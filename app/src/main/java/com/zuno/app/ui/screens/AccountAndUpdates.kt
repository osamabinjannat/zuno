package com.zuno.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zuno.app.BuildConfig
import com.zuno.app.container
import com.zuno.app.data.AppRelease
import com.zuno.app.data.Platform
import com.zuno.app.data.UpdateState
import com.zuno.app.ui.components.Mascot
import com.zuno.app.ui.components.Mood
import com.zuno.app.ui.components.PlatformBadge
import com.zuno.app.ui.components.formatBytes
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Updates
// ---------------------------------------------------------------------------------------------

/** Shown over any screen when a newer ZUNO is on GitHub Releases. */
@Composable
fun UpdateDialog() {
    val ctx = LocalContext.current
    val updater = ctx.container.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val release: AppRelease = when (val s = state) {
        is UpdateState.Available -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.Ready -> s.release
        is UpdateState.Failed -> s.release ?: return
        else -> return
    }
    LaunchedEffect(state) {
        val s = state
        if (s is UpdateState.Ready && !updater.install(s.file)) ctx.toast("Couldn't open the installer")
    }
    AlertDialog(
        onDismissRequest = { if (state !is UpdateState.Downloading) updater.dismiss() },
        icon = { Mascot(Mood.EXCITED, 64.dp) },
        title = { Text("ZUNO ${release.version} is here") },
        text = {
            Column {
                Text(
                    "You have ${BuildConfig.VERSION_NAME}." + if (release.apkSize > 0) " Update size: ${formatBytes(release.apkSize)}." else "",
                    style = MaterialTheme.typography.bodyMedium, color = Z.TextDim,
                )
                if (release.notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        release.notes, style = MaterialTheme.typography.bodySmall, color = Z.Text,
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    )
                }
                when (val s = state) {
                    is UpdateState.Downloading -> {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { s.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = Z.Violet, trackColor = Z.Outline, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Downloading… ${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = Z.TextDim)
                    }
                    is UpdateState.Ready -> {
                        Spacer(Modifier.height(12.dp))
                        Text("Downloaded. Android will ask you to confirm the install.", style = MaterialTheme.typography.labelMedium, color = Z.Mint)
                    }
                    is UpdateState.Failed -> {
                        Spacer(Modifier.height(12.dp))
                        Text(s.message, style = MaterialTheme.typography.labelMedium, color = Z.Error)
                    }
                    else -> {}
                }
            }
        },
        confirmButton = {
            when (val s = state) {
                is UpdateState.Downloading -> TextButton(onClick = { updater.dismiss() }) { Text("Cancel", color = Z.TextDim) }
                is UpdateState.Ready -> TextButton(onClick = { if (!updater.install(s.file)) ctx.toast("Couldn't open the installer") }) {
                    Text("Install", color = Z.Pink)
                }
                else -> TextButton(onClick = {
                    if (release.apkUrl != null) updater.download(release)
                    else ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(release.pageUrl)))
                }) { Text(if (state is UpdateState.Failed) "Try again" else "Update now", color = Z.Pink) }
            }
        },
        dismissButton = {
            if (state is UpdateState.Available) {
                Row {
                    TextButton(onClick = { updater.skip(release) }) { Text("Skip this version", color = Z.TextFaint) }
                    TextButton(onClick = { updater.dismiss() }) { Text("Later", color = Z.TextDim) }
                }
            } else if (state is UpdateState.Failed) {
                TextButton(onClick = { updater.dismiss() }) { Text("Close", color = Z.TextDim) }
            }
        },
        containerColor = Z.SurfaceHigh,
    )
}

