package com.cfsstudio.videoeditor

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LinkImport(onReady: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text("Direct video link (https)") })
    FilledTonalButton(enabled = !busy, onClick = {
        val uri = Uri.parse(link.trim())
        val type = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
        if (uri.scheme != "https" || type !in listOf("mp4", "webm", "mov", "mkv")) {
            status = "Only direct video file links work. YouTube, Facebook, TikTok and Instagram pages " +
                "are not supported. Get the original file from its owner, then use Import video."
        } else {
            busy = true
            status = "Downloading..."
            scope.launch {
                val file = File(context.cacheDir, "link_${System.currentTimeMillis()}.$type")
                try {
                    withContext(Dispatchers.IO) {
                        URL(uri.toString()).openStream().use { input ->
                            file.outputStream().use { input.copyTo(it) }
                        }
                    }
                    status = "Downloaded"
                    onReady(Uri.fromFile(file))
                } catch (e: Exception) {
                    file.delete()
                    status = "Download failed: ${e.message}"
                }
                busy = false
            }
        }
    }) { Text("I have permission: download") }
    Text(status)
}
