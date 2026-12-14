package com.zuno.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zuno.app.container
import com.zuno.app.data.ExtractException
import com.zuno.app.data.MediaInfo
import com.zuno.app.data.Platform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
        _state.update {
            it.copy(
                input = text,
                platform = if (url == null) Platform.UNKNOWN else Platform.detect(url),
                error = null,
                info = it.info?.takeIf { info -> info.sourceUrl == url },
            )
        }
    }

    fun fetch() {
        val url = Platform.extractUrl(_state.value.input.trim())
        if (url == null) {
            _state.update { it.copy(error = "That doesn't look like a link. Paste a full URL starting with https://", errorNeedsSetup = false) }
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
                _state.update { it.copy(loading = false, info = null, error = e.message, errorNeedsSetup = e.needsSetup) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, info = null, error = "Something went wrong: ${e.message}", errorNeedsSetup = false) }
            }
        }
    }

    fun setQuality(q: String) {
        if (q == _state.value.quality) return
        _state.update { it.copy(quality = q) }
        c.settings.update { it.copy(quality = q) }
        val info = _state.value.info ?: return
        // Variants are already known locally; only server results need a new request.
        if (info.supportsQuality && info.items.none { it.variants.isNotEmpty() }) fetch()
    }

    fun toggle(i: Int) = _state.update {
        it.copy(selected = if (i in it.selected) it.selected - i else it.selected + i)
    }

    fun preview(i: Int) = _state.update { it.copy(previewIndex = i) }

    fun clear() {
        job?.cancel()
        _state.update { HomeState(quality = it.quality) }
    }

    /** Queues the selected items. Returns how many were queued. */
    fun download(): Int {
        val s = _state.value
        val info = s.info ?: return 0
        s.selected.sorted().forEach { c.downloader.enqueue(info, info.items[it].forQuality(s.quality), it) }
        return s.selected.size
    }

    fun cancel(id: String) = c.downloader.cancel(id)
    fun dismiss(id: String) = c.downloader.dismiss(id)
}
