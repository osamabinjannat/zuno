package com.zuno.app.ui.screens

import com.zuno.app.data.QUALITIES
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zuno.app.container
import com.zuno.app.data.ExtractException
import com.zuno.app.data.describeError
import com.zuno.app.data.MediaInfo
import com.zuno.app.data.Platform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BatchStatus { WAITING, FETCHING, QUEUED, FAILED }

/** One link in a multi-link paste. */
data class BatchItem(val url: String, val platform: Platform, val status: BatchStatus = BatchStatus.WAITING, val message: String? = null)

data class HomeState(
    val input: String = "",
    val platform: Platform = Platform.UNKNOWN,
    val loading: Boolean = false,
    val info: MediaInfo? = null,
    val error: String? = null,
    val errorNeedsSetup: Boolean = false,
    val quality: String = "1080",
    val selected: Set<Int> = emptySet(),
    val previewIndex: Int = 0,
    /** Save a video's sound only, as an M4A file. */
    val audioOnly: Boolean = false,
    /** All links found in the input; more than one switches Home into queue mode. */
    val links: List<String> = emptyList(),
    val batch: List<BatchItem> = emptyList(),
    val batchRunning: Boolean = false,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    private val _state = MutableStateFlow(HomeState(quality = c.settings.state.value.quality))
    val state = _state.asStateFlow()
    val tasks = c.downloader.tasks
    val recent = c.history.items
    private var job: Job? = null

    fun onInput(text: String) {
        val url = Platform.extractUrl(text)
        val links = Platform.extractUrls(text)
        _state.update {
            it.copy(
                input = text,
                links = links,
                platform = if (url == null || links.size > 1) Platform.UNKNOWN else Platform.detect(url),
                error = null,
                info = it.info?.takeIf { info -> info.sourceUrl == url },
                // A size picked for one post doesn't carry over to the next link.
                quality = if (it.info != null && it.info.sourceUrl != url) defaultQuality() else it.quality,
            )
        }
    }

    fun fetch() {
        if (_state.value.links.size > 1) { queueBatch(); return }
        val url = Platform.extractUrl(_state.value.input.trim())
        if (url == null) {
            _state.update { it.copy(error = "That doesn't look like a link. Paste a full URL starting with https://", errorNeedsSetup = false) }
            return
        }
        job?.cancel()
        _state.update { it.copy(loading = true, error = null, batch = emptyList(), batchRunning = false) }
        job = viewModelScope.launch {
            try {
                val info = c.extractor.resolve(url, _state.value.quality)
                _state.update { it.copy(loading = false, info = info, selected = info.items.indices.toSet(), previewIndex = 0) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ExtractException) {
                _state.update { it.copy(loading = false, info = null, error = e.message, errorNeedsSetup = e.needsSetup) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, info = null, error = describeError(e), errorNeedsSetup = false) }
            }
        }
    }

    private fun defaultQuality() = c.settings.state.value.quality

    init {
        // Follow the default quality when it's changed in Settings.
        viewModelScope.launch {
            c.settings.state.map { it.quality }.distinctUntilChanged().drop(1).collect { q -> _state.update { it.copy(quality = q) } }
        }
    }

    /** Picks one of the sizes a post offers. Applies to this post only; the saved default is untouched. */
    fun pickVariant(height: Int) = _state.update { it.copy(quality = if (height > 0) height.toString() else "best") }

    fun setQuality(q: String) {
        if (q == _state.value.quality) return
        _state.update { it.copy(quality = q) }
        if (QUALITIES.any { it.first == q }) c.settings.update { it.copy(quality = q) }
        val info = _state.value.info ?: return
        // Variants are already known locally; only server results need a new request.
        if (info.supportsQuality && info.items.none { it.variants.isNotEmpty() }) fetch()
    }

    fun toggle(i: Int) = _state.update {
        it.copy(selected = if (i in it.selected) it.selected - i else it.selected + i)
    }

    fun setAudioOnly(on: Boolean) = _state.update { it.copy(audioOnly = on) }

    /**
     * Queue mode: fetches each pasted link in turn and queues everything it finds at the default
     * quality. Links that fail are listed with the reason; the rest keep going.
     */
    private fun queueBatch() {
        val links = _state.value.links
        job?.cancel()
        _state.update {
            it.copy(
                batch = links.map { u -> BatchItem(u, Platform.detect(u)) }, batchRunning = true,
                info = null, error = null, loading = false,
            )
        }
        job = viewModelScope.launch {
          try {
            links.forEachIndexed { i, url ->
                setBatch(i) { it.copy(status = BatchStatus.FETCHING) }
                try {
                    val q = defaultQuality()
                    val info = c.extractor.resolve(url, q)
                    info.items.forEachIndexed { n, item -> c.downloader.enqueue(info, item.forQuality(q), n) }
                    val count = info.items.size
                    setBatch(i) { it.copy(status = BatchStatus.QUEUED, message = if (count == 1) "Queued" else "$count items queued") }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    setBatch(i) { it.copy(status = BatchStatus.FAILED, message = if (e is ExtractException) e.message else describeError(e)) }
                }
            }
          } finally {
            _state.update { it.copy(batchRunning = false) }
          }
        }
    }

    private fun setBatch(i: Int, f: (BatchItem) -> BatchItem) =
        _state.update { s -> s.copy(batch = s.batch.mapIndexed { n, b -> if (n == i) f(b) else b }) }

    fun clearBatch() {
        job?.cancel()
        _state.update { HomeState(quality = defaultQuality()) }
    }

    fun preview(i: Int) = _state.update { it.copy(previewIndex = i) }

    fun clear() {
        job?.cancel()
        _state.update { HomeState(quality = defaultQuality()) }
    }

    /** Queues the selected items. Returns how many were queued. */
    fun download(): Int {
        val s = _state.value
        val info = s.info ?: return 0
        s.selected.sorted().forEach { c.downloader.enqueue(info, info.items[it].forQuality(s.quality), it, audioOnly = s.audioOnly) }
        return s.selected.size
    }

    fun cancel(id: String) = c.downloader.cancel(id)
    fun dismiss(id: String) = c.downloader.dismiss(id)
}
