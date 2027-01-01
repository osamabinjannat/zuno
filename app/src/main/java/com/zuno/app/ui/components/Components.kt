package com.zuno.app.ui.components

import android.os.Build
import com.zuno.app.BuildConfig
import com.zuno.app.data.ProblemReport
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zuno.app.data.DownloadTask
import com.zuno.app.data.MediaType
import com.zuno.app.data.Platform
import com.zuno.app.data.TaskState
import com.zuno.app.ui.theme.Z

@Composable
fun ZCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Z.Surface,
        border = BorderStroke(1.dp, Z.Outline),
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 600f), label = "press")
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .scale(scale)
            .clip(shape)
            .then(if (enabled || loading) Modifier.background(Z.brandBrush) else Modifier.background(Z.SurfaceHigh))
            .clickable(enabled = enabled && !loading, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, null, tint = if (enabled) Color.White else Z.TextFaint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text,
                color = if (enabled || loading) Color.White else Z.TextFaint,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Z.Text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Z.TextDim)
        }
        trailing()
    }
}

@Composable
fun EmptyState(
    icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier,
    mood: Mood? = null, action: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (mood != null) {
            // Tap the sleeping mascot: it wakes up for a moment and says something.
            val lines = remember {
                listOf("Zzz… oh! Hi there.", "Nothing here yet, but I'm ready.", "Five more minutes…", "Wake me when there's media!")
            }
            var said by remember { mutableIntStateOf(-1) }
            var tick by remember { mutableIntStateOf(0) }
            LaunchedEffect(tick) { if (said >= 0) { delay(3000); said = -1 } }
            Mascot(mood, 128.dp, onTap = { said = (said + 1 + tick) % lines.size; tick++ })
            AnimatedVisibility(said >= 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                SpeechBubble(lines[said.coerceAtLeast(0)], tailFromEnd = 0.dp, modifier = Modifier.padding(top = 4.dp))
            }
        } else Box(
            Modifier.size(72.dp).clip(CircleShape).background(Z.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Z.Violet, modifier = Modifier.size(32.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Z.Text)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Z.TextDim, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        action()
    }
}

@Composable
fun DownloadTaskRow(
    task: DownloadTask,
    onCancel: () -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onShare: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onReport: (() -> Unit)? = null,
) {
    val progress by animateFloatAsState(task.progress.coerceAtLeast(0f), label = "progress")
    val accent by animateColorAsState(
        when (task.state) {
            TaskState.DONE -> Z.Mint
            TaskState.FAILED -> Z.Error
            TaskState.CANCELLED -> Z.TextFaint
            else -> Z.Violet
        }, label = "accent"
    )
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Z.Surface,
        border = BorderStroke(1.dp, Z.Outline),
    ) {
        Row(
            Modifier
                .clickable(enabled = task.state == TaskState.DONE, onClick = onOpen)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Z.SurfaceHigh), contentAlignment = Alignment.Center) {
                Icon(typeIcon(task.type), null, tint = Z.TextFaint)
                AsyncImage(
                    model = task.resultUri ?: task.thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformBadge(task.platform, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(task.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, color = Z.Text)
                }
                Spacer(Modifier.height(4.dp))
                val status = when (task.state) {
                    TaskState.QUEUED -> "Waiting…"
                    TaskState.RUNNING -> if (task.note != null) task.note else if (task.total > 0) "${(task.progress * 100).toInt()}% · ${formatBytes(task.bytes)} of ${formatBytes(task.total)}"
                    else "Downloading · ${formatBytes(task.bytes)}"
                    TaskState.DONE -> "Saved to gallery · ${formatBytes(task.bytes)}"
                    TaskState.FAILED -> task.error ?: "Download failed"
                    TaskState.CANCELLED -> "Cancelled"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (task.state == TaskState.FAILED) Z.Error else Z.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (task.state == TaskState.FAILED && onReport != null) {
                    Text(
                        "Report a problem", style = MaterialTheme.typography.labelLarge, color = Z.Violet,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onReport).padding(vertical = 8.dp),
                    )
                }
                if (task.active) {
                    Spacer(Modifier.height(8.dp))
                    if (task.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = accent, trackColor = Z.SurfaceHigh, strokeCap = StrokeCap.Round,
                            gapSize = 0.dp, drawStopIndicator = {},
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = accent, trackColor = Z.SurfaceHigh, strokeCap = StrokeCap.Round,
                        )
                    }
                }
            }
            when (task.state) {
                TaskState.QUEUED, TaskState.RUNNING -> IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Cancel", tint = Z.TextDim) }
                TaskState.DONE -> {
                    Icon(Icons.Rounded.CheckCircle, "Saved", tint = Z.Mint, modifier = Modifier.padding(start = 8.dp).size(20.dp))
                    if (onShare != null) IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, "Share", tint = Z.TextDim, modifier = Modifier.size(20.dp)) }
                }
                else -> {
                    if (onRetry != null) IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, "Try again", tint = Z.Violet) }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Dismiss", tint = Z.TextDim) }
                }
            }
        }
    }
}

