package com.zuno.app.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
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

/**
 * Video player on the platform VideoView (no ExoPlayer, so the APK stays small), with its own
 * controls: tap to show or hide them, a play/pause button, a seek bar with times, mute, and
 * double-tap on the left or right to skip back or forward 10 seconds. Loops by default.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayer(
    uri: Uri,
    modifier: Modifier = Modifier,
    headers: Map<String, String> = emptyMap(),
    onError: () -> Unit = {},
    controlsBottomPadding: Dp = 0.dp,
    compact: Boolean = false,
) {
    var prepared by remember(uri) { mutableStateOf(false) }
    var playing by remember(uri) { mutableStateOf(true) }
    var muted by remember(uri) { mutableStateOf(false) }
    var showControls by remember(uri) { mutableStateOf(true) }
    var position by remember(uri) { mutableIntStateOf(0) }
    var duration by remember(uri) { mutableIntStateOf(0) }
    var dragging by remember(uri) { mutableStateOf<Float?>(null) }
    var skipHint by remember(uri) { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var lastTouch by remember(uri) { mutableLongStateOf(0L) }

    fun touch() { lastTouch = System.currentTimeMillis() }
    fun toggle() {
        val v = view ?: return
        if (v.isPlaying) { v.pause(); playing = false } else { v.start(); playing = true }
        touch()
    }
    fun skip(ms: Int) {
        val v = view ?: return
        val target = (v.currentPosition + ms).coerceIn(0, maxOf(0, v.duration - 250))
        v.seekTo(target); position = target
        skipHint = if (ms > 0) "+10s" else "-10s"
        touch()
    }

    // Keep the time and seek bar current, and hide the controls a moment after the last touch.
    LaunchedEffect(uri) {
        while (true) {
            view?.let { v ->
                if (prepared && dragging == null) {
                    position = v.currentPosition
                    duration = v.duration.coerceAtLeast(0)
                }
                playing = v.isPlaying || !prepared
            }
            if (showControls && playing && dragging == null && System.currentTimeMillis() - lastTouch > 2800) showControls = false
            delay(200)
        }
    }
    LaunchedEffect(skipHint) { if (skipHint != null) { delay(600); skipHint = null } }

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                // VideoView sizes itself to the video's shape; the frame centres it.
                android.widget.FrameLayout(ctx).apply {
                    val v = VideoView(ctx).apply {
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            player = mp
                            if (muted) mp.setVolume(0f, 0f)
                            prepared = true
                            duration = mp.duration
                            start()
                        }
                        setOnErrorListener { _, _, _ -> onError(); true }
                        if (headers.isEmpty()) setVideoURI(uri) else setVideoURI(uri, headers)
                    }
                    // MATCH_PARENT makes VideoView scale the video up to fit (keeping its shape);
                    // with WRAP_CONTENT it stays at the file's pixel size.
                    addView(v, android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.CENTER,
                    ))
                    view = v
                }
            },
            onRelease = { view?.stopPlayback(); player = null },
            modifier = Modifier.fillMaxSize(),
        )

        // Gestures: single tap shows/hides controls, double tap on a side skips.
        Box(
            Modifier.matchParentSize().pointerInput(uri) {
                detectTapGestures(
                    onTap = { showControls = !showControls; touch() },
                    onDoubleTap = { o -> if (prepared) skip(if (o.x < size.width / 2) -10_000 else 10_000) },
                )
            }
        )

        if (!prepared) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(32.dp))

        AnimatedVisibility(skipHint != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
            Text(
                skipHint.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        AnimatedVisibility(
            prepared && (showControls || !playing) && skipHint == null,
            enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                Modifier.size(if (compact) 56.dp else 68.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    .clickable { toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) "Pause" else "Play", tint = Color.White,
                    modifier = Modifier.size(if (compact) 32.dp else 40.dp),
                )
            }
        }

        AnimatedVisibility(
            prepared && (showControls || !playing),
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                    .padding(bottom = controlsBottomPadding)
                    .padding(start = 14.dp, end = 4.dp, top = 18.dp, bottom = if (compact) 2.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shown = dragging?.let { (it * duration).toInt() } ?: position
                Text(formatTime(shown), color = Color.White, style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = if (duration > 0) (dragging ?: (position.toFloat() / duration)).coerceIn(0f, 1f) else 0f,
                    onValueChange = { dragging = it; touch() },
                    onValueChangeFinished = {
                        dragging?.let { f -> view?.seekTo((f * duration).toInt()); position = (f * duration).toInt() }
                        dragging = null
                        touch()
                    },
                    thumb = { Box(Modifier.size(14.dp).clip(CircleShape).background(Color.White)) },
                    track = { st ->
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                            Box(Modifier.fillMaxWidth(st.value.coerceIn(0f, 1f)).fillMaxHeight().background(Z.brandBrush))
                        }
                    },
                    modifier = Modifier.weight(1f).height(28.dp).padding(horizontal = 10.dp),
                )
                Text(formatTime(duration), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = {
                    muted = !muted
                    player?.let { runCatching { if (muted) it.setVolume(0f, 0f) else it.setVolume(1f, 1f) } }
                    touch()
                }) {
                    Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, if (muted) "Unmute" else "Mute", tint = Color.White)
                }
            }
        }
    }
}

private fun formatTime(ms: Int): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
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
            VideoPlayer(Uri.parse(item.url), Modifier.fillMaxSize(), item.headers, onError = { playing = false; failed = true }, compact = true)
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
            if (isVideo) VideoPlayer(uri, Modifier.fillMaxSize(), controlsBottomPadding = 128.dp)
            else AsyncImage(uri, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)),
            ) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    // Dialogs don't always receive the navigation-bar inset, so keep a safe margin too.
                    .navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                content = actions,
            )
        }
    }
}

@Composable
fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit, highlight: Boolean = false) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .then(if (highlight) Modifier.background(Z.brandBrush) else Modifier.background(Color.White.copy(alpha = 0.14f))),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
