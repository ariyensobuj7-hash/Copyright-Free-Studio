package com.cfsstudio.videoeditor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val PRIVACY = "Your videos are processed on this device. The internet is used only to download links you enter. No ads, no tracking."
private const val TERMS = "Edit only content you own or have permission to use. Editing does not remove copyright. You are responsible for what you export and share."
private const val ABOUT = "Copyright Free Studio (CFS Studio), version 0.1"

@Composable
fun Settings(dark: Boolean, onDark: (Boolean) -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableStateOf<Pair<String, String>?>(null) }
    HorizontalDivider()
    Text("Settings", style = MaterialTheme.typography.titleLarge)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Dark mode", Modifier.weight(1f))
        Switch(dark, onDark)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("বাংলা (home and editor tabs)", Modifier.weight(1f))
        Switch(bangla, {
            bangla = it
            context.getSharedPreferences("settings", 0).edit().putBoolean("bn", it).apply()
        })
    }
    Default("Default resolution", "res", listOf(0, 480, 720, 1080, 1440, 2160), "p")
    Default("Default frame rate", "fps", listOf(0, 24, 30, 60, 90, 120), " FPS")
    Default("Default video bitrate", "mbps", listOf(0, 4, 8, 16, 35), " Mbps")
    Text("Defaults apply to the next imported video.")
    Text("Free storage: ${context.filesDir.usableSpace / 1_000_000_000} GB")
    TextButton(onClick = {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        page = "Cache" to "Cache cleared."
    }) { Text("Clear cache (not during export)") }
    TextButton(onClick = { page = "Privacy Policy" to PRIVACY }) { Text("Privacy Policy") }
    TextButton(onClick = { page = "Terms and Conditions" to TERMS }) { Text("Terms and Conditions") }
    TextButton(onClick = { page = "About" to ABOUT }) { Text("About App") }
    page?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { page = null },
            confirmButton = { TextButton(onClick = { page = null }) { Text("Close") } },
            title = { Text(title) },
            text = { Text(body, Modifier.padding(top = 4.dp)) }
        )
    }
}

@Composable
private fun Default(title: String, key: String, options: List<Int>, unit: String) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", 0) }
    var value by remember { mutableIntStateOf(prefs.getInt(key, 0)) }
    Choices(title, options, value, { if (it == 0) "Original/Auto" else if (unit == "p") resName(it) else "$it$unit" }) {
        value = it
        prefs.edit().putInt(key, it).apply()
    }
}
