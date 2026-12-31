package com.zuno.app.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Reads a public X (Twitter) post through the syndication endpoint that X's official embedded-post
 * widget uses. Returns photos at original size and every MP4 quality of videos and GIFs.
 * Posts from protected accounts or marked sensitive are not served there and aren't supported.
 */
class XExtractor(private val http: OkHttpClient) {

    private val idRe = Regex("(?:twitter\\.com|x\\.com)/(?:[A-Za-z0-9_]+|i(?:/web)?)/status(?:es)?/(\\d+)")
    private val sizeRe = Regex("/(\\d{2,5})x(\\d{2,5})/")
    private val tcoRe = Regex("\\s*https://t\\.co/\\w+")

    fun resolve(url: String): MediaInfo {
        val id = idRe.find(url)?.groupValues?.get(1)
            ?: idRe.find(finalUrl(http, url, DESKTOP_UA))?.groupValues?.get(1)
            ?: throw ExtractException("Couldn't find a post in this X link. Use a link to a specific post.", definitive = true)

        val req = Request.Builder()
            .url("https://cdn.syndication.twimg.com/tweet-result?id=$id&token=${token(id)}&lang=en")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "application/json")
            .header("Origin", "https://platform.twitter.com")
            .header("Referer", "https://platform.twitter.com/")
            .build()
        val json = http.newCall(req).execute().use { resp ->
            if (resp.code == 404) throw ExtractException("This post was deleted, or it's from a protected account.", definitive = true)
            // Since December 2026 X answers only its own embed widget, so the UI opens that widget instead.
            if (resp.code == 403) throw ExtractException(
                "X only opens in a browser. Paste this link on its own, and ZUNO will open it for you.",
                browserUrl = "https://platform.twitter.com/embed/Tweet.html?id=$id&dnt=true",
            )
            if (!resp.isSuccessful) throw ExtractException("X responded with HTTP ${resp.code}. Try again in a moment.")
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) throw ExtractException("X isn't sharing this post publicly. It may be marked sensitive or from a protected account.", definitive = true)
            try {
                JSONObject(body)
            } catch (e: JSONException) {
                throw ExtractException("X sent an unexpected response. Check for a ZUNO update in Settings.")
            }
        }
        return parse(url, json)
    }

    /** Reads a post from X's own data, fetched directly or loaded by its embed widget. */
    internal fun parse(url: String, json: JSONObject): MediaInfo {
        if (json.optString("__typename") == "TweetTombstone") {
            throw ExtractException("X isn't showing this post publicly. It may be age-restricted, from a protected account, or deleted.", definitive = true)
        }

        val media = json.optJSONArray("mediaDetails")?.takeIf { it.length() > 0 }
            ?: json.optJSONObject("quoted_tweet")?.optJSONArray("mediaDetails")?.takeIf { it.length() > 0 }
            ?: throw ExtractException("This post has no photos or videos.", definitive = true)

        val items = (0 until media.length()).mapNotNull { i -> media.optJSONObject(i)?.let(::item) }
        if (items.isEmpty()) throw ExtractException("X didn't provide a downloadable file for this post.")

        val user = json.optJSONObject("user")?.optString("screen_name")?.ifBlank { null }
        val text = json.optString("text").replace(tcoRe, "").trim()
            .lineSequence().firstOrNull { it.isNotBlank() }?.take(90)
        return MediaInfo(
            sourceUrl = url, platform = Platform.X,
            title = text ?: user?.let { "@$it" },
            thumbnail = items.first().thumb,
            items = items,
            supportsQuality = items.any { it.variants.size > 1 },
            via = "X",
        )
    }

    private fun item(m: JSONObject): MediaItem? {
        val still = m.optString("media_url_https").ifBlank { null }
        return when (m.optString("type")) {
            "photo" -> still?.let { MediaItem("$it?name=orig", MediaType.IMAGE, "$it?name=small") }
            "video", "animated_gif" -> {
                val variants = mp4Variants(m.optJSONObject("video_info")?.optJSONArray("variants"))
                val best = variants.firstOrNull() ?: return null
                MediaItem(best.url, MediaType.VIDEO, still, variants = variants)
            }
            else -> null
        }
    }

    /** MP4 variants, best first. Quality label uses the shorter side, so 720×1280 is "720p". */
    private fun mp4Variants(arr: JSONArray?): List<MediaVariant> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val v = arr.optJSONObject(i) ?: return@mapNotNull null
            if (v.optString("content_type") != "video/mp4") return@mapNotNull null
            val u = v.optString("url").ifBlank { return@mapNotNull null }
            val size = sizeRe.find(u)?.groupValues
            val height = size?.let { min(it[1].toInt(), it[2].toInt()) } ?: 0
            Triple(u, height, v.optLong("bitrate"))
        }
            .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third })
            .distinctBy { it.second }
            .map { (u, h, _) -> MediaVariant(if (h > 0) "${h}p" else "Original", u, h) }
    }

    /**
     * The embed widget's request token: (id / 1e15 × π) written in base 36 with zeros and the
     * point removed. This mirrors JavaScript's Number.toString(36), as the widget computes it.
     */
    private fun token(id: String): String = jsBase36(id.toDouble() / 1e15 * Math.PI).replace(Regex("(0+|\\.)"), "")

    private fun jsBase36(value: Double): String {
        val chars = "0123456789abcdefghijklmnopqrstuvwxyz"
        var integer = floor(value)
        var fraction = value - integer
        var delta = max(0.5 * (Math.nextUp(value) - value), Math.nextUp(0.0))
        val frac = StringBuilder()
        if (fraction >= delta) {
            while (true) {
                fraction *= 36
                delta *= 36
                val digit = fraction.toInt()
                frac.append(chars[digit])
                fraction -= digit
                if ((fraction > 0.5 || (fraction == 0.5 && digit and 1 == 1)) && fraction + delta > 1) {
                    // Round up, carrying into earlier digits.
                    var i = frac.length - 1
                    while (true) {
                        if (i < 0) { integer += 1; break }
                        val d = chars.indexOf(frac[i]) + 1
                        if (d < 36) { frac.setCharAt(i, chars[d]); frac.setLength(i + 1); break }
                        frac.setLength(i)
                        i--
                    }
                    break
                }
                if (fraction < delta) break
            }
        }
        val intPart = java.lang.Long.toString(integer.toLong(), 36)
        return if (frac.isEmpty()) intPart else "$intPart.$frac"
    }
}
