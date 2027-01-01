package com.zuno.app.ui.screens

import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import com.zuno.app.data.DownloadTask
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.zuno.app.data.BatchItem
import com.zuno.app.data.BatchStatus
import com.zuno.app.container
import com.zuno.app.ui.components.rememberNotificationAsk
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material3.CircularProgressIndicator
import com.zuno.app.ui.components.SpeechBubble
import com.zuno.app.data.TaskState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.delay
import com.zuno.app.ui.components.shortAgo
import com.zuno.app.ui.components.Mascot
import com.zuno.app.ui.components.Mood
import com.zuno.app.ui.components.ZunoMark
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.runtime.CompositionLocalProvider
import com.zuno.app.ui.components.LocalNavInset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.TextStyle
import android.content.ClipboardManager
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import com.zuno.app.data.DownloadRecord
import com.zuno.app.ui.components.MediaViewer
import com.zuno.app.ui.components.ViewerAction
import com.zuno.app.ui.components.rememberShimmerBrush
import com.zuno.app.ui.components.relativeTime
import com.zuno.app.ui.components.shareMedia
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
import com.zuno.app.ui.components.reportProblem
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z

@Composable
fun HomeScreen(vm: HomeViewModel, onOpenSettings: () -> Unit, onOpenStatus: () -> Unit, onOpenLibrary: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val storageGate = rememberStorageGate()
    val askNotifications = rememberNotificationAsk()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dupes by remember { mutableStateOf<List<DownloadRecord>>(emptyList()) }
    var suggestion by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    fun startDownload() {
        val n = vm.download()
        if (n == 0) return
        ctx.toast(if (n == 1) "Downloading…" else "Downloading $n items…")
        // Make room for the progress, and leave the field ready for the next link.
        suggestion = null
        vm.clear()
        scope.launch { list.animateScrollToItem(0) }
    }
    if (dupes.isNotEmpty()) {
        val first = dupes.first()
        val count = dupes.size
        AlertDialog(
            onDismissRequest = { dupes = emptyList() },
            containerColor = Z.Surface,
            title = { Text("Already saved", color = Z.Text) },
            text = {
                Text(
                    "You saved this ${relativeTime(first.createdAt).replaceFirstChar { it.lowercase() }}" +
                        (if (count > 1) " ($count files)" else "") + ". It's still in your gallery. Download it again?",
                    color = Z.TextDim,
                )
            },
            confirmButton = {
                TextButton(onClick = { dupes = emptyList(); storageGate { startDownload() } }) { Text("Download again") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { dupes = emptyList(); ctx.openMedia(first.uri, first.mime) }) { Text("View") }
                    TextButton(onClick = { dupes = emptyList() }) { Text("Cancel") }
                }
            },
        )
    }
    val recent by vm.recent.collectAsStateWithLifecycle()
    var viewing by remember { mutableStateOf<DownloadRecord?>(null) }

    var viewingTask by remember { mutableStateOf<DownloadTask?>(null) }

    // Offer a supported link the user just copied, once per clipboard change. Reading only the
    // clip's timestamp first means ZUNO doesn't touch the clipboard text unless it changed.
    val windowInfo = LocalWindowInfo.current
    var lastSuggestion by remember { mutableStateOf("") }
    var clipStamp by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(windowInfo.isWindowFocused) {
        if (!windowInfo.isWindowFocused) return@LaunchedEffect
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return@LaunchedEffect
        val desc = cm.primaryClipDescription ?: return@LaunchedEffect
        if (desc.timestamp == clipStamp) return@LaunchedEffect
        clipStamp = desc.timestamp
        if (!desc.hasMimeType("text/*")) return@LaunchedEffect
        val text = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull() ?: return@LaunchedEffect
        val url = Platform.extractUrl(text) ?: return@LaunchedEffect
        val needsServer = setOf(Platform.YOUTUBE, Platform.REDDIT, Platform.SNAPCHAT)
        val hasServer = ctx.container.settings.state.value.apiUrl.isNotBlank()
        val detected = Platform.detect(url)
        val supported = detected in setOf(Platform.INSTAGRAM, Platform.TIKTOK, Platform.X, Platform.FACEBOOK, Platform.PINTEREST, Platform.BLUESKY) ||
            (detected in needsServer && hasServer)
        if (supported && url != Platform.extractUrl(vm.state.value.input)) suggestion = url
    }
    suggestion?.let { lastSuggestion = it }

    s.browserUrl?.let { PostBrowser(it, onResult = vm::onBrowserResult, onError = vm::onBrowserError, onClose = vm::closeBrowser) }
    // X and TikTok links from a pasted list, one after another.
    if (s.browserUrl == null) s.batch.firstOrNull { it.status == BatchStatus.BROWSER }?.let { b ->
        key(b.url) {
            PostBrowser(
                b.browserUrl.orEmpty(),
                onResult = { detail, cookies, ua -> vm.onBatchBrowserResult(b.url, detail, cookies, ua) },
                onError = { vm.onBatchBrowserError(b.url, it) },
                onClose = vm::skipBatchBrowser,
            )
        }
    }

    // Zuno reacts to what's happening and talks in a speech bubble that fades after a few seconds.
    var bubble by remember { mutableStateOf<String?>(null) }
    var bubbleTick by remember { mutableIntStateOf(0) }
    fun say(text: String) { bubble = text; bubbleTick++ }
    LaunchedEffect(bubbleTick) { if (bubble != null) { delay(4200); bubble = null } }

    val event = when {
        s.batchRunning -> "batch:${s.batch.size}"
        s.loading -> "loading"
        s.error != null -> "error"
        s.info != null -> "found:${s.info?.items?.size}"
        s.batch.isNotEmpty() -> "batchdone:${s.batch.count { it.status == BatchStatus.QUEUED }}"
        s.links.size > 1 -> "links:${s.links.size}"
        s.platform != Platform.UNKNOWN -> "platform:${s.platform}"
        else -> "idle"
    }
    LaunchedEffect(event) {
        when {
            event == "loading" -> say("On it… fetching your media.")
            event.startsWith("batch:") -> say("Queuing ${s.batch.size} links. I'll work through them one by one.")
            event.startsWith("batchdone:") -> {
                val ok = s.batch.count { it.status == BatchStatus.QUEUED }
                say(if (ok == s.batch.size) "All ${s.batch.size} links queued!" else "$ok of ${s.batch.size} links queued.")
            }
            event.startsWith("links:") -> say("${s.links.size} links! I can queue them all at once.")
            event == "error" -> say("Oops, I couldn't get that one.")
            event.startsWith("found") -> {
                val n = s.info?.items?.size ?: 1
                say(if (n > 1) "Found $n items! Pick the ones you want." else "Found it! Ready when you are.")
            }
            event.startsWith("platform") -> say(
                if (s.platform == Platform.WHATSAPP) "WhatsApp statuses live in the Status tab."
                else "Ooh, ${if (s.platform == Platform.INSTAGRAM) "an" else "a"} ${s.platform.label} link! Tap Fetch."
            )
        }
    }

    // Celebrate each finished download.
    val doneCount = tasks.count { it.state == TaskState.DONE }
    var prevDone by remember { mutableIntStateOf(doneCount) }
    var celebrating by remember { mutableStateOf(false) }
    LaunchedEffect(doneCount) {
        if (doneCount > prevDone) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            say("Saved to your gallery! ✨")
            celebrating = true
            prevDone = doneCount
            delay(2600)
            celebrating = false
        } else prevDone = doneCount
    }

    val mood = when {
        celebrating -> Mood.EXCITED
        s.loading || s.batchRunning -> Mood.WORKING
        s.error != null -> Mood.SAD
        else -> Mood.HAPPY
    }
    var tip by rememberSaveable { mutableIntStateOf(0) }
    var greeted by rememberSaveable { mutableStateOf(false) }
    val firstLook = remember { !greeted }
    LaunchedEffect(Unit) {
        if (!greeted) {
            greeted = true
            delay(600)
            if (event == "idle") { say(if (vm.recent.value.isEmpty()) "Hi, I'm Zuno! Paste a link and I'll grab it." else "Welcome back! What are we saving today?"); tip = 1 }
        }
    }
    val tips = remember {
        listOf(
            "Hi, I'm Zuno! Paste a link and I'll grab it.",
            "Tip: share a post straight to ZUNO from Instagram, TikTok or X.",
            "Tip: copy a link, come back, and I'll offer to fetch it.",
            "Your saves live in the Library tab.",
            "WhatsApp and Business statuses are in the Status tab.",
            "Psst… tap me five times, fast.",
            "Your media. Your way. ✨",
        )
    }

    // Keep the last value so exit animations still have content to draw.
    var lastInfo by remember { mutableStateOf<MediaInfo?>(null) }
    if (s.info != null) lastInfo = s.info
    var lastFound by remember { mutableStateOf(s) }
    if (s.info != null) lastFound = s
    var lastError by remember { mutableStateOf("") }
    if (s.error != null) lastError = s.error!!

    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp + LocalNavInset.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Header(mood, bubble, greet = firstLook, onMascotTap = { say(tips[tip % tips.size]); tip++ }) }

        item {
          Column {
            InputCard(
                state = s, compact = s.info != null && s.links.size <= 1,
                onInput = vm::onInput,
                onPaste = {
                    val text = clipboard.getText()?.text.orEmpty()
                    if (text.isBlank()) ctx.toast("Clipboard is empty")
                    else {
                        vm.onInput(text)
                        if (Platform.extractUrl(text) != null) {
                            focus.clearFocus()
                            if (Platform.extractUrls(text).size > 1) { askNotifications(); storageGate { vm.fetch() } } else vm.fetch()
                        }
                    }
                },
                onClear = vm::clear,
                onFetch = {
                    focus.clearFocus()
                    if (s.links.size > 1) { askNotifications(); storageGate { vm.fetch() } } else vm.fetch()
                },
            )
            AnimatedVisibility(s.batch.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Box(Modifier.padding(top = 16.dp)) { BatchCard(s.batch, s.batchRunning, onClear = vm::clearBatch, onOpen = { focus.clearFocus(); vm.openFromBatch(it) }) }
            }
            AnimatedVisibility(suggestion != null && s.input.isBlank(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Box(Modifier.padding(top = 16.dp)) { ClipSuggestion(
                    url = lastSuggestion,
                    onFetch = { suggestion?.let { vm.onInput(it); focus.clearFocus(); vm.fetch() }; suggestion = null },
                    onDismiss = { suggestion = null },
                ) }
            }

            AnimatedVisibility(s.loading && s.info == null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Box(Modifier.padding(top = 16.dp)) { SkeletonCard() }
            }

            AnimatedVisibility(s.error != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Box(Modifier.padding(top = 16.dp)) { ErrorBanner(
                    lastError, s.errorNeedsSetup, onOpenSettings, showStatusLink = s.platform == Platform.WHATSAPP, onOpenStatus = onOpenStatus,
                    onRetry = vm::fetch.takeIf { Platform.extractUrl(s.input) != null },
                    onReport = Platform.extractUrl(s.input)?.takeIf { s.canReport }?.let { link -> { ctx.reportProblem(link, lastError) } },
                ) }
            }

            AnimatedVisibility(s.info != null, enter = fadeIn(tween(300)) + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                lastInfo?.let { info ->
                  Box(Modifier.padding(top = 16.dp)) {
                    ResultCard(
                        info = info, state = if (s.info != null) s else lastFound,
                        onQuality = vm::setQuality, onToggle = vm::toggle, onToggleAll = vm::toggleAll, onPreview = vm::preview, onAudioOnly = vm::setAudioOnly, onVariant = vm::pickVariant,
                        onDownload = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            askNotifications()
                            scope.launch {
                                val earlier = vm.previousSaves()
                                if (earlier.isNotEmpty()) dupes = earlier else storageGate { startDownload() }
                            }
                        },
                    )
                  }
                }
            }
          }
        }

        if (tasks.isNotEmpty()) {
            item {
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Downloads", style = MaterialTheme.typography.titleMedium, color = Z.Text, modifier = Modifier.weight(1f))
                    if (tasks.any { !it.active }) TextButton(onClick = vm::clearFinished) { Text("Clear finished", color = Z.Violet) }
                }
            }
            // Running downloads first, so a long list never hides them.
            items(tasks.sortedByDescending { it.active }.take(8), key = { it.id }) { t ->
                DownloadTaskRow(
                    task = t,
                    onCancel = { vm.cancel(t.id) },
                    onOpen = { viewingTask = t },
                    onShare = { t.resultUri?.let { ctx.shareMedia(it, t.mime ?: "*/*") } },
                    onRetry = { storageGate { vm.retry(t.id) } },
                    onDismiss = { vm.dismiss(t.id) },
                    onReport = { ctx.reportProblem(t.sourceUrl, t.error.orEmpty()) }.takeIf { t.canReport },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (s.info == null && !s.loading && recent.isNotEmpty()) {
            item { RecentStrip(recent, onOpen = { viewing = it }, onSeeAll = onOpenLibrary) }
        }

        if (s.info == null && tasks.isEmpty() && recent.isEmpty()) {
            item { HowItWorks() }
        }
    }

    viewingTask?.let { t ->
        val uri = t.resultUri ?: return@let
        val mime = t.mime ?: "*/*"
        MediaViewer(uri, t.type != MediaType.IMAGE, onDismiss = { viewingTask = null }) {
            ViewerAction(Icons.Rounded.Share, "Share", onClick = { ctx.shareMedia(uri, mime) })
            ViewerAction(Icons.Rounded.OpenInNew, "Open", onClick = { ctx.openMedia(uri, mime) })
        }
    }
    viewing?.let { r ->
        MediaViewer(r.uri, r.isPlayable, onDismiss = { viewing = null }) {
            ViewerAction(Icons.Rounded.Share, "Share", onClick = { ctx.shareMedia(r.uri, r.mime) })
            ViewerAction(Icons.Rounded.OpenInNew, "Open", onClick = { ctx.openMedia(r.uri, r.mime) })
        }
    }
}

