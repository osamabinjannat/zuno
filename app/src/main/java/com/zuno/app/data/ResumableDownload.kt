package com.zuno.app.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** A file that may be only partly here, with what's needed to ask the site for the rest. */
class Partial(val file: File) {
    /** The full size, or -1 when the site didn't say. */
    var total = -1L
        internal set
    var contentType: String? = null
        internal set
    /** The site's name for this exact version of the file, so two versions are never joined together. */
    internal var validator: String? = null

    /** Without a size or a version there's no way to tell whether the rest still belongs to this file. */
    internal val resumable get() = file.length() > 0 && (validator != null || total > 0)
}

/**
 * Downloads into a [Partial]. When the connection drops it waits and carries on from the same place.
 * If it has to give up, a later [fetch] with the same [Partial] continues too. Sites that don't
 * support this simply start the file again.
 */
class ResumableDownload(
    private val http: OkHttpClient,
    private val waits: List<Long> = listOf(1_000, 2_000, 4_000, 8_000, 15_000),
) {
    private class Dropped(cause: IOException) : IOException(cause.message, cause)

    /** [onCall] gets each request, so it can be cancelled. [onProgress] gets bytes here, and bytes in all (or -1). */
    suspend fun fetch(request: Request, part: Partial, onCall: (Call) -> Unit, onWaiting: (Boolean) -> Unit, onProgress: (Long, Long) -> Unit) {
        var failures = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val before = part.file.length()
            try {
                attempt(request, part, onCall, onProgress) { onWaiting(false) }
                return
            } catch (e: Dropped) {
                currentCoroutineContext().ensureActive()
                if (part.file.length() > before) failures = 0
                // Nothing to carry on from, or it keeps failing: tell the person.
                if (!part.resumable || failures >= waits.size) throw e.cause ?: e
                onWaiting(true)
                delay(waits[failures++])
            }
        }
    }

    private suspend fun attempt(request: Request, part: Partial, onCall: (Call) -> Unit, onProgress: (Long, Long) -> Unit, onConnected: () -> Unit) {
        val job = currentCoroutineContext()
        val have = if (part.resumable) part.file.length() else 0L
        // Already complete: only what comes after the download had failed.
        if (have > 0 && have == part.total) { onProgress(have, have); return }
        // Without compression, positions in the file and in the response are the same.
        val rb = request.newBuilder().header("Accept-Encoding", "identity")
        if (have > 0) {
            rb.header("Range", "bytes=$have-")
            part.validator?.let { rb.header("If-Range", it) }
        }
        val call = http.newCall(rb.build())
        onCall(call)
        job.ensureActive()
        val response = try { call.execute() } catch (e: IOException) { throw Dropped(e) }
        response.use { resp ->
            if (resp.code == 416 && have > 0) {
                // The saved piece doesn't fit the file any more. Start again.
                forget(part)
                throw Dropped(IOException("The download was interrupted. Try again."))
            }
            if (resp.code in 500..599 && have > 0) throw Dropped(IOException(httpMessage(resp.code)))
            if (!resp.isSuccessful) throw IOException(httpMessage(resp.code))
            val append = resp.code == 206 && have > 0
            if (append && !continues(resp, have, part.total)) {
                forget(part)
                throw Dropped(IOException("The download was interrupted. Try again."))
            }
            val body = resp.body ?: throw IOException("The site sent an empty file. Try again.")
            val type = body.contentType()?.let { "${it.type}/${it.subtype}" }?.lowercase()
            // A login, consent or expired-link page must not be saved as a video or photo.
            if (type != null && (type.startsWith("text/") || type.contains("json") || type.contains("xml"))) throw IOException(WEB_PAGE)
            if (!append) {
                if (body.contentLength() == 0L) throw IOException("The site sent an empty file. Try again.")
                part.total = body.contentLength()
                part.contentType = type
                // A weak ETag ("W/…") may not be used to continue a file.
                part.validator = resp.header("ETag")?.takeIf { it.startsWith("\"") } ?: resp.header("Last-Modified")
            }
            val shownTotal = if (part.total > 0) part.total else resp.header("Estimated-Content-Length")?.toLongOrNull() ?: -1L
            onConnected()
            FileOutputStream(part.file, append).use { out ->
                val input = body.byteStream()
                val buf = ByteArray(64 * 1024)
                var done = if (append) have else 0L
                onProgress(done, shownTotal)
                while (true) {
                    job.ensureActive()
                    val n = try { input.read(buf) } catch (e: IOException) { throw Dropped(e) }
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress(done, shownTotal)
                }
                if (done == 0L) throw IOException("The site sent an empty file. Try again.")
                if (part.total < 0) part.total = done
            }
        }
    }

    /** The site really is sending the rest of the same file: "bytes 500-999/1000". */
    private fun continues(resp: Response, have: Long, total: Long): Boolean {
        val m = Regex("bytes (\\d+)-\\d+/(\\d+|\\*)").find(resp.header("Content-Range").orEmpty()) ?: return false
        val size = m.groupValues[2].toLongOrNull()
        return m.groupValues[1].toLong() == have && (size == null || total <= 0 || size == total)
    }

    private fun forget(part: Partial) {
        part.file.delete()
        part.total = -1
        part.validator = null
    }

    private fun httpMessage(code: Int) = when (code) {
        401, 403 -> "HTTP $code: the site refused the download. The link may have expired: fetch it again and retry."
        404, 410 -> "HTTP $code: the file is no longer there. It may have been deleted."
        429 -> "HTTP 429: the site is limiting requests. Wait a few minutes and try again."
        in 500..599 -> "HTTP $code: the site is having problems. Try again later."
        else -> "HTTP $code: the download failed. Try again."
    }

    companion object {
        const val WEB_PAGE = "The site sent a web page instead of the file. The link may have expired: fetch it again and retry."
    }
}
