package com.zuno.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BatchStatus { WAITING, FETCHING, QUEUED, FAILED }

/** One link in a multi-link paste. */
data class BatchItem(val url: String, val platform: Platform, val status: BatchStatus = BatchStatus.WAITING, val message: String? = null)

data class BatchState(val items: List<BatchItem> = emptyList(), val running: Boolean = false)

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

    fun start(links: List<String>, quality: String) {
        job?.cancel()
        _state.value = BatchState(links.map { BatchItem(it, Platform.detect(it)) }, running = true)
        keepAlive()
        job = scope.launch {
            try {
                links.forEachIndexed { i, url ->
                    set(i) { it.copy(status = BatchStatus.FETCHING) }
                    try {
                        val info = extractor.resolve(url, quality)
                        info.items.forEachIndexed { n, item -> downloader.enqueue(info, item.forQuality(quality), n) }
                        val count = info.items.size
                        set(i) { it.copy(status = BatchStatus.QUEUED, message = if (count == 1) "Queued" else "$count items queued") }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        set(i) { it.copy(status = BatchStatus.FAILED, message = if ((e as? ExtractException)?.browserUrl != null) "Opens in ZUNO's browser. Tap Open." else describeError(e)) }
                    }
                }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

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