@Composable
private fun ClipSuggestion(url: String, onFetch: () -> Unit, onDismiss: () -> Unit) {
    val p = Platform.detect(url)
    val tint = Color(p.color)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.clickable(onClick = onFetch).padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PlatformBadge(p, 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Copied ${p.label} link", style = MaterialTheme.typography.titleSmall, color = Z.Text)
                Text(
                    url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                    style = MaterialTheme.typography.bodySmall, color = Z.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onFetch) { Text("Fetch", color = Z.Pink) }
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Dismiss", tint = Z.TextFaint, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun SkeletonCard() {
    val brush = rememberShimmerBrush()
    ZCard(padding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(brush), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ZunoMark(64.dp)
                Spacer(Modifier.height(10.dp))
                Text("Zuno is fetching…", style = MaterialTheme.typography.labelLarge, color = Z.TextDim)
            }
        }
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(brush))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(0.8f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(brush))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.45f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(brush))
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { Box(Modifier.size(width = 64.dp, height = 32.dp).clip(RoundedCornerShape(12.dp)).background(brush)) }
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(brush))
        }
    }
}

@Composable
private fun RecentStrip(records: List<DownloadRecord>, onOpen: (DownloadRecord) -> Unit, onSeeAll: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent saves", style = MaterialTheme.typography.titleMedium, color = Z.Text, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeAll) { Text("See all", color = Z.Violet) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(records.take(12), key = { it.id }) { r ->
                Box(
                    Modifier.size(width = 104.dp, height = 140.dp).clip(RoundedCornerShape(18.dp))
                        .background(Z.SurfaceHigh).clickable { onOpen(r) },
                ) {
                    AsyncImage(r.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
                    if (r.isAudio) Icon(Icons.Rounded.MusicNote, "Audio", tint = Z.Violet, modifier = Modifier.align(Alignment.Center).size(36.dp))
                    if (r.isVideo) {
                        Icon(
                            Icons.Rounded.PlayArrow, "Video", tint = Color.White,
                            modifier = Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
                        )
                    }
                    Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { PlatformBadge(r.platform, 20.dp) }
                    Text(
                        shortAgo(r.createdAt), style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QualityChip(
    label: String, selected: Boolean, enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = icon?.let { { Icon(it, null, modifier = Modifier.size(18.dp)) } },
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Z.SurfaceHigh, labelColor = Z.TextDim,
            selectedContainerColor = Z.Violet.copy(alpha = 0.22f), selectedLabelColor = Z.Text,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = Z.Outline, selectedBorderColor = Z.Violet,
        ),
    )
}

@Composable
private fun Header(mood: Mood, bubble: String?, greet: Boolean, onMascotTap: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val glow by pulse.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "glow")
    var lastBubble by remember { mutableStateOf("") }
    bubble?.let { lastBubble = it }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            ZunoMark(52.dp, Modifier.graphicsLayer { alpha = 0.85f + 0.15f * glow })
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "ZUNO",
                    style = MaterialTheme.typography.headlineMedium.copy(brush = Z.brandBrush, fontWeight = FontWeight.Black, letterSpacing = 3.sp),
                )
                Text("Your media. Your way.", style = MaterialTheme.typography.bodyMedium, color = Z.TextDim, maxLines = 1)
            }
            Mascot(mood, 84.dp, greet = greet, onTap = onMascotTap)
        }
        AnimatedVisibility(bubble != null, enter = fadeIn() + expandVertically(expandFrom = Alignment.Top), exit = fadeOut() + shrinkVertically()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
                SpeechBubble(lastBubble, Modifier.widthIn(max = 300.dp), tailFromEnd = 34.dp)
            }
        }
    }
}

