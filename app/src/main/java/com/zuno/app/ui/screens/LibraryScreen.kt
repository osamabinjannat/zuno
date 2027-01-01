package com.zuno.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.zuno.app.ui.components.shareAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.rounded.MusicNote
import com.zuno.app.ui.components.Mascot
import com.zuno.app.ui.components.Mood
import com.zuno.app.ui.components.LocalNavInset
import android.app.Application
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.zuno.app.container
import com.zuno.app.data.DownloadRecord
import com.zuno.app.ui.components.DownloadTaskRow
import com.zuno.app.ui.components.EmptyState
import com.zuno.app.ui.components.MediaViewer
import com.zuno.app.ui.components.PlatformBadge
import com.zuno.app.ui.components.ScreenTitle
import com.zuno.app.ui.components.ViewerAction
import com.zuno.app.ui.components.formatBytes
import com.zuno.app.ui.components.openMedia
import com.zuno.app.ui.components.relativeTime
import com.zuno.app.ui.components.shareMedia
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    val records = c.history.items
    val tasks = c.downloader.tasks

    /** Removes the history entry and deletes the file. False if only the entry could be removed. */
    fun delete(r: DownloadRecord): Boolean {
        val deleted = c.saver.delete(r.uri)
        c.history.remove(r.id)
        return deleted
    }

    /** Deletes several at once. Returns how many files couldn't be deleted. */
    suspend fun delete(list: List<DownloadRecord>): Int = withContext(Dispatchers.IO) { list.count { !delete(it) } }

    fun clearHistory() = c.history.clear()
    fun cancel(id: String) = c.downloader.cancel(id)
    fun dismiss(id: String) = c.downloader.dismiss(id)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: LibraryViewModel) {
    val records by vm.records.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val active = tasks.filter { it.active }
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var viewing by remember { mutableStateOf<DownloadRecord?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<DownloadRecord?>(null) }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    // Only offer the kinds there are; a filter whose last file was deleted falls back to All.
    val kinds = listOf<Pair<String, (DownloadRecord) -> Boolean>>(
        "All" to { true }, "Videos" to { it.isVideo }, "Photos" to { !it.isVideo && !it.isAudio }, "Audio" to { it.isAudio },
    )
    val offered = kinds.indices.filter { i -> i == 0 || records.any(kinds[i].second) }
    val picked = if (kind in offered) kind else 0
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = records.filter { kinds[picked].second(it) && matches(it, query) }
    // Files picked with a long press. Ones that are deleted or filtered away drop out by themselves.
    var marked by rememberSaveable(stateSaver = listSaver({ it.toList() }, { it.toSet() })) { mutableStateOf(setOf<String>()) }
    val chosen = if (marked.isEmpty()) emptyList() else shown.filter { it.id in marked }
    val selecting = chosen.isNotEmpty()
    var confirmMany by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    fun toggle(r: DownloadRecord) { marked = chosen.map { it.id }.toSet().let { if (r.id in it) it - r.id else it + r.id } }
    fun hold(r: DownloadRecord) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); toggle(r) }
    fun closeSearch() { searching = false; query = "" }
    BackHandler(enabled = selecting || searching) { if (selecting) marked = emptySet() else closeSearch() }

    fun delete(r: DownloadRecord) {
        ctx.toast(if (vm.delete(r)) "Deleted" else "Removed from ZUNO. The file may still be in your gallery.")
    }

    Column(Modifier.fillMaxSize()) {
        if (selecting) SelectionBar(
            count = chosen.size, all = chosen.size == shown.size,
            onClose = { marked = emptySet() },
            onAll = { marked = if (chosen.size == shown.size) emptySet() else shown.map { it.id }.toSet() },
            onShare = {
                if (chosen.size > 100) ctx.toast("Pick up to 100 files to share at once")
                else { ctx.shareAll(chosen.map { it.uri to it.mime }); marked = emptySet() }
            },
            onDelete = { confirmMany = true },
        ) else ScreenTitle(
            "Library",
            if (records.isEmpty()) "Your saved media" else "${records.size} saved · ${formatBytes(records.sumOf { it.size })}",
        ) {
            Mascot(if (active.isNotEmpty()) Mood.WORKING else Mood.HAPPY, 60.dp)
            if (records.isNotEmpty()) IconButton(onClick = { if (searching) closeSearch() else searching = true }) {
                Icon(if (searching) Icons.Rounded.SearchOff else Icons.Rounded.Search, if (searching) "Close search" else "Search", tint = Z.TextDim)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = Z.TextDim) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Z.SurfaceHigh) {
                    DropdownMenuItem(
                        text = { Text("Select files") },
                        leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                        enabled = shown.isNotEmpty(),
                        onClick = { menu = false; marked = setOf(shown.first().id) },
                    )
                    DropdownMenuItem(
                        text = { Text("Clear history") },
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                        enabled = records.isNotEmpty(),
                        onClick = { menu = false; confirmClear = true },
                    )
                }
            }
        }
        AnimatedVisibility(searching && records.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            SearchField(query, onChange = { query = it })
        }
        Segmented(listOf("Gallery", "History"), tab, { tab = it }, Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(12.dp))

        if (active.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                active.forEach { t ->
                    DownloadTaskRow(t, onCancel = { vm.cancel(t.id) }, onOpen = {}, onDismiss = { vm.dismiss(t.id) })
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (records.isEmpty()) {
            EmptyState(Icons.Rounded.PhotoLibrary, "Nothing saved yet", "Media you download and statuses you save will appear here.", mood = Mood.SLEEPY)
        } else {
            if (offered.size > 2) {
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    offered.forEach { i ->
                        FilterChip(
                            selected = i == picked, onClick = { kind = i }, label = { Text(kinds[i].first) },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Z.SurfaceHigh, labelColor = Z.TextDim,
                                selectedContainerColor = Z.Violet.copy(alpha = 0.22f), selectedLabelColor = Z.Text,
                            ),
                            border = FilterChipDefaults.filterChipBorder(true, i == picked, borderColor = Z.Outline, selectedBorderColor = Z.Violet),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (shown.isEmpty()) EmptyState(Icons.Rounded.SearchOff, "Nothing found", "Try another word, or a site name like Instagram.")
            else AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lib") { t ->
                if (t == 0) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp + LocalNavInset.current),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(shown, key = { it.id }) { r ->
                            Box(
                                Modifier.animateItem().aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                    .background(Z.SurfaceHigh)
                                    .combinedClickable(onLongClickLabel = "Select", onLongClick = { hold(r) }) { if (selecting) toggle(r) else viewing = r }
                                    .semantics { if (selecting) selected = r.id in marked },
                            ) {
                                AsyncImage(r.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                if (r.isAudio) Icon(Icons.Rounded.MusicNote, "Audio", tint = Z.Violet, modifier = Modifier.align(Alignment.Center).size(36.dp))
                                if (r.isVideo) {
                                    Icon(
                                        Icons.Rounded.PlayArrow, "Video", tint = Color.White,
                                        modifier = Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.4f)),
                                    )
                                }
                                Box(Modifier.align(Alignment.TopStart).padding(5.dp)) { PlatformBadge(r.platform, 20.dp) }
                                if (selecting) Tick(r.id in marked, Modifier.matchParentSize())
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp + LocalNavInset.current),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(shown, key = { it.id }) { r ->
                            HistoryRow(r, onOpen = { viewing = r }, onDelete = { confirmDelete = r }, onHold = { hold(r) }, onToggle = { toggle(r) }, marked = (r.id in marked).takeIf { selecting }, modifier = Modifier.animateItem())
                        }
                    }
                }
            }
        }
    }

    viewing?.let { r ->
        MediaViewer(r.uri, r.isPlayable, onDismiss = { viewing = null }) {
            ViewerAction(Icons.Rounded.Share, "Share", onClick = { ctx.shareMedia(r.uri, r.mime) })
            ViewerAction(Icons.Rounded.OpenInNew, "Open", onClick = { ctx.openMedia(r.uri, r.mime) })
            ViewerAction(Icons.Rounded.Delete, "Delete", onClick = { viewing = null; confirmDelete = r })
        }
    }

    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this file?") },
            text = { Text("It will be removed from ZUNO and from your gallery. This can't be undone.") },
            confirmButton = { TextButton(onClick = { delete(r); confirmDelete = null }) { Text("Delete", color = Z.Error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
            containerColor = Z.SurfaceHigh,
        )
    }

    if (confirmMany && selecting) {
        val many = chosen
        AlertDialog(
            onDismissRequest = { confirmMany = false },
            title = { Text(if (many.size == 1) "Delete this file?" else "Delete ${many.size} files?") },
            text = { Text("They will be removed from ZUNO and from your gallery. This can't be undone.".let { if (many.size == 1) it.replace("They", "It") else it }) },
            confirmButton = {
                TextButton(onClick = {
                    confirmMany = false; marked = emptySet()
                    scope.launch {
                        val kept = vm.delete(many)
                        ctx.toast(if (kept == 0) "Deleted" else "Removed from ZUNO. $kept may still be in your gallery.")
                    }
                }) { Text("Delete", color = Z.Error) }
            },
            dismissButton = { TextButton(onClick = { confirmMany = false }) { Text("Cancel") } },
            containerColor = Z.SurfaceHigh,
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("This clears the list in ZUNO. Files already saved in your gallery are kept.") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("Clear", color = Z.Pink) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
            containerColor = Z.SurfaceHigh,
        )
    }
}

