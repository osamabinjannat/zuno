package com.zuno.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.zuno.app.ui.components.EmptyState
import com.zuno.app.ui.components.GradientButton
import com.zuno.app.ui.components.MediaViewer
import com.zuno.app.ui.components.ScreenTitle
import com.zuno.app.ui.components.ViewerAction
import com.zuno.app.ui.components.ZCard
import com.zuno.app.ui.components.rememberStorageGate
import com.zuno.app.ui.components.shareMedia
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z

@Composable
fun StatusScreen(vm: StatusViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val saved by vm.savedUris.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val storageGate = rememberStorageGate()
    var viewing by remember { mutableStateOf<StatusItem?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(vm::onFolderPicked)
    }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { vm.messages.collect { ctx.toast(it) } }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Status", "Save WhatsApp statuses you've viewed") {
            if (s.sources.isNotEmpty()) {
                IconButton(onClick = vm::refresh) { Icon(Icons.Rounded.Refresh, "Refresh", tint = Z.TextDim) }
            }
        }
        AnimatedContent(
            targetState = when { s.loading -> 0; s.sources.isEmpty() -> 1; else -> 2 },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "status",
        ) { mode ->
            when (mode) {
                0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Z.Violet) }
                1 -> ConnectCard(
                    onWhatsApp = { picker.launch(StatusViewModel.initialUri(business = false)) },
                    onBusiness = { picker.launch(StatusViewModel.initialUri(business = true)) },
                )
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
                                    selectedContainerColor = Z.Violet.copy(alpha = 0.22f), selectedLabelColor = Z.Text,
                                ),
                                border = FilterChipDefaults.filterChipBorder(true, s.filter == f, borderColor = Z.Outline, selectedBorderColor = Z.Violet),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        s.sources.forEach { src ->
                            InputChip(
                                selected = false, onClick = {}, label = { Text(src.label) },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, "Disconnect ${src.label}", Modifier.size(16.dp).clickable { vm.removeSource(src) })
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = InputChipDefaults.inputChipColors(containerColor = Z.SurfaceHigh, labelColor = Z.TextDim, trailingIconColor = Z.TextDim),
                            )
                        }
                        IconButton(onClick = { picker.launch(StatusViewModel.initialUri(business = s.sources.any { !it.label.contains("Business") })) }) {
                            Icon(Icons.Rounded.Add, "Add folder", tint = Z.TextDim)
                        }
                    }
                    if (s.visible.isEmpty()) {
                        EmptyState(
                            Icons.Rounded.HourglassEmpty, "No statuses yet",
                            "Open WhatsApp and view some statuses, then come back. Statuses disappear after 24 hours.",
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(s.visible, key = { it.uri.toString() }) { item ->
                                StatusTile(
                                    item = item,
                                    saved = item.uri.toString() in saved,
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
}

@Composable
private fun StatusTile(item: StatusItem, saved: Boolean, onClick: () -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.aspectRatio(0.72f).clip(RoundedCornerShape(16.dp)).background(Z.SurfaceHigh).clickable(onClick = onClick),
    ) {
        AsyncImage(item.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (item.isVideo) {
            Icon(
                Icons.Rounded.PlayArrow, "Video", tint = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
            )
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp).clip(CircleShape)
                .then(if (saved) Modifier.background(Z.Mint) else Modifier.background(Z.brandBrush))
                .clickable(enabled = !saved, onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (saved) Icons.Rounded.CheckCircle else Icons.Rounded.Download, if (saved) "Saved" else "Save", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ConnectCard(onWhatsApp: () -> Unit, onBusiness: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        ZCard {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF25D366).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.DonutLarge, null, tint = Color(0xFF25D366), modifier = Modifier.size(28.dp)) }
            Spacer(Modifier.height(14.dp))
            Text("Connect WhatsApp statuses", style = MaterialTheme.typography.titleLarge, color = Z.Text)
            Spacer(Modifier.height(6.dp))
            Text(
                "ZUNO shows the statuses WhatsApp has already stored on this phone. Android will open the .Statuses folder for you. Just tap \"Use this folder\" and then \"Allow\".",
                style = MaterialTheme.typography.bodyMedium, color = Z.TextDim,
            )
            Spacer(Modifier.height(18.dp))
            GradientButton("Connect WhatsApp", onClick = onWhatsApp, icon = Icons.Rounded.Folder)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onBusiness, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(18.dp)) {
                Text("Connect WhatsApp Business", color = Z.Text)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Access is read-only and stays on your device. Remove it any time.",
                style = MaterialTheme.typography.labelSmall, color = Z.TextFaint,
            )
        }
    }
}
