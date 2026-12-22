package com.example.video

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.CaptionSegment
import com.example.data.CaptionStyle
import com.example.data.ExportResolution
import com.example.data.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "VideoExporter"

data class ExportOutput(
    val cacheFile: File,
    val galleryUri: Uri?,
    val shareUri: Uri,
    val resolution: ExportResolution
)

@OptIn(UnstableApi::class)
class VideoExporter(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var activeRenderer: CaptionBitmapRenderer? = null
    private var progressRunnable: Runnable? = null

    fun startExport(
        videoUri: Uri,
        metadata: VideoMetadata,
        segments: List<CaptionSegment>,
        style: CaptionStyle,
        resolution: ExportResolution,
        onProgress: (Float) -> Unit,
        onSuccess: (ExportOutput) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            try {
                cancelInternal()

                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                exportDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

                val safeTitle = metadata.displayName
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .take(24)
                    .ifBlank { "video" }
                val outputFile = File(exportDir, "SubSpark_${safeTitle}_${System.currentTimeMillis()}.mp4")

                val (targetW, targetH) = computeTargetDimensions(metadata, resolution)
                val renderer = CaptionBitmapRenderer(context, style, targetW, targetH)
                activeRenderer = renderer

                val sortedSegments = segments.sortedBy { it.startMs }
                val overlaySettings = OverlaySettings.Builder()
                    .setBackgroundFrameAnchor(0f, style.position.frameAnchorY)
                    .setOverlayFrameAnchor(0f, 0f)
                    .build()

                val captionOverlay = object : BitmapOverlay() {
                    override fun getBitmap(presentationTimeUs: Long): Bitmap {
                        val timeMs = presentationTimeUs / 1000L
                        val activeSegment = sortedSegments.firstOrNull {
                            timeMs in it.startMs..it.endMs
                        }
                        return renderer.renderForSegment(activeSegment, timeMs)
                    }

                    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                        return overlaySettings
                    }
                }

                val overlays: List<TextureOverlay> = listOf(captionOverlay)
                val videoEffects = listOf(
                    Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT),
                    OverlayEffect(overlays)
                )

                val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(videoUri))
                    .setEffects(Effects(emptyList(), videoEffects))
                    .build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            stopProgressPolling()
                            renderer.release()
                            activeRenderer = null
                            activeTransformer = null
                            onProgress(1f)

                            val shareUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                outputFile
                            )
                            onSuccess(
                                ExportOutput(
                                    cacheFile = outputFile,
                                    galleryUri = null,
                                    shareUri = shareUri,
                                    resolution = resolution
                                )
                            )
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            Log.e(TAG, "Video export failed", exportException)
                            stopProgressPolling()
                            renderer.release()
                            activeRenderer = null
                            activeTransformer = null
                            onError(
                                exportException.localizedMessage
                                    ?: "Video export failed on this device."
                            )
                        }
                    })
                    .build()

                activeTransformer = transformer
                transformer.start(editedMediaItem, outputFile.absolutePath)
                startProgressPolling(transformer, onProgress)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start export pipeline", e)
                stopProgressPolling()
                activeRenderer?.release()
                activeRenderer = null
                activeTransformer = null
                onError(e.localizedMessage ?: "Could not start video export.")
            }
        }
    }

    fun cancel() {
        mainHandler.post {
            cancelInternal()
        }
    }

    private fun cancelInternal() {
        stopProgressPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        activeRenderer?.release()
        activeRenderer = null
    }

    private fun startProgressPolling(transformer: Transformer, onProgress: (Float) -> Unit) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                }
                if (activeTransformer != null) {
                    mainHandler.postDelayed(this, 150L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 150L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun computeTargetDimensions(
        metadata: VideoMetadata,
        resolution: ExportResolution
    ): Pair<Int, Int> {
        val shortSide = resolution.shortSidePx
        val aspect = metadata.aspectRatio
        val (w, h) = if (metadata.isPortrait) {
            shortSide to (shortSide / aspect).toInt()
        } else {
            (shortSide * aspect).toInt() to shortSide
        }
        val evenW = (w / 2) * 2
        val evenH = (h / 2) * 2
        return evenW.coerceAtLeast(320) to evenH.coerceAtLeast(320)
    }

    companion object {
        suspend fun saveVideoToGallery(context: Context, sourceFile: File, displayTitle: String): Uri =
            withContext(Dispatchers.IO) {
                val fileName = "SubSpark_${displayTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)}_${System.currentTimeMillis()}.mp4"
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SubSpark")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }

                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry for exported video.")

                try {
                    resolver.openOutputStream(uri)?.use { output ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    } ?: throw IllegalStateException("Could not open output stream for gallery video.")

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val done = ContentValues().apply {
                            put(MediaStore.Video.Media.IS_PENDING, 0)
                        }
                        resolver.update(uri, done, null, null)
                    }
                    uri
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            }

        fun buildShareIntent(shareUri: Uri): Intent {
            return Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
