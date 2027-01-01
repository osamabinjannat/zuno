package com.zuno.app.data

import android.net.Uri

enum class MediaType(val label: String) { VIDEO("Video"), IMAGE("Photo"), AUDIO("Audio") }

data class MediaItem(
    val url: String,
    val type: MediaType,
    val thumb: String? = null,
    val filename: String? = null,
    /** Extra HTTP headers the host requires to serve this file (Referer, session cookies). */
    val headers: Map<String, String> = emptyMap(),
    /** Alternative qualities of the same file, best first (when the source offers them). */
    val variants: List<MediaVariant> = emptyList(),
) {
    /** The variant matching a quality key ("best", "1080", …): best one at or below it, else the smallest. */
    fun variantFor(quality: String): MediaVariant? {
        if (variants.isEmpty()) return null
        if (quality == "best") return variants.first()
        val target = quality.toIntOrNull() ?: return variants.first()
        return variants.filter { it.height in 1..target }.maxByOrNull { it.height } ?: variants.minByOrNull { it.height }
    }

    fun forQuality(quality: String): MediaItem = variantFor(quality)?.let { copy(url = it.url) } ?: this
}

data class MediaVariant(val label: String, val url: String, val height: Int)


data class MediaInfo(
    val sourceUrl: String,
    val platform: Platform,
    val title: String?,
    val thumbnail: String?,
    val items: List<MediaItem>,
    val supportsQuality: Boolean,
    val via: String,
)

/**
 * @param needsSetup the user can fix this by configuring a media server.
 * @param definitive retrying another source won't help (private, deleted, age-restricted…).
 */
class ExtractException(
    message: String,
    val needsSetup: Boolean = false,
    val definitive: Boolean = false,
    /** The post is known to be a video: never fall back to its cover picture. */
    val knownVideo: Boolean = false,
    /** The site wants a real browser: opening this page in ZUNO's browser may get the post. */
    val browserUrl: String? = null,
) : Exception(message)

data class DownloadRecord(
    val id: String,
    val sourceUrl: String,
    val platform: Platform,
    val title: String,
    val mediaUri: String,
    val mime: String,
    val size: Long,
    val createdAt: Long,
) {
    val uri: Uri get() = Uri.parse(mediaUri)
    val isVideo: Boolean get() = mime.startsWith("video")
    val isAudio: Boolean get() = mime.startsWith("audio")
    /** Video or audio: opens in the player rather than as an image. */
    val isPlayable: Boolean get() = isVideo || isAudio
}

enum class TaskState { QUEUED, RUNNING, DONE, FAILED, CANCELLED }

data class DownloadTask(
    val id: String,
    val title: String,
    val platform: Platform,
    val type: MediaType,
    val thumb: String?,
    val bytes: Long = 0,
    val total: Long = -1,
    val state: TaskState = TaskState.QUEUED,
    val error: String? = null,
    val resultUri: Uri? = null,
    val mime: String? = null,
    /** A short status shown instead of the byte count, e.g. "Extracting audio…". */
    val note: String? = null,
    /** The post it came from, and whether a failure is worth telling ZUNO's developers about. */
    val sourceUrl: String = "",
    val canReport: Boolean = false,
) {
    val progress: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else -1f
    val active: Boolean get() = state == TaskState.QUEUED || state == TaskState.RUNNING
}

val QUALITIES = listOf("best" to "Best", "1080" to "1080p", "720" to "720p", "480" to "480p", "360" to "360p")
