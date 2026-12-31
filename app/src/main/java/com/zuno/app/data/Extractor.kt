package com.zuno.app.data

import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

const val BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/** Reads at most [cap] bytes of a response body as UTF-8. */
internal fun readCapped(body: ResponseBody, cap: Long): String {
    val buf = Buffer()
    val src = body.source()
    while (buf.size < cap && src.read(buf, 16_384) != -1L) { /* keep reading */ }
    return buf.readUtf8()
}

/**
 * Follows redirects (short links like vm.tiktok.com) and returns the final URL. Connection problems are
 * thrown, so being offline isn't reported as a link with no post in it.
 */
@Throws(IOException::class)
internal fun finalUrl(http: OkHttpClient, url: String, ua: String): String = try {
    http.newCall(Request.Builder().url(url).header("User-Agent", ua).build()).execute().use { it.request.url.toString() }
} catch (e: IllegalArgumentException) {
    url
}

/**
 * Turns a pasted link into downloadable media. Tried in order:
 *  1. Direct media file (the URL itself serves video/image/audio).
 *  2. Built-in readers for public Instagram, X, Facebook, Bluesky and Pinterest posts (no server needed).
 *     TikTok and X usually want a real browser, so the UI opens the post in one and reads it from there.
 *  3. The media server set in Settings (optional; a cobalt-compatible API you host or may use).
 *  4. The page's public Open Graph tags (og:video / og:image).
 */
