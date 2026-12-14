package com.zuno.app.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads a public Pinterest pin from its web page. Pinterest describes each pin for search engines in
 * schema.org data on the page: the full-size image for photo pins, and a direct MP4 for video pins.
 * Falls back to the page's Open Graph image. Short pin.it links are followed first.
 */
class PinterestExtractor(private val http: OkHttpClient) {

    private val pinRe = Regex("pinterest\\.[a-z.]+/pin/(?:[^/?#]*--)?(\\d{6,})")
    private val ldRe = Regex("<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)

    fun resolve(url: String): MediaInfo {
        val id = pinRe.find(url)?.groupValues?.get(1)
            ?: pinRe.find(finalUrl(http, url, DESKTOP_UA))?.groupValues?.get(1)
            ?: throw ExtractException("Couldn't find a pin in this Pinterest link. Use a link to a specific pin.", definitive = true)

        val pageUrl = "https://www.pinterest.com/pin/$id/"
        val html = http.newCall(
            Request.Builder().url(pageUrl).header("User-Agent", DESKTOP_UA).header("Accept-Language", "en").build(),
        ).execute().use { resp ->
            if (resp.code == 404) throw ExtractException("This pin was deleted, or it's private.", definitive = true)
            if (!resp.isSuccessful) throw ExtractException("Pinterest responded with HTTP ${resp.code}. Try again in a moment.")
            resp.body?.let { readCapped(it, 3_000_000) }.orEmpty()
        }.replace("\\u002F", "/")

        var title: String? = null
        var video: MediaItem? = null
        var image: String? = null
        for (block in ldRe.findAll(html)) {
            val nodes = runCatching { JSONObject(block.groupValues[1]) }.map { listOf(it) }
                .recoverCatching { JSONArray(block.groupValues[1]).let { a -> (0 until a.length()).mapNotNull(a::optJSONObject) } }
                .getOrNull() ?: continue
            for (n in nodes) {
                when (n.optString("@type")) {
                    // Pages also describe related pins, so only take the video whose @id is this pin.
                    "VideoObject" -> if (video == null && n.optString("@id").contains("/pin/$id")) {
                        val mp4 = n.optString("contentUrl").takeIf { it.startsWith("http") && it.contains(".mp4") }
                        if (mp4 != null) {
                            video = MediaItem(mp4, MediaType.VIDEO, firstString(n.opt("thumbnailUrl")), headers = mapOf("Referer" to "https://www.pinterest.com/"))
                            title = title ?: n.optString("name").ifBlank { null }
                        }
                    }
                    "SocialMediaPosting", "ImageObject", "Article" -> if (image == null) {
                        image = firstString(n.opt("image"))
                        title = title ?: n.optString("headline").ifBlank { null }
                    }
                }
            }
        }
        // The full-size original is best, but Pinterest refuses it for some pins: then the
        // large 736px copy is used. The first address that actually answers wins.
        val og = meta(html, "og:image")
        // The page may list the original under its real file type (.png, .gif), so look for it.
        val stem = og?.substringAfterLast('/')?.substringBeforeLast('.')
        val listed = stem?.let { st -> Regex("https://i\\.pinimg\\.com/originals/[0-9a-f/]+/" + Regex.escape(st) + "\\.(?:jpg|jpeg|png|gif|webp)").find(html)?.value }
        val candidates = listOfNotNull(
            image, listed, image?.let(::original), og?.let(::original), og, og?.let(::large), image?.let(::largeFromOriginal),
        ).distinct()
        image = candidates.firstOrNull(::reachable) ?: candidates.lastOrNull()
        title = (title ?: meta(html, "og:title"))?.substringBefore(" | ")?.trim()?.take(90)

        val item = video ?: image?.let { MediaItem(it, MediaType.IMAGE, it) }
            ?: throw ExtractException("Couldn't find a photo or video in this pin. It may be private or deleted.")
        return MediaInfo(
            sourceUrl = url, platform = Platform.PINTEREST, title = title,
            thumbnail = item.thumb ?: image, items = listOf(item), supportsQuality = false, via = "Pinterest",
        )
    }

    private fun firstString(v: Any?): String? = when (v) {
        is String -> v.ifBlank { null }
        is JSONArray -> (0 until v.length()).firstNotNullOfOrNull { firstString(v.opt(it)) }
        is JSONObject -> v.optString("url").ifBlank { null } ?: v.optString("contentUrl").ifBlank { null }
        else -> null
    }

    /** Reads a meta tag whatever order its attributes come in. */
    private fun meta(html: String, prop: String): String? =
        Extractor.parseMeta(html)[prop.lowercase()]?.firstOrNull()

    /** i.pinimg.com/236x/ab/cd/ef/hash.jpg → i.pinimg.com/736x/ab/cd/ef/hash.jpg */
    private fun large(u: String) = u.replace(Regex("pinimg\\.com/\\d+x\\d*(?:_RS)?/"), "pinimg.com/736x/")

    /** i.pinimg.com/originals/ab/cd/ef/hash.png → i.pinimg.com/736x/ab/cd/ef/hash.jpg (sized copies are JPEGs). */
    private fun largeFromOriginal(u: String) =
        if ("/originals/" in u) u.replace("/originals/", "/736x/").replace(Regex("\\.(png|gif|webp|jpeg)$"), ".jpg") else null

    private fun reachable(u: String): Boolean = runCatching {
        val req = Request.Builder().url(u).head().header("User-Agent", DESKTOP_UA).header("Referer", "https://www.pinterest.com/").build()
        http.newCall(req).execute().use { it.isSuccessful && it.header("Content-Type").orEmpty().startsWith("image/") }
    }.getOrDefault(false)

    /** i.pinimg.com/736x/ab/cd/ef/hash.jpg → i.pinimg.com/originals/ab/cd/ef/hash.jpg */
    private fun original(u: String) = u.replace(Regex("pinimg\\.com/\\d+x\\d*(?:_RS)?/"), "pinimg.com/originals/")
}
