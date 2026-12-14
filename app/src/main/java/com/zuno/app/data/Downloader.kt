package com.zuno.app.data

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
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

class Downloader(
    private val http: OkHttpClient,
    private val saver: MediaSaver,
    private val history: HistoryStore,
    private val scope: CoroutineScope,
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val calls = ConcurrentHashMap<String, Call>()

    fun enqueue(info: MediaInfo, item: MediaItem, index: Int): String {
        val id = UUID.randomUUID().toString()
        val base = info.title?.trim()?.take(80)?.ifBlank { null } ?: "${info.platform.label} ${item.type.label.lowercase()}"
        val title = if (info.items.size > 1) "$base · ${index + 1}" else base
        val task = DownloadTask(id, title, info.platform, item.type, item.thumb ?: info.thumbnail)
        _tasks.update { listOf(task) + it }
        jobs[id] = scope.launch(Dispatchers.IO) { execute(task, info, item) }
        return id
    }

    fun cancel(id: String) {
        update(id) { it.copy(state = TaskState.CANCELLED) }
        calls.remove(id)?.cancel()
        jobs.remove(id)?.cancel()
    }

    fun dismiss(id: String) {
        _tasks.update { list -> list.filterNot { it.id == id && !it.active } }
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.active } }
    }

    private fun update(id: String, f: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    private suspend fun execute(task: DownloadTask, info: MediaInfo, item: MediaItem) {
        val job = coroutineContext[Job]
        update(task.id) { it.copy(state = TaskState.RUNNING) }
        try {
            val rb = Request.Builder().url(item.url).header("User-Agent", BROWSER_UA)
            item.headers.forEach { (k, v) -> rb.header(k, v) }
            val call = http.newCall(rb.build())
            calls[task.id] = call
            val (uri, mime, written) = call.execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Server responded with ${resp.code}")
                val body = resp.body ?: throw IOException("Empty response")
                val total = body.contentLength().takeIf { it > 0 }
                    ?: resp.header("Estimated-Content-Length")?.toLongOrNull() ?: -1L
                val mime = pickMime(body.contentType()?.let { "${it.type}/${it.subtype}" }, item)
                val name = fileName(info.platform, mime)
                update(task.id) { it.copy(total = total, mime = mime) }

                var written = 0L
                var lastEmit = 0L
                val uri = saver.save(name, mime) { out ->
                    val input = body.byteStream()
                    val buf = ByteArray(64 * 1024)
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
                            update(task.id) { it.copy(bytes = w) }
                        }
                    }
                }
                Triple(uri, mime, written)
            }
            history.add(
                DownloadRecord(
                    id = task.id, sourceUrl = info.sourceUrl, platform = info.platform, title = task.title,
                    mediaUri = uri.toString(), mime = mime, size = written, createdAt = System.currentTimeMillis(),
                )
            )
            update(task.id) { it.copy(state = TaskState.DONE, bytes = written, total = written, resultUri = uri) }
        } catch (e: CancellationException) {
            update(task.id) { it.copy(state = TaskState.CANCELLED) }
        } catch (e: Exception) {
            update(task.id) {
                if (it.state == TaskState.CANCELLED) it
                else it.copy(state = TaskState.FAILED, error = e.message ?: "Download failed")
            }
        } finally {
            calls.remove(task.id)
            jobs.remove(task.id)
        }
    }

    private fun pickMime(contentType: String?, item: MediaItem): String {
        val ct = contentType?.lowercase()
        if (ct != null && Extractor.typeFromMime(ct) != null) return ct
        val ext = item.filename?.substringAfterLast('.', "")?.lowercase()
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
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: mime.substringAfter('/')
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tag = platform.label.filter { it.isLetter() }
        return "ZUNO_${tag}_${stamp}_${UUID.randomUUID().toString().take(4)}.$ext"
    }
}