@Composable
private fun InputCard(state: HomeState, compact: Boolean, onInput: (String) -> Unit, onPaste: () -> Unit, onClear: () -> Unit, onFetch: () -> Unit) {
    val border by animateColorAsState(
        if (state.platform != Platform.UNKNOWN) Color(state.platform.color).copy(alpha = 0.6f) else Z.Outline,
        label = "border",
    )
    ZCard {
        // Once the media is found, this shrinks to just the link so the Download button is on screen.
        AnimatedVisibility(!compact) {
            Column {
                Text("Paste a link", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                Text("Instagram, TikTok, X, Facebook, Pinterest, Bluesky, or any direct media link", style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
                Spacer(Modifier.height(14.dp))
            }
        }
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
                singleLine = state.links.size <= 1,
                maxLines = 4,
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
                if (compact) IconButton(onClick = onPaste) { Icon(Icons.Rounded.ContentPaste, "Paste a new link", tint = Z.Violet, modifier = Modifier.size(20.dp)) }
                IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Clear", tint = Z.TextDim) }
            }
        }
        AnimatedVisibility(!compact) {
        Column {
        Spacer(Modifier.height(12.dp))
        if (state.links.size > 1) {
            Text(
                "${state.links.size} links found. They'll be queued one by one at your default quality.",
                style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
            )
        } else {
            PlatformStrip(state.platform)
        }
        Spacer(Modifier.height(16.dp))
        GradientButton(
            text = when {
                state.batchRunning && state.links.size > 1 -> "Queuing…"
                state.links.size > 1 -> "Queue ${state.links.size} links"
                state.loading -> "Fetching…"
                else -> "Fetch media"
            },
            onClick = onFetch,
            icon = if (state.links.size > 1) Icons.Rounded.Queue else Icons.Rounded.Bolt,
            enabled = state.input.isNotBlank() && !(state.batchRunning && state.links.size > 1),
            loading = state.loading || (state.batchRunning && state.links.size > 1),
        )
        }
        }
    }
}

