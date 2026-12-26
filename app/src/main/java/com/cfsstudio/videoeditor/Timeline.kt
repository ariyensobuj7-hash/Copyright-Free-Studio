package com.cfsstudio.videoeditor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Timeline(uri: Uri, durationMs: Long) {
    val context = LocalContext.current
    val frames by produceState(emptyList<Bitmap>(), uri) {
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                (0 until 8).mapNotNull {
                    retriever.getScaledFrameAtTime(
                        durationMs * 1000 * it / 8, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160
                    )
                }
            } catch (e: Exception) {
                emptyList()
            } finally {
                retriever.release()
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp)) {
        frames.forEach {
            Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
        }
    }
}