fun typeIcon(type: MediaType): ImageVector = when (type) {
    MediaType.VIDEO -> Icons.Rounded.Movie
    MediaType.IMAGE -> Icons.Rounded.Image
    MediaType.AUDIO -> Icons.Rounded.MusicNote
}

fun formatBytes(b: Long): String = when {
    b <= 0 -> "0 B"
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.0f KB".format(b / 1024f)
    b < 1024L * 1024 * 1024 -> "%.1f MB".format(b / 1048576f)
    else -> "%.2f GB".format(b / 1073741824f)
}

fun relativeTime(ts: Long): String =
    DateUtils.getRelativeTimeSpanString(ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.openMedia(uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(shareable(uri), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(Intent.createChooser(intent, "Open with"))
    } catch (e: Exception) {
        toast("No app can open this file")
    }
}

fun Context.shareMedia(uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, shareable(uri))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(Intent.createChooser(intent, "Share via"))
    } catch (e: Exception) {
        toast("Couldn't share this file")
    }
}

/** Shares several files at once. */
fun Context.shareAll(files: List<Pair<Uri, String>>) {
    val kinds = files.map { it.second.substringBefore('/') }.distinct()
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType(if (kinds.size == 1) "${kinds.first()}/*" else "*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { shareable(it.first) }))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(Intent.createChooser(intent, "Share via"))
    } catch (e: Exception) {
        toast("Couldn't share these files")
    }
}

/** Opens a filled-in report on GitHub. Nothing is sent until the person posts it there. */
fun Context.reportProblem(link: String, error: String) {
    val url = ProblemReport.url(link, error, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, "${Build.MANUFACTURER} ${Build.MODEL}")
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        toast("No browser to open the report in")
    }
}

/** Plain file paths (possible on Android 8-9) can't be handed to other apps; wrap them first. */
private fun Context.shareable(uri: Uri): Uri {
    if (uri.scheme != "file") return uri
    val path = uri.path ?: return uri
    return runCatching { androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", java.io.File(path)) }.getOrDefault(uri)
}

/** Soft brand-coloured light behind the whole app. Drawn once per frame size, no animation cost. */
fun Modifier.ambientGlow(): Modifier = drawBehind {
    drawRect(Z.Bg)
    val w = size.width
    val violet = Offset(w * 0.08f, size.height * 0.02f)
    drawCircle(Brush.radialGradient(listOf(Z.Violet.copy(alpha = 0.20f), Color.Transparent), violet, w * 0.95f), w * 0.95f, violet)
    val pink = Offset(w * 1.0f, size.height * 0.10f)
    drawCircle(Brush.radialGradient(listOf(Z.Pink.copy(alpha = 0.10f), Color.Transparent), pink, w * 0.75f), w * 0.75f, pink)
}

/** A moving highlight for loading placeholders. */
@Composable
fun rememberShimmerBrush(): Brush {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-600f, 1600f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    return Brush.linearGradient(
        listOf(Z.SurfaceHigh, Z.Outline.copy(alpha = 0.9f), Z.SurfaceHigh),
        start = Offset(x, 0f), end = Offset(x + 500f, 260f),
    )
}

/** Height of the floating bottom bar, so scrolling content can pass under it and still end above it. */
val LocalNavInset = staticCompositionLocalOf { 0.dp }

/** Compact age for small tiles: "now", "12m", "3h", "2d". */
fun shortAgo(ts: Long): String {
    val m = ((System.currentTimeMillis() - ts) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "now"
        m < 60 -> "${m}m"
        m < 24 * 60 -> "${m / 60}h"
        else -> "${m / (24 * 60)}d"
    }
}
