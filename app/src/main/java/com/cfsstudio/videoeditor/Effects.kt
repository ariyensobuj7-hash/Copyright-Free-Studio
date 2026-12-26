@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.cfsstudio.videoeditor

import android.graphics.Color
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import com.google.common.collect.ImmutableList

fun fadeEffect(lengthMs: Long?): RgbMatrix = object : RgbMatrix {
    var start: Long? = null
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
        val begin = start ?: presentationTimeUs.also { start = it }
        val passed = (presentationTimeUs - begin) / 1000f
        var level = passed / 400f
        if (lengthMs != null) level = minOf(level, (lengthMs - passed) / 400f)
        val v = level.coerceIn(0f, 1f)
        return floatArrayOf(v, 0f, 0f, 0f, 0f, v, 0f, 0f, 0f, 0f, v, 0f, 0f, 0f, 0f, 1f)
    }
}

fun subtitleEffect(source: String, height: Int, offsetMs: Long): OverlayEffect {
    val pattern = Regex("""^\s*([\d.]+)\s*-\s*([\d.]+)\s+(.+)$""")
    val lines = source.lines().mapNotNull { pattern.find(it) }.mapNotNull {
        val (from, to, words) = it.destructured
        val a = from.toFloatOrNull()
        val b = to.toFloatOrNull()
        if (a == null || b == null) null else Triple(a, b, words)
    }
    val overlay = object : TextOverlay() {
        var start: Long? = null
        override fun getText(presentationTimeUs: Long): SpannableString {
            val begin = start ?: presentationTimeUs.also { start = it }
            val seconds = (offsetMs * 1000 + presentationTimeUs - begin) / 1_000_000f
            val words = lines.firstOrNull { seconds >= it.first && seconds < it.second }?.third ?: " "
            val padding = "\n".repeat(9)
            val text = SpannableString(padding + words)
            text.setSpan(AbsoluteSizeSpan(height / 18), 0, text.length, 0)
            text.setSpan(ForegroundColorSpan(Color.WHITE), 0, text.length, 0)
            if (words.isNotBlank()) text.setSpan(BackgroundColorSpan(Color.BLACK), padding.length, text.length, 0)
            return text
        }
    }
    return OverlayEffect(ImmutableList.of<TextureOverlay>(overlay))
}
