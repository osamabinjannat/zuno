package com.zuno.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zuno.app.ui.theme.Z
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONTokener
import kotlin.coroutines.resume

/** The post's data, once TikTok's page has loaded. Null while its browser check is still running. */
private const val READ_POST = """(function(){try{
  var e=document.getElementById('__UNIVERSAL_DATA_FOR_REHYDRATION__');
  var d=e&&JSON.parse(e.textContent).__DEFAULT_SCOPE__['webapp.video-detail'];
  return d?JSON.stringify(d):null;
}catch(x){return null}})()"""

/**
 * Opens a TikTok post in a real, visible browser and hands its data back as soon as the page has it.
 * TikTok's own check runs as it would in Chrome; if it asks for something, the person answers it here.
 * The browser starts empty and is wiped when it closes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TikTokBrowser(url: String, onResult: (detail: String, cookies: String?, userAgent: String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val result by rememberUpdatedState(onResult)
    var slow by remember { mutableStateOf(false) }
    val web = remember(url) {
        clearBrowser()
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // TikTok's mobile page leaves the video out, so ask for the desktop site as Chrome does.
            settings.userAgentString = desktopSite(WebSettings.getDefaultUserAgent(ctx))
            webViewClient = object : WebViewClient() {
                // Stay on TikTok: no jumping to its app or to other sites.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val host = request.url.host.orEmpty()
                    return request.url.scheme != "https" || !(host == "tiktok.com" || host.endsWith(".tiktok.com"))
                }
            }
            loadUrl(url)
        }
    }
    DisposableEffect(web) {
        onDispose {
            web.stopLoading()
            web.destroy()
            clearBrowser()
        }
    }
    LaunchedEffect(web) {
        var tries = 0
        while (true) {
            delay(500)
            val detail = web.read(READ_POST)
            if (detail != null) {
                result(detail, CookieManager.getInstance().getCookie("https://www.tiktok.com/"), web.settings.userAgentString)
                break
            }
            if (++tries == 30) slow = true
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Z.Bg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text("Opening TikTok…", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                    Text(
                        if (slow) "Still waiting. If TikTok is asking for something below, finish it there. You don't need to log in."
                        else "ZUNO picks up the post once the page loads.",
                        style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                    )
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Z.Text) }
            }
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Z.Violet, trackColor = Z.Outline)
            AndroidView(factory = { web }, modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** Runs [js] in the page and returns its string result, or null. */
private suspend fun WebView.read(js: String): String? = suspendCancellableCoroutine { cont ->
    evaluateJavascript(js) { raw ->
        if (cont.isActive) cont.resume(runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull())
    }
}

/** The WebView's own user agent in the form Chrome uses for "Desktop site". */
internal fun desktopSite(ua: String): String =
    ua.replace(Regex("\\(Linux; [^)]*\\)"), "(X11; Linux x86_64)").replace(Regex(" Version/[\\d.]+"), "").replace(" Mobile ", " ")

private fun clearBrowser() {
    CookieManager.getInstance().removeAllCookies(null)
    WebStorage.getInstance().deleteAllData()
}
