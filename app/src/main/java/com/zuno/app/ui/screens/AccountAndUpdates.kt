package com.zuno.app.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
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

private var autoInstalled: String? = null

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
    // Opens the installer by itself once per download, not again on every rotation.
    LaunchedEffect(state) {
        val s = state
        if (s is UpdateState.Ready && autoInstalled != s.file.path) {
            autoInstalled = s.file.path
            if (!updater.install(s.file)) ctx.toast("Couldn't open the installer")
        }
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
                    else runCatching {
                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(release.pageUrl)))
                    }.onFailure { ctx.toast("No browser found to open the release page") }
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