/** Every word must appear in the title or the site's name. */
internal fun matches(r: DownloadRecord, query: String): Boolean {
    val text = "${r.title} ${r.platform.label}"
    return query.trim().split(Regex("\\s+")).all { text.contains(it, ignoreCase = true) }
}

@Composable
private fun SelectionBar(count: Int, all: Boolean, onClose: () -> Unit, onAll: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Stop selecting", tint = Z.TextDim) }
        Text("$count selected", style = MaterialTheme.typography.titleLarge, color = Z.Text, modifier = Modifier.weight(1f))
        TextButton(onClick = onAll) { Text(if (all) "None" else "All", color = Z.Violet) }
        IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, "Share selected", tint = Z.Text) }
        IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Delete selected", tint = Z.Error) }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
    OutlinedTextField(
        query, onChange,
        placeholder = { Text("Search your saves", color = Z.TextFaint) },
        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Z.TextDim) },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Close, "Clear", tint = Z.TextDim) } },
        singleLine = true, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Z.Surface, unfocusedContainerColor = Z.Surface, focusedBorderColor = Z.Violet, unfocusedBorderColor = Z.Outline,
            focusedTextColor = Z.Text, unfocusedTextColor = Z.Text, cursorColor = Z.Violet,
        ),
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp).focusRequester(focus),
    )
}

