@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.cfsstudio.videoeditor

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Scales 16-bit PCM audio by a fixed factor (export volume). */
class VolumeAudioProcessor(private val factor: Float) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        while (input.remaining() >= 2) {
            val sample = input.short.toInt()
            val scaled = (sample * factor).toInt().coerceIn(-32768, 32767)
            output.putShort(scaled.toShort())
        }
        output.flip()
    }
}

class ExportHandle internal constructor() {
    @Volatile var cancelled: Boolean = false
        private set
    internal var transformer: Transformer? = null

    fun cancel() {
        cancelled = true
        transformer?.cancel()
    }
}

object Exporter {

    fun aspectRatio(aspect: String): Float? = when (aspect) {
        "16:9" -> 16f / 9f
        "9:16" -> 9f / 16f
        "1:1" -> 1f
        "4:3" -> 4f / 3f
        "3:4" -> 3f / 4f
        "21:9" -> 21f / 9f
        else -> null
    }

    fun export(
        context: Context,
        project: Project,
        onProgress: (Int) -> Unit,
        onDone: (fileName: String, uriString: String) -> Unit,
        onError: (String) -> Unit
    ): ExportHandle {
        val handle = ExportHandle()
        val handler = Handler(Looper.getMainLooper())
        try {
            val videoEffects = mutableListOf<Effect>()
            val audioProcessors = mutableListOf<AudioProcessor>()

            // Resolution + aspect ratio
            val ratio = aspectRatio(project.aspect)
            val targetHeight = when (project.resolution) {
                "720p" -> 720
                "1080p" -> 1080
                else -> 0 // Original
            }
            when {
                ratio != null && targetHeight > 0 -> {
                    var width = (targetHeight * ratio).toInt()
                    if (width % 2 != 0) width += 1
                    videoEffects += Presentation.createForWidthAndHeight(
                        width, targetHeight, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                    )
                }
                ratio != null -> videoEffects += Presentation.createForAspectRatio(
                    ratio, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                )
                targetHeight > 0 -> videoEffects += Presentation.createForHeight(targetHeight)
            }

            // Rotation
            if (project.rotation % 360 != 0) {
                videoEffects += ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(project.rotation.toFloat())
                    .build()
            }

            // Filter presets
            when (project.filter) {
                "Grayscale" -> videoEffects += RgbFilter.createGrayscaleFilter()
                "Invert" -> videoEffects += RgbFilter.createInvertedFilter()
                "Sepia" -> {
                    videoEffects += HslAdjustment.Builder().adjustSaturation(-0.45f).build()
                    videoEffects += RgbAdjustment.Builder()
                        .setRedScale(1.12f).setGreenScale(0.92f).setBlueScale(0.68f).build()
                }
                "Warm" -> videoEffects += RgbAdjustment.Builder()
                    .setRedScale(1.12f).setGreenScale(1.0f).setBlueScale(0.82f).build()
                "Cool" -> videoEffects += RgbAdjustment.Builder()
                    .setRedScale(0.85f).setGreenScale(0.96f).setBlueScale(1.15f).build()
                "Vivid" -> {
                    videoEffects += HslAdjustment.Builder().adjustSaturation(0.4f).build()
                    videoEffects += Contrast(0.08f)
                }
            }

            // Manual adjustments
            if (project.brightness != 0f) videoEffects += Brightness(project.brightness)
            if (project.contrast != 0f) videoEffects += Contrast(project.contrast)
            if (project.saturation != 0f) {
                videoEffects += HslAdjustment.Builder()
                    .adjustSaturation(project.saturation).build()
            }

            // Text + subtitle overlays (burned into the exported video)
            val overlays = mutableListOf<TextOverlay>()
            if (project.overlayText.isNotBlank()) {
                overlays += TextOverlay.createStaticTextOverlay(
                    styledText(project.overlayText),
                    OverlaySettings.Builder()
                        .setBackgroundFrameAnchor(0f, 0.78f)
                        .setOverlayFrameAnchor(0f, 0f)
                        .build()
                )
            }
            if (project.subtitleText.isNotBlank()) {
                overlays += TextOverlay.createStaticTextOverlay(
                    styledText(project.subtitleText),
                    OverlaySettings.Builder()
                        .setBackgroundFrameAnchor(0f, -0.82f)
                        .setOverlayFrameAnchor(0f, 0f)
                        .build()
                )
            }
            if (overlays.isNotEmpty()) {
                videoEffects += OverlayEffect(ImmutableList.copyOf(overlays))
            }

            // Speed (audio + video kept in sync by Media3)
            if (project.speed != 1f && !project.muted) {
                val provider = object : SpeedProvider {
                    override fun getSpeed(timeUs: Long): Float = project.speed
                    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
                }
                val pair = Effects.createExperimentalSpeedChangingEffect(provider)
                audioProcessors += pair.first
                videoEffects += pair.second
            } else if (project.speed != 1f && project.muted) {
                val provider = object : SpeedProvider {
                    override fun getSpeed(timeUs: Long): Float = project.speed
                    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
                }
                val pair = Effects.createExperimentalSpeedChangingEffect(provider)
                videoEffects += pair.second
            }

            // Volume
            if (!project.muted && project.volume < 0.99f) {
                audioProcessors += VolumeAudioProcessor(project.volume.coerceIn(0f, 1f))
            }

            // Media item with trimming
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(project.trimStartMs.coerceAtLeast(0L))
            if (project.trimEndMs > project.trimStartMs) {
                clipping.setEndPositionMs(project.trimEndMs)
            }
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(project.uriString))
                .setClippingConfiguration(clipping.build())
                .build()

            val edited = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(project.muted)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()
            val composition = Composition.Builder(EditedMediaItemSequence(edited)).build()

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeName = project.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim()
                .ifBlank { "CFS_Video" }.replace(' ', '_')
            val fileName = "${safeName}_$stamp.mp4"
            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(outDir, fileName)
            if (outFile.exists()) outFile.delete()

            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        if (handle.cancelled) {
                            outFile.delete()
                            onError("Export cancelled")
                            return
                        }
                        Thread {
                            try {
                                val uri = copyToGallery(context, outFile, fileName)
                                outFile.delete()
                                handler.post { onProgress(100); onDone(fileName, uri) }
                            } catch (e: Exception) {
                                handler.post {
                                    onError("Export rendered but saving failed: ${e.message}")
                                }
                            }
                        }.start()
                    }

