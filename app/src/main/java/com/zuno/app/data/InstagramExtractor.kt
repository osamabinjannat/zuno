package com.zuno.app.data

import android.util.Base64
import java.math.BigInteger
import org.json.JSONArray
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlin.random.Random

/**
 * Reads a public Instagram post or reel without logging in. Tried in order:
 *  1. the post's public embed page, whose data includes the full media JSON,
 *  2. Instagram's public web GraphQL query for a post, the same request instagram.com makes,
 *  3. loose parsing of the embed page (video_url / embedded image).
 * When the user has signed in (optional, Settings), Instagram's own web API is tried first with
 * their session, which also unlocks stories, highlights and private accounts they follow.
 */
class InstagramExtractor(
    private val http: OkHttpClient,
    private val cookies: MemoryCookieJar,
    private val account: InstagramAccount,
) {

    private val codeRe = Regex("instagram\\.com/(?:(?!share/)[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]{5,})")

    fun resolve(url: String): MediaInfo {
        val session = account.session.value
        if ("/stories/" in url || "/s/" in url) {
            if (session == null) throw ExtractException(
                "Stories and highlights need an Instagram sign-in. You can turn it on in Settings.", needsSetup = true, definitive = true,
            )
            return resolveStory(url, session)
        }
        val code = codeRe.find(url)?.groupValues?.get(1)
            ?: codeRe.find(finalUrl(http, url, DESKTOP_UA))?.groupValues?.get(1)
            ?: throw ExtractException("Couldn't find a post in this Instagram link. Use a post or reel link.", definitive = true)

        if (session != null) {
            account.get(session, "media/${mediaId(code)}/info/")?.optJSONArray("items")?.optJSONObject(0)
                ?.let { v1Info(url, it) }?.let { return it }
        }

        val embed = runCatching { fetchEmbed(code) }.getOrNull()

        embed?.let { parseEmbedContext(it) }?.let { media -> build(url, media)?.let { return it } }
        runCatching { queryGraphQL(code, embed.orEmpty()) }.getOrNull()?.let { media -> build(url, media)?.let { return it } }
        embed?.let { parseEmbedLoose(url, it) }?.let { return it }

        throw ExtractException(
            if (session == null) "Couldn't read this Instagram post. It may be private or deleted, or Instagram is limiting requests right now. " +
                "If it's from a private account you follow, sign in to Instagram in Settings."
            else "Couldn't read this Instagram post. It may be deleted, or from a private account you don't follow."
        )
    }

    // --- Signed-in paths -------------------------------------------------------------------

    /** Stories (instagram.com/stories/user/123), highlights (/stories/highlights/123) and /s/ share links. */
    private fun resolveStory(url: String, session: InstagramSession): MediaInfo {
        var target = url
        Regex("instagram\\.com/s/([A-Za-z0-9_=-]+)").find(url)?.groupValues?.get(1)?.let { token ->
            val decoded = runCatching { String(Base64.decode(token, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)) }.getOrNull()
            target = if (decoded?.startsWith("highlight:") == true) "https://www.instagram.com/stories/highlights/${decoded.removePrefix("highlight:")}/"
            else finalUrl(http, url, DESKTOP_UA)
        }
        val storyPk = Regex("story_media_id=(\\d+)").find(url)?.groupValues?.get(1)

        val highlight = Regex("/stories/highlights/(\\d+)").find(target)?.groupValues?.get(1)
        val (reelId, pk, owner) = if (highlight != null) {
            Triple("highlight:$highlight", storyPk, null)
        } else {
            val m = Regex("/stories/([A-Za-z0-9_.]+)(?:/(\\d+))?").find(target)
                ?: throw ExtractException("Couldn't find a story in this link.", definitive = true)
            val username = m.groupValues[1]
            val userId = account.get(session, "users/web_profile_info/?username=$username")
                ?.optJSONObject("data")?.optJSONObject("user")?.optString("id")?.ifBlank { null }
                ?: throw ExtractException("Couldn't find @$username on Instagram.", definitive = true)
            Triple(userId, m.groupValues[2].ifBlank { null } ?: storyPk, username)
        }

        val json = account.get(session, "feed/reels_media/?reel_ids=$reelId")
            ?: throw ExtractException("Instagram didn't return this story. Try again in a moment.")
        val reel = json.optJSONObject("reels")?.optJSONObject(reelId)
            ?: json.optJSONArray("reels_media")?.optJSONObject(0)
            ?: throw ExtractException("This story has expired or isn't visible to your account.", definitive = true)
        val all = reel.optJSONArray("items") ?: JSONArray()
        val chosen = (0 until all.length()).mapNotNull { all.optJSONObject(it) }
            .filter { pk == null || it.optString("pk") == pk || it.optString("id").startsWith("${pk}_") }
        val items = chosen.mapNotNull(::v1Item)
        if (items.isEmpty()) throw ExtractException("This story has expired or isn't visible to your account.", definitive = true)
        val who = owner ?: reel.optJSONObject("user")?.optString("username")?.ifBlank { null }
        val title = when {
            highlight != null -> reel.optString("title").ifBlank { null }?.let { "Highlight: $it" } ?: "Instagram highlight"
            else -> "@${who ?: "instagram"} story"
        }
        return MediaInfo(url, Platform.INSTAGRAM, title, items.first().thumb, items, items.any { it.variants.size > 1 }, "Instagram (signed in)")
    }

    /** A post from the signed-in web API (also covers carousels). */
    private fun v1Info(url: String, item: JSONObject): MediaInfo? {
        val carousel = item.optJSONArray("carousel_media")
        val items = if (carousel != null && carousel.length() > 0) {
            (0 until carousel.length()).mapNotNull { carousel.optJSONObject(it)?.let(::v1Item) }
        } else listOfNotNull(v1Item(item))
        if (items.isEmpty()) return null
        val caption = item.optJSONObject("caption")?.optString("text")
            ?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.take(90)
        val owner = item.optJSONObject("user")?.optString("username")?.ifBlank { null }
        return MediaInfo(
            url, Platform.INSTAGRAM, caption ?: owner?.let { "@$it" }, items.first().thumb, items,
            items.any { it.variants.size > 1 }, "Instagram (signed in)",
        )
    }

    private fun v1Item(n: JSONObject): MediaItem? {
        val image = n.optJSONObject("image_versions2")?.optJSONArray("candidates")?.optJSONObject(0)?.optString("url")?.ifBlank { null }
        val videos = n.optJSONArray("video_versions")
        if (videos != null && videos.length() > 0) {
            val variants = (0 until videos.length()).mapNotNull { videos.optJSONObject(it) }.mapNotNull { v ->
                val u = v.optString("url").ifBlank { null } ?: return@mapNotNull null
                val h = minOf(v.optInt("width"), v.optInt("height")).takeIf { it > 0 } ?: v.optInt("height")
                MediaVariant("${h}p", u, h)
            }.sortedByDescending { it.height }.distinctBy { it.height }
            if (variants.isNotEmpty()) {
                return MediaItem(variants.first().url, MediaType.VIDEO, image, variants = if (variants.size > 1) variants else emptyList())
            }
        }
        return image?.let { MediaItem(it, MediaType.IMAGE, it) }
    }

    /** Converts a post shortcode (the part after /p/) into Instagram's numeric media id. */
    private fun mediaId(code: String): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        var id = BigInteger.ZERO
        for (c in code.take(11)) id = id.shiftLeft(6).add(BigInteger.valueOf(alphabet.indexOf(c).coerceAtLeast(0).toLong()))
        return id.toString()
    }

    private fun fetchEmbed(code: String): String =
        http.newCall(
            Request.Builder().url("https://www.instagram.com/p/$code/embed/captioned/")
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Dest", "iframe")
                .build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            readCapped(resp.body ?: throw java.io.IOException("empty"), 3_000_000)
        }

    private fun parseEmbedContext(html: String): JSONObject? {
        val init = Regex("\"init\",\\[\\],\\[(.*?)\\]\\],", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1) ?: return null
        val ctx = runCatching { JSONObject(init).optString("contextJSON") }.getOrNull()?.ifBlank { null } ?: return null
        return runCatching { JSONObject(ctx).optJSONObject("gql_data")?.optJSONObject("shortcode_media") }.getOrNull()
    }

    private fun queryGraphQL(code: String, embedHtml: String): JSONObject? {
        val lsd = Regex("\"LSD\",\\[\\],\\{\"token\":\"([^\"]+)\"").find(embedHtml)?.groupValues?.get(1)
            ?: Regex("\"lsd\":\"([^\"]+)\"").find(embedHtml)?.groupValues?.get(1)
            ?: randomToken(12)
        val appId = Regex("\"appId\":\"(\\d+)\"").find(embedHtml)?.groupValues?.get(1) ?: "936619743392459"
        val csrf = cookies.value("https://www.instagram.com/".toHttpUrl(), "csrftoken") ?: randomToken(32)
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
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Origin", "https://www.instagram.com")
            .header("Referer", "https://www.instagram.com/p/$code/")
            .header("X-FB-LSD", lsd)
            .header("X-CSRFToken", csrf)
            .header("X-IG-App-ID", appId)
            .header("X-ASBD-ID", "129477")
            .header("X-FB-Friendly-Name", "PolarisPostActionLoadPostQueryQuery")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .build()
        return http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val text = resp.body?.string().orEmpty()
            runCatching { JSONObject(text).optJSONObject("data")?.optJSONObject("xdt_shortcode_media") }.getOrNull()
        }
    }

    private fun parseEmbedLoose(url: String, html: String): MediaInfo? {
        val video = listOf(
            Regex("\\\\\"video_url\\\\\":\\\\\"(.*?)\\\\\""),
            Regex("\"video_url\":\"(.*?)\""),
        ).firstNotNullOfOrNull { it.find(html)?.groupValues?.get(1) }?.let(::unescapeJs)?.takeIf { it.startsWith("http") }
        val image = Regex("class=\"EmbeddedMediaImage\"[^>]*src=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?.let(Extractor::decodeEntities)
            ?: Regex("src=\"([^\"]+)\"[^>]*class=\"EmbeddedMediaImage\"").find(html)?.groupValues?.get(1)?.let(Extractor::decodeEntities)
        val items = when {
            video != null -> listOf(MediaItem(video, MediaType.VIDEO, image))
            image != null -> listOf(MediaItem(image, MediaType.IMAGE, image))
            else -> return null
        }
        return MediaInfo(url, Platform.INSTAGRAM, null, image, items, false, "Instagram")
    }

    private fun build(url: String, media: JSONObject): MediaInfo? {
        val edges = media.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
        val items = if (edges != null && edges.length() > 0) {
            (0 until edges.length()).mapNotNull { i -> edges.optJSONObject(i)?.optJSONObject("node")?.let(::node) }
        } else {
            listOfNotNull(node(media))
        }
        if (items.isEmpty()) return null
        val caption = media.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
            ?.optJSONObject(0)?.optJSONObject("node")?.optString("text")
            ?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.take(90)
        val owner = media.optJSONObject("owner")?.optString("username")?.ifBlank { null }
        return MediaInfo(
            sourceUrl = url, platform = Platform.INSTAGRAM,
            title = caption ?: owner?.let { "@$it" },
            thumbnail = items.first().thumb,
            items = items, supportsQuality = false, via = "Instagram",
        )
    }

    private fun node(n: JSONObject): MediaItem? {
        val resources = n.optJSONArray("display_resources")
        val image = resources?.optJSONObject(resources.length() - 1)?.optString("src")?.ifBlank { null }
            ?: n.optString("display_url").ifBlank { null }
        val videoUrl = n.optString("video_url").ifBlank { null }
        return when {
            n.optBoolean("is_video") && videoUrl != null -> MediaItem(videoUrl, MediaType.VIDEO, image)
            image != null -> MediaItem(image, MediaType.IMAGE, image)
            else -> null
        }
    }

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
}