/** Settings card: current version, manual check and the automatic-check switch. */
@Composable
fun UpdatesCardContent() {
    val ctx = LocalContext.current
    val updater = ctx.container.updater
    val state by updater.state.collectAsStateWithLifecycle()
    var auto by remember { mutableStateOf(updater.autoCheck) }
    Text("You're on ZUNO ${BuildConfig.VERSION_NAME}.", style = MaterialTheme.typography.bodyMedium, color = Z.Text)
    val status = when (val s = state) {
        UpdateState.Checking -> "Checking…"
        UpdateState.UpToDate -> "You have the latest version."
        is UpdateState.Failed -> if (s.release == null) s.message else null
        else -> null
    }
    status?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = if (state is UpdateState.Failed) Z.Error else Z.TextDim)
    }
    Spacer(Modifier.height(12.dp))
    OutlinedButton(
        onClick = { updater.check() },
        enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading,
        modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
    ) {
        Icon(Icons.Rounded.SystemUpdate, null, tint = Z.Text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Check for updates", color = Z.Text)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { auto = !auto; updater.autoCheck = auto }) {
        Column(Modifier.weight(1f)) {
            Text("Check automatically", style = MaterialTheme.typography.bodyMedium, color = Z.Text)
            Text("Looks for new versions on GitHub about twice a day.", style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
        }
        Switch(
            checked = auto, onCheckedChange = { auto = it; updater.autoCheck = it },
            colors = SwitchDefaults.colors(checkedTrackColor = Z.Violet),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Instagram sign-in (optional)
// ---------------------------------------------------------------------------------------------

/** Settings card for the optional Instagram sign-in: warning first, then Instagram's own login page. */
@Composable
fun InstagramCardContent() {
    val ctx = LocalContext.current
    val account = ctx.container.instagram
    val session by account.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var warn by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf(false) }
    var confirmOut by remember { mutableStateOf(false) }

    LaunchedEffect(session?.userId) {
        if (session != null && session?.username == null) withContext(Dispatchers.IO) { account.refreshUsername() }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        PlatformBadge(Platform.INSTAGRAM, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val s = session
            Text(
                if (s == null) "Not signed in" else "Signed in" + (s.username?.let { " as @$it" } ?: ""),
                style = MaterialTheme.typography.titleSmall, color = Z.Text,
            )
            Text(
                if (s == null) "Optional. Unlocks stories, highlights and private accounts you follow."
                else "Stories, highlights and private accounts you follow can be saved.",
                style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    if (session == null) {
        OutlinedButton(onClick = { warn = true }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Sign in to Instagram", color = Z.Text)
        }
    } else {
        OutlinedButton(onClick = { confirmOut = true }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Sign out", color = Z.Error)
        }
    }

    if (warn) InstagramWarningDialog(onContinue = { warn = false; login = true }, onCancel = { warn = false })
    if (login) InstagramLoginDialog(
        onCookies = { cookies ->
            login = false
            if (account.signIn(cookies) != null) ctx.toast("Signed in to Instagram") else ctx.toast("Sign-in didn't finish. Try again.")
        },
        onClose = { login = false },
    )
    if (confirmOut) AlertDialog(
        onDismissRequest = { confirmOut = false },
        title = { Text("Sign out of Instagram?") },
        text = { Text("ZUNO deletes the saved session from this phone. Stories and private posts won't be available until you sign in again.") },
        confirmButton = {
            TextButton(onClick = {
                confirmOut = false
                scope.launch(Dispatchers.IO) { account.signOut() }
                ctx.toast("Signed out")
            }) { Text("Sign out", color = Z.Error) }
        },
        dismissButton = { TextButton(onClick = { confirmOut = false }) { Text("Cancel") } },
        containerColor = Z.SurfaceHigh,
    )
}

@Composable
private fun InstagramWarningDialog(onContinue: () -> Unit, onCancel: () -> Unit) {
    var agreed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { PlatformBadge(Platform.INSTAGRAM, 44.dp) },
        title = { Text("Before you sign in") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Bullet("You sign in on Instagram's own page. ZUNO never sees or stores your password.")
                Bullet("ZUNO keeps only the session Instagram creates, encrypted on this phone. It's never uploaded or backed up.")
                Bullet("Instagram doesn't allow third-party apps to download content. Using this can lead to security checks, temporary blocks or, rarely, a ban on your account.")
                Bullet("Posts from private accounts are shared with you, not for re-posting. Only save what you have permission to keep.")
                Bullet("You can sign out at any time in Settings, which deletes the session from this phone.")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { agreed = !agreed },
                ) {
                    Checkbox(agreed, { agreed = it }, colors = CheckboxDefaults.colors(checkedColor = Z.Violet))
                    Text("I understand the risks", style = MaterialTheme.typography.bodyMedium, color = Z.Text)
                }
            }
        },
        confirmButton = { TextButton(onClick = onContinue, enabled = agreed) { Text("Continue", color = if (agreed) Z.Pink else Z.TextFaint) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        containerColor = Z.SurfaceHigh,
    )
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("•", color = Z.Violet, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Z.TextDim)
    }
}

/**
 * Instagram's real login page in a WebView. As soon as Instagram sets a session cookie, ZUNO takes
 * the cookies and wipes everything the WebView stored, so the session lives only in ZUNO's
 * encrypted storage.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InstagramLoginDialog(onCookies: (String) -> Unit, onClose: () -> Unit) {
    val cm = remember { CookieManager.getInstance() }
    var done by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    fun wipe() {
        cm.removeAllCookies(null)
        cm.flush()
        WebStorage.getInstance().deleteAllData()
        webView?.clearCache(true)
        webView?.clearHistory()
    }

    fun checkSession() {
        if (done) return
        val cookies = cm.getCookie("https://www.instagram.com").orEmpty()
        if ("sessionid=" in cookies && "ds_user_id=" in cookies) {
            done = true
            wipe()
            onCookies(cookies)
        }
    }

    LaunchedEffect(Unit) {
        while (!done) { delay(800); checkSession() }
    }
    DisposableEffect(Unit) {
        onDispose {
            wipe()
            webView?.destroy()
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Z.Bg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Z.Text) }
                Column(Modifier.weight(1f)) {
                    Text("Sign in to Instagram", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = Z.Mint, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("instagram.com", style = MaterialTheme.typography.labelSmall, color = Z.TextDim)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { context ->
                        cm.removeAllCookies(null)
                        cm.setAcceptCookie(true)
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            cm.setAcceptThirdPartyCookies(this, false)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) { checkSession() }
                            }
                            loadUrl("https://www.instagram.com/accounts/login/")
                            webView = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
