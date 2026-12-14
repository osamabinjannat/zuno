package com.zuno.app.data

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Copies the sound track out of an MP4 video into an M4A audio file. The audio is copied as is,
 * not re-encoded, so it's fast, lossless and needs no extra libraries.
 */
object AudioExtractor {

    /**
     * Reads only the start of a remote video to see whether its sound can be saved, so a whole
     * video isn't downloaded for nothing. Returns a reason it can't, or null when it can (or when
     * the check itself couldn't run, in which case the normal download decides).
     */
    fun probe(url: String, headers: Map<String, String>): String? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(url, headers)
            val mimes = (0 until extractor.trackCount).mapNotNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
            val audio = mimes.filter { it.startsWith("audio/") }
            when {
                mimes.isEmpty() -> null
                audio.isEmpty() -> "This video has no sound"
                MediaFormat.MIMETYPE_AUDIO_AAC !in audio -> "This video's sound format can't be saved as audio only"
                else -> null
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun extract(video: File, output: File) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(video.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("This video has no sound")
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime != MediaFormat.MIMETYPE_AUDIO_AAC) {
                throw IOException("This video's sound format can't be saved as audio only")
            }
            extractor.selectTrack(track)

            val muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started = false
            try {
                val dst = muxer.addTrack(format)
                muxer.start()
                started = true
                val maxInput = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
                val buffer = ByteBuffer.allocate(maxOf(maxInput, 256 * 1024))
                val info = MediaCodec.BufferInfo()
                var samples = 0
                while (true) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = extractor.sampleTime
                    info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(dst, buffer, info)
                    samples++
                    extractor.advance()
                }
                if (samples == 0) throw IOException("This video has no sound")
                muxer.stop()
            } finally {
                if (!started) output.delete()
                runCatching { muxer.release() }
            }
        } finally {
            extractor.release()
        }
    }
}
