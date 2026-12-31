package com.zuno.app.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory cookie store for this app session. Some sites (e.g. TikTok) only serve a video file
 * to clients that carry the cookies set when the post page was loaded. Nothing is written to disk.
 */
class MemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, Cookie>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { store["${it.domain}|${it.path}|${it.name}"] = it }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        store.entries.removeIf { it.value.expiresAt < now }
        return store.values.filter { it.matches(url) }
    }

    /** Adds cookies from a browser's "a=1; b=2" string, replacing same-named ones already held for [domain]. */
    fun importHeader(domain: String, header: String) {
        header.split(';').forEach { part ->
            val name = part.substringBefore('=').trim()
            val value = part.substringAfter('=', "").trim()
            if (name.isEmpty()) return@forEach
            val cookie = runCatching { Cookie.Builder().domain(domain).path("/").name(name).value(value).build() }.getOrNull() ?: return@forEach
            store["$domain|/|$name"] = cookie
        }
    }

    fun headerFor(url: HttpUrl): String? =
        loadForRequest(url).takeIf { it.isNotEmpty() }?.joinToString("; ") { "${it.name}=${it.value}" }

    fun value(url: HttpUrl, name: String): String? = loadForRequest(url).firstOrNull { it.name == name }?.value
}
