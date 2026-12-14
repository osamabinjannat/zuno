package com.zuno.app.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zuno.app.data.MediaItem
import com.zuno.app.data.MediaType
import com.zuno.app.ui.theme.Z

/** Lightweight inline player on the platform VideoView (no ExoPlayer, keeps the APK small). */
@Composable
fun VideoPlayer(uri: Uri, modifier: Modifier = Modifier, headers: Map<String, String> = emptyMap(), onError: () -> Unit = {}) {
    var prepared by remember(uri) { mutableStateOf(false) }
    var paused by remember(uri) { mutableStateOf(false) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setOnPreparedListener { mp -> mp.isLooping = true; prepared = true; start() }
                    setOnErrorListener { _, _, _ -> onError(); true }
                    if (headers.isEmpty()) setVideoURI(uri) else setVideoURI(uri, headers)
                    view = this
                }
            },
            onRelease = { it.stopPlayback() },
        )
        // Tap anywhere to pause / resume.
        Box(
            Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) {
                view?.let { v -> if (v.isPlaying) { v.pause(); paused = true } else { v.start(); paused = false } }
            }
        )
        if (!prepared) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(32.dp))
        AnimatedVisibility(paused, enter = fadeIn(), exit = fadeOut()) { PlayBadge() }
    }
}

@Composable
fun PlayBadge(size: androidx.compose.ui.unit.Dp = 64.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(size * 0.55f)) }
}

/** Preview for a fetched remote item: thumbnail first, tap to stream the video inline. */
@Composable
fun RemotePreview(item: MediaItem, fallbackThumb: String?, modifier: Modifier = Modifier) {
    var playing by remember(item.url) { mutableStateOf(false) }
    var failed by remember(item.url) { mutableStateOf(false) }
    val thumb = item.thumb ?: fallbackThumb ?: item.url.takeIf { item.type == MediaType.IMAGE }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (item.type == MediaType.VIDEO && playing) {
            VideoPlayer(Uri.parse(item.url), Modifier.fillMaxSize(), item.headers, onError = { playing = false; failed = true })
        } else {
            if (thumb != null) {
                AsyncImage(
                    model = remoteImage(thumb, item.headers), contentDescription = null,
                    contentScale = if (item.type == MediaType.IMAGE) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(Z.brand.map { it.copy(alpha = 0.35f) })))
            }
            if (item.type == MediaType.VIDEO) {
                Box(Modifier.clip(CircleShape).clickable { playing = true; failed = false }) { PlayBadge() }
                if (failed) {
                    Text(
                        "Preview unavailable. You can still download it.",
                        color = Color.White, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp),
                    )
                }
            }
        }
    }
}

/** Coil request carrying the headers some CDNs require (e.g. TikTok's Referer). */
@Composable
fun remoteImage(url: String?, headers: Map<String, String>): Any? {
    val ctx = LocalContext.current
    if (url == null || headers.isEmpty()) return url
    return remember(url, headers) {
        ImageRequest.Builder(ctx).data(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
    }
}

/** Full-screen viewer for local media (saved files and WhatsApp statuses). */
@Composable
fun MediaViewer(uri: Uri, isVideo: Boolean, onDismiss: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (isVideo) VideoPlayer(uri, Modifier.fillMaxSize())
            else AsyncImage(uri, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)),
            ) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .navigationBarsPadding().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                content = actions,
            )
        }
    }
}

@Composable
fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit, highlight: Boolean = false) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlight) Color.Transparent else Color.White.copy(alpha = 0.14f),
        modifier = if (highlight) Modifier.clip(CircleShape).background(Z.brandBrush) else Modifier,
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Runs [action] once storage write access is available. Android 10+ needs no permission for
 * MediaStore; Android 8-9 asks for WRITE_EXTERNAL_STORAGE first.
 */
@Composable
fun rememberStorageGate(): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pending?.invoke() else ctx.toast("Storage permission is needed to save media")
        pending = null
    }
    return remember(launcher) {
        { action ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            ) action()
            else {
                pending = action
                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }
}

/**
 * Asks once (Android 13+) for permission to show download notifications. Downloads work either
 * way; without it the progress and "Saved" notifications just aren't shown.
 */
@Composable
fun rememberNotificationAsk(): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember(ctx) {
        {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                val prefs = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)
                if (!prefs.getBoolean("asked_notifications", false)) {
                    prefs.edit().putBoolean("asked_notifications", true).apply()
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }
}
