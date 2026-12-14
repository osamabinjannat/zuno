package com.zuno.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.zuno.app.data.MediaInfo
import com.zuno.app.data.MediaType
import com.zuno.app.data.Platform
import com.zuno.app.data.QUALITIES
import com.zuno.app.ui.components.DownloadTaskRow
import com.zuno.app.ui.components.GradientButton
import com.zuno.app.ui.components.PlatformBadge
import com.zuno.app.ui.components.RemotePreview
import com.zuno.app.ui.components.ZCard
import com.zuno.app.ui.components.openMedia
import com.zuno.app.ui.components.rememberStorageGate
import com.zuno.app.ui.components.remoteImage
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z

@Composable
fun HomeScreen(vm: HomeViewModel, onOpenSettings: () -> Unit, onOpenStatus: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val storageGate = rememberStorageGate()

    // Keep the last value so exit animations still have content to draw.
    var lastInfo by remember { mutableStateOf<MediaInfo?>(null) }
    if (s.info != null) lastInfo = s.info
    var lastError by remember { mutableStateOf("") }
    if (s.error != null) lastError = s.error!!

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Header() }

        item {
            InputCard(
                state = s,
                onInput = vm::onInput,
                onPaste = {
                    val text = clipboard.getText()?.text.orEmpty()
                    if (text.isBlank()) ctx.toast("Clipboard is empty")
                    else {
                        vm.onInput(text)
                        if (Platform.extractUrl(text) != null) { focus.clearFocus(); vm.fetch() }
                    }
                },
                onClear = vm::clear,
                onFetch = { focus.clearFocus(); vm.fetch() },
            )
        }

        item {
            AnimatedVisibility(s.error != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                ErrorBanner(lastError, s.errorNeedsSetup, onOpenSettings, showStatusLink = s.platform == Platform.WHATSAPP, onOpenStatus = onOpenStatus)
            }
        }

        item {
            AnimatedVisibility(s.info != null, enter = fadeIn(tween(300)) + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                lastInfo?.let { info ->
                    ResultCard(
                        info = info, state = s,
                        onQuality = vm::setQuality, onToggle = vm::toggle, onPreview = vm::preview,
                        onDownload = {
                            storageGate {
                                val n = vm.download()
                                if (n > 0) ctx.toast(if (n == 1) "Downloading…" else "Downloading $n items…")
                            }
                        },
                    )
                }
            }
        }

        if (tasks.isNotEmpty()) {
            item {
                Text("Downloads", style = MaterialTheme.typography.titleMedium, color = Z.Text, modifier = Modifier.padding(top = 4.dp))
            }
            items(tasks.take(6), key = { it.id }) { t ->
                DownloadTaskRow(
                    task = t,
                    onCancel = { vm.cancel(t.id) },
                    onOpen = { t.resultUri?.let { ctx.openMedia(it, t.mime ?: "*/*") } },
                    onDismiss = { vm.dismiss(t.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (s.info == null && tasks.isEmpty()) {
            item { HowItWorks() }
        }
    }
}

@Composable
private fun Header() {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val glow by pulse.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "glow")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        Box(
            Modifier.size(46.dp).graphicsLayer { alpha = glow }.clip(RoundedCornerShape(14.dp)).background(Z.brandBrush),
            contentAlignment = Alignment.Center,
        ) { Text("Z", color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                "ZUNO",
                style = MaterialTheme.typography.headlineMedium.copy(brush = Z.brandBrush, fontWeight = FontWeight.Black, letterSpacing = 3.sp),
            )
            Text("Your media. Your way.", style = MaterialTheme.typography.bodyMedium, color = Z.TextDim)
        }
    }
}

@Composable
private fun InputCard(state: HomeState, onInput: (String) -> Unit, onPaste: () -> Unit, onClear: () -> Unit, onFetch: () -> Unit) {
    val border by animateColorAsState(
        if (state.platform != Platform.UNKNOWN) Color(state.platform.color).copy(alpha = 0.6f) else Z.Outline,
        label = "border",
    )
    ZCard {
        Text("Paste a link", style = MaterialTheme.typography.titleMedium, color = Z.Text)
        Text("Public Instagram, TikTok and X posts, or any direct media URL", style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Z.SurfaceHigh)
                .border(1.5.dp, border, RoundedCornerShape(18.dp))
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Crossfade(state.platform, label = "platform") { p ->
                if (p == Platform.UNKNOWN) Icon(Icons.Rounded.Link, null, tint = Z.TextFaint, modifier = Modifier.size(32.dp).padding(4.dp))
                else PlatformBadge(p, 32.dp)
            }
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = state.input,
                onValueChange = onInput,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Z.Text),
                cursorBrush = SolidColor(Z.Violet),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onFetch() }),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (state.input.isEmpty()) Text("https://…", color = Z.TextFaint, style = MaterialTheme.typography.bodyLarge)
                        inner()
                    }
                },
            )
            if (state.input.isEmpty()) {
                TextButton(onClick = onPaste) {
                    Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(18.dp), tint = Z.Violet)
                    Spacer(Modifier.width(6.dp))
                    Text("Paste", color = Z.Violet)
                }
            } else {
                IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Clear", tint = Z.TextDim) }
            }
        }
        Spacer(Modifier.height(12.dp))
        PlatformStrip(state.platform)
        Spacer(Modifier.height(16.dp))
        GradientButton(
            text = if (state.loading) "Fetching…" else "Fetch media",
            onClick = onFetch,
            icon = Icons.Rounded.Bolt,
            enabled = state.input.isNotBlank(),
            loading = state.loading,
        )
    }
}

