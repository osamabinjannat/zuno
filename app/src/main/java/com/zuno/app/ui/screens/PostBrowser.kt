package com.zuno.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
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

/**
 * TikTok: reads post [id]'s data once TikTok's page has loaded. Null while its browser check is still running,
 * and for any other post the person has tapped through to.
 */
internal fun tiktokPostJs(id: String) = """(function(){try{
  var e=document.getElementById('__UNIVERSAL_DATA_FOR_REHYDRATION__');
  var d=e&&JSON.parse(e.textContent).__DEFAULT_SCOPE__['webapp.video-detail'];
  var p=d&&d.itemInfo&&d.itemInfo.itemStruct;
  if(p&&p.id!=='$id')return null;
  return d?JSON.stringify(d):null;
}catch(x){return null}})()"""

/**
 * X: finds the data X's embed widget loaded for post [id] and reads that same address again from inside the
 * page (normally from the browser's cache). Gives null until it's ready, and stops after three failures.
 */
internal fun xPostJs(id: String) = """(function(){try{
  var w=window;
  if(w.__zuno)return w.__zuno;
  if(w.__zunoBusy||(w.__zunoFails||0)>2)return null;
  var u=performance.getEntriesByType('resource').map(function(e){return e.name}).find(function(n){
    return n.indexOf('https://cdn.syndication.twimg.com/tweet-result?')===0&&new URL(n).searchParams.get('id')==='$id'});
  if(!u)return null;
  w.__zunoBusy=true;
  fetch(u,{cache:'force-cache'}).then(function(r){
    if(r.status===404)return '{"__typename":"TweetTombstone"}';
    if(!r.ok)throw 0;
    return r.text()
  }).then(function(t){w.__zuno=t}).catch(function(){w.__zunoBusy=false;w.__zunoFails=(w.__zunoFails||0)+1});
  return null;
}catch(x){return null}})()"""

/**
 * Opens a TikTok post, or X's own embed of a post, in a real, visible browser and hands its data back as
 * soon as the page has it. TikTok's own check runs as it would in Chrome; if it asks for something, the person answers it here.
 * The browser starts empty and is wiped when it closes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PostBrowser(
    url: String,
    onResult: (detail: String, cookies: String?, userAgent: String) -> Unit,
    onError: (String) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val isX = "://platform.twitter.com/" in url
    val site = if (isX) "X" else "TikTok"
    val result by rememberUpdatedState(onResult)
    val fail by rememberUpdatedState(onError)
    var slow by remember { mutableStateOf(false) }
    var problem by remember(url) { mutableStateOf<String?>(null) }
    // Creating a WebView throws when Android System WebView is missing, disabled or being updated.
    val web = remember(url) { runCatching {
        clearBrowser()
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // TikTok's mobile page leaves the video out, so ask for the desktop site as Chrome does.
            if (!isX) settings.userAgentString = desktopSite(WebSettings.getDefaultUserAgent(ctx))
            webViewClient = object : WebViewClient() {
                // Stay on the post: no jumping to apps or to other sites.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val host = request.url.host.orEmpty()
                    return request.url.scheme != "https" || !(if (isX) host == "platform.twitter.com" else host == "tiktok.com" || host.endsWith(".tiktok.com"))
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) problem = "$site's page couldn't be opened. Check your connection and try again."
                }

                // Returning true keeps ZUNO running when Android ends the page's process (low memory or a crash).
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    problem = "$site's page stopped working. Try again."
                    return true
                }
            }
            loadUrl(url)
        }
    }.getOrNull() }
    val failure = problem ?: if (web == null) "ZUNO couldn't open its browser. Turn on or update Android System WebView, then try again." else null
    LaunchedEffect(failure) { failure?.let { fail(it) } }
    DisposableEffect(web) {
        onDispose {
            web?.destroy()
            if (web != null) clearBrowser()
        }
    }
    if (web == null || failure != null) return
    LaunchedEffect(web) {
        val js = if (isX) xPostJs(url.substringAfter("id=").substringBefore('&')) else tiktokPostJs(url.substringAfterLast('/'))
        var tries = 0
        while (true) {
            delay(500)
            val detail = web.read(js)
            if (detail != null) {
                result(detail, CookieManager.getInstance().getCookie("https://www.tiktok.com/"), web.settings.userAgentString)
                break
            }
            if (++tries == 30) slow = true
            // X's embed has nothing for a person to complete, so waiting longer won't help.
            if (isX && tries == 40) fail("X didn't share this post. Try again in a moment.")
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Z.Bg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text("Opening $site…", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                    Text(
                        if (slow && !isX) "Still waiting. If TikTok is asking for something below, finish it there. You don't need to log in."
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
