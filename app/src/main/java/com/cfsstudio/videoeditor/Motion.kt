@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.cfsstudio.videoeditor

import android.graphics.Matrix
import androidx.media3.common.Effect
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.RgbMatrix
import kotlin.math.PI
import kotlin.math.sin

val effectNames = listOf("None", "Zoom", "Shake", "Heartbeat", "Slide", "Disco", "Flash", "Night glow", "Zoom intro", "Fire", "Ocean", "Old film")

private fun wave(timeUs: Long, seconds: Float) =
    sin((timeUs % (seconds * 1_000_000).toLong()) / (seconds * 1_000_000f) * 2 * PI.toFloat())

private fun move(change: (Long, Matrix) -> Unit): Effect = object : MatrixTransformation {
    override fun getMatrix(presentationTimeUs: Long) = Matrix().also { change(presentationTimeUs, it) }
}

private fun colors(rgb: (Long) -> Triple<Float, Float, Float>): Effect = object : RgbMatrix {
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
        val (r, g, b) = rgb(presentationTimeUs)
        return floatArrayOf(r, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 1f)
    }
}

fun motionEffects(name: String): List<Effect> = when (name) {
    "Zoom" -> listOf(move { t, m -> val s = 1.15f + 0.15f * wave(t, 4f); m.postScale(s, s) })
    "Shake" -> listOf(move { t, m ->
        m.postScale(1.1f, 1.1f)
        m.postTranslate(0.05f * wave(t, 0.17f), 0.04f * wave(t, 0.23f))
    })
    "Heartbeat" -> listOf(move { t, m ->
        val s = 1f + 0.12f * maxOf(0f, wave(t, 0.8f))
        m.postScale(s, s)
    })
    "Slide" -> listOf(move { t, m ->
        m.postScale(1.25f, 1.25f)
        m.postTranslate(0.2f * wave(t, 6f), 0f)
    })
    "Disco" -> listOf(colors { t ->
        Triple(1f + 0.4f * wave(t, 1.5f), 1f + 0.4f * wave(t + 500_000, 1.5f), 1f + 0.4f * wave(t + 1_000_000, 1.5f))
    })
    "Flash" -> listOf(colors { t -> val v = if (t % 1_000_000 < 100_000) 2.2f else 1f; Triple(v, v, v) })
    "Night glow" -> listOf(colors { Triple(0.6f, 0.85f, 1.35f) })
    "Zoom intro" -> {
        var start: Long? = null
        listOf(move { t, m ->
            val begin = start ?: t.also { start = it }
            val s = 1f + 0.5f * (1f - ((t - begin) / 1_500_000f).coerceIn(0f, 1f))
            m.postScale(s, s)
        })
    }
    "Fire" -> listOf(colors { t -> Triple(1.35f + 0.15f * wave(t, 0.4f), 0.95f, 0.65f) })
    "Ocean" -> listOf(colors { t -> Triple(0.7f, 1f + 0.1f * wave(t, 3f), 1.3f) })
    "Old film" -> listOf(colors { t -> val v = 1f + 0.12f * wave(t, 0.13f); Triple(1.15f * v, v, 0.75f * v) })
    else -> emptyList()
}