@Composable
private fun PlatformStrip(detected: Platform) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf(Platform.INSTAGRAM, Platform.TIKTOK, Platform.X, Platform.WHATSAPP).forEach { p ->
            val active = p == detected
            val bg by animateColorAsState(if (active) Color(p.color).copy(alpha = 0.18f) else Z.SurfaceHigh, label = "bg")
            val fg by animateColorAsState(if (active) Color(p.color) else Z.TextFaint, label = "fg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(bg).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(p.label, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String, needsSetup: Boolean, onOpenSettings: () -> Unit, showStatusLink: Boolean, onOpenStatus: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Z.Error.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Z.Error.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Z.Error, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(message, color = Z.Text, style = MaterialTheme.typography.bodyMedium)
            }
            if (needsSetup) {
                TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) { Text("Open Settings", color = Z.Pink) }
            } else if (showStatusLink) {
                TextButton(onClick = onOpenStatus, modifier = Modifier.align(Alignment.End)) { Text("Go to Status", color = Z.Pink) }
            }
        }
    }
}

@Composable
private fun ResultCard(
    info: MediaInfo,
    state: HomeState,
    onQuality: (String) -> Unit,
    onToggle: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    onDownload: () -> Unit,
) {
    val current = info.items.getOrElse(state.previewIndex) { info.items.first() }
    ZCard(padding = PaddingValues(0.dp)) {
        RemotePreview(
            item = current.forQuality(state.quality),
            fallbackThumb = info.thumbnail,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        )
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlatformBadge(info.platform, 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        info.title?.ifBlank { null } ?: "${info.platform.label} ${current.type.label.lowercase()}",
                        style = MaterialTheme.typography.titleMedium, color = Z.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    val count = info.items.size
                    Text(
                        "${if (count > 1) "$count items" else current.type.label} · via ${info.via}",
                        style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                    )
                }
            }

            if (info.items.size > 1) {
                Spacer(Modifier.height(14.dp))
                Text("Choose items", style = MaterialTheme.typography.labelLarge, color = Z.TextDim)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(info.items) { i, item ->
                        val selected = i in state.selected
                        val ring by animateColorAsState(if (i == state.previewIndex) Z.Pink else Color.Transparent, label = "ring")
                        Box(
                            Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).border(2.dp, ring, RoundedCornerShape(14.dp))
                                .background(Z.SurfaceHigh).clickable { onPreview(i) },
                        ) {
                            AsyncImage(remoteImage(item.thumb ?: item.url.takeIf { item.type == MediaType.IMAGE }, item.headers), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            if (item.type == MediaType.VIDEO) {
                                Icon(Icons.Rounded.PlayCircle, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(24.dp))
                            }
                            Icon(
                                if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                if (selected) "Selected" else "Not selected",
                                tint = if (selected) Z.Mint else Color.White,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp)
                                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).clickable { onToggle(i) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Quality", style = MaterialTheme.typography.labelLarge, color = Z.TextDim)
            Spacer(Modifier.height(8.dp))
            if (info.supportsQuality) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QUALITIES.forEach { (key, label) ->
                        FilterChip(
                            selected = state.quality == key,
                            onClick = { onQuality(key) },
                            label = { Text(label) },
                            enabled = !state.loading,
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Z.SurfaceHigh, labelColor = Z.TextDim,
                                selectedContainerColor = Z.Violet.copy(alpha = 0.22f), selectedLabelColor = Z.Text,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true, selected = state.quality == key,
                                borderColor = Z.Outline, selectedBorderColor = Z.Violet,
                            ),
                        )
                    }
                }
                current.variantFor(state.quality)?.let { v ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Saving ${v.label} · available: ${current.variants.joinToString(" · ") { it.label }}",
                        style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                    )
                }
            } else {
                Text("Original quality (best available)", style = MaterialTheme.typography.bodyMedium, color = Z.Text)
            }

            Spacer(Modifier.height(18.dp))
            val n = state.selected.size
            GradientButton(
                text = when {
                    n == 0 -> "Select at least one item"
                    info.items.size > 1 -> "Download $n of ${info.items.size}"
                    else -> "Download"
                },
                onClick = onDownload,
                icon = Icons.Rounded.Download,
                enabled = n > 0 && !state.loading,
            )
        }
    }
}

@Composable
private fun HowItWorks() {
    ZCard {
        Text("How it works", style = MaterialTheme.typography.titleMedium, color = Z.Text)
        Spacer(Modifier.height(12.dp))
        listOf(
            Triple(Icons.Rounded.ContentPaste, "Copy a link", "Use Share → Copy link in Instagram, TikTok or X. Or share straight to ZUNO."),
            Triple(Icons.Rounded.Bolt, "Fetch", "ZUNO detects the platform and finds the media."),
            Triple(Icons.Rounded.TouchApp, "Tap download", "Saved to your gallery under Movies/ZUNO and Pictures/ZUNO."),
        ).forEachIndexed { i, (icon, title, body) ->
            if (i > 0) Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Z.Violet.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Z.Violet, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = Z.Text, fontWeight = FontWeight.SemiBold)
                    Text(body, style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Only download content you own or have permission to save.",
            style = MaterialTheme.typography.labelSmall, color = Z.TextFaint,
        )
    }
}
