package com.zuno.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/** BROWSER: X and TikTok links, which Home opens one after another in ZUNO's browser. */
enum class BatchStatus { WAITING, FETCHING, BROWSER, QUEUED, FAILED }

/** One link in a multi-link paste. */
data class BatchItem(
    val url: String, val platform: Platform, val status: BatchStatus = BatchStatus.WAITING, val message: String? = null,
    val browserUrl: String? = null,
)

data class BatchState(val items: List<BatchItem> = emptyList(), val running: Boolean = false) {
    /** Still something to do, including links waiting for the browser. */
    val busy get() = running || items.any { it.status == BatchStatus.BROWSER }
}

/**
 * Queue mode: fetches each pasted link in turn and queues everything it finds. It runs in the
 * app-wide scope, not the screen's, and keeps the download service in the foreground while it
 * works, so leaving ZUNO doesn't stop it. Links that fail are listed with the reason.
 */
class BatchQueue(
    private val extractor: Extractor,
    private val downloader: Downloader,
    private val scope: CoroutineScope,
    private val keepAlive: () -> Unit,
) {
    private val _state = MutableStateFlow(BatchState())
    val state: StateFlow<BatchState> = _state.asStateFlow()
    private var job: Job? = null
    private var quality = ""

    fun start(links: List<String>, quality: String) {
        job?.cancel()
        this.quality = quality
        _state.value = BatchState(links.map { BatchItem(it, Platform.detect(it)) }, running = true)
        keepAlive()
        job = scope.launch {
            try {
                links.forEachIndexed { i, url ->
                    set(i) { it.copy(status = BatchStatus.FETCHING) }
                    try {
                        val info = extractor.resolve(url, quality)
                        val done = queue(info)
                        set(i) { it.copy(status = BatchStatus.QUEUED, message = done) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val page = (e as? ExtractException)?.browserUrl
                        set(i) {
                            if (page != null) it.copy(status = BatchStatus.BROWSER, browserUrl = page)
                            else it.copy(status = BatchStatus.FAILED, message = describeError(e))
                        }
                    }
                }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    private fun queue(info: MediaInfo): String {
        info.items.forEachIndexed { n, item -> downloader.enqueue(info, item.forQuality(quality), n) }
        return if (info.items.size == 1) "Queued" else "${info.items.size} items queued"
    }

    /** ZUNO's browser loaded the post behind [url]; see [Extractor.fromBrowser]. */
    fun onBrowserResult(url: String, detail: String, cookieHeader: String?, userAgent: String) {
        if (_state.value.items.none { it.url == url && it.status == BatchStatus.BROWSER }) return
        try {
            val done = queue(extractor.fromBrowser(url, JSONObject(detail), cookieHeader, userAgent))
            set(url) { it.copy(status = BatchStatus.QUEUED, message = done) }
        } catch (e: Exception) {
            onBrowserError(url, (e as? ExtractException)?.message ?: "Couldn't read this post.")
        }
    }

    fun onBrowserError(url: String, message: String) = set(url) { it.copy(status = BatchStatus.FAILED, message = message) }

    /** The person closed the browser: leave the rest for later instead of opening it again. */
    fun skipBrowser() = _state.update { s ->
        s.copy(items = s.items.map { if (it.status == BatchStatus.BROWSER) it.copy(status = BatchStatus.FAILED, message = "Skipped. Tap Open to try it.") else it })
    }

    /** Stops fetching. Links that weren't reached stay listed, so they can still be opened. */
    fun stop() {
        job?.cancel()
        _state.update { s ->
            s.copy(running = false, items = s.items.map {
                if (it.status == BatchStatus.QUEUED || it.status == BatchStatus.FAILED) it
                else it.copy(status = BatchStatus.FAILED, message = "Cancelled")
            })
        }
    }

    private fun set(url: String, f: (BatchItem) -> BatchItem) =
        _state.update { s -> s.copy(items = s.items.map { if (it.url == url) f(it) else it }) }

    /** Takes one link off the list, for when it's opened on its own instead. */
    fun remove(url: String) {
        if (!_state.value.running) _state.update { s -> s.copy(items = s.items.filterNot { it.url == url }) }
    }

    fun clear() {
        job?.cancel()
        _state.value = BatchState()
    }

    private fun set(i: Int, f: (BatchItem) -> BatchItem) =
        _state.update { s -> s.copy(items = s.items.mapIndexed { n, b -> if (n == i) f(b) else b }) }
}
