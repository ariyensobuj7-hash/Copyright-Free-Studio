@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.cfsstudio.videoeditor

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import com.google.common.collect.ImmutableList
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.*
import java.io.File

fun export(
    context: Context, items: List<MediaItem>, speed: Float, rotation: Int,
    width: Int, height: Int, hevc: Boolean, mute: Boolean, filter: String, flip: Boolean, caption: String,
    volume: Float, fps: Int?, mbps: Int?, crop: Boolean, music: android.net.Uri?, brightness: Float, contrast: Float, saturation: Float, fade: Boolean, subtitles: String, sticker: String, kbps: Int, fx: String, done: (String) -> Unit
): Transformer {
    fun edited(item: MediaItem, first: Boolean, offsetMs: Long, lengthMs: Long?): EditedMediaItem {
        val video = mutableListOf<Effect>()
        val audio = mutableListOf<AudioProcessor>()
        if (speed != 1f) {
            video += SpeedChangeEffect(speed)
            audio += SonicAudioProcessor().apply { setSpeed(speed) }
        }
        if (volume != 1f) {
            val mixer = ChannelMixingAudioProcessor()
            for (n in 1..2) mixer.putChannelMixingMatrix(ChannelMixingMatrix.create(n, n).scaleBy(volume))
            audio += mixer
        }
        if (fps != null) video += FrameDropEffect.createDefaultFrameDropEffect(fps.toFloat())
        video += lookEffects(if (first) rotation else 0, flip, filter, brightness, contrast, saturation)
        video += Presentation.createForWidthAndHeight(
            width, height,
            if (crop) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT
        )
        video += motionEffects(fx)
        if (caption.isNotBlank()) video += textEffect(caption, height)
        if (subtitles.isNotBlank()) video += subtitleEffect(subtitles, height, offsetMs)
        if (sticker.isNotEmpty()) video += stickerEffect(sticker, height)
        if (fade) video += fadeEffect(lengthMs)
        return EditedMediaItem.Builder(item).setRemoveAudio(mute).setEffects(Effects(audio, video)).build()
    }

    val temp = File(context.cacheDir, "cfs_${System.currentTimeMillis()}.mp4")
    val encoders = DefaultEncoderFactory.Builder(context)
    if (mbps != null) {
        encoders.setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(mbps * 1_000_000).build())
    }
    encoders.setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(kbps * 1000).build())
    val transformer = Transformer.Builder(context)
        .setEncoderFactory(encoders.build())
        .setVideoMimeType(if (hevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, result: ExportResult) {
                done(
                    try {
                        save(context, temp)
                        "Saved to Movies/CFS Studio"
                    } catch (e: Exception) {
                        "Could not save: ${e.message}"
                    } finally {
                        temp.delete()
                    }
                )
            }

            override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                temp.delete()
                done("Export failed: ${exception.errorCodeName}")
            }
        })
        .build()
    var offset = 0L
    val clips = items.map { item ->
        val cut = item.clippingConfiguration
        val length = if (cut.endPositionMs == androidx.media3.common.C.TIME_END_OF_SOURCE) null
            else ((cut.endPositionMs - cut.startPositionMs) / speed).toLong()
        val main = item.localConfiguration?.uri == items[0].localConfiguration?.uri
        edited(item, main, offset, length).also { offset += length ?: 0L }
    }
    val tracks = mutableListOf(EditedMediaItemSequence(clips))
    if (music != null) {
        val song = EditedMediaItem.Builder(MediaItem.fromUri(music)).setRemoveVideo(true).build()
        tracks += EditedMediaItemSequence(listOf(song), true)
    }
    transformer.start(Composition.Builder(tracks).build(), temp.absolutePath)
    return transformer
}

private fun save(context: Context, file: File) {
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/CFS Studio")
    }
    val resolver = context.contentResolver
    val uri = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(resolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

fun lookEffects(
    rotation: Int, flip: Boolean, filter: String, brightness: Float, contrast: Float, saturation: Float
): List<Effect> {
    val list = mutableListOf<Effect>()
    if (rotation != 0) list += ScaleAndRotateTransformation.Builder().setRotationDegrees(rotation.toFloat()).build()
    if (flip) list += ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build()
    fun tint(r: Float, b: Float) = RgbAdjustment.Builder().setRedScale(r).setBlueScale(b).build()
    when (filter) {
        "Black & white" -> list += RgbFilter.createGrayscaleFilter()
        "Invert" -> list += RgbFilter.createInvertedFilter()
        "Warm" -> list += tint(1.15f, 0.85f)
        "Cool" -> list += tint(0.85f, 1.15f)
        "Vivid" -> list += HslAdjustment.Builder().adjustSaturation(35f).build()
        "Bright" -> list += Brightness(0.12f)
        "Contrast" -> list += Contrast(0.25f)
    }
    if (brightness != 0f) list += Brightness(brightness)
    if (contrast != 0f) list += Contrast(contrast)
    if (saturation != 0f) list += HslAdjustment.Builder().adjustSaturation(saturation).build()
    return list
}

fun textEffect(caption: String, height: Int): Effect {
    val text = SpannableString(caption)
    text.setSpan(AbsoluteSizeSpan(height / 15), 0, text.length, 0)
    text.setSpan(ForegroundColorSpan(Color.WHITE), 0, text.length, 0)
    return OverlayEffect(ImmutableList.of<TextureOverlay>(TextOverlay.createStaticTextOverlay(text)))
}

fun stickerEffect(emoji: String, height: Int): Effect {
    val text = SpannableString(emoji + "\n".repeat(6))
    text.setSpan(AbsoluteSizeSpan(height / 10), 0, text.length, 0)
    return OverlayEffect(ImmutableList.of<TextureOverlay>(TextOverlay.createStaticTextOverlay(text)))
}
