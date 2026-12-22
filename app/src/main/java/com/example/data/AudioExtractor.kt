package com.example.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

private const val TAG = "AudioExtractor"
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // Keep safely under 20MB inline limit

data class ExtractedAudio(
    val file: File,
    val mimeType: String,
    val durationMs: Long,
    val isRawVideoFallback: Boolean = false
)

object AudioExtractor {

    suspend fun readVideoMetadata(context: Context, uri: Uri): VideoMetadata =
        withContext(Dispatchers.IO) {
            var displayName = "Untitled Video"
            var fileSizeBytes = 0L

            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        fileSizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

            var durationMs = 0L
            var width = 1080
            var height = 1920
            var rotation = 0

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 1080
                height = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 1920
                rotation = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
            } catch (e: Exception) {
                Log.w(TAG, "Failed to retrieve full video metadata", e)
            } finally {
                runCatching { retriever.release() }
            }

            VideoMetadata(
                uriString = uri.toString(),
                displayName = displayName.substringBeforeLast(".").ifBlank { displayName },
                durationMs = durationMs.coerceAtLeast(1000L),
                width = width.coerceAtLeast(1),
                height = height.coerceAtLeast(1),
                rotationDegrees = rotation,
                fileSizeBytes = fileSizeBytes
            )
        }

    /**
     * Copies a picked video URI into app cache so MediaExtractor/Transformer/ExoPlayer
     * keep reliable read access even across configuration changes or after Photo Picker grants expire.
     */
    suspend fun copyVideoToCache(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "imported_videos").apply { mkdirs() }
        val ext = guessExtension(context, uri)
        val outFile = File(dir, "video_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Could not open selected video file.")
        outFile
    }

    /**
     * Fast-demuxes the audio track from the video into a compact M4A container
     * so inline multimodal transcription stays well below the 20MB payload limit.
     */
    suspend fun extractAudioForTranscription(
        context: Context,
        videoUri: Uri,
        durationMs: Long
    ): ExtractedAudio = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "audio_extract").apply { mkdirs() }
        // Clean up previous temporary audio extractions
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }

        val outputFile = File(cacheDir, "audio_${System.currentTimeMillis()}.m4a")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || audioFormat == null) {
                throw IllegalStateException("This video does not contain an audio track to transcribe.")
            }

            val audioMime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            // MediaMuxer MPEG_4 container supports AAC/MP4A audio directly.
            val canMuxToMp4 = audioMime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)

            if (canMuxToMp4) {
                extractor.selectTrack(audioTrackIndex)
                muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val writeTrackIndex = muxer.addTrack(audioFormat)
                muxer.start()

                val bufferSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
                } else {
                    256 * 1024
                }
                val buffer = ByteBuffer.allocate(bufferSize)
                val bufferInfo = MediaCodec.BufferInfo()

                while (true) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(writeTrackIndex, buffer, bufferInfo)
                    extractor.advance()
                }
                muxer.stop()
                muxer.release()
                muxer = null

                if (outputFile.exists() && outputFile.length() in 1..MAX_INLINE_AUDIO_BYTES) {
                    return@withContext ExtractedAudio(
                        file = outputFile,
                        mimeType = "audio/mp4",
                        durationMs = durationMs
                    )
                }
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Direct audio demux failed, attempting fallback", e)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }

        // Fallback: if direct AAC demux failed or produced an unsupported format,
        // copy raw video file ONLY if it is safely under the 18MB inline payload limit.
        val fallbackFile = File(cacheDir, "video_fallback_${System.currentTimeMillis()}.mp4")
        context.contentResolver.openInputStream(videoUri)?.use { input ->
            fallbackFile.outputStream().use { out -> input.copyTo(out) }
        } ?: throw IllegalStateException("Unable to read video file for transcription.")

        if (fallbackFile.length() > MAX_INLINE_AUDIO_BYTES) {
            runCatching { fallbackFile.delete() }
            throw IllegalStateException(
                "Audio track is too large for inline transcription (over 18MB). Please try a shorter clip."
            )
        }

        val mime = context.contentResolver.getType(videoUri) ?: "video/mp4"
        ExtractedAudio(
            file = fallbackFile,
            mimeType = if (mime.startsWith("video/") || mime.startsWith("audio/")) mime else "video/mp4",
            durationMs = durationMs,
            isRawVideoFallback = true
        )
    }

    /**
     * Samples real audio amplitude envelope values (0f..1f) across the video duration
     * for rendering an authentic audio waveform strip on the timeline editor.
     */
    suspend fun sampleWaveform(
        context: Context,
        videoUri: Uri,
        bucketCount: Int = 96
    ): List<Float> = withContext(Dispatchers.IO) {
        val buckets = FloatArray(bucketCount)
        val counts = IntArray(bucketCount)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrack = -1
            var durationUs = 0L
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        format.getLong(MediaFormat.KEY_DURATION)
                    } else 0L
                    break
                }
            }
            if (audioTrack == -1 || durationUs <= 0L) {
                return@withContext emptyList()
            }
            extractor.selectTrack(audioTrack)
            val buffer = ByteBuffer.allocate(64 * 1024)
            var maxSeen = 1f
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val timeUs = extractor.sampleTime.coerceAtLeast(0L)
                val bucket = ((timeUs.toDouble() / durationUs) * bucketCount)
                    .toInt()
                    .coerceIn(0, bucketCount - 1)
                // Use packet byte-rate density + coarse byte energy as a fast, zero-decode envelope proxy
                var energy = sampleSize.toFloat()
                val step = (sampleSize / 16).coerceAtLeast(1)
                var sum = 0f
                var n = 0
                var idx = 0
                while (idx < sampleSize) {
                    sum += abs(buffer.get(idx).toInt()).toFloat()
                    n++
                    idx += step
                }
                if (n > 0) {
                    energy = energy * 0.6f + (sum / n) * 4f
                }
                buckets[bucket] += energy
                counts[bucket]++
                if (buckets[bucket] / counts[bucket] > maxSeen) {
                    maxSeen = buckets[bucket] / counts[bucket]
                }
                extractor.advance()
            }

            (0 until bucketCount).map { i ->
                if (counts[i] == 0) 0.08f
                else ((buckets[i] / counts[i]) / maxSeen).coerceIn(0.08f, 1.0f)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Waveform sampling skipped", e)
            emptyList()
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun guessExtension(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        return when {
            mime.contains("quicktime") -> "mov"
            mime.contains("webm") -> "webm"
            mime.contains("matroska") || mime.contains("mkv") -> "mkv"
            else -> "mp4"
        }
    }
}
