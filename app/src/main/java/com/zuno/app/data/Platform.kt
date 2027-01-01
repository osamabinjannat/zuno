package com.zuno.app.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class Platform(val label: String, val short: String, val color: Long) {
    INSTAGRAM("Instagram", "IG", 0xFFE1306C),
    TIKTOK("TikTok", "TT", 0xFF25F4EE),
    X("X", "X", 0xFFF4F4F8),
    YOUTUBE("YouTube", "YT", 0xFFFF0033),
    PINTEREST("Pinterest", "P", 0xFFE60023),
    BLUESKY("Bluesky", "B", 0xFF1185FE),
    REDDIT("Reddit", "R", 0xFFFF4500),
    FACEBOOK("Facebook", "FB", 0xFF0866FF),
    SNAPCHAT("Snapchat", "SC", 0xFFFFFC00),
    WHATSAPP("WhatsApp", "WA", 0xFF25D366),
    DIRECT("Direct link", "↓", 0xFF7C5CFF),
    UNKNOWN("Link", "•", 0xFF6E6E82);

    companion object {
        private val urlRegex = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
        private val mediaExt = Regex("\\.(mp4|mov|webm|m4v|mkv|jpg|jpeg|png|webp|gif|mp3|m4a|aac|ogg)$", RegexOption.IGNORE_CASE)

        /** Known hosts pasted without "https://", e.g. "instagram.com/p/…" or "x.com/user/status/…". */
        private val bareRegex = Regex(
            "(?<![\\w./:])((?:www\\.|m\\.|vm\\.|vt\\.|music\\.|old\\.)?(?:instagram\\.com|instagr\\.am|tiktok\\.com|x\\.com|twitter\\.com|youtube\\.com|youtu\\.be|pinterest\\.com|pin\\.it|bsky\\.app|reddit\\.com|redd\\.it|facebook\\.com|fb\\.watch|snapchat\\.com)/[^\\s<>\"']+)",
            RegexOption.IGNORE_CASE,
        )

        private fun clean(u: String) = u.trimEnd('.', ',', ')', ']', '!', '?')

        /** Pulls the first URL out of shared text like "Check this out https://… via @app". */
        fun extractUrl(text: String): String? = extractUrls(text).firstOrNull()

        /** Every distinct link in a block of text, in order (for pasting several at once). */
        fun extractUrls(text: String): List<String> {
            val full = urlRegex.findAll(text).map { clean(it.value) }.toList()
            if (full.isNotEmpty()) return full.distinct()
            return bareRegex.findAll(text).map { "https://" + clean(it.groupValues[1]) }.distinct().toList()
        }

        fun detect(raw: String): Platform {
            val parsed = raw.trim().toHttpUrlOrNull() ?: return UNKNOWN
            val host = parsed.host.lowercase().removePrefix("www.").removePrefix("m.")
            fun isHost(vararg domains: String) = domains.any { host == it || host.endsWith(".$it") }
            return when {
                isHost("instagram.com", "instagr.am") -> INSTAGRAM
                isHost("tiktok.com") -> TIKTOK
                isHost("x.com", "twitter.com", "t.co") -> X
                isHost("youtube.com", "youtu.be", "youtube-nocookie.com") -> YOUTUBE
                isHost("pin.it") || host.startsWith("pinterest.") || host.contains(".pinterest.") -> PINTEREST
                isHost("bsky.app") -> BLUESKY
                isHost("reddit.com", "redd.it") -> REDDIT
                isHost("facebook.com", "fb.watch", "fb.com") -> FACEBOOK
                isHost("snapchat.com") -> SNAPCHAT
                isHost("whatsapp.com", "wa.me") -> WHATSAPP
                mediaExt.containsMatchIn(parsed.encodedPath) -> DIRECT
                else -> UNKNOWN
            }
        }

        /** Query parameters that say which post a link is for. */
        val KEEP_QUERY = setOf("v", "story_fbid", "fbid", "id")

        /**
         * A comparable key for "the same post": ignores tracking parameters, www/m., letter case in the
         * host, a trailing slash, twitter.com vs x.com, Instagram's /reel/ vs /p/ for the same code, and the
         * username in TikTok links.
         */
        fun sourceKey(raw: String): String {
            val url = raw.trim().let { if ("://" in it) it else "https://$it" }
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return raw.trim().lowercase()
            var host = (uri.host ?: return raw.trim().lowercase()).lowercase()
                .removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
            if (host == "twitter.com") host = "x.com"
            var path = (uri.rawPath ?: "").trimEnd('/')
            if (host == "instagram.com") {
                Regex("^(?:/[A-Za-z0-9_.]+)?/(?:p|reels?|tv)/([A-Za-z0-9_-]+)").find(path)?.let { path = "/p/" + it.groupValues[1] }
            }
            if (host == "tiktok.com") Regex("/(?:video|photo|v)/(\\d+)").find(path)?.let { path = "/video/" + it.groupValues[1] }
            if (host == "x.com") Regex("^/[^/]+/status/(\\d+)").find(path)?.let { path = "/status/" + it.groupValues[1] }
            val query = uri.rawQuery?.split('&')
                ?.filter { it.substringBefore('=') in KEEP_QUERY }?.sorted()?.joinToString("&").orEmpty()
            return host + path + if (query.isNotEmpty()) "?$query" else ""
        }
    }
}
