package com.zuno.app

import com.zuno.app.data.DownloadRecord
import com.zuno.app.data.ExtractException
import com.zuno.app.data.Partial
import com.zuno.app.data.Platform
import com.zuno.app.data.ProblemReport
import com.zuno.app.data.ResumableDownload
import com.zuno.app.ui.screens.matches
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class ResumeTest {
    private val whole = ByteArray(300_000) { (it * 31 % 251).toByte() }

    /** A tiny web server. [answer] gets the request number and its Range start; it returns headers, and the bytes to send before hanging up. */
    private class Site(private val answer: (Int, Int?) -> Pair<String, ByteArray>) : AutoCloseable {
        private val socket = ServerSocket(0)
        val requests = CopyOnWriteArrayList<String>()
        val url = "http://127.0.0.1:${socket.localPort}/video.mp4"
        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) runCatching {
                    socket.accept().use { s ->
                        val r = s.getInputStream().bufferedReader()
                        val head = generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.joinToString("\n")
                        requests += head
                        val from = Regex("(?i)range: bytes=(\\d+)-").find(head)?.groupValues?.get(1)?.toInt()
                        val (headers, bytes) = answer(requests.size, from)
                        s.getOutputStream().apply { write("HTTP/1.1 $headers\r\nConnection: close\r\n\r\n".toByteArray()); write(bytes); flush() }
                    }
                }
            }
        }
        override fun close() = socket.close()
    }

    private fun full(tag: String = "\"a\"") = "200 OK\r\nContent-Type: video/mp4\r\nETag: $tag\r\nContent-Length: ${whole.size}"
    private fun rest(from: Int) = "206 Partial Content\r\nContent-Type: video/mp4\r\nContent-Range: bytes $from-${whole.size - 1}/${whole.size}\r\nContent-Length: ${whole.size - from}"
    private fun part() = Partial(File.createTempFile("zuno", ".part").apply { deleteOnExit() })
    private fun get(site: Site, part: Partial, tries: Int = 3) = runBlocking {
        ResumableDownload(OkHttpClient(), List(tries) { 1L }).fetch(Request.Builder().url(site.url).build(), part, {}, {}, { _, _ -> })
    }

    @Test fun carriesOnAfterADrop() = Site { n, from ->
        if (n == 1) full() to whole.copyOf(100_000) else rest(from!!) to whole.copyOfRange(from, whole.size)
    }.use { site ->
        val p = part(); get(site, p)
        assertArrayEquals(whole, p.file.readBytes())
        assertEquals(2, site.requests.size)
        assertTrue(site.requests[1].contains("If-Range: \"a\""))
    }

    @Test fun tryAgainContinuesAFailedDownload() {
        var online = false
        Site { _, from -> if (!online) full() to whole.copyOf(100_000) else rest(from!!) to whole.copyOfRange(from, whole.size) }.use { site ->
            val p = part()
            assertThrows(IOException::class.java) { get(site, p, tries = 0) }
            val kept = p.file.length()
            assertTrue(kept > 0)
            online = true
            get(site, p)
            assertArrayEquals(whole, p.file.readBytes())
            assertTrue(site.requests.last().contains("bytes=$kept-"))
        }
    }

    @Test fun startsAgainWhenTheSiteCannotResume() = Site { n, _ -> full() to if (n == 1) whole.copyOf(100_000) else whole }.use { site ->
        val p = part(); get(site, p)
        assertArrayEquals(whole, p.file.readBytes())
    }

    @Test fun neverJoinsADifferentFile() = Site { n, from ->
        when {
            n == 1 -> full() to whole.copyOf(100_000)
            from != null -> "206 Partial Content\r\nContent-Range: bytes $from-999999/1000000\r\nContent-Length: 5" to ByteArray(5)
            else -> full("\"b\"") to whole
        }
    }.use { site ->
        val p = part()
        // The piece is thrown away rather than joined; trying again downloads the whole file.
        runCatching { get(site, p) }
        get(site, p)
        assertArrayEquals(whole, p.file.readBytes())
    }

    @Test fun webPagesAndRefusalsAreNotRetried() {
        Site { _, _ -> "200 OK\r\nContent-Type: text/html\r\nContent-Length: 4" to "<ht>".toByteArray() }.use { site ->
            assertThrows(IOException::class.java) { get(site, part()) }
            assertEquals(1, site.requests.size)
        }
        Site { _, _ -> "403 Forbidden\r\nContent-Length: 0" to ByteArray(0) }.use { site ->
            assertThrows(IOException::class.java) { get(site, part()) }
            assertEquals(1, site.requests.size)
        }
    }

    @Test fun reportsLeaveOutTrackingAndSecrets() {
        assertEquals("https://www.instagram.com/reel/C9/", ProblemReport.shareable("https://www.instagram.com/reel/C9/?igsh=abc&utm_source=x#f"))
        assertEquals("https://www.facebook.com/watch?v=12", ProblemReport.shareable("https://me:pw@www.facebook.com/watch?v=12&fbclid=z"))
        val url = ProblemReport.url("https://x.com/a/status/1?s=20", "It broke & stopped", "1.8.0", "14", "Pixel")
        assertTrue(url.startsWith("https://github.com/osamabinjannat/zuno/issues/new?title=X"))
        assertFalse(url.contains("s=20") || url.contains("s%3D20"))
        assertTrue(url.contains("%26%20stopped"))
    }

    @Test fun onlyFixableProblemsAreReported() {
        assertTrue(ProblemReport.worthIt(ExtractException("TikTok changed its page format.")))
        assertTrue(ProblemReport.worthIt(IOException("HTTP 403: the site refused the download.")))
        assertFalse(ProblemReport.worthIt(ExtractException("This TikTok is private.", definitive = true)))
        assertFalse(ProblemReport.worthIt(UnknownHostException("x.com")))
        assertFalse(ProblemReport.worthIt(IOException("HTTP 404: the file is no longer there.")))
        assertFalse(ProblemReport.worthIt(IOException("write failed: ENOSPC (No space left on device)")))
    }

    @Test fun librarySearch() {
        val r = DownloadRecord("1", "", Platform.INSTAGRAM, "Rain on the tin roof", "content://x/1", "video/mp4", 1, 1)
        assertTrue(matches(r, "")); assertTrue(matches(r, " RAIN insta ")); assertFalse(matches(r, "rain tiktok"))
    }
}
