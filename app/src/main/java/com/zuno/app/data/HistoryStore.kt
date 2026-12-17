package com.zuno.app.data

import kotlinx.coroutines.CompletableDeferred
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Download history persisted as a small JSON file: no database needed. */
class HistoryStore(private val context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "history.json")
    private val lock = Mutex()
    private val _items = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val items: StateFlow<List<DownloadRecord>> = _items.asStateFlow()

    /** Completes once the saved history is in memory; writes wait for it so nothing is lost. */
    private val ready = CompletableDeferred<Unit>()
    @Volatile private var clearedWhileLoading = false

    init {
        scope.launch(Dispatchers.IO) {
            val loaded = runCatching { parse(file.readText()) }.getOrDefault(emptyList())
            // Drop entries whose file the user deleted from their gallery.
            val alive = loaded.filter { exists(it) }
            // Anything added while we were loading stays on top.
            _items.update { current -> if (clearedWhileLoading) current else (current + alive).distinctBy { it.id } }
            ready.complete(Unit)
            if (alive.size != loaded.size) persist()
        }
    }

    fun add(record: DownloadRecord) {
        _items.update { listOf(record) + it.filterNot { r -> r.id == record.id } }
        save()
    }

    /** Earlier saves of the same post whose files are still in the gallery, newest first. */
    fun savedFrom(sourceUrl: String): List<DownloadRecord> {
        val key = Platform.sourceKey(sourceUrl)
        return _items.value.filter { Platform.sourceKey(it.sourceUrl) == key && exists(it) }
    }

    fun remove(id: String) {
        _items.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun clear() {
        if (!ready.isCompleted) clearedWhileLoading = true
        _items.value = emptyList()
        save()
    }

    /**
     * False only when the gallery clearly says the file is gone. If the check itself fails (no
     * storage permission on Android 8-9, an unmounted SD card), the record is kept.
     */
    private fun exists(r: DownloadRecord): Boolean = runCatching {
        context.contentResolver.query(r.uri, arrayOf("_id"), null, null, null)?.use { it.count > 0 } ?: true
    }.getOrDefault(true)

    private fun save() {
        scope.launch(Dispatchers.IO) { ready.await(); persist() }
    }

    private suspend fun persist() = lock.withLock {
        val arr = JSONArray()
        _items.value.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id).put("src", r.sourceUrl).put("platform", r.platform.name)
                    .put("title", r.title).put("uri", r.mediaUri).put("mime", r.mime)
                    .put("size", r.size).put("at", r.createdAt)
            )
        }
        // A full disk must not crash the app; the previous history file is kept as it was.
        val tmp = File(file.parentFile, "history.json.tmp")
        runCatching {
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }.onFailure { tmp.delete() }
    }

    private fun parse(text: String): List<DownloadRecord> {
        val arr = JSONArray(text)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            DownloadRecord(
                id = o.getString("id"),
                sourceUrl = o.optString("src"),
                platform = runCatching { Platform.valueOf(o.optString("platform")) }.getOrDefault(Platform.UNKNOWN),
                title = o.optString("title"),
                mediaUri = o.getString("uri"),
                mime = o.optString("mime", "video/mp4"),
                size = o.optLong("size"),
                createdAt = o.optLong("at"),
            )
        }
    }
}