@Composable
private fun PlatformStrip(detected: Platform) {
    // YouTube, Reddit and Snapchat only work with a media server (Settings > Advanced), so they're
    // shown only once one is set up.
    val hasServer by LocalContext.current.container.settings.state.collectAsStateWithLifecycle()
    val strip = if (hasServer.apiUrl.isNotBlank()) STRIP_ALL else STRIP
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val oneRow = strip.size <= 8
    strip.chunked(if (oneRow) strip.size else 5).forEach { row ->
    Row(horizontalArrangement = Arrangement.spacedBy(if (oneRow) 6.dp else 8.dp), modifier = Modifier.fillMaxWidth()) {
        row.forEach { p ->
            val active = p == detected
            val anyActive = detected != Platform.UNKNOWN
            val bg by animateColorAsState(if (active) Color(p.color).copy(alpha = 0.14f) else Z.SurfaceHigh, label = "bg")
            val iconAlpha by animateFloatAsState(if (active || !anyActive) 1f else 0.35f, label = "alpha")
            val scale by animateFloatAsState(if (active) 1.12f else 1f, label = "scale")
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(bg)
                    .border(1.dp, if (active) Color(p.color).copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(14.dp))
                    .padding(vertical = if (oneRow) 10.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.scale(scale).graphicsLayer { alpha = iconAlpha }) { PlatformBadge(p, if (oneRow) 26.dp else 30.dp) }
            }
        }
    }
    }
    // One line naming the detected platform keeps every tile the same, whatever the font size.
    val shown = detected.takeIf { it in STRIP_ALL }
    AnimatedVisibility(shown != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val name = (shown ?: Platform.UNKNOWN)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, start = 4.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color(name.color)))
            Spacer(Modifier.width(8.dp))
            Text("${name.label} link detected", style = MaterialTheme.typography.labelLarge, color = Z.Text)
        }
    }
    }
}

