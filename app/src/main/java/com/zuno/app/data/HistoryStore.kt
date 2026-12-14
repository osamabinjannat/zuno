package com.zuno.app.data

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

    init {
        scope.launch(Dispatchers.IO) {
            val loaded = runCatching { parse(file.readText()) }.getOrDefault(emptyList())
            // Drop entries whose file the user deleted from their gallery.
            val alive = loaded.filter { exists(it) }
            _items.value = alive
            if (alive.size != loaded.size) persist()
        }
    }

    fun add(record: DownloadRecord) {
        _items.update { listOf(record) + it.filterNot { r -> r.id == record.id } }
        save()
    }

    fun remove(id: String) {
        _items.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun clear() {
        _items.value = emptyList()
        save()
    }

    private fun exists(r: DownloadRecord): Boolean = runCatching {
        context.contentResolver.query(r.uri, arrayOf("_id"), null, null, null)?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    private fun save() {
        scope.launch(Dispatchers.IO) { persist() }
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
        val tmp = File(file.parentFile, "history.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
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