class Extractor(
    private val http: OkHttpClient,
    private val settings: SettingsStore,
    cookies: MemoryCookieJar,
) {
    private val instagram = InstagramExtractor(http, cookies)
    private val tiktok = TikTokExtractor(http, cookies)
    private val x = XExtractor(http)
    private val bluesky = BlueskyExtractor(http)
    private val pinterest = PinterestExtractor(http)
    private val facebook = FacebookExtractor(http)

    /** Reads an X or TikTok post from the page ZUNO's browser loaded (see [ExtractException.browserUrl]). */
    fun fromBrowser(url: String, data: JSONObject, cookieHeader: String?, userAgent: String): MediaInfo =
        if (Platform.detect(url) == Platform.X) x.parse(url, data) else tiktok.fromBrowser(url, data, cookieHeader, userAgent)

    /** Interruptible, so cancelling a fetch (Clear, a new link) also stops its network calls. */
    suspend fun resolve(url: String, quality: String): MediaInfo = runInterruptible(Dispatchers.IO) {
        val platform = Platform.detect(url)
        if (platform == Platform.WHATSAPP) {
            throw ExtractException("WhatsApp links can't be downloaded. Open the Status tab to save statuses you've viewed on this phone.")
        }
        if (platform == Platform.DIRECT || platform == Platform.UNKNOWN) {
            probeDirect(url)?.let { return@runInterruptible it }
        }

        var nativeError: ExtractException? = null
        val native: ((String) -> MediaInfo)? = when (platform) {
            Platform.INSTAGRAM -> instagram::resolve
            Platform.TIKTOK -> tiktok::resolve
            Platform.X -> x::resolve
            Platform.BLUESKY -> bluesky::resolve
            Platform.PINTEREST -> pinterest::resolve
            Platform.FACEBOOK -> facebook::resolve
            else -> null
        }
        if (native != null) {
            try {
                return@runInterruptible native(url)
            } catch (e: ExtractException) {
                if (e.definitive) throw e
                nativeError = e
            } catch (e: IOException) {
                nativeError = ExtractException("Network error while contacting ${platform.label}. Check your connection and try again.")
            } catch (e: Exception) {
                nativeError = ExtractException("Couldn't read this ${platform.label} post (${e.javaClass.simpleName}).")
            }
        }

        val cfg = settings.state.value
        var apiError: String? = null
        if (cfg.apiUrl.isNotBlank()) {
            try {
                return@runInterruptible viaApi(url, platform, quality, cfg)
            } catch (e: ExtractException) {
                apiError = e.message
            } catch (e: IOException) {
                apiError = "Couldn't reach your media server. Check the address in Settings."
            } catch (e: IllegalArgumentException) {
                apiError = "The media server address in Settings isn't valid. It should start with https://"
            }
        }

        // YouTube pages only offer a thumbnail, which would look like a broken download. Instagram's page
        // image is a cropped preview, and its reader has already said why the real file isn't available.
        val og = if (platform == Platform.YOUTUBE || platform == Platform.INSTAGRAM ||
            nativeError?.knownVideo == true || nativeError?.browserUrl != null)  null else try {
            viaOpenGraph(url, platform)
        } catch (e: IOException) {
            if (apiError == null && nativeError == null) throw ExtractException("Network error: couldn't open this link. Check your connection.")
            null
        }
        og?.let { return@runInterruptible it }

        when {
            nativeError != null -> throw nativeError
            apiError != null -> throw ExtractException(apiError)
            cfg.apiUrl.isBlank() && platform == Platform.YOUTUBE -> throw ExtractException(
                "ZUNO can't save YouTube videos. YouTube protects its videos from download apps.",
            )
            cfg.apiUrl.isBlank() && platform == Platform.REDDIT -> throw ExtractException(
                "ZUNO can't save from Reddit. Reddit blocks apps from reading its posts.",
            )
            cfg.apiUrl.isBlank() && platform == Platform.SNAPCHAT -> throw ExtractException(
                "ZUNO can't save from Snapchat. Snapchat only opens its pages in a full web browser.",
            )
            cfg.apiUrl.isBlank() -> throw ExtractException(
                if (platform == Platform.DIRECT || platform == Platform.UNKNOWN) "No media found at this link. The file may have been moved or deleted, or the page has nothing ZUNO can save."
                else "No public media found at this link. It may be private, or ${platform.label} isn't supported yet.",
            )
            else -> throw ExtractException("No downloadable media found at this link.")
        }
    }

    // ---- 1. direct files ----------------------------------------------------------------------

    private fun probeDirect(url: String): MediaInfo? = try {
        val req = Request.Builder().url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Range", "bytes=0-0")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val ct = resp.header("Content-Type")?.lowercase().orEmpty()
            val name = url.toHttpUrlOrNull()?.pathSegments?.lastOrNull()?.takeIf { it.contains('.') }
            // Many file hosts send a generic type; then trust the file extension.
            val generic = ct.isBlank() || ct.startsWith("application/octet-stream") || ct.startsWith("binary/")
            val type = typeFromMime(ct) ?: (if (generic) name?.let(::typeFromName) else null) ?: return null
            val thumb = if (type == MediaType.IMAGE) url else null
            MediaInfo(url, Platform.DIRECT, name, thumb, listOf(MediaItem(url, type, thumb, name)), false, "Direct file")
        }
    } catch (e: Exception) {
        null
    }

    // ---- 2. media server (cobalt API) ---------------------------------------------------------

    /** A YouTube video's public thumbnail, for the preview (the server doesn't send one). */
    private fun youtubeThumb(url: String): String? =
        Regex("(?:v=|youtu\\.be/|shorts/|embed/|live/)([A-Za-z0-9_-]{11})").find(url)?.groupValues?.get(1)
            ?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

    private fun viaApi(url: String, platform: Platform, quality: String, cfg: Settings): MediaInfo {
        val endpoint = cfg.apiUrl.trim().trimEnd('/') + "/"
        val payload = JSONObject()
            .put("url", url)
            .put("videoQuality", if (quality == "best") "max" else quality)
            .put("filenameStyle", "basic")
            .put("alwaysProxy", true)
        val rb = Request.Builder().url(endpoint)
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        cfg.apiKey.trim().takeIf { it.isNotEmpty() }?.let {
            rb.header("Authorization", if (it.contains(' ')) it else "Api-Key $it")
        }
        val json = try {
            http.newCall(rb.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                try {
                    JSONObject(text)
                } catch (e: JSONException) {
                    throw ExtractException("Your media server sent an invalid response (HTTP ${resp.code}).")
                }
            }
        } catch (e: IllegalArgumentException) {
            throw ExtractException("The media server address in Settings isn't a valid URL.")
        }

        return when (val status = json.optString("status")) {
            "tunnel", "redirect", "stream" -> {
                val fileUrl = json.optString("url").ifBlank { throw ExtractException("Media server returned no file.") }
                val fname = json.optString("filename").ifBlank { null }
                val type = fname?.let { typeFromName(it) } ?: MediaType.VIDEO
                MediaInfo(
                    sourceUrl = url, platform = platform,
                    title = fname?.substringBeforeLast('.'),
                    thumbnail = youtubeThumb(url).takeIf { platform == Platform.YOUTUBE },
                    items = listOf(MediaItem(fileUrl, type, null, fname)),
                    supportsQuality = type == MediaType.VIDEO,
                    via = "Media server",
                )
            }
            "picker" -> {
                val arr = json.optJSONArray("picker") ?: JSONArray()
                val items = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val u = o.optString("url").ifBlank { return@mapNotNull null }
                    val type = if (o.optString("type") == "photo") MediaType.IMAGE else MediaType.VIDEO
                    val thumb = o.optString("thumb").ifBlank { null } ?: u.takeIf { type == MediaType.IMAGE }
                    MediaItem(u, type, thumb)
                }
                if (items.isEmpty()) throw ExtractException("No media found in this post.")
                MediaInfo(url, platform, null, items.firstNotNullOfOrNull { it.thumb }, items, false, "Media server")
            }
            "error" -> {
                val code = json.optJSONObject("error")?.optString("code") ?: json.optString("text")
                throw ExtractException(friendlyError(code))
            }
            "local-processing" -> throw ExtractException("This post needs on-device processing, which ZUNO doesn't support yet.")
            else -> throw ExtractException("Unexpected media server response${if (status.isNotBlank()) " ($status)" else ""}.")
        }
    }

    private fun friendlyError(code: String): String {
        val c = code.lowercase()
        return when {
            "auth" in c || "jwt" in c || "key" in c -> "Your media server rejected the request. Check the API key in Settings."
            "rate" in c -> "Too many requests. Try again in a minute."
            "private" in c -> "This post is private."
            "age" in c -> "This post is age-restricted."
            "unavailable" in c || "not_found" in c || "deleted" in c -> "This post is unavailable or was deleted."
            "unsupported" in c || "invalid" in c -> "This link isn't supported."
            "empty" in c || "no_media" in c -> "No downloadable media in this post."
            else -> "Couldn't fetch media" + if (code.isBlank()) "." else " ($code)."
        }
    }

    // ---- 3. public Open Graph tags ------------------------------------------------------------

    private fun viaOpenGraph(url: String, platform: Platform): MediaInfo? {
        val req = try {
            Request.Builder().url(url)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
        } catch (e: IllegalArgumentException) {
            throw ExtractException("That link isn't a valid URL.")
        }
        val (finalPath, html) = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            if (!resp.header("Content-Type").orEmpty().contains("html")) return null
            resp.request.url.encodedPath to readCapped(resp.body ?: return null, 1_500_000)
        }
        // Sites that redirect to a login wall only expose their own logo; don't offer that.
        if (Regex("login|signup|challenge", RegexOption.IGNORE_CASE).containsMatchIn(finalPath)) return null

        val meta = parseMeta(html)
        fun first(vararg keys: String) = keys.firstNotNullOfOrNull { k -> meta[k]?.firstOrNull { it.startsWith("http") } }
        val video = first("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream")
        val image = first("og:image:secure_url", "og:image", "twitter:image")
        val title = meta["og:title"]?.firstOrNull() ?: meta["twitter:title"]?.firstOrNull() ?: meta["og:description"]?.firstOrNull()
        val items = when {
            video != null -> listOf(MediaItem(video, MediaType.VIDEO, image))
            image != null -> listOf(MediaItem(image, MediaType.IMAGE, image))
            else -> return null
        }
        // On video-first platforms a page image is usually just the cover, so say so.
        val coverOnly = video == null && platform in setOf(Platform.INSTAGRAM, Platform.TIKTOK, Platform.X)
        // A reel or video link must give a video. Handing back its cover picture looks like a broken
        // download, so report the real failure instead.
        if (coverOnly && VIDEO_LINK.containsMatchIn(url)) return null
        return MediaInfo(url, platform, title, image, items, false, if (coverOnly) "public page (cover image only)" else "Public page")
    }

    companion object {
        private val VIDEO_LINK = Regex("instagram\\.com/(?:[A-Za-z0-9_.]+/)?(?:reels?|tv)/|tiktok\\.com/.*/video/|vm\\.tiktok|vt\\.tiktok|/status/\\d+/video/")
        private val metaTag = Regex("<meta\\s[^>]*>", RegexOption.IGNORE_CASE)
        private val attr = Regex("([a-zA-Z:_-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')")

        fun parseMeta(html: String): Map<String, List<String>> {
            val out = LinkedHashMap<String, MutableList<String>>()
            metaTag.findAll(html).forEach { m ->
                val attrs = attr.findAll(m.value).associate {
                    it.groupValues[1].lowercase() to (it.groups[3]?.value ?: it.groups[4]?.value.orEmpty())
                }
                val key = (attrs["property"] ?: attrs["name"])?.lowercase() ?: return@forEach
                val content = attrs["content"] ?: return@forEach
                out.getOrPut(key) { mutableListOf() }.add(decodeEntities(content))
            }
            return out
        }

        fun decodeEntities(s: String): String = s
            .replace(Regex("&#x([0-9a-fA-F]+);")) { codePoint(it.groupValues[1].toIntOrNull(16)) ?: it.value }
            .replace(Regex("&#(\\d+);")) { codePoint(it.groupValues[1].toIntOrNull()) ?: it.value }
            .replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&amp;", "&")

        /** Emoji and other characters above U+FFFF need two chars, so a plain toChar() garbles them. */
        private fun codePoint(n: Int?): String? = n?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }

        fun typeFromMime(mime: String): MediaType? = when {
            mime.startsWith("video/") -> MediaType.VIDEO
            mime.startsWith("image/") -> MediaType.IMAGE
            mime.startsWith("audio/") -> MediaType.AUDIO
            else -> null
        }

        fun typeFromName(name: String): MediaType? = when (name.substringAfterLast('.', "").lowercase()) {
            "mp4", "mov", "webm", "mkv", "m4v", "gif" -> MediaType.VIDEO
            "jpg", "jpeg", "png", "webp", "heic" -> MediaType.IMAGE
            "mp3", "m4a", "ogg", "opus", "wav", "aac" -> MediaType.AUDIO
            else -> null
        }
    }
}
