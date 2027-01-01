package com.zuno.app.ui.screens

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.zuno.app.data.DownloadRecord
import com.zuno.app.data.BatchItem
import com.zuno.app.data.MediaType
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
import com.zuno.app.data.ProblemReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject


data class HomeState(
    val input: String = "",
    val platform: Platform = Platform.UNKNOWN,
    val loading: Boolean = false,
    val info: MediaInfo? = null,
    val error: String? = null,
    val errorNeedsSetup: Boolean = false,
    /** The failure looks like something a ZUNO update could fix, so offer to report it. */
    val canReport: Boolean = false,
    /** A page to open in ZUNO's browser, for sites that only answer real browsers. */
    val browserUrl: String? = null,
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
                // A page opened for the previous link must not be read as this one.
                browserUrl = null,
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
            _state.update { it.copy(error = "That doesn't look like a link. Paste a full URL starting with https://", errorNeedsSetup = false, canReport = false) }
            return
        }
        job?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        job = viewModelScope.launch {
            try {
                val info = c.extractor.resolve(url, _state.value.quality)
                _state.update { it.copy(loading = false, info = info, selected = info.items.indices.toSet(), previewIndex = 0) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ExtractException) {
                _state.update {
                    if (e.browserUrl != null) it.copy(loading = false, info = null, browserUrl = e.browserUrl)
                    else it.copy(loading = false, info = null, error = e.message, errorNeedsSetup = e.needsSetup, canReport = ProblemReport.worthIt(e))
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, info = null, error = describeError(e), errorNeedsSetup = false, canReport = ProblemReport.worthIt(e)) }
            }
        }
    }

    /** The browser loaded the post: [detail] is its data as JSON. */
    fun onBrowserResult(detail: String, cookieHeader: String?, userAgent: String) {
        val url = Platform.extractUrl(_state.value.input.trim()) ?: return closeBrowser()
        try {
            val info = c.extractor.fromBrowser(url, JSONObject(detail), cookieHeader, userAgent)
            _state.update { it.copy(browserUrl = null, info = info, error = null, selected = info.items.indices.toSet(), previewIndex = 0) }
        } catch (e: Exception) {
            val message = (e as? ExtractException)?.message ?: "Couldn't read this post. Check for a ZUNO update in Settings."
            _state.update { it.copy(browserUrl = null, info = null, error = message, errorNeedsSetup = false, canReport = ProblemReport.worthIt(e)) }
        }
    }

    fun onBrowserError(message: String) =
        _state.update { it.copy(browserUrl = null, info = null, error = message, errorNeedsSetup = false, canReport = true) }

    fun closeBrowser() = _state.update { it.copy(browserUrl = null) }

    private fun defaultQuality() = c.settings.state.value.quality

    init {
        viewModelScope.launch {
            c.batch.state.collect { b -> _state.update { it.copy(batch = b.items, batchRunning = b.busy) } }
        }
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

    fun toggleAll() = _state.update {
        val all = it.info?.items?.indices?.toSet().orEmpty()
        it.copy(selected = if (it.selected == all) emptySet() else all)
    }

    fun setAudioOnly(on: Boolean) = _state.update { it.copy(audioOnly = on) }

    /** Several links: handed to the app-wide queue, which keeps going if you leave ZUNO. */
    private fun queueBatch() {
        val links = _state.value.links
        _state.update { it.copy(info = null, error = null, loading = false) }
        c.batch.start(links, defaultQuality())
    }

    fun clearBatch() = c.batch.clear()
    fun onBatchBrowserResult(url: String, detail: String, cookieHeader: String?, userAgent: String) = c.batch.onBrowserResult(url, detail, cookieHeader, userAgent)
    fun onBatchBrowserError(url: String, message: String) = c.batch.onBrowserError(url, message)
    fun skipBatchBrowser() = c.batch.skipBrowser()

    /** Fetches one queued link on its own, as if it had just been pasted. */
    fun openFromBatch(url: String) {
        c.batch.remove(url)
        onInput(url)
        fetch()
    }

    fun preview(i: Int) = _state.update { it.copy(previewIndex = i) }

    fun clear() {
        job?.cancel()
        _state.update { HomeState(quality = defaultQuality(), batch = it.batch, batchRunning = it.batchRunning) }
    }

    /** Queues the selected items. Returns how many were queued. */
    fun download(): Int {
        val s = _state.value
        val info = s.info ?: return 0
        val audio = s.audioOnly && info.items.any { it.type == MediaType.VIDEO }
        // Audio only saves each selected video's sound; photos in the selection are skipped.
        val picked = s.selected.sorted().filter { !audio || info.items[it].type == MediaType.VIDEO }
        picked.forEach { c.downloader.enqueue(info, info.items[it].forQuality(s.quality), it, audioOnly = audio) }
        return picked.size
    }

    /** Files already saved from the post on screen (checked off the main thread). */
    suspend fun previousSaves(): List<DownloadRecord> {
        val info = _state.value.info ?: return emptyList()
        return withContext(Dispatchers.IO) { c.history.savedFrom(info.sourceUrl) }
    }

    fun cancel(id: String) = c.downloader.cancel(id)
    fun dismiss(id: String) = c.downloader.dismiss(id)
    fun retry(id: String) = c.downloader.retry(id)
    fun clearFinished() = c.downloader.clearFinished()
}