                    override fun onError(
                        composition: Composition,
                        result: ExportResult,
                        exception: ExportException
                    ) {
                        outFile.delete()
                        if (handle.cancelled) onError("Export cancelled")
                        else onError("Export failed: ${exception.message ?: exception.errorCode}")
                    }
                })
                .build()
            handle.transformer = transformer

            // Poll progress
            val holder = ProgressHolder()
            val poll = object : Runnable {
                override fun run() {
                    if (handle.cancelled) return
                    val state = try {
                        transformer.getProgress(holder)
                    } catch (e: Exception) {
                        Transformer.PROGRESS_STATE_UNAVAILABLE
                    }
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                        handler.postDelayed(this, 500)
                    } else if (state == Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY ||
                        state == Transformer.PROGRESS_STATE_NOT_STARTED
                    ) {
                        handler.postDelayed(this, 500)
                    }
                    // UNAVAILABLE / NO_TRANSFORMATION: export finished, listener reports result
                }
            }
            transformer.start(composition, outFile.absolutePath)
            handler.postDelayed(poll, 500)
        } catch (e: Exception) {
            onError("Could not start export: ${e.message}")
        }
        return handle
    }

    private fun styledText(text: String): SpannableString {
        val span = SpannableString(text)
        span.setSpan(ForegroundColorSpan(Color.WHITE), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(
            BackgroundColorSpan(Color.argb(140, 0, 0, 0)),
            0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return span
    }

    /** Copies the rendered file into Movies/CFSStudio via MediaStore. Returns its Uri string. */
    private fun copyToGallery(context: Context, file: File, fileName: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MOVIES + "/CFSStudio"
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Could not open output stream")
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri.toString()
    }
}
