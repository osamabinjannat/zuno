package com.zuno.app.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import com.zuno.app.ui.components.Mascot
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.zuno.app.data.Platform
import com.zuno.app.ui.components.EmptyState
import com.zuno.app.ui.components.GradientButton
import com.zuno.app.ui.components.LocalNavInset
import com.zuno.app.ui.components.MediaViewer
import com.zuno.app.ui.components.Mood
import com.zuno.app.ui.components.PlatformBadge
import com.zuno.app.ui.components.ScreenTitle
import com.zuno.app.ui.components.ViewerAction
import com.zuno.app.ui.components.WhatsAppBusinessBadge
import com.zuno.app.ui.components.WhatsAppBusinessGreen
import com.zuno.app.ui.components.WhatsAppGreen
import com.zuno.app.ui.components.ZCard
import com.zuno.app.ui.components.shortAgo
import com.zuno.app.ui.components.rememberStorageGate
import com.zuno.app.ui.components.shareMedia
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z

private val StatusApp.color: Color get() = if (this == StatusApp.BUSINESS) WhatsAppBusinessGreen else WhatsAppGreen
private val StatusApp.shortLabel: String get() = if (this == StatusApp.BUSINESS) "Business" else "WhatsApp"

@Composable
fun StatusAppBadge(app: StatusApp, size: Dp) {
    if (app == StatusApp.BUSINESS) WhatsAppBusinessBadge(size) else PlatformBadge(Platform.WHATSAPP, size)
}

