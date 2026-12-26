package com.cfsstudio.videoeditor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun open(context: Context, uri: Uri, share: Boolean) {
    val intent = if (share) Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
    else Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, if (share) "Share" else "Play"))
}

@Composable
fun RecentExports() {
    val context = LocalContext.current
    val videos = remember { load(context).take(6) }
    if (videos.isEmpty()) return
    Text("Recent exports", style = MaterialTheme.typography.titleLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        videos.forEach { video ->
            val picture by produceState<ImageBitmap?>(null, video.uri) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.loadThumbnail(video.uri, Size(480, 320), null).asImageBitmap()
                    }.getOrNull()
                }
            }
            Box(
                Modifier.size(160.dp, 104.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF17305F))
                    .clickable { open(context, video.uri, false) },
                contentAlignment = Alignment.Center
            ) {
                picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Text("▶", color = Color.White, fontSize = 28.sp)
            }
        }
    }
}

@Composable
fun ExportProgress(percent: Int, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = { TextButton(onClick = onCancel) { Text("Cancel export") } },
        title = { Text("🚀 Creating your video") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { percent / 100f }, modifier = Modifier.size(140.dp), strokeWidth = 10.dp
                    )
                    Text("$percent%", fontSize = 30.sp)
                }
                Spacer(Modifier.height(16.dp))
                Text("Please keep the app open.")
            }
        }
    )
}

@Composable
fun ExportDone(onClose: () -> Unit) {
    val context = LocalContext.current
    val latest = remember { load(context).firstOrNull() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("🎉 Video ready!") },
        text = { Text("Saved to Movies/CFS Studio.\n\n${latest?.details ?: ""}") },
        confirmButton = {
            latest?.let { video -> Button(onClick = { open(context, video.uri, false) }) { Text("▶ Play") } }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onClose) { Text("Close") }
                latest?.let { video -> TextButton(onClick = { open(context, video.uri, true) }) { Text("Share") } }
            }
        }
    )
}
