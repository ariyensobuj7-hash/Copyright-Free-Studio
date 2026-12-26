@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.cfsstudio.videoeditor

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.EncoderUtil
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.verticalScroll
import androidx.media3.effect.Presentation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Info(val width: Int, val height: Int, val durationMs: Long)

private fun readInfo(context: android.content.Context, uri: Uri): Info? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        fun num(k: Int) = r.extractMetadata(k)?.toLongOrNull() ?: 0L
        val w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
        val h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        val turned = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L
        val d = num(MediaMetadataRetriever.METADATA_KEY_DURATION)
        if (w <= 0 || h <= 0 || d <= 0) null
        else Info(if (turned) h else w, if (turned) w else h, d)
    } catch (e: Exception) {
        null
    } finally {
        r.release()
    }
}

fun readFps(context: android.content.Context, uri: Uri): Int {
    val extractor = android.media.MediaExtractor()
    return try {
        extractor.setDataSource(context, uri, null)
        (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            .first { it.getString("mime")!!.startsWith("video/") }
            .getInteger("frame-rate")
    } catch (e: Exception) {
        0
    } finally {
        extractor.release()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(uri: Uri, saved: org.json.JSONObject? = null) {
    val context = LocalContext.current
    val info = remember { readInfo(context, uri) }
    if (info == null) {
        Text("This video format is not supported.")
        return
    }
    var range by remember { mutableStateOf(0f..info.durationMs.toFloat()) }
    var speed by remember { mutableFloatStateOf(1f) }
    var rotation by remember { mutableIntStateOf(0) }
    val defaults = remember { context.getSharedPreferences("settings", 0) }
    var resolution by remember { mutableStateOf(defaults.getInt("res", 0).takeIf { it > 0 }) }
    var hevc by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Transformer?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(1f) }
    var fps by remember { mutableStateOf(defaults.getInt("fps", 0).takeIf { it > 0 }) }
    var mbps by remember { mutableStateOf(defaults.getInt("mbps", 0).takeIf { it > 0 }) }
    var ratio by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val sourceFps = remember { readFps(context, uri) }
    var music by remember { mutableStateOf<Uri?>(null) }
    val addMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { music = it }
    if (fps != null && fps!! >= sourceFps) fps = null
    var message by remember { mutableStateOf("") }
    var mute by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("None") }
    var flip by remember { mutableStateOf(false) }
    var fade by remember { mutableStateOf(false) }
    var sticker by remember { mutableStateOf("") }
    var fx by remember { mutableStateOf("None") }
    var kbps by remember { mutableIntStateOf(128) }
    var subtitles by remember { mutableStateOf("") }
    var cuts by remember { mutableStateOf(listOf<Long>()) }
    var removed by remember { mutableStateOf(setOf<Long>()) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var second by remember { mutableStateOf<Uri?>(null) }
    val addClip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) {
            if (readInfo(context, it) != null) second = it else message = "Unsupported video"
        }
    }

    val player = remember { ExoPlayer.Builder(context).build().apply { setVideoEffects(emptyList()) } }
    DisposableEffect(Unit) {
        onDispose { job?.cancel(); player.release() }
    }
    val view = LocalView.current
    DisposableEffect(job) {
        view.keepScreenOn = job != null
        onDispose { view.keepScreenOn = false }
    }
    fun segments(): List<Pair<Long, Long>> {
        val inside = cuts.filter { it > range.start + 300 && it < range.endInclusive - 300 }.distinct().sorted()
        return (listOf(range.start.toLong()) + inside + range.endInclusive.toLong()).zipWithNext()
    }
    fun kept() = segments().filter { it.first !in removed }.ifEmpty { segments() }
    fun clips() = kept().map { (from, to) ->
        MediaItem.Builder().setUri(uri).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).setEndPositionMs(to).build()
        ).build()
    }
    fun playhead() = (kept().getOrNull(player.currentMediaItemIndex)?.first ?: range.start.toLong()) +
        player.currentPosition
    fun reload() {
        player.setMediaItems(clips())
        player.prepare()
    }
    LaunchedEffect(Unit) { reload() }
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(mute) { player.volume = if (mute) 0f else minOf(volume, 1f) }
    LaunchedEffect(volume) { player.volume = if (mute) 0f else minOf(volume, 1f) }
    LaunchedEffect(job) {
        val holder = ProgressHolder()
        while (job != null) {
            if (job?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress = holder.progress
            delay(300)
        }
    }

    fun snapshot(): org.json.JSONObject {
        return org.json.JSONObject()
            .put("uri", uri.toString()).put("start", range.start.toDouble()).put("end", range.endInclusive.toDouble())
            .put("speed", speed.toDouble()).put("volume", volume.toDouble()).put("rotation", rotation)
            .put("res", resolution ?: 0).put("fps", fps ?: 0).put("mbps", mbps ?: 0)
            .put("hevc", hevc).put("mute", mute).put("filter", filter).put("flip", flip).put("fade", fade).put("sticker", sticker).put("fx", fx).put("kbps", kbps).put("subs", subtitles)
            .put("cuts", cuts.joinToString(",")).put("removed", removed.joinToString(","))
            .put("bright", brightness.toDouble()).put("contrast", contrast.toDouble()).put("sat", saturation.toDouble()).put("caption", caption)
            .put("second", second?.toString() ?: "").put("music", music?.toString() ?: "")
            .put("ratio", ratio?.let { "${it.first}:${it.second}" } ?: "")
    }
    fun restore(p: org.json.JSONObject) {
            range = p.getDouble("start").toFloat()..p.getDouble("end").toFloat()
            speed = p.getDouble("speed").toFloat()
            volume = p.getDouble("volume").toFloat()
            rotation = p.getInt("rotation")
            resolution = p.optInt("res").takeIf { it > 0 }
            fps = p.optInt("fps").takeIf { it > 0 }
            mbps = p.optInt("mbps").takeIf { it > 0 }
            hevc = p.getBoolean("hevc")
            mute = p.getBoolean("mute")
            filter = p.optString("filter", "None")
            flip = p.optBoolean("flip")
            fade = p.optBoolean("fade")
            sticker = p.optString("sticker")
            fx = p.optString("fx", "None")
            kbps = p.optInt("kbps", 128)
            subtitles = p.optString("subs")
            cuts = p.optString("cuts").split(",").mapNotNull { it.toLongOrNull() }
            removed = p.optString("removed").split(",").mapNotNull { it.toLongOrNull() }.toSet()
            brightness = p.optDouble("bright", 0.0).toFloat()
            contrast = p.optDouble("contrast", 0.0).toFloat()
            saturation = p.optDouble("sat", 0.0).toFloat()
            caption = p.getString("caption")
            second = p.optString("second").takeIf { it.isNotEmpty() }?.let(Uri::parse)
            music = p.optString("music").takeIf { it.isNotEmpty() }?.let(Uri::parse)
            ratio = p.optString("ratio").takeIf { it.isNotEmpty() }?.split(":")
                ?.let { it[0].toInt() to it[1].toInt() }
            reload()
    }
    val history = remember { mutableStateListOf<String>() }
    var position by remember { mutableIntStateOf(-1) }
    fun commit() {
        val now = snapshot().toString()
        if (history.getOrNull(position) == now) return
        while (history.size > position + 1) history.removeAt(history.lastIndex)
        history.add(now)
        position++
    }
    fun step(by: Int) {
        commit()
        val next = position + by
        if (next in history.indices) {
            position = next
            restore(org.json.JSONObject(history[next]))
        }
    }
    val current = snapshot().toString()
    LaunchedEffect(current) {
        delay(700)
        commit()
    }
    LaunchedEffect(Unit) { saved?.let { restore(it) } }

    var tab by remember { mutableIntStateOf(0) }
    var original by remember { mutableStateOf(false) }
    val sideways = rotation % 180 != 0
    val outW = if (sideways) info.height else info.width
    val outH = if (sideways) info.width else info.height
    LaunchedEffect(rotation, flip, filter, brightness, contrast, saturation, ratio, caption, sticker, fx, original) {
        delay(150)
        val effects = mutableListOf<androidx.media3.common.Effect>()
        if (!original) {
            effects += lookEffects(rotation, flip, filter, brightness, contrast, saturation)
            effects += motionEffects(fx)
            ratio?.let {
                effects += Presentation.createForAspectRatio(
                    it.first.toFloat() / it.second, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
            }
            if (caption.isNotBlank()) effects += textEffect(caption, outH)
            if (sticker.isNotEmpty()) effects += stickerEffect(sticker, outH)
        }
        player.setVideoEffects(effects)
        player.seekTo(player.currentPosition)
        if (fx != "None" && !original && job == null) player.play()
    }
    Column(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player } },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
        Timeline(uri, info.durationMs)
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { step(-1) }, enabled = job == null) { Text("Undo") }
            TextButton(onClick = { step(1) }, enabled = job == null && position < history.lastIndex) { Text("Redo") }
            TextButton(onClick = {
                listOfNotNull(uri, second, music).filter { it.scheme == "content" }.forEach {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                context.getSharedPreferences("projects", 0).edit()
                    .putString(uri.toString(), snapshot().toString()).apply()
                message = "Project saved"
            }) { Text("Save") }
            FilterChip(selected = original, onClick = { original = !original }, label = { Text("Original") })
        }
        Text(message, Modifier.padding(horizontal = 16.dp))
        key(tab) {
            Column(
                Modifier.fillMaxWidth().height(250.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (tab) {
                    0 -> {
                        Text("Trim: %.1f s to %.1f s".format(range.start / 1000, range.endInclusive / 1000))
                        RangeSlider(
                            value = range,
                            onValueChange = { if (it.endInclusive - it.start >= 500f) range = it },
                            onValueChangeFinished = { reload() },
                            valueRange = 0f..info.durationMs.toFloat(),
                            enabled = job == null
                        )
                        FilledTonalButton(onClick = { cuts = cuts + playhead(); reload() }, enabled = job == null) {
                            Text("✂ Split at current position")
                        }
                        val parts = segments()
                        if (parts.size > 1) {
                            Text("Tap a part to remove or keep it")
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                parts.forEachIndexed { i, (from, to) ->
                                    FilterChip(
                                        selected = from !in removed,
                                        onClick = {
                                            if (from in removed) removed = removed - from
                                            else if (kept().size > 1) removed = removed + from
                                            reload()
                                        },
                                        label = { Text("Part ${i + 1}: %.1f-%.1f s".format(from / 1000f, to / 1000f)) }
                                    )
                                }
                            }
                            TextButton(onClick = { cuts = emptyList(); removed = emptySet(); reload() }) { Text("Clear splits") }
                        }
                        FilterChip(selected = fade, onClick = { fade = !fade },
                            label = { Text("Fade transition between parts (seen in export)") })
                        Choices("Speed", listOf(0.5f, 1f, 1.5f, 2f), speed, { "${it}x" }) { speed = it }
                        Choices("Rotate left", listOf(0, 90, 180, 270), rotation, { "$it°" }) { rotation = it }
                        FilterChip(selected = flip, onClick = { flip = !flip }, label = { Text("Flip (mirror)") })
                        Choices("Crop (center)", listOf(null, 1 to 1, 16 to 9, 9 to 16, 4 to 5), ratio,
                            { if (it == null) "None" else "${it.first}:${it.second}" }) { ratio = it }
                        FilledTonalButton(onClick = { if (second == null) addClip.launch(arrayOf("video/*")) else second = null }) {
                            Text(if (second == null) "Merge: add a second video" else "Remove second video")
                        }
                    }
                    1 -> {
                        Choices("✨ Video effects (moving)", effectNames, fx, { it }) { fx = it }
                        Choices("Filter", listOf("None", "Black & white", "Warm", "Cool", "Vivid", "Bright", "Contrast", "Invert"),
                            filter, { it }) { filter = it }
                        Text("Brightness")
                        Slider(brightness, { brightness = it }, valueRange = -0.5f..0.5f)
                        Text("Contrast")
                        Slider(contrast, { contrast = it }, valueRange = -0.5f..0.5f)
                        Text("Saturation")
                        Slider(saturation, { saturation = it }, valueRange = -100f..100f)
                        FilledTonalButton(onClick = { filter = "None"; brightness = 0f; contrast = 0f; saturation = 0f }) {
                            Text("Reset color")
                        }
                    }
                    2 -> {
                        Choices("Sticker", listOf("", "🔥", "❤️", "⭐", "😂", "🎉", "👍", "😎", "👑", "💯", "🎵", "✨", "🌹", "🚀"), sticker,
                            { if (it.isEmpty()) "None" else it }) { sticker = it }
                        OutlinedTextField(caption, { caption = it }, Modifier.fillMaxWidth(), label = { Text("Text on video") })
                        OutlinedTextField(subtitles, { subtitles = it }, Modifier.fillMaxWidth(), minLines = 3,
                            label = { Text("Subtitles (English), one per line") },
                            placeholder = { Text("1-4 Hello everyone") })
                        Text("Format: start-end text, in seconds of the exported video. Seen in export.")
                        FilledTonalButton(onClick = {
                            val at = playhead()
                            scope.launch { message = saveFrame(context, uri, at) }
                        }) { Text("Save current frame as photo") }
                    }
                    3 -> {
                        FilterChip(selected = mute, onClick = { mute = !mute }, label = { Text("Mute video sound") })
                        Text("Volume: ${(volume * 100).toInt()}%")
                        Slider(volume, { volume = it }, valueRange = 0f..2f, enabled = !mute)
                        FilledTonalButton(onClick = { if (music == null) addMusic.launch(arrayOf("audio/*")) else music = null }) {
                            Text(if (music == null) "Add music you own or licensed" else "Remove music")
                        }
                        Text("Added music is heard in the exported video.")
                        Choices("Audio quality", listOf(96, 128, 192, 256), kbps, { "$it kbps" }) { kbps = it }
                    }
                    else -> {
                        Text("Your video: ${info.width}x${info.height}, $sourceFps FPS. Saved as an MP4 file.")
                        val sizes = listOf<Int?>(null) + listOf(480, 720, 1080, 1440, 2160).filter { it <= minOf(outW, outH) }
                        if (resolution !in sizes) resolution = null
                        Choices("Resolution", sizes, resolution, { if (it == null) "Original" else resName(it) }) { resolution = it }
                        Text("Frame rate", color = MaterialTheme.colorScheme.primary)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf<Int?>(null, 24, 30, 60, 90, 120).forEach {
                                FilterChip(
                                    selected = fps == it, onClick = { fps = it },
                                    enabled = it == null || it < sourceFps,
                                    label = { Text(if (it == null) "Original" else "$it FPS") }
                                )
                            }
                        }
                        Text("Grey rates are not below your video's $sourceFps FPS. Original keeps $sourceFps FPS.")
                        val rates = listOf(null to "Auto", 4 to "Standard", 8 to "High", 16 to "Very High", 35 to "Maximum")
                        Choices("Quality (video bitrate)", rates.map { it.first }, mbps,
                            { v -> rates.first { it.first == v }.second + if (v == null) "" else " $v Mbps" }) { mbps = it }
                        val canHevc = remember { EncoderUtil.getSupportedEncoders(MimeTypes.VIDEO_H265).isNotEmpty() }
                        Choices("Codec", if (canHevc) listOf(false, true) else listOf(false), hevc,
                            { if (it) "H.265" else "H.264" }) { hevc = it }
                        mbps?.let {
                            val secondMs = second?.let { u -> readInfo(context, u)?.durationMs } ?: 0L
                            val seconds = (kept().sumOf { p -> p.second - p.first } + secondMs) / 1000f / speed
                            Text("Estimated size: about %.0f MB".format((it * 1_000_000 + kbps * 1000) * seconds / 8 / 1_000_000))
                        }
                        Text("Stay on this screen until export finishes.")
                    }
                }
            }
        }
        if (job == null) {
            Button(onClick = {
                player.pause()
                progress = 0
                message = ""
                val target = resolution?.let { if (outH > outW) it * outH / outW / 2 * 2 else it }
                var h = target ?: outH
                var w = outW * h / outH
                ratio?.let { (x, y) ->
                    val short = resolution ?: minOf(outW, outH)
                    w = if (x >= y) short * x / y else short
                    h = if (x >= y) short else short * y / x
                    if (resolution == null && (w > outW || h > outH)) {
                        w = minOf(outW, outH * x / y)
                        h = w * y / x
                    }
                }
                val items = clips() + listOfNotNull(second?.let { MediaItem.fromUri(it) })
                job = export(context, items, speed, rotation, w / 2 * 2, h / 2 * 2, hevc, mute, filter, flip, caption,
                    volume, fps, mbps, ratio != null, music, brightness, contrast, saturation,
                    fade, subtitles, sticker, kbps, fx) {
                    job = null
                    message = it
                }
            }, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Export: ${resolution?.let { resName(it) } ?: "Original"}, ${fps?.let { "$it FPS" } ?: "original FPS"}")
            }
        } else {
            ExportProgress(progress) { job?.cancel(); job = null; message = "Export cancelled" }
        }
        if (message.startsWith("Saved")) ExportDone { message = "" }
        TabRow(selectedTabIndex = tab) {
            listOf(tr("Edit", "এডিট"), tr("Effects", "ইফেক্ট"), tr("Text", "লেখা"), tr("Audio", "অডিও"), tr("Export", "সেভ")).forEachIndexed { i, name ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(name, maxLines = 1) },
                    icon = { Text(listOf("✂️", "🎨", "🔤", "🎵", "🚀")[i]) })
            }
        }
    }
}

@Composable
fun <T> Choices(title: String, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach {
            FilterChip(selected = it == selected, onClick = { onPick(it) }, label = { Text(label(it)) })
        }
    }
}

fun resName(p: Int) = when (p) {
    720 -> "720p HD"
    1080 -> "1080p Full HD"
    1440 -> "2K"
    2160 -> "4K"
    else -> "${p}p"
}
