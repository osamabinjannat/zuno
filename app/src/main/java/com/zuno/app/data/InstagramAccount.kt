package com.zuno.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** The signed-in Instagram session: the browser cookies Instagram set when the user signed in. */
data class InstagramSession(val cookies: String, val userId: String, val username: String?) {
    fun cookie(name: String): String? =
        cookies.split(';').map { it.trim() }.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')
}

/**
 * Optional Instagram sign-in. The user signs in on Instagram's own page (ZUNO never sees the
 * password); ZUNO keeps only the resulting session cookies, encrypted on this device, and uses
 * them for links the user asks to save. Signing out deletes them.
 */
class InstagramAccount(context: Context, http: OkHttpClient) {
    private val store = SecureStore(context, "ig_session")
    // A separate client with no cookie jar, so the session is sent only where we add it.
    private val client = http.newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
    private val _session = MutableStateFlow(load())
    val session: StateFlow<InstagramSession?> = _session.asStateFlow()

    private fun load(): InstagramSession? {
        val cookies = store.get("cookies") ?: return null
        val userId = store.get("user_id") ?: return null
        return InstagramSession(cookies, userId, store.get("username"))
    }

    /** Called with the cookie string from the sign-in page once Instagram has set a session. */
    fun signIn(cookieHeader: String): InstagramSession? {
        val only = cookieHeader.split(';').map { it.trim() }
            .filter { c -> KEEP.any { c.startsWith("$it=") } }
            .joinToString("; ")
        val partial = InstagramSession(only, "", null)
        val sessionId = partial.cookie("sessionid") ?: return null
        val userId = partial.cookie("ds_user_id") ?: sessionId.substringBefore("%3A").substringBefore(':')
        val session = InstagramSession(only, userId, null)
        store.put("cookies", only)
        store.put("user_id", userId)
        _session.value = session
        return session
    }

    /** Looks up the signed-in username for display. Safe to call off the main thread only. */
    fun refreshUsername() {
        val s = _session.value ?: return
        val name = runCatching {
            client.newCall(apiRequest(s, "users/${s.userId}/info/").build()).execute().use { resp ->
                if (!resp.isSuccessful) return
                JSONObject(resp.body?.string().orEmpty()).optJSONObject("user")?.optString("username")?.ifBlank { null }
            }
        }.getOrNull() ?: return
        store.put("username", name)
        _session.value = s.copy(username = name)
    }

    /** Deletes the session from this phone and asks Instagram to end it. Call off the main thread. */
    fun signOut() {
        val s = _session.value
        store.clear()
        _session.value = null
        if (s != null) runCatching {
            val body = FormBody.Builder().add("one_tap_app_login", "0").add("user_id", s.userId).build()
            client.newCall(
                Request.Builder().url("https://www.instagram.com/api/v1/web/accounts/logout/ajax/").post(body)
                    .header("User-Agent", DESKTOP_UA)
                    .header("Cookie", s.cookies)
                    .header("X-CSRFToken", s.cookie("csrftoken").orEmpty())
                    .header("X-IG-App-ID", APP_ID)
                    .header("Referer", "https://www.instagram.com/")
                    .build()
            ).execute().close()
        }
    }

    /** A request to Instagram's web API carrying the session, as instagram.com itself sends it. */
    fun apiRequest(s: InstagramSession, path: String): Request.Builder =
        Request.Builder().url("https://www.instagram.com/api/v1/$path")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", s.cookies)
            .header("X-CSRFToken", s.cookie("csrftoken").orEmpty())
            .header("X-IG-App-ID", APP_ID)
            .header("X-ASBD-ID", "129477")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "https://www.instagram.com/")

    fun get(s: InstagramSession, path: String): JSONObject? =
        client.newCall(apiRequest(s, path).build()).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) throw ExtractException(
                "Instagram signed ZUNO out. Sign in again in Settings.", needsSetup = true,
            )
            if (!resp.isSuccessful) return null
            runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
        }

    companion object {
        const val APP_ID = "936619743392459"
        private val KEEP = listOf("sessionid", "ds_user_id", "csrftoken", "mid", "ig_did", "rur", "datr")
    }
}