/** The mark over a picture while selecting. */
@Composable
private fun Tick(on: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.background(if (on) Z.Violet.copy(alpha = 0.35f) else Color.Transparent)) {
        Icon(
            if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(if (on) Z.Violet else Color.Black.copy(alpha = 0.35f)),
        )
    }
}

/** [marked] is null unless files are being selected. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    r: DownloadRecord, onOpen: () -> Unit, onDelete: () -> Unit, onHold: () -> Unit, onToggle: () -> Unit, marked: Boolean?, modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Z.Surface, border = BorderStroke(1.dp, if (marked == true) Z.Violet else Z.Outline)) {
        Row(
            Modifier.combinedClickable(onLongClickLabel = "Select", onLongClick = onHold) { if (marked != null) onToggle() else onOpen() }
                .semantics { if (marked != null) selected = marked }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Z.SurfaceHigh)) {
                AsyncImage(r.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (r.isVideo) Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center))
                if (r.isAudio) Icon(Icons.Rounded.MusicNote, null, tint = Z.Violet, modifier = Modifier.align(Alignment.Center))
                if (marked != null) Tick(marked, Modifier.matchParentSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, color = Z.Text)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformBadge(r.platform, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("${relativeTime(r.createdAt)} · ${formatBytes(r.size)}", style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
                }
            }
            if (marked == null) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Actions", tint = Z.TextDim) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Z.SurfaceHigh) {
                    DropdownMenuItem(
                        text = { Text("Share") }, leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        onClick = { menu = false; ctx.shareMedia(r.uri, r.mime) },
                    )
                    DropdownMenuItem(
                        text = { Text("Open with…") }, leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) },
                        onClick = { menu = false; ctx.openMedia(r.uri, r.mime) },
                    )
                    if (r.sourceUrl.startsWith("http")) {
                        DropdownMenuItem(
                            text = { Text("Copy source link") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                            onClick = { menu = false; clipboard.setText(AnnotatedString(r.sourceUrl)); ctx.toast("Link copied") },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete", color = Z.Error) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Z.Error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Z.Surface).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            val bg by animateColorAsState(if (active) Z.SurfaceHigh else Color.Transparent, label = "seg")
            val fg by animateColorAsState(if (active) Z.Text else Z.TextDim, label = "segfg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(bg).clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = fg, style = MaterialTheme.typography.labelLarge) }
        }
    }
}
