package com.zuno.app.ui.screens

import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zuno.app.container
import com.zuno.app.data.DownloadRecord
import com.zuno.app.data.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** The two WhatsApp apps whose statuses ZUNO can show. Each is connected separately. */
enum class StatusApp(val label: String, val pkg: String, val folderName: String) {
    WHATSAPP("WhatsApp", "com.whatsapp", "WhatsApp"),
    BUSINESS("WhatsApp Business", "com.whatsapp.w4b", "WhatsApp Business");

    /** Opens the system picker directly at this app's .Statuses folder so the user only taps "Use this folder". */
    val initialUri: Uri
        get() {
            val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Android/media/$pkg/$folderName/Media/.Statuses"
            else "$folderName/Media/.Statuses"
            return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$path")
        }
}

data class StatusItem(val uri: Uri, val name: String, val mime: String, val modified: Long, val size: Long, val app: StatusApp) {
    val isVideo: Boolean get() = mime.startsWith("video")
}

data class StatusSource(val treeUri: Uri, val app: StatusApp)

enum class StatusFilter(val label: String) { ALL("All"), PHOTOS("Photos"), VIDEOS("Videos") }

data class StatusState(
    val sources: List<StatusSource> = emptyList(),
    val items: List<StatusItem> = emptyList(),
    val installed: Set<StatusApp> = emptySet(),
    val loading: Boolean = true,
    val app: StatusApp = StatusApp.WHATSAPP,
    val filter: StatusFilter = StatusFilter.ALL,
) {
    fun connected(app: StatusApp) = sources.any { it.app == app }
    fun count(app: StatusApp) = items.count { it.app == app }

    val visible: List<StatusItem>
        get() = items.filter { it.app == app }.filter {
            when (filter) {
                StatusFilter.ALL -> true
                StatusFilter.PHOTOS -> !it.isVideo
                StatusFilter.VIDEOS -> it.isVideo
            }
        }
}

/**
 * Reads statuses WhatsApp and WhatsApp Business have already cached on this phone. The user grants
 * access to each app's .Statuses folder once through the system folder picker (Storage Access Framework).
 */
class StatusViewModel(private val app: Application) : AndroidViewModel(app) {
    private val c = app.container
    private val resolver = app.contentResolver
    private val _state = MutableStateFlow(StatusState())
    val state = _state.asStateFlow()
    // A channel keeps messages until the screen is back to show them (e.g. "Saved" after switching tabs).
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()
    private var refreshJob: Job? = null
    /** Statuses being saved right now, so a double tap doesn't save two copies. */
    private val _saving = MutableStateFlow<Set<String>>(emptySet())
    val saving = _saving.asStateFlow()
    private var picked = false

    val savedUris = c.history.items
        .map { list -> list.filter { it.platform == Platform.WHATSAPP }.map { it.sourceUrl }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setFilter(f: StatusFilter) = _state.update { it.copy(filter = f) }
    fun selectApp(a: StatusApp) { picked = true; _state.update { it.copy(app = a) } }

    fun refresh() {
        // Only the newest refresh may publish, so a slow old one can't bring back stale data.
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(Dispatchers.IO) {
            val installed = StatusApp.entries.filter { isInstalled(it.pkg) }.toSet()
            val sources = resolver.persistedUriPermissions
                .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
                .map { StatusSource(it.uri, appFor(it.uri)) }
            val items = sources.flatMap { src -> listChildren(src.treeUri, src.app) }
                .distinctBy { it.app to it.name }
                .sortedByDescending { it.modified }
            _state.update { s ->
                // Until the user picks a tab, open the one that has something to show.
                val app = if (picked) s.app else when {
                    sources.any { it.app == StatusApp.WHATSAPP } -> StatusApp.WHATSAPP
                    sources.any { it.app == StatusApp.BUSINESS } -> StatusApp.BUSINESS
                    StatusApp.WHATSAPP !in installed && StatusApp.BUSINESS in installed -> StatusApp.BUSINESS
                    else -> s.app
                }
                s.copy(sources = sources, items = items, installed = installed, loading = false, app = app)
            }
        }
    }

    fun onFolderPicked(uri: Uri, expected: StatusApp) {
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            _messages.trySend("Couldn't get access to that folder")
            return
        }
        val id = DocumentsContract.getTreeDocumentId(uri)
        when {
            !id.contains(".Statuses") -> _messages.trySend("Tip: pick the folder named .Statuses inside ${expected.folderName}/Media")
            appFor(uri) != expected -> _messages.trySend("That's the ${appFor(uri).label} folder, so it was added there")
        }
        picked = true
        _state.update { it.copy(app = appFor(uri)) }
        refresh()
    }

    fun disconnect(a: StatusApp) {
        _state.value.sources.filter { it.app == a }.forEach {
            runCatching { resolver.releasePersistableUriPermission(it.treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        refresh()
    }

    fun save(item: StatusItem) {
        val key = item.uri.toString()
        if (key in _saving.value) return
        _saving.update { it + key }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var size = 0L
                val tag = if (item.app == StatusApp.BUSINESS) "BizStatus" else "Status"
                val name = "ZUNO_${tag}_${item.name.substringBeforeLast('.')}.${item.name.substringAfterLast('.', if (item.isVideo) "mp4" else "jpg")}"
                val saved = c.saver.save(name, item.mime) { out ->
                    (resolver.openInputStream(item.uri) ?: error("Status is no longer available")).use { size = it.copyTo(out) }
                }
                c.history.add(
                    DownloadRecord(
                        id = UUID.randomUUID().toString(), sourceUrl = item.uri.toString(), platform = Platform.WHATSAPP,
                        title = "${item.app.label} status ${if (item.isVideo) "video" else "photo"}",
                        mediaUri = saved.toString(), mime = item.mime, size = size, createdAt = System.currentTimeMillis(),
                    )
                )
                _messages.send("Saved to gallery")
            } catch (e: Exception) {
                _messages.send("Couldn't save: ${e.message}")
            } finally {
                _saving.update { it - key }
            }
        }
    }

    private fun isInstalled(pkg: String): Boolean = try {
        app.packageManager.getPackageInfo(pkg, 0); true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun listChildren(tree: Uri, source: StatusApp): List<StatusItem> = runCatching {
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val out = mutableListOf<StatusItem>()
        resolver.query(children, cols, null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                val mime = cur.getString(2) ?: continue
                if (!mime.startsWith("image/") && !mime.startsWith("video/")) continue
                out += StatusItem(
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0)),
                    name = cur.getString(1) ?: continue,
                    mime = mime,
                    modified = cur.getLong(3),
                    size = cur.getLong(4),
                    app = source,
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun appFor(uri: Uri): StatusApp {
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
        return if (id.contains("w4b", true) || id.contains("Business", true)) StatusApp.BUSINESS else StatusApp.WHATSAPP
    }
}
