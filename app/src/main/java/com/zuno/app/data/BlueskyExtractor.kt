package com.zuno.app.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject

/**
 * Reads a Bluesky post through the open AT Protocol APIs that every Bluesky app uses, with no login.
 * Photos come at full size. Videos are fetched as the original MP4 the author uploaded, from the
 * author's own data server (their PDS), rather than the streaming copy.
 */
class BlueskyExtractor(private val http: OkHttpClient) {

    private val postRe = Regex("bsky\\.app/profile/([^/?#]+)/post/([A-Za-z0-9]+)")

    fun resolve(url: String): MediaInfo {
        val m = postRe.find(url)
            ?: throw ExtractException("Couldn't find a post in this Bluesky link. Use a link to a specific post.", definitive = true)
        val actor = m.groupValues[1]
        val rkey = m.groupValues[2]
        val did = if (actor.startsWith("did:")) actor else resolveHandle(actor)

        val thread = get(
            API.toHttpUrl().newBuilder().addPathSegments("app.bsky.feed.getPostThread")
                .addQueryParameter("uri", "at://$did/app.bsky.feed.post/$rkey")
                .addQueryParameter("depth", "0").addQueryParameter("parentHeight", "0").build().toString(),
            notFound = "This Bluesky post was deleted, or its author limits who can see it.",
        ).optJSONObject("thread")
        if (thread == null || thread.optString("\$type").endsWith("#notFoundPost") || thread.optString("\$type").endsWith("#blockedPost")) {
            throw ExtractException("This Bluesky post was deleted, or its author limits who can see it.", definitive = true)
        }
        val post = thread.optJSONObject("post")
            ?: throw ExtractException("Bluesky sent an unexpected response. Try again in a moment.")
        val author = post.optJSONObject("author")
        val authorDid = author?.optString("did")?.ifBlank { null } ?: did
        val handle = author?.optString("handle")?.ifBlank { null }

        val items = media(post.optJSONObject("embed"), post.optJSONObject("record")?.optJSONObject("embed"), authorDid)
        if (items.isEmpty()) throw ExtractException("This Bluesky post has no photos or videos.", definitive = true)

        val text = post.optJSONObject("record")?.optString("text")
            ?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.take(90)
        return MediaInfo(
            sourceUrl = url, platform = Platform.BLUESKY,
            title = text ?: handle?.let { "@$it" },
            thumbnail = items.first().thumb ?: items.first().url.takeIf { items.first().type == MediaType.IMAGE },
            items = items, supportsQuality = false, via = "Bluesky",
        )
    }

    /** Images, video, or both (a quote post with media), from the post's embed view and record. */
    internal fun media(view: JSONObject?, record: JSONObject?, did: String): List<MediaItem> {
        view ?: return emptyList()
        val type = view.optString("\$type")
        return when {
            type.startsWith("app.bsky.embed.images") -> {
                val images = view.optJSONArray("images") ?: return emptyList()
                (0 until images.length()).mapNotNull { i ->
                    val img = images.optJSONObject(i) ?: return@mapNotNull null
                    val full = img.optString("fullsize").ifBlank { null } ?: return@mapNotNull null
                    MediaItem(full, MediaType.IMAGE, img.optString("thumb").ifBlank { full })
                }
            }
            // Posts with up to 10 photos.
            type.startsWith("app.bsky.embed.gallery") -> {
                val photos = view.optJSONArray("items") ?: return emptyList()
                (0 until photos.length()).mapNotNull { i ->
                    val photo = photos.optJSONObject(i) ?: return@mapNotNull null
                    val full = photo.optString("fullsize").ifBlank { null } ?: return@mapNotNull null
                    MediaItem(full, MediaType.IMAGE, photo.optString("thumbnail").ifBlank { full })
                }
            }
            type.startsWith("app.bsky.embed.video") -> {
                val cid = view.optString("cid").ifBlank { null }
                    ?: record?.optJSONObject("video")?.optJSONObject("ref")?.optString("\$link")?.ifBlank { null }
                    ?: return emptyList()
                listOf(MediaItem(blobUrl(did, cid), MediaType.VIDEO, view.optString("thumbnail").ifBlank { null }))
            }
            type.startsWith("app.bsky.embed.recordWithMedia") ->
                media(view.optJSONObject("media"), record?.optJSONObject("media"), did)
            type.startsWith("app.bsky.embed.external") -> {
                // GIFs from the GIF picker are external links to a media file.
                val ext = view.optJSONObject("external") ?: return emptyList()
                val uri = ext.optString("uri")
                when {
                    Regex("\\.(gif|mp4|webm)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(uri) ->
                        listOf(MediaItem(uri, if (uri.contains(".gif", true)) MediaType.IMAGE else MediaType.VIDEO, ext.optString("thumb").ifBlank { null }))
                    else -> emptyList()
                }
            }
            else -> emptyList()
        }
    }

    /** The original uploaded file, served by the author's PDS (it redirects to its storage). */
    private fun blobUrl(did: String, cid: String): String {
        val pds = pdsFor(did) ?: "https://bsky.social"
        return pds.trimEnd('/').toHttpUrl().newBuilder().addPathSegments("xrpc/com.atproto.sync.getBlob")
            .addQueryParameter("did", did).addQueryParameter("cid", cid).build().toString()
    }

    private fun pdsFor(did: String): String? = runCatching {
        val doc = when {
            did.startsWith("did:plc:") -> get("https://plc.directory/$did", notFound = null)
            did.startsWith("did:web:") -> get("https://${did.removePrefix("did:web:")}/.well-known/did.json", notFound = null)
            else -> return null
        }
        val services = doc.optJSONArray("service") ?: return null
        (0 until services.length()).mapNotNull { services.optJSONObject(it) }
            .firstOrNull { it.optString("id").endsWith("#atproto_pds") }
            ?.optString("serviceEndpoint")?.ifBlank { null }
    }.getOrNull()

    private fun resolveHandle(handle: String): String {
        val json = get(
            API.toHttpUrl().newBuilder().addPathSegments("com.atproto.identity.resolveHandle")
                .addQueryParameter("handle", handle).build().toString(),
            notFound = "Couldn't find @$handle on Bluesky.",
        )
        return json.optString("did").ifBlank { null }
            ?: throw ExtractException("Couldn't find @$handle on Bluesky.", definitive = true)
    }

    private fun get(url: String, notFound: String?): JSONObject {
        val req = Request.Builder().url(url).header("User-Agent", BROWSER_UA).header("Accept", "application/json").build()
        return http.newCall(req).execute().use { resp ->
            if (notFound != null && resp.code in listOf(400, 404)) throw ExtractException(notFound, definitive = true)
            if (!resp.isSuccessful) throw ExtractException("Bluesky responded with HTTP ${resp.code}. Try again in a moment.")
            try {
                JSONObject(resp.body?.string().orEmpty())
            } catch (e: JSONException) {
                throw ExtractException("Bluesky sent an unexpected response. Try again in a moment.")
            }
        }
    }

    private companion object {
        const val API = "https://public.api.bsky.app/xrpc/"
    }
}