private val STRIP = listOf(
    Platform.INSTAGRAM, Platform.TIKTOK, Platform.X, Platform.FACEBOOK,
    Platform.PINTEREST, Platform.BLUESKY, Platform.WHATSAPP,
)
private val STRIP_ALL = listOf(
    Platform.INSTAGRAM, Platform.TIKTOK, Platform.X, Platform.FACEBOOK, Platform.YOUTUBE,
    Platform.PINTEREST, Platform.BLUESKY, Platform.REDDIT, Platform.SNAPCHAT, Platform.WHATSAPP,
)

@Composable
private fun ErrorBanner(message: String, needsSetup: Boolean, onOpenSettings: () -> Unit, showStatusLink: Boolean, onOpenStatus: () -> Unit, onRetry: (() -> Unit)?, onReport: (() -> Unit)?) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Z.Error.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Z.Error.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Z.Error, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(message, color = Z.Text, style = MaterialTheme.typography.bodyMedium)
            }
            if (needsSetup) {
                TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) { Text("Open Settings", color = Z.Pink) }
            } else if (showStatusLink) {
                TextButton(onClick = onOpenStatus, modifier = Modifier.align(Alignment.End)) { Text("Go to Status", color = Z.Pink) }
            } else if (onRetry != null) {
                Row(Modifier.align(Alignment.End)) {
                    if (onReport != null) TextButton(onClick = onReport) { Text("Report a problem", color = Z.TextDim) }
                    TextButton(onClick = onRetry) { Text("Try again", color = Z.Pink) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ResultCard(
    info: MediaInfo,
    state: HomeState,
    onQuality: (String) -> Unit,
    onToggle: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onPreview: (Int) -> Unit,
    onDownload: () -> Unit,
    onAudioOnly: (Boolean) -> Unit,
    onVariant: (Int) -> Unit,
) {
    val current = info.items.getOrElse(state.previewIndex) { info.items.first() }
    val hasVideo = info.items.any { it.type == MediaType.VIDEO }
    val audio = state.audioOnly && hasVideo
    // On short screens, scroll just enough to show the Download button above the bottom bar.
    val button = remember { BringIntoViewRequester() }
    var buttonSize by remember { mutableStateOf(IntSize.Zero) }
    val below = with(LocalDensity.current) { (LocalNavInset.current + 12.dp).toPx() }
    LaunchedEffect(info) {
        delay(450)
        button.bringIntoView(Rect(0f, 0f, buttonSize.width.toFloat(), buttonSize.height + below))
    }
    val hasQualityChoice = current.variants.isNotEmpty() || info.supportsQuality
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
                        "${if (count > 1) "$count items" else current.type.label} · ${if (hasQualityChoice) "" else "original quality · "}via ${info.via}",
                        style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                    )
                }
            }

            if (info.items.size > 1) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Choose items", style = MaterialTheme.typography.labelLarge, color = Z.TextDim, modifier = Modifier.weight(1f))
                    TextButton(onClick = onToggleAll) {
                        Text(if (state.selected.size == info.items.size) "Select none" else "Select all", color = Z.Violet)
                    }
                }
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

            if (hasVideo) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityChip("Video", selected = !audio, enabled = true, icon = Icons.Rounded.Movie) { onAudioOnly(false) }
                    QualityChip("Audio only", selected = audio, enabled = true, icon = Icons.Rounded.MusicNote) { onAudioOnly(true) }
                }
                if (audio) {
                    Spacer(Modifier.height(6.dp))
                    Text("Saves the sound as an M4A file in Music/ZUNO.", style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
                }
            }

            // With nothing to choose, the line under the title says "original quality" instead.
            if (!audio && hasQualityChoice) {
            Spacer(Modifier.height(if (hasVideo) 4.dp else 16.dp))
            if (current.variants.isNotEmpty()) {
                // The source listed its real sizes: offer exactly those.
                val chosen = current.variantFor(state.quality)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    current.variants.forEach { v ->
                        QualityChip(v.label, selected = v == chosen, enabled = true) { onVariant(v.height) }
                    }
                }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QUALITIES.forEach { (key, label) ->
                        QualityChip(label, selected = state.quality == key, enabled = !state.loading) { onQuality(key) }
                    }
                }
            }
            }

            Spacer(Modifier.height(18.dp))
            val n = state.selected.size
            // In audio mode only videos are saved (as sound); selected photos are left out.
            val videos = state.selected.count { info.items.getOrNull(it)?.type == MediaType.VIDEO }
            GradientButton(
                text = when {
                    n == 0 -> "Select at least one item"
                    audio && videos == 0 -> "Select a video to save its audio"
                    audio && info.items.size > 1 -> if (videos == 1) "Download audio from 1 video" else "Download audio from $videos videos"
                    info.items.size > 1 -> "Download $n of ${info.items.size}"
                    audio -> "Download audio"
                    else -> "Download"
                },
                onClick = onDownload,
                icon = if (audio) Icons.Rounded.MusicNote else Icons.Rounded.Download,
                enabled = n > 0 && !state.loading && (!audio || videos > 0),
                modifier = Modifier.onSizeChanged { buttonSize = it }.bringIntoViewRequester(button),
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
            Triple(Icons.Rounded.ContentPaste, "Copy a link", "Use Share → Copy link in Instagram, TikTok, X or Facebook. Or share straight to ZUNO."),
            Triple(Icons.Rounded.Bolt, "Fetch", "ZUNO detects the platform and finds the media."),
            Triple(Icons.Rounded.TouchApp, "Tap download", "Saved to your gallery under Movies/ZUNO, Pictures/ZUNO and Music/ZUNO."),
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

/** One line of text that shrinks its font until it fits the width (large system font sizes). */
@Composable
private fun FitText(text: String, color: Color, style: TextStyle) {
    var size by remember(text, style) { mutableStateOf(style.fontSize) }
    Text(
        text, color = color, style = style.copy(fontSize = size), maxLines = 1, softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size.value > 8f) size = size * 0.9f },
    )
}

