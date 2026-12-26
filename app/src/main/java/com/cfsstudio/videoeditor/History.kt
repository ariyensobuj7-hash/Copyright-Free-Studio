package com.cfsstudio.videoeditor

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore.Video.Media
import android.text.format.DateFormat
import android.text.format.Formatter
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

data class Saved(val uri: Uri, val details: String)

fun load(context: Context): List<Saved> {
    val columns = arrayOf(Media._ID, Media.DISPLAY_NAME, Media.WIDTH, Media.HEIGHT, Media.SIZE, Media.DATE_ADDED)
    val list = mutableListOf<Saved>()
    context.contentResolver.query(
        Media.EXTERNAL_CONTENT_URI, columns, "${Media.RELATIVE_PATH} LIKE ?",
        arrayOf("Movies/CFS Studio%"), "${Media.DATE_ADDED} DESC"
    )?.use { c ->
        while (c.moveToNext()) {
            val date = DateFormat.format("dd MMM yyyy", c.getLong(5) * 1000)
            val size = Formatter.formatFileSize(context, c.getLong(4))
            list += Saved(
                ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, c.getLong(0)),
                "${c.getString(1)}\n${c.getInt(2)}x${c.getInt(3)}, $size, $date, " +
                    "${readFps(context, ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, c.getLong(0)))} FPS"
            )
        }
    }
    return list
}

@Composable
fun History() {
    val context = LocalContext.current
    var items by remember { mutableStateOf(load(context)) }
    FilledTonalButton(onClick = { items = load(context) }) { Text("Refresh export history") }
    items.forEach { video ->
        val picture by produceState<ImageBitmap?>(null, video.uri) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.loadThumbnail(video.uri, Size(640, 360), null).asImageBitmap()
                }.getOrNull()
            }
        }
        picture?.let { Image(it, null, Modifier.fillMaxWidth().height(180.dp)) }
        Text(video.details)
        Row {
            TextButton(onClick = {
                val play = Intent(Intent.ACTION_VIEW).setDataAndType(video.uri, "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(play, "Play"))
            }) { Text("Play") }
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("video/mp4")
                    .putExtra(Intent.EXTRA_STREAM, video.uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, "Share"))
            }) { Text("Share") }
            TextButton(onClick = {
                runCatching { context.contentResolver.delete(video.uri, null, null) }
                items = load(context)
            }) { Text("Delete") }
        }
    }
}
