package com.zuno.app.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Reads a public Facebook video or reel from its web page, which lists the video's own HD and SD
 * files for the browser's player. Share links (fb.watch, /share/v/, /share/r/) are followed first.
 * Videos that need a login (private, friends-only, some groups) aren't available this way.
 */
class FacebookExtractor(private val http: OkHttpClient) {

    private val idRes = listOf(
        Regex("/videos/(?:[^/?#]+/)?(\\d{6,})"),
        Regex("[?&]v=(\\d{6,})"),
        Regex("/reels?/(\\d{6,})"),
        Regex("video_id=(\\d{6,})"),
    )

    fun resolve(url: String): MediaInfo {
        val target = if (idRes.any { it.containsMatchIn(url) }) url else finalUrl(http, url, DESKTOP_UA)
        if (Regex("/login|/checkpoint", RegexOption.IGNORE_CASE).containsMatchIn(target)) throw loginNeeded()
        val id = idRes.firstNotNullOfOrNull { it.find(target)?.groupValues?.get(1) }

        val (finalPath, html) = http.newCall(
            Request.Builder().url(target)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Dest", "document")
                .build(),
        ).execute().use { resp ->
            if (resp.code == 404) throw ExtractException("This Facebook video was deleted, or the link is wrong.", definitive = true)
            if (!resp.isSuccessful) throw ExtractException("Facebook responded with HTTP ${resp.code}. Try again in a moment.")
            resp.request.url.encodedPath to resp.body?.let { readCapped(it, 4_000_000) }.orEmpty()
        }
        if (Regex("/login|/checkpoint", RegexOption.IGNORE_CASE).containsMatchIn(finalPath)) throw loginNeeded()

        val hd = pick(html, "browser_native_hd_url", id)
        val sd = pick(html, "browser_native_sd_url", id)
        val best = hd ?: sd ?: throw if (html.contains("login_form") && !html.contains("browser_native")) loginNeeded()
        else ExtractException("Couldn't find a public video at this Facebook link. Photos and posts without video aren't supported yet.")

        val thumb = meta(html, "og:image")
        val variants = listOfNotNull(hd?.let { MediaVariant("HD", it, 720) }, sd?.let { MediaVariant("SD", it, 360) })
        return MediaInfo(
            sourceUrl = url, platform = Platform.FACEBOOK, title = title(html), thumbnail = thumb,
            items = listOf(MediaItem(best, MediaType.VIDEO, thumb, variants = if (variants.size > 1) variants else emptyList())),
            supportsQuality = variants.size > 1, via = "Facebook",
        )
    }

    /** The page can also describe suggested videos, so prefer the occurrence next to this video's id. */
    private fun pick(html: String, key: String, id: String?): String? {
        val matches = Regex("\"$key\":\"([^\"]+)\"").findAll(html).toList()
        val chosen = matches.firstOrNull { m -> id != null && html.regionContains(m.range.first, id) } ?: matches.firstOrNull()
        return chosen?.let { runCatching { JSONObject("{\"u\":\"${it.groupValues[1]}\"}").getString("u") }.getOrNull() }
            ?.takeIf { it.startsWith("https://") }
    }

    private fun String.regionContains(at: Int, needle: String): Boolean =
        substring((at - 4000).coerceAtLeast(0), (at + 4000).coerceAtMost(length)).contains(needle)

    private fun meta(html: String, prop: String): String? =
        Regex("<meta[^>]+property=\"$prop\"[^>]+content=\"([^\"]+)\"").find(html)?.groupValues?.get(1)?.let(Extractor::decodeEntities)

    /** "2.8M views · 1.3K reactions | How to share… | Facebook" → "How to share…" */
    private fun title(html: String): String? {
        val raw = meta(html, "og:title") ?: return null
        val parts = raw.split(" | ").map { it.trim() }.filter { it.isNotEmpty() && it != "Facebook" }
        return parts.lastOrNull { !Regex("^[\\d.,]+[KMB]? (views|reactions)").containsMatchIn(it) }?.take(90)
    }

    private fun loginNeeded() = ExtractException(
        "Facebook only shows this video to logged-in people, so ZUNO can't save it. Public videos and reels work.",
        definitive = true,
    )
}
