package com.cfsstudio.videoeditor

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bangla = getSharedPreferences("settings", MODE_PRIVATE).getBoolean("bn", false)
        setContent {
            val prefs = remember { getSharedPreferences("settings", MODE_PRIVATE) }
            var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
            val colors = if (dark) darkColorScheme(
                primary = Color(0xFF4A9BFF), onPrimary = Color.White,
                secondaryContainer = Color(0xFF1B55B8), onSecondaryContainer = Color.White,
                background = Color(0xFF050914), surface = Color(0xFF0B1426)
            ) else lightColorScheme(
                primary = Color(0xFF1565D8),
                secondaryContainer = Color(0xFFCFE0FF), onSecondaryContainer = Color(0xFF06275C)
            )
            val top = if (dark) Color(0xFF0D2450) else Color(0xFFDCE9FF)
            MaterialTheme(colorScheme = colors) {
                Surface(
                    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, colors.background))),
                    color = Color.Transparent, contentColor = colors.onBackground
                ) {
                    Home {
                        Settings(dark) {
                            dark = it
                            prefs.edit().putBoolean("dark", it).apply()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Home(settings: @Composable () -> Unit) {
        var video by remember { mutableStateOf<Uri?>(null) }
        var project by remember { mutableStateOf<org.json.JSONObject?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) {
                project = null
                video = it
            }
        }
        val open = video
        if (open != null) {
            BackHandler { video = null }
            Column(Modifier.safeDrawingPadding().fillMaxSize()) {
                TextButton(onClick = { video = null }) { Text("‹ Home") }
                key(open, project) { Editor(open, project) }
            }
            return
        }
        var page by remember { mutableStateOf("home") }
        BackHandler(enabled = page != "home") { page = "home" }
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (page != "home") TextButton(onClick = { page = "home" }) { Text("‹ Home") }
            when (page) {
                "home" -> {
                    Hero()
                    FeatureCard("＋", tr("Create New Project", "নতুন প্রজেক্ট"), tr("Pick a video and start editing", "ভিডিও বেছে এডিট শুরু করুন"),
                        listOf(Color(0xFF1565D8), Color(0xFF00B4D8)), Modifier.fillMaxWidth()) {
                        picker.launch(arrayOf("video/*"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FeatureCard("🔗", tr("Video link", "ভিডিও লিংক"), tr("Direct file links", "সরাসরি ফাইল লিংক"),
                            listOf(Color(0xFF6A35D9), Color(0xFFB05CFF)), Modifier.weight(1f)) { page = "link" }
                        FeatureCard("📁", tr("Projects", "প্রজেক্ট"), tr("Continue editing", "আবার এডিট করুন"),
                            listOf(Color(0xFF0B7A75), Color(0xFF17C3A2)), Modifier.weight(1f)) { page = "recent" }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FeatureCard("🎬", tr("Exports", "এক্সপোর্ট"), tr("Play and share", "দেখুন ও শেয়ার করুন"),
                            listOf(Color(0xFFC2410C), Color(0xFFF59E0B)), Modifier.weight(1f)) { page = "history" }
                        FeatureCard("⚙️", tr("Settings", "সেটিংস"), tr("Theme and defaults", "থিম ও ডিফল্ট"),
                            listOf(Color(0xFF334155), Color(0xFF64748B)), Modifier.weight(1f)) { page = "settings" }
                    }
                    RecentExports()
                    Text("Edit only videos you own or have permission to use. Editing does not remove copyright.",
                        style = MaterialTheme.typography.bodySmall)
                }
                "link" -> LinkImport { project = null; video = it }
                "recent" -> {
                    val store = getSharedPreferences("projects", MODE_PRIVATE)
                    var saved by remember {
                        mutableStateOf(store.all.values.map { org.json.JSONObject(it as String) })
                    }
                    if (saved.isEmpty()) Text("No saved projects yet.")
                    saved.forEachIndexed { i, p ->
                        FilledTonalButton(onClick = {
                            project = p
                            video = Uri.parse(p.getString("uri"))
                        }, Modifier.fillMaxWidth()) {
                            Text("Project ${i + 1}: ${Uri.parse(p.getString("uri")).lastPathSegment}")
                        }
                        TextButton(onClick = {
                            store.edit().remove(p.getString("uri")).apply()
                            saved = saved - p
                        }) { Text("Delete project ${i + 1}") }
                    }
                }
                "history" -> History()
                else -> settings()
            }
        }
    }
}
