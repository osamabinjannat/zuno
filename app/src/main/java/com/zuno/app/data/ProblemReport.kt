package com.zuno.app.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * "Report a problem": a filled-in GitHub issue, opened in the browser. ZUNO itself sends nothing.
 * The person reads it there and decides whether to post it.
 */
object ProblemReport {
    fun url(link: String, error: String, appVersion: String, android: String, phone: String): String {
        val platform = Platform.detect(link)
        val body = """
            |<!-- This report will be public. Delete anything you don't want to share, then press the green button. -->
            |**Link:** ${shareable(link)}
            |**What ZUNO said:** $error
            |**ZUNO:** $appVersion
            |**Phone:** $phone, Android $android
            |
            |**Anything else?** (for example: does the post open in a browser without logging in?)
            |
        """.trimMargin()
        return "https://github.com/${Updater.REPO}/issues/new".toHttpUrl().newBuilder()
            .addQueryParameter("title", "${platform.label}: couldn't save a post")
            .addQueryParameter("body", body)
            .build().toString()
    }

    /** The link without tracking or access codes: only the parts that say which post it is. */
    fun shareable(link: String): String {
        val u = runCatching { link.trim().toHttpUrl() }.getOrNull() ?: return "(not a full link)"
        return u.newBuilder().username("").password("").fragment(null).query(null).apply {
            Platform.KEEP_QUERY.forEach { k -> u.queryParameter(k)?.let { addQueryParameter(k, it) } }
        }.build().toString()
    }

    /** True for failures a new ZUNO version could fix, not for a lost connection or a private post. */
    fun worthIt(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return when {
            e is ExtractException -> !e.needsSetup && !e.definitive && e.browserUrl == null &&
                !msg.startsWith("Network error") && !msg.startsWith("WhatsApp links")
            e is UnknownHostException || e is InterruptedIOException || e is SocketException || e is ConnectException || e is SSLException -> false
            e is SecurityException -> false
            e is IOException -> msg == ResumableDownload.WEB_PAGE || (msg.startsWith("HTTP 4") && listOf("404", "410", "429").none { it in msg.take(8) })
            else -> true
        }
    }
}
