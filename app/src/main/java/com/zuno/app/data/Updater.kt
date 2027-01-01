package com.zuno.app.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.zuno.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI

data class AppRelease(
    val version: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val apkSize: Long,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Ready(val release: AppRelease, val file: File) : UpdateState
    data class Failed(val message: String, val release: AppRelease? = null) : UpdateState
}

/**
 * Checks GitHub Releases for a newer ZUNO and installs it. Android verifies the new APK is signed
 * with the same key before it replaces this app, and asks the user to confirm the install.
 */
class Updater(private val context: Context, private val http: OkHttpClient, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    var autoCheck: Boolean
        get() = prefs.getBoolean("auto", true)
        set(v) { prefs.edit().putBoolean("auto", v).apply() }

    /** Quiet check on app start, at most every 12 hours. Shows nothing unless an update exists. */
    fun checkIfDue() {
        val last = prefs.getLong("last_check", 0)
        if (autoCheck && System.currentTimeMillis() - last > 12 * 60 * 60 * 1000L) check(silent = true)
    }

    fun check(silent: Boolean = false) {
        // Stores that deliver updates themselves get a build without this.
        if (!BuildConfig.SELF_UPDATE) return
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            if (!silent) _state.value = UpdateState.Checking
            try {
                val release = fetchLatest()
                prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
                _state.value = when {
                    !isNewer(release.version, BuildConfig.VERSION_NAME) -> if (silent) UpdateState.Idle else UpdateState.UpToDate
                    silent && prefs.getString("skipped", null) == release.version -> UpdateState.Idle
                    else -> UpdateState.Available(release)
                }
            } catch (e: Exception) {
                _state.value = if (silent) UpdateState.Idle else UpdateState.Failed("Couldn't check for updates. Check your connection and try again.")
            }
        }
    }

    fun skip(release: AppRelease) {
        prefs.edit().putString("skipped", release.version).apply()
        _state.value = UpdateState.Idle
    }

    fun dismiss() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    fun download(release: AppRelease) {
        val url = release.apkUrl ?: return
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            _state.value = UpdateState.Downloading(release, 0f)
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "ZUNO-${release.version}.apk")
            try {
                if (!trustedHost(url)) throw IOException("Unexpected download location")
                http.newCall(Request.Builder().url(url).header("User-Agent", "ZUNO-Android").build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    if (!trustedHost(resp.request.url.toString())) throw IOException("Unexpected download location")
                    val body = resp.body ?: throw IOException("Empty response")
                    val total = body.contentLength().takeIf { it > 0 } ?: release.apkSize
                    file.outputStream().use { out ->
                        val input = body.byteStream()
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastPct = -1
                        while (isActive) {
                            val n = input.read(buf)
                            // Cancelled while waiting for data: don't bring the dismissed dialog back.
                            if (n < 0 || !isActive) break
                            out.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                _state.value = UpdateState.Downloading(release, pct / 100f)
                            }
                        }
                    }
                }
                if (isActive) _state.value = UpdateState.Ready(release, file)
            } catch (e: Exception) {
                file.delete()
                if (isActive) _state.value = UpdateState.Failed("The update couldn't be downloaded. Try again later.", release)
            }
        }
    }

    /** Hands the APK to Android's installer, which asks the user to confirm. */
    fun install(file: File): Boolean = try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    private fun fetchLatest(): AppRelease {
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ZUNO-Android")
            .build()
        val json = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            JSONObject(resp.body?.string().orEmpty())
        }
        val tag = json.optString("tag_name").ifBlank { throw IOException("No release tag") }
        val assets = json.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).mapNotNull { assets?.optJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk", true) }
        return AppRelease(
            version = tag.removePrefix("v").removePrefix("V"),
            title = json.optString("name").ifBlank { "ZUNO $tag" },
            notes = cleanNotes(json.optString("body")),
            pageUrl = json.optString("html_url").ifBlank { "https://github.com/$REPO/releases" },
            apkUrl = apk?.optString("browser_download_url")?.ifBlank { null },
            apkSize = apk?.optLong("size") ?: -1L,
        )
    }

    companion object {
        const val REPO = "osamabinjannat/zuno"

        /** True when [candidate] (e.g. "1.0.2") is a higher version than [current] ("1.0.1"). */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val a = parts(candidate)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }

        private fun trustedHost(url: String): Boolean {
            val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
            return url.startsWith("https://") &&
                (host == "github.com" || host.endsWith(".github.com") || host.endsWith(".githubusercontent.com"))
        }

        /** Turns release Markdown into short plain text for the update dialog. */
        private fun cleanNotes(md: String): String = md.lineSequence()
            .map { it.trim() }
            .filterNot { it.startsWith("SHA-256", true) }
            .map { line ->
                line.replace(Regex("^#{1,6}\\s*"), "")
                    .replace(Regex("^[-*]\\s+"), "• ")
                    .replace("**", "").replace("`", "")
                    .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                    .replace(Regex("(?<!\\w)_([^_]+)_(?!\\w)"), "$1")
                    .replace(Regex("(?<![*\\w])\\*([^*]+)\\*(?![*\\w])"), "$1")
            }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .take(1500)
    }
}
