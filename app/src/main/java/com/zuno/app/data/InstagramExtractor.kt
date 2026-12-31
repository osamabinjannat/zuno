package com.zuno.app.data

import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.math.BigInteger
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.random.Random

/**
 * Reads a public Instagram post or reel without logging in. Each source below is what Instagram's own
 * website loads for a visitor who isn't signed in; ZUNO never pretends to be the Instagram app.
 * Tried in order, stopping at the first that gives every item in the post:
 *  1. the post's public embed page, whose data sometimes includes the full media JSON,
 *  2. the logged-out "post root" web query instagram.com makes when you open a post signed out,
 *  3. the post page's own embedded data,
 *  4. the older public post query,
 *  5. loose parsing of the embed page.
 * A post that is a video never falls back to its cover picture: if no source shares the video,
 * the user gets an honest message instead of a photo.
 * Stories, highlights and private accounts need a login, which ZUNO doesn't offer.
 */
class InstagramExtractor(
    private val http: OkHttpClient,
    private val cookies: MemoryCookieJar,
) {

    private val codeRe = Regex("instagram\\.com/(?:(?!share/)[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]{5,})")

    @Volatile private var session: Pair<String, Long>? = null // LSD token, fetched at

    fun resolve(url: String): MediaInfo {
        if ("/stories/" in url || Regex("instagram\\.com/s/").containsMatchIn(url)) {
            throw ExtractException(
                "ZUNO can't save Instagram stories or highlights, because they're only visible when you're logged in. Posts and reels work.",
                definitive = true,
            )
        }
        val code = codeRe.find(url)?.groupValues?.get(1)
            ?: codeRe.find(finalUrl(http, url, DESKTOP_UA))?.groupValues?.get(1)
            ?: throw ExtractException("Couldn't find a post in this Instagram link. Use a post or reel link.", definitive = true)

        // A reel/tv link is a video even if no source says so.
        var sawVideo = Regex("/(?:reels?|tv)/").containsMatchIn(url)
        var sawThumbs = false
        fun attempt(media: JSONObject?): MediaInfo? {
            if (media == null) return null
            val parsed = parse(url, media)
            if (parsed.videoMissing) sawVideo = true
            if (parsed.thumbnailsOnly) sawThumbs = true
            return parsed.info
        }

        // Remembers whether any source answered, so being offline isn't reported as a private post.
        var reached = false
        var offline: IOException? = null
        fun <T> source(read: () -> T?): T? = try {
            read().also { reached = true }
        } catch (e: Exception) {
            if (e is UnknownHostException || e is ConnectException || e is SocketTimeoutException) offline = e as IOException else reached = true
            null
        }

        // Full-size sources first. The embed page now often carries only small previews.
        attempt(source { queryLoggedOut(code) })?.let { return it }
        attempt(source { fetchPostPage(code) })?.let { return it }
        val embed = source { fetchEmbed(code) }
        attempt(embed?.let { parseEmbedContext(it) })?.let { return it }
        attempt(source { queryGraphQL(code, embed.orEmpty()) })?.let { return it }
        if (!reached) offline?.let { throw it }
        embed?.let { parseEmbedLoose(url, it, allowPhoto = !sawVideo && !embedLooksLikeVideo(it)) }?.let { return it }

        if (sawVideo || embed?.let(::embedLooksLikeVideo) == true) {
            throw ExtractException(
                "This is a video, but Instagram only shared its cover picture with ZUNO. Instagram does this for some " +
                    "videos when you're not logged in. Try again in a few minutes, or on a different connection.",
                knownVideo = true,
            )
        }
        if (sawThumbs) {
            throw ExtractException(
                "Instagram only shared small previews of this post with ZUNO, not the full-size photos. Instagram does " +
                    "this for some posts when you're not logged in. Try again in a few minutes, or on a different connection."
            )
        }
        throw ExtractException(
            "Instagram didn't share this post with ZUNO. It may be private, age-restricted or deleted, or Instagram is " +
                "limiting requests from your connection. Try again in a few minutes."
        )
    }

    // ---- sources ----------------------------------------------------------------------------

    private fun fetchEmbed(code: String): String = getHtml("https://www.instagram.com/p/$code/embed/captioned/", dest = "iframe")

    private fun parseEmbedContext(html: String): JSONObject? {
        val init = Regex("\"init\",\\[\\],\\[(.*?)\\]\\],", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1) ?: return null
        val ctx = runCatching { JSONObject(init).optString("contextJSON") }.getOrNull()?.ifBlank { null } ?: return null
        return runCatching { JSONObject(ctx).optJSONObject("gql_data")?.optJSONObject("shortcode_media") }.getOrNull()
    }

    /** The LSD token instagram.com hands every signed-out visitor, plus its cookies (kept by the jar). */
    private fun lsdToken(): String {
        session?.let { (token, at) -> if (System.currentTimeMillis() - at < 20 * 60_000) return token }
        val home = getHtml("https://www.instagram.com/", dest = "document")
        val token = findLsd(home) ?: randomToken(12)
        session = token to System.currentTimeMillis()
        return token
    }

    /** The query instagram.com itself runs when a signed-out visitor opens a post. */
    private fun queryLoggedOut(code: String): JSONObject? {
        val lsd = lsdToken()
        val body = FormBody.Builder()
            .add("lsd", lsd)
            .add("fb_api_caller_class", "RelayModern")
            .add("fb_api_req_friendly_name", "PolarisLoggedOutDesktopWWWPostRootContentQuery")
            .add("server_timestamps", "true")
            .add("variables", JSONObject().put("media_id", shortcodeToPk(code)).toString())
            .add("doc_id", "27130156389949648")
            .build()
        val req = Request.Builder().url("https://www.instagram.com/api/graphql")
            .post(body)
            .apiHeaders(code, lsd, "PolarisLoggedOutDesktopWWWPostRootContentQuery")
            .header("X-ASBD-ID", "359341")
            .header("X-IG-WWW-Claim", "0")
            .header("X-Requested-With", "XMLHttpRequest")
            .build()
        val json = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            parseJsonResponse(readCapped(resp.body ?: return null, 4_000_000))
        } ?: return null
        val polaris = json.optJSONObject("data")?.optJSONObject("xig_polaris_media")
        return polaris?.optJSONObject("if_not_gated_logged_out") ?: findMedia(json, code)
    }

    /** The post page embeds the same data for its first render. */
    private fun fetchPostPage(code: String): JSONObject? {
        val html = getHtml("https://www.instagram.com/p/$code/", dest = "document")
        if (session == null) findLsd(html)?.let { session = it to System.currentTimeMillis() }
        return findMediaInPage(html, code)
    }

    private fun queryGraphQL(code: String, embedHtml: String): JSONObject? {
        val lsd = findLsd(embedHtml) ?: session?.first ?: randomToken(12)
        val variables = JSONObject()
            .put("shortcode", code)
            .put("fetch_tagged_user_count", JSONObject.NULL)
            .put("hoisted_comment_id", JSONObject.NULL)
            .put("hoisted_reply_id", JSONObject.NULL)
        val body = FormBody.Builder()
            .add("av", "0").add("__d", "www").add("__user", "0").add("__a", "1").add("__req", "b")
            .add("__comet_req", "7").add("lsd", lsd)
            .add("fb_api_caller_class", "RelayModern")
            .add("fb_api_req_friendly_name", "PolarisPostActionLoadPostQueryQuery")
            .add("variables", variables.toString())
            .add("server_timestamps", "true")
            .add("doc_id", "8845758582119845")
            .build()
        val req = Request.Builder().url("https://www.instagram.com/graphql/query")
            .post(body)
            .apiHeaders(code, lsd, "PolarisPostActionLoadPostQueryQuery")
            .header("X-ASBD-ID", "129477")
            .build()
        val json = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            parseJsonResponse(readCapped(resp.body ?: return null, 4_000_000))
        } ?: return null
        return json.optJSONObject("data")?.optJSONObject("xdt_shortcode_media") ?: findMedia(json, code)
    }

    private fun parseEmbedLoose(url: String, html: String, allowPhoto: Boolean): MediaInfo? {
        val video = listOf(
            Regex("\\\\\"video_url\\\\\":\\\\\"(.*?)\\\\\""),
            Regex("\"video_url\":\"(.*?)\""),
        ).firstNotNullOfOrNull { it.find(html)?.groupValues?.get(1) }?.let(::unescapeJs)?.takeIf { it.startsWith("http") }
        val image = Regex("class=\"EmbeddedMediaImage\"[^>]*src=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?.let(Extractor::decodeEntities)
            ?: Regex("src=\"([^\"]+)\"[^>]*class=\"EmbeddedMediaImage\"").find(html)?.groupValues?.get(1)?.let(Extractor::decodeEntities)
        val items = when {
            video != null -> listOf(MediaItem(video, MediaType.VIDEO, image))
            image != null && allowPhoto && !isThumbnailUrl(image) -> listOf(MediaItem(image, MediaType.IMAGE, image))
            else -> return null
        }
        return MediaInfo(url, Platform.INSTAGRAM, null, image, items, false, "Instagram")
    }

    // ---- helpers ----------------------------------------------------------------------------

    private fun getHtml(url: String, dest: String): String =
        http.newCall(
            Request.Builder().url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Dest", dest)
                .build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            if ("/accounts/login" in resp.request.url.encodedPath) throw java.io.IOException("login wall")
            readCapped(resp.body ?: throw java.io.IOException("empty"), 4_000_000)
        }

    private fun Request.Builder.apiHeaders(code: String, lsd: String, name: String): Request.Builder {
        header("User-Agent", DESKTOP_UA)
        header("Accept", "*/*")
        header("Accept-Language", "en-US,en;q=0.9")
        header("Content-Type", "application/x-www-form-urlencoded")
        header("Origin", "https://www.instagram.com")
        header("Referer", "https://www.instagram.com/p/$code/")
        header("X-FB-LSD", lsd)
        header("X-IG-App-ID", WEB_APP_ID)
        header("X-FB-Friendly-Name", name)
        header("Sec-Fetch-Site", "same-origin")
        header("Sec-Fetch-Mode", "cors")
        header("Sec-Fetch-Dest", "empty")
        cookies.value("https://www.instagram.com/".toHttpUrl(), "csrftoken")?.let { header("X-CSRFToken", it) }
        return this
    }

    private fun findLsd(html: String): String? =
        Regex("\"LSD\",\\[\\],\\{\"token\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?: Regex("\"lsd\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)

    private fun embedLooksLikeVideo(html: String): Boolean =
        "\"is_video\":true" in html || "\\\"is_video\\\":true" in html || "GraphVideo" in html ||
            Regex("class=\"[^\"]*(?:EmbeddedMediaVideo|VideoPlayer|videoSpritePlayButton)").containsMatchIn(html)

    private fun unescapeJs(s: String): String {
        var out = s
        repeat(2) {
            out = out.replace("\\\\", "\\").replace("\\/", "/")
                .replace(Regex("\\\\u([0-9a-fA-F]{4})")) { it.groupValues[1].toInt(16).toChar().toString() }
        }
        return out
    }

    private fun randomToken(n: Int): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..n).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    /** What one source gave: a complete post, or a sign that it was a video without its file. */
    data class Parsed(val info: MediaInfo?, val videoMissing: Boolean, val thumbnailsOnly: Boolean = false)

    companion object {
        const val WEB_APP_ID = "936619743392459"
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        /** Instagram's numeric media id, which a shortcode encodes in base 64. */
        fun shortcodeToPk(code: String): String {
            var n = BigInteger.ZERO
            val sixtyFour = BigInteger.valueOf(64)
            for (c in code.take(11)) {
                val i = ALPHABET.indexOf(c)
                require(i >= 0) { "bad shortcode" }
                n = n.multiply(sixtyFour).add(BigInteger.valueOf(i.toLong()))
            }
            return n.toString()
        }

        /** Instagram prefixes some JSON with an anti-hijacking guard. */
        fun parseJsonResponse(text: String): JSONObject? {
            val t = text.trim().removePrefix("for (;;);").trim()
            return runCatching { JSONObject(t) }.getOrNull()
                ?: runCatching { JSONObject(t.lineSequence().first()) }.getOrNull()
        }

        /** Finds the post's media object in a page's embedded JSON scripts. */
        fun findMediaInPage(html: String, code: String): JSONObject? {
            val scripts = Regex("<script[^>]*type=\"application/json\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
            for (m in scripts.findAll(html)) {
                val body = m.groupValues[1]
                if ("video_versions" !in body && "image_versions2" !in body && "xig_polaris_media" !in body) continue
                val root = runCatching { JSONObject(body) }.getOrNull() ?: continue
                findMedia(root, code)?.let { return it }
            }
            return null
        }

        /** Searches any Instagram JSON for the media object of [code], whatever wraps it. */
        fun findMedia(root: Any?, code: String): JSONObject? {
            var fallback: JSONObject? = null
            fun walk(node: Any?, depth: Int): JSONObject? {
                if (depth > 40) return null
                when (node) {
                    is JSONObject -> {
                        node.optJSONObject("if_not_gated_logged_out")?.let { if (isMedia(it)) return it }
                        if (isMedia(node)) {
                            val c = node.optString("code").ifBlank { node.optString("shortcode") }
                            if (c == code) return node
                            if (fallback == null && c.isBlank()) fallback = node
                        }
                        val keys = node.keys()
                        while (keys.hasNext()) walk(node.opt(keys.next()), depth + 1)?.let { return it }
                    }
                    is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), depth + 1)?.let { return it }
                }
                return null
            }
            return walk(root, 0) ?: fallback
        }

        private fun isMedia(o: JSONObject): Boolean =
            o.has("video_versions") || o.has("image_versions2") || o.has("carousel_media") ||
                o.has("display_url") || o.has("edge_sidecar_to_children") || o.has("video_url")

        fun isVideo(n: JSONObject): Boolean =
            n.optBoolean("is_video") || n.optInt("media_type") == 2 || n.optString("product_type") == "clips" ||
                n.optString("__typename").contains("Video") ||
                (n.optJSONArray("video_versions")?.length() ?: 0) > 0 || n.optString("video_url").isNotBlank()

        /** Turns one media object (old or new Instagram format) into ZUNO items. */
        fun parse(url: String, media: JSONObject): Parsed {
            val children: List<JSONObject> = media.optJSONArray("carousel_media")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            } ?: media.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")?.let { edges ->
                (0 until edges.length()).mapNotNull { edges.optJSONObject(it)?.optJSONObject("node") }
            } ?: emptyList()
            val nodes = children.ifEmpty { listOf(media) }
            val items = ArrayList<MediaItem>()
            for (n in nodes) {
                val item = node(n)
                if (item == null) {
                    if (isVideo(n)) return Parsed(null, videoMissing = true)
                    continue
                }
                // A photo we only have as a small preview isn't worth saving: try another source.
                if (item.type == MediaType.IMAGE && bestImageSide(n).let { it in 1 until MIN_PHOTO_SIDE } ) {
                    return Parsed(null, videoMissing = false, thumbnailsOnly = true)
                }
                items += item
            }
            if (items.isEmpty()) return Parsed(null, false)
            val caption = (media.optJSONObject("caption")?.optString("text")
                ?: media.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
                    ?.optJSONObject(0)?.optJSONObject("node")?.optString("text"))
                ?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.take(90)
            val owner = (media.optJSONObject("user") ?: media.optJSONObject("owner"))?.optString("username")?.ifBlank { null }
            val info = MediaInfo(
                sourceUrl = url, platform = Platform.INSTAGRAM,
                title = caption ?: owner?.let { "@$it" },
                thumbnail = items.first().thumb,
                items = items, supportsQuality = items.any { it.variants.size > 1 }, via = "Instagram",
            )
            return Parsed(info, false)
        }

        private fun node(n: JSONObject): MediaItem? {
            val image = bestImage(n)
            if (isVideo(n)) {
                val versions = n.optJSONArray("video_versions")?.let { arr ->
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                        .filter { it.optString("url").startsWith("http") }
                        .distinctBy { it.optInt("height") }
                        .sortedByDescending { it.optInt("width") * it.optInt("height") }
                }.orEmpty()
                val best = versions.firstOrNull()?.optString("url") ?: n.optString("video_url").ifBlank { null } ?: return null
                val variants = if (versions.size > 1) versions.map {
                    val h = minOf(it.optInt("height"), it.optInt("width")).takeIf { s -> s > 0 } ?: it.optInt("height")
                    MediaVariant("${h}p", it.optString("url"), h)
                } else emptyList()
                return MediaItem(best, MediaType.VIDEO, image, variants = variants)
            }
            return image?.let { MediaItem(it, MediaType.IMAGE, it) }
        }

        private const val MIN_PHOTO_SIDE = 320
        private val THUMB_URL = Regex("[/_.=](?:s|p)(\\d{2,4})x(\\d{2,4})[/_.&]")

        /** True when an Instagram image address asks the CDN for a small square preview. */
        fun isThumbnailUrl(url: String): Boolean =
            THUMB_URL.findAll(url).any { m -> maxOf(m.groupValues[1].toInt(), m.groupValues[2].toInt()) < MIN_PHOTO_SIDE }

        /** The longer side of the best image we have for [n]; 0 when unknown, 1 when its address says it's a preview. */
        fun bestImageSide(n: JSONObject): Int {
            val sizes = ArrayList<Int>()
            n.optJSONObject("image_versions2")?.optJSONArray("candidates")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { sizes += maxOf(it.optInt("width"), it.optInt("height")) }
            }
            n.optJSONArray("display_resources")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { sizes += maxOf(it.optInt("config_width"), it.optInt("config_height")) }
            }
            // Not "dimensions": that is the original's size, even when only a preview is shared.
            val url = bestImage(n)
            if (url != null && isThumbnailUrl(url)) return 1
            return sizes.maxOrNull() ?: 0
        }

        private fun bestImage(n: JSONObject): String? {
            n.optJSONObject("image_versions2")?.optJSONArray("candidates")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                    .maxByOrNull { it.optInt("width") * it.optInt("height") }
                    ?.optString("url")?.takeIf { it.startsWith("http") }?.let { return it }
            }
            n.optJSONArray("display_resources")?.let { arr ->
                val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                val best = list.maxByOrNull { it.optInt("config_width") * it.optInt("config_height") }
                    ?.takeIf { it.optInt("config_width") > 0 } ?: list.lastOrNull()
                best?.optString("src")?.takeIf { it.startsWith("http") }?.let { return it }
            }
            return n.optString("display_url").ifBlank { null }
        }
    }
}