@Composable
fun StatusScreen(vm: StatusViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val saved by vm.savedUris.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val storageGate = rememberStorageGate()
    var viewing by remember { mutableStateOf<StatusItem?>(null) }
    var confirmDisconnect by remember { mutableStateOf<StatusApp?>(null) }
    // Survives rotation while Android's folder picker is open, so the folder goes to the right app.
    var pending by rememberSaveable { mutableStateOf(StatusApp.WHATSAPP) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.onFolderPicked(it, pending) }
    }
    fun connect(app: StatusApp) { pending = app; picker.launch(app.initialUri) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { vm.messages.collect { ctx.toast(it) } }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Status", "Save statuses you've already viewed") {
            if (s.connected(s.app)) {
                IconButton(onClick = vm::refresh) { Icon(Icons.Rounded.Refresh, "Refresh", tint = Z.TextDim) }
            }
        }
        AppSwitcher(s, onSelect = vm::selectApp, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(12.dp))

        AnimatedContent(
            targetState = Triple(s.app, s.loading, s.connected(s.app)),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "status",
        ) { (app, loading, connected) ->
            when {
                loading -> Box(Modifier.fillMaxSize().padding(top = 80.dp), contentAlignment = Alignment.TopCenter) { Mascot(Mood.WORKING, 120.dp) }
                !connected -> ConnectPanel(app, installed = app in s.installed, onConnect = { connect(app) })
                else -> Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusFilter.entries.forEach { f ->
                            FilterChip(
                                selected = s.filter == f, onClick = { vm.setFilter(f) }, label = { Text(f.label) },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Z.SurfaceHigh, labelColor = Z.TextDim,
                                    selectedContainerColor = app.color.copy(alpha = 0.2f), selectedLabelColor = Z.Text,
                                ),
                                border = FilterChipDefaults.filterChipBorder(true, s.filter == f, borderColor = Z.Outline, selectedBorderColor = app.color),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { confirmDisconnect = app }) {
                            Icon(Icons.Rounded.LinkOff, "Disconnect ${app.label}", tint = Z.TextFaint, modifier = Modifier.size(20.dp))
                        }
                    }
                    val visible = s.visible
                    if (visible.isEmpty()) {
                        EmptyState(
                            Icons.Rounded.HourglassEmpty,
                            if (s.count(app) == 0) "No ${app.shortLabel} statuses yet" else "Nothing in this filter",
                            "Open ${app.label} and view some statuses, then come back here. Statuses disappear after 24 hours.",
                            mood = Mood.SLEEPY,
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp + LocalNavInset.current),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(visible, key = { it.uri.toString() }) { item ->
                                StatusTile(
                                    item = item,
                                    saved = item.uri.toString() in saved,
                                    busy = item.uri.toString() in saving,
                                    onClick = { viewing = item },
                                    onSave = { storageGate { vm.save(item) } },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    viewing?.let { item ->
        val isSaved = item.uri.toString() in saved
        MediaViewer(item.uri, item.isVideo, onDismiss = { viewing = null }) {
            ViewerAction(Icons.Rounded.Share, "Share", onClick = { ctx.shareMedia(item.uri, item.mime) })
            ViewerAction(
                if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                if (isSaved) "Saved" else "Save",
                onClick = { if (!isSaved) storageGate { vm.save(item) } },
                highlight = !isSaved,
            )
        }
    }

    confirmDisconnect?.let { app ->
        AlertDialog(
            onDismissRequest = { confirmDisconnect = null },
            title = { Text("Disconnect ${app.label}?") },
            text = { Text("ZUNO will stop reading ${app.label} statuses. Statuses you already saved stay in your gallery.") },
            confirmButton = { TextButton(onClick = { vm.disconnect(app); confirmDisconnect = null }) { Text("Disconnect", color = Z.Pink) } },
            dismissButton = { TextButton(onClick = { confirmDisconnect = null }) { Text("Cancel") } },
            containerColor = Z.SurfaceHigh,
        )
    }
}

/** Two side-by-side cards, one per app, each with its own icon, colour and status count. */
@Composable
private fun AppSwitcher(s: StatusState, onSelect: (StatusApp) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatusApp.entries.forEach { app ->
            val selected = s.app == app
            val border by animateColorAsState(if (selected) app.color else Z.Outline, label = "border")
            val bg by animateColorAsState(if (selected) app.color.copy(alpha = 0.12f) else Z.Surface, label = "bg")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = bg,
                border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
                modifier = Modifier.weight(1f).selectable(selected, role = Role.Tab) { onSelect(app) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusAppBadge(app, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.shortLabel, style = MaterialTheme.typography.titleSmall, color = Z.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = when {
                            s.loading -> "…"
                            s.connected(app) -> if (s.count(app) == 1) "1 status" else "${s.count(app)} statuses"
                            app !in s.installed -> "Not installed"
                            else -> "Tap to connect"
                        }
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = if (s.connected(app)) app.color else Z.TextDim, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusTile(item: StatusItem, saved: Boolean, busy: Boolean, onClick: () -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.aspectRatio(0.72f).clip(RoundedCornerShape(16.dp)).background(Z.SurfaceHigh).clickable(onClick = onClick),
    ) {
        AsyncImage(item.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
        if (item.isVideo) {
            Icon(
                Icons.Rounded.PlayArrow, "Video", tint = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
            )
        }
        Text(
            shortAgo(item.modified), style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 10.dp),
        )
        Box(
            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp).clip(CircleShape)
                .then(if (saved) Modifier.background(Z.Mint) else Modifier.background(Z.brandBrush))
                .clickable(enabled = !saved && !busy, onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(if (saved) Icons.Rounded.CheckCircle else Icons.Rounded.Download, if (saved) "Saved" else "Save", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ConnectPanel(app: StatusApp, installed: Boolean, onConnect: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp + LocalNavInset.current)) {
        ZCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusAppBadge(app, 56.dp)
                Spacer(Modifier.weight(1f))
                Mascot(if (installed) Mood.HAPPY else Mood.SAD, 88.dp)
            }
            Spacer(Modifier.height(10.dp))
            Text("Connect ${app.label}", style = MaterialTheme.typography.titleLarge, color = Z.Text)
            Spacer(Modifier.height(6.dp))
            Text(
                if (installed) "ZUNO shows the statuses ${app.label} has already stored on this phone. Android will open its .Statuses folder for you. Just tap \"Use this folder\" and then \"Allow\"."
                else "${app.label} doesn't seem to be installed on this phone. If it is, you can still connect its .Statuses folder.",
                style = MaterialTheme.typography.bodyMedium, color = Z.TextDim,
            )
            Spacer(Modifier.height(18.dp))
            GradientButton("Connect ${app.shortLabel}", onClick = onConnect, icon = Icons.Rounded.Folder)
            Spacer(Modifier.height(14.dp))
            Text(
                "Access is read-only and stays on your device. Disconnect any time.",
                style = MaterialTheme.typography.labelSmall, color = Z.TextFaint,
            )
        }
    }
}
