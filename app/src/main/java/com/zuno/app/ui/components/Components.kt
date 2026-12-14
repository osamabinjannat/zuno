package com.zuno.app.ui.components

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
fun PlatformBadge(platform: Platform, size: Dp = 36.dp) {
    val color = Color(platform.color)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            platform.short,
            color = color,
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.36f).sp,
        )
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
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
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
                    TaskState.RUNNING -> if (task.total > 0) "${(task.progress * 100).toInt()}% · ${formatBytes(task.bytes)} of ${formatBytes(task.total)}"
                    else "Downloading · ${formatBytes(task.bytes)}"
                    TaskState.DONE -> "Saved to gallery · ${formatBytes(task.bytes)}"
                    TaskState.FAILED -> task.error ?: "Download failed"
                    TaskState.CANCELLED -> "Cancelled"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (task.state == TaskState.FAILED) Z.Error else Z.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                TaskState.DONE -> Icon(Icons.Rounded.CheckCircle, null, tint = Z.Mint, modifier = Modifier.padding(12.dp).alpha(0.9f))
                else -> IconButton(onClick = onDismiss) { Icon(if (task.state == TaskState.FAILED) Icons.Rounded.ErrorOutline else Icons.Rounded.Close, "Dismiss", tint = accent) }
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
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(Intent.createChooser(intent, "Open with"))
    } catch (e: ActivityNotFoundException) {
        toast("No app can open this file")
    }
}

fun Context.shareMedia(uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(intent, "Share via"))
}
