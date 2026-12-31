package com.zuno.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import android.os.SystemClock
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * Runs downloads on the app scope and publishes their progress. [onWork] is called whenever a
 * download starts, so the app can keep a foreground service (and its notification) alive while
 * anything is still running, even after the user leaves the app.
 */
class Downloader(
    private val http: OkHttpClient,
    private val saver: MediaSaver,
    private val history: HistoryStore,
    private val scope: CoroutineScope,
    private val cacheDir: File,
    private val onWork: () -> Unit,
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val calls = ConcurrentHashMap<String, Call>()
    /** What each listed download was asked to fetch, so a failed one can be tried again. */
    private val requests = ConcurrentHashMap<String, Order>()
    /** At most three files at once, so big carousels don't flood the connection or get throttled. */
    private val slots = Semaphore(3)

    /** Queues one item. With [audioOnly], a video's sound is saved as an M4A file instead. */
    fun enqueue(info: MediaInfo, item: MediaItem, index: Int, audioOnly: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        val asAudio = audioOnly && item.type == MediaType.VIDEO
        val base = info.title?.trim()?.take(80)?.ifBlank { null } ?: "${info.platform.label} ${item.type.label.lowercase()}"
        val title = (if (info.items.size > 1) "$base · ${index + 1}" else base) + if (asAudio) " (audio)" else ""
        val task = DownloadTask(id, title, info.platform, if (asAudio) MediaType.AUDIO else item.type, item.thumb ?: info.thumbnail)
        start(task, Order(info, item, asAudio)) { listOf(task) + it }
        return id
    }

    /** Runs a failed or cancelled download again, in the same place in the list. */
    fun retry(id: String) {
        val order = requests[id] ?: return
        val old = _tasks.value.firstOrNull { it.id == id && !it.active } ?: return
        requests.remove(id)
        // A new id, so whatever is left of the first attempt can't touch this one.
        val task = DownloadTask(UUID.randomUUID().toString(), old.title, old.platform, old.type, old.thumb)
        start(task, order) { list -> list.map { if (it.id == id) task else it } }
    }

    private fun start(task: DownloadTask, order: Order, place: (List<DownloadTask>) -> List<DownloadTask>) {
        val id = task.id
        requests[id] = order
        _tasks.update(place)
        val job = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) { slots.withPermit { execute(task, order.info, order.item, order.asAudio) } }
        jobs[id] = job
        job.start()
        runCatching { onWork() }
    }

    fun cancel(id: String) {
        update(id) { if (it.active) it.copy(state = TaskState.CANCELLED) else it }
        calls.remove(id)?.cancel()
        jobs.remove(id)?.cancel()
    }

    fun cancelAll() = _tasks.value.filter { it.active }.forEach { cancel(it.id) }

    fun dismiss(id: String) {
        _tasks.update { list -> list.filterNot { it.id == id && !it.active } }
        forget()
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.active } }
        forget()
    }

    private fun forget() {
        val listed = _tasks.value.map { it.id }.toSet()
        requests.keys.filter { it !in listed }.forEach { requests.remove(it) }
    }

    private class Order(val info: MediaInfo, val item: MediaItem, val asAudio: Boolean)

    private fun update(id: String, f: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    private suspend fun execute(task: DownloadTask, info: MediaInfo, item: MediaItem, asAudio: Boolean) {
        val job = coroutineContext[Job]
        update(task.id) { if (it.state == TaskState.QUEUED) it.copy(state = TaskState.RUNNING) else it }
        try {
            if (job?.isActive == false) throw CancellationException()
            if (asAudio) {
                update(task.id) { it.copy(note = "Checking the sound…") }
                val headers = mapOf("User-Agent" to BROWSER_UA) + item.headers
                // The check reads the video's header over the network. It runs on its own so a slow
                // server can't hold the download up: after 12 seconds the normal download goes ahead.
                val check = scope.async(Dispatchers.IO) { AudioExtractor.probe(item.url, headers) }
                val problem = withTimeoutOrNull(12_000) { check.await() }
                if (problem != null) throw IOException(problem)
                update(task.id) { it.copy(note = null) }
            }
            val rb = Request.Builder().url(item.url).header("User-Agent", BROWSER_UA)
            item.headers.forEach { (k, v) -> rb.header(k, v) }
            val call = http.newCall(rb.build())
            calls[task.id] = call
            val (uri, mime, written) = call.execute().use { resp ->
                if (!resp.isSuccessful) throw IOException(httpMessage(resp.code))
                val body = resp.body ?: throw IOException("The site sent an empty file. Try again.")
                // A login, consent or expired-link page must not be saved as a video or photo.
                val ct = body.contentType()?.let { "${it.type}/${it.subtype}" }?.lowercase()
                if (ct != null && (ct.startsWith("text/") || ct.contains("json") || ct.contains("xml"))) {
                    throw IOException("The site sent a web page instead of the file. The link may have expired: fetch it again and retry.")
                }
                if (body.contentLength() == 0L) throw IOException("The site sent an empty file. Try again.")
                val total = body.contentLength().takeIf { it > 0 }
                    ?: resp.header("Estimated-Content-Length")?.toLongOrNull() ?: -1L
                update(task.id) { it.copy(total = total) }

                if (asAudio) {
                    val video = File(cacheDir, "zuno_${task.id}.mp4")
                    val audio = File(cacheDir, "zuno_${task.id}.m4a")
                    try {
                        FileOutputStream(video).use { copyWithProgress(body, it, task.id, job) }
                        update(task.id) { it.copy(note = "Extracting audio…") }
                        AudioExtractor.extract(video, audio)
                        val m = "audio/mp4"
                        val uri = saver.save(fileName(info.platform, m), m) { out -> audio.inputStream().use { it.copyTo(out) } }
                        Triple(uri, m, audio.length())
                    } finally {
                        video.delete()
                        audio.delete()
                    }
                } else {
                    val m = pickMime(body.contentType()?.let { "${it.type}/${it.subtype}" }, item)
                    update(task.id) { it.copy(mime = m) }
                    var written = 0L
                    val uri = saver.save(fileName(info.platform, m), m) { out ->
                        written = copyWithProgress(body, out, task.id, job)
                        if (written == 0L) throw IOException("The site sent an empty file. Try again.")
                    }
                    Triple(uri, m, written)
                }
            }
            history.add(
                DownloadRecord(
                    id = task.id, sourceUrl = info.sourceUrl, platform = info.platform, title = task.title,
                    mediaUri = uri.toString(), mime = mime, size = written, createdAt = System.currentTimeMillis(),
                )
            )
            update(task.id) { it.copy(state = TaskState.DONE, bytes = written, total = written, resultUri = uri, mime = mime, note = null) }
        } catch (e: CancellationException) {
            update(task.id) { it.copy(state = TaskState.CANCELLED, note = null) }
        } catch (e: Exception) {
            update(task.id) {
                if (it.state == TaskState.CANCELLED) it
                else it.copy(state = TaskState.FAILED, error = describeError(e), note = null)
            }
        } finally {
            calls.remove(task.id)
            jobs.remove(task.id)
        }
    }

    /** Copies the response into [out], publishing progress about eight times a second. */
    private fun copyWithProgress(body: ResponseBody, out: OutputStream, id: String, job: Job?): Long {
        val input = body.byteStream()
        val buf = ByteArray(64 * 1024)
        var written = 0L
        var lastEmit = 0L
        while (true) {
            if (job?.isActive == false) throw CancellationException()
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            written += n
            val now = SystemClock.uptimeMillis()
            if (now - lastEmit > 120) {
                lastEmit = now
                val w = written
                update(id) { it.copy(bytes = w) }
            }
        }
        return written
    }

    private fun httpMessage(code: Int) = when (code) {
        401, 403 -> "HTTP $code: the site refused the download. The link may have expired: fetch it again and retry."
        404, 410 -> "HTTP $code: the file is no longer there. It may have been deleted."
        429 -> "HTTP 429: the site is limiting requests. Wait a few minutes and try again."
        in 500..599 -> "HTTP $code: the site is having problems. Try again later."
        else -> "HTTP $code: the download failed. Try again."
    }

    private fun pickMime(contentType: String?, item: MediaItem): String {
        val ct = contentType?.lowercase()
        if (ct != null && Extractor.typeFromMime(ct) != null) return ct
        val ext = item.filename?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: item.url.substringBefore('?').substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 }
        ext?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }?.let { return it }
        return when (item.type) {
            MediaType.VIDEO -> "video/mp4"
            MediaType.IMAGE -> "image/jpeg"
            MediaType.AUDIO -> "audio/mpeg"
        }
    }

    private fun fileName(platform: Platform, mime: String): String {
        val ext = when (mime) {
            "image/jpeg" -> "jpg"
            "audio/mpeg" -> "mp3"
            "audio/mp4" -> "m4a"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: mime.substringAfter('/')
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tag = platform.label.filter { it.isLetter() }
        return "ZUNO_${tag}_${stamp}_${UUID.randomUUID().toString().take(4)}.$ext"
    }
}