@Composable
private fun BatchCard(items: List<BatchItem>, running: Boolean, onClear: () -> Unit, onOpen: (String) -> Unit) {
    ZCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Queue", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                val done = items.count { it.status == BatchStatus.QUEUED || it.status == BatchStatus.FAILED }
                Text(
                    if (running) "Fetching $done of ${items.size}…" else "${items.count { it.status == BatchStatus.QUEUED }} of ${items.size} queued",
                    style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                )
            }
            if (!running) TextButton(onClick = onClear) { Text("Clear", color = Z.Violet) }
        }
        Spacer(Modifier.height(10.dp))
        items.forEachIndexed { i, b ->
            if (i > 0) Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlatformBadge(b.platform, 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        b.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                        style = MaterialTheme.typography.bodyMedium, color = Z.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when (b.status) {
                            BatchStatus.WAITING -> "Waiting"
                            BatchStatus.FETCHING -> "Fetching…"
                            BatchStatus.BROWSER -> "Opening in ZUNO's browser…"
                            else -> b.message.orEmpty()
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (b.status == BatchStatus.FAILED) Z.Error else Z.TextDim,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                when (b.status) {
                    BatchStatus.FETCHING, BatchStatus.BROWSER -> CircularProgressIndicator(Modifier.size(18.dp), color = Z.Violet, strokeWidth = 2.dp)
                    BatchStatus.QUEUED -> Icon(Icons.Rounded.CheckCircle, "Queued", tint = Z.Mint, modifier = Modifier.size(20.dp))
                    // One link at a time can use ZUNO's browser, which X and TikTok need.
                    BatchStatus.FAILED -> if (running) Icon(Icons.Rounded.ErrorOutline, "Failed", tint = Z.Error, modifier = Modifier.size(20.dp))
                    else TextButton(onClick = { onOpen(b.url) }) { Text("Open", color = Z.Pink) }
                    BatchStatus.WAITING -> {}
                }
            }
        }
    }
}
