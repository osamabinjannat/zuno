package com.zuno.app.ui.screens

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zuno.app.container
import com.zuno.app.data.DownloadRecord
import com.zuno.app.data.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class StatusItem(val uri: Uri, val name: String, val mime: String, val modified: Long, val size: Long) {
    val isVideo: Boolean get() = mime.startsWith("video")
}

data class StatusSource(val treeUri: Uri, val label: String)

enum class StatusFilter(val label: String) { ALL("All"), PHOTOS("Photos"), VIDEOS("Videos") }

data class StatusState(
    val sources: List<StatusSource> = emptyList(),
    val items: List<StatusItem> = emptyList(),
    val loading: Boolean = true,
    val filter: StatusFilter = StatusFilter.ALL,
) {
    val visible: List<StatusItem>
        get() = when (filter) {
            StatusFilter.ALL -> items
            StatusFilter.PHOTOS -> items.filterNot { it.isVideo }
            StatusFilter.VIDEOS -> items.filter { it.isVideo }
        }
}

/**
 * Reads statuses WhatsApp has already cached on this phone. The user grants access to the
 * .Statuses folder once through the system folder picker (Storage Access Framework).
 */
class StatusViewModel(private val app: Application) : AndroidViewModel(app) {
    private val c = app.container
    private val resolver = app.contentResolver
    private val _state = MutableStateFlow(StatusState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val savedUris = c.history.items
        .map { list -> list.filter { it.platform == Platform.WHATSAPP }.map { it.sourceUrl }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setFilter(f: StatusFilter) = _state.update { it.copy(filter = f) }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val sources = resolver.persistedUriPermissions
                .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
                .map { StatusSource(it.uri, labelFor(it.uri)) }
            val items = sources.flatMap { listChildren(it.treeUri) }
                .distinctBy { it.name }
                .sortedByDescending { it.modified }
            _state.update { it.copy(sources = sources, items = items, loading = false) }
        }
    }

    fun onFolderPicked(uri: Uri) {
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            _messages.tryEmit("Couldn't get access to that folder")
            return
        }
        if (!DocumentsContract.getTreeDocumentId(uri).contains(".Statuses")) {
            _messages.tryEmit("Tip: pick the folder named .Statuses inside WhatsApp/Media")
        }
        refresh()
    }

    fun removeSource(source: StatusSource) {
        runCatching { resolver.releasePersistableUriPermission(source.treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        refresh()
    }

    fun save(item: StatusItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var size = 0L
                val name = "ZUNO_Status_${item.name.substringBeforeLast('.')}.${item.name.substringAfterLast('.', if (item.isVideo) "mp4" else "jpg")}"
                val saved = c.saver.save(name, item.mime) { out ->
                    (resolver.openInputStream(item.uri) ?: error("Status is no longer available")).use { size = it.copyTo(out) }
                }
                c.history.add(
                    DownloadRecord(
                        id = UUID.randomUUID().toString(), sourceUrl = item.uri.toString(), platform = Platform.WHATSAPP,
                        title = if (item.isVideo) "WhatsApp status video" else "WhatsApp status photo",
                        mediaUri = saved.toString(), mime = item.mime, size = size, createdAt = System.currentTimeMillis(),
                    )
                )
                _messages.emit("Saved to gallery")
            } catch (e: Exception) {
                _messages.emit("Couldn't save: ${e.message}")
            }
        }
    }

    private fun listChildren(tree: Uri): List<StatusItem> = runCatching {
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
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun labelFor(uri: Uri): String {
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
        return when {
            id.contains("w4b", true) || id.contains("Business", true) -> "WhatsApp Business"
            id.contains("whatsapp", true) -> "WhatsApp"
            else -> id.substringAfterLast('/').ifBlank { "Folder" }
        }
    }

    companion object {
        /** Opens the system picker directly at the .Statuses folder so the user only taps "Use this folder". */
        fun initialUri(business: Boolean): Uri {
            val pkg = if (business) "com.whatsapp.w4b" else "com.whatsapp"
            val app = if (business) "WhatsApp Business" else "WhatsApp"
            val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Android/media/$pkg/$app/Media/.Statuses"
            else "$app/Media/.Statuses"
            return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$path")
        }
    }
}
