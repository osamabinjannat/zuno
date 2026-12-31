package com.zuno.app.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Reads a public TikTok post straight from tiktok.com: the post page embeds its data as JSON in
 * the __UNIVERSAL_DATA_FOR_REHYDRATION__ script. Handles videos and photo slideshows.
 *
 * TikTok usually answers apps with a browser check. [resolve] then throws with a browserUrl, the UI
 * opens that page in a WebView, and [fromBrowser] reads the same data once the page has loaded.
 */
class TikTokExtractor(private val http: OkHttpClient, private val cookies: MemoryCookieJar) {

    private val idRe = Regex("/(?:video|photo|v)/(\\d{8,})")
    private val dataRe = Regex(
        "<script[^>]+id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>",
        RegexOption.DOT_MATCHES_ALL,
    )

    fun resolve(url: String): MediaInfo {
        val id = idRe.find(url)?.groupValues?.get(1)
            ?: idRe.find(finalUrl(http, url, DESKTOP_UA))?.groupValues?.get(1)
            ?: throw ExtractException("Couldn't find a TikTok video in this link.", definitive = true)

        val pageUrl = "https://www.tiktok.com/@i/video/$id"
        val html = http.newCall(
            Request.Builder().url(pageUrl)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw ExtractException("TikTok responded with HTTP ${resp.code}. Try again in a moment.")
            readCapped(resp.body ?: throw ExtractException("Empty response from TikTok."), 4_000_000)
        }

        if ("_wafchallengeid" in html || "Please wait..." in html && html.length < 5_000) {
            throw ExtractException(
                "TikTok only opens in a browser. Paste this link on its own, and ZUNO will open it for you.",
                browserUrl = pageUrl,
            )
        }
        val raw = dataRe.find(html)?.groupValues?.get(1)
            ?: throw ExtractException("TikTok didn't return the post data. It may be limiting requests, so try again shortly.")
        val scope = runCatching {
            JSONObject(raw).getJSONObject("__DEFAULT_SCOPE__").getJSONObject("webapp.video-detail")
        }.getOrNull() ?: throw ExtractException("TikTok changed its page format. Check for a ZUNO update in Settings.")

        return parse(url, scope) { headersFor(it, DESKTOP_UA) }
    }

    /** Reads the post data taken from a loaded TikTok page. [cookieHeader] is that browser's cookies. */
    fun fromBrowser(url: String, scope: JSONObject, cookieHeader: String?, userAgent: String): MediaInfo {
        // Into the shared jar, not just the headers: OkHttp replaces a Cookie header with the jar's own.
        cookieHeader?.let { cookies.importHeader("tiktok.com", it) }
        return parse(url, scope) { headersFor(it, userAgent) }
    }

    /** TikTok's CDN checks the Referer and the session cookies from the page request. */
    private fun headersFor(mediaUrl: String, userAgent: String): Map<String, String> {
        val h = mutableMapOf("Referer" to "https://www.tiktok.com/", "User-Agent" to userAgent)
        mediaUrl.toHttpUrlOrNull()?.let { cookies.headerFor(it) }?.let { h["Cookie"] = it }
        return h
    }

    companion object {
        /** Turns the page's "webapp.video-detail" object into downloadable media. */
        internal fun parse(url: String, scope: JSONObject, headersFor: (String) -> Map<String, String>): MediaInfo {
            val detail = scope.optJSONObject("itemInfo")?.optJSONObject("itemStruct")
                ?: throw when (scope.optInt("statusCode")) {
                    10216, 10222 -> ExtractException("This TikTok is private.", definitive = true)
                    // Also used for posts set to "Only me", which carry their own message.
                    10204 -> if (scope.optString("statusMsg") == "status_self_see") ExtractException("This TikTok is private.", definitive = true)
                    else ExtractException("This TikTok was deleted or doesn't exist.", definitive = true)
                    else -> ExtractException("TikTok didn't share this post (code ${scope.optInt("statusCode")}).")
                }
            if (detail.optBoolean("isContentClassified")) {
                throw ExtractException("This TikTok is age-restricted and needs a logged-in account.", definitive = true)
            }

            val title = detail.optString("desc").trim().ifBlank { null }
                ?: detail.optJSONObject("author")?.optString("uniqueId")?.ifBlank { null }?.let { "@$it" }

            // Photo slideshow
            val images = detail.optJSONObject("imagePost")?.optJSONArray("images")
            if (images != null && images.length() > 0) {
                val items = (0 until images.length()).mapNotNull { i ->
                    val list = images.optJSONObject(i)?.optJSONObject("imageURL")?.optJSONArray("urlList") ?: return@mapNotNull null
                    val urls = (0 until list.length()).map { list.optString(it) }.filter { it.startsWith("http") }
                    val best = urls.firstOrNull { ".jpeg?" in it } ?: urls.firstOrNull() ?: return@mapNotNull null
                    MediaItem(best, MediaType.IMAGE, best, headers = headersFor(best))
                }
                if (items.isEmpty()) throw ExtractException("No photos found in this TikTok.")
                return MediaInfo(url, Platform.TIKTOK, title, items.first().thumb, items, false, "TikTok")
            }

            val video = detail.optJSONObject("video") ?: throw ExtractException("No video found in this TikTok.")
            val variants = variants(video)
            val play = variants.firstOrNull()?.url
                ?: video.optString("playAddr").ifBlank { null }
                ?: video.optString("downloadAddr").ifBlank { null }
                ?: throw ExtractException("TikTok didn't provide a playable video for this post.")
            val cover = video.optString("cover").ifBlank { null } ?: video.optString("originCover").ifBlank { null }
            return MediaInfo(
                sourceUrl = url, platform = Platform.TIKTOK, title = title, thumbnail = cover,
                items = listOf(MediaItem(play, MediaType.VIDEO, cover, headers = headersFor(play), variants = variants.takeIf { it.size > 1 }.orEmpty())),
                supportsQuality = variants.size > 1, via = "TikTok",
            )
        }

        /** Every size TikTok lists, best first. At equal size H.264 wins, since more apps can play it. */
        internal fun variants(video: JSONObject): List<MediaVariant> {
            val list = video.optJSONArray("bitrateInfo") ?: return emptyList()
            return (0 until list.length()).mapNotNull { i ->
                val o = list.optJSONObject(i) ?: return@mapNotNull null
                val play = o.optJSONObject("PlayAddr") ?: return@mapNotNull null
                val urls = play.optJSONArray("UrlList") ?: return@mapNotNull null
                // The www.tiktok.com address in this list refuses downloads; the CDN ones work.
                val file = (0 until urls.length()).map { urls.optString(it) }
                    .firstOrNull { it.startsWith("https://") && !it.startsWith("https://www.tiktok.com/") } ?: return@mapNotNull null
                val side = minOf(play.optInt("Width"), play.optInt("Height"))
                if (side <= 0) return@mapNotNull null
                Triple(MediaVariant("${side}p", file, side), o.optString("CodecType").startsWith("h264"), o.optLong("Bitrate"))
            }
                .sortedWith(compareByDescending<Triple<MediaVariant, Boolean, Long>> { it.first.height }.thenByDescending { it.second }.thenByDescending { it.third })
                .map { it.first }
                .distinctBy { it.height }
        }
    }
}
