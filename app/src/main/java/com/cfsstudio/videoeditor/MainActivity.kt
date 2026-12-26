@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.cfsstudio.videoeditor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CfsBlue = Color(0xFF1E90FF)
private val CfsBlack = Color(0xFF05070D)
private val CfsSurface = Color(0xFF0D1420)
private val CfsCard = Color(0xFF111B2C)

private val DarkScheme = darkColorScheme(
    primary = CfsBlue,
    onPrimary = Color.White,
    background = CfsBlack,
    onBackground = Color(0xFFE8EEF7),
    surface = CfsSurface,
    onSurface = Color(0xFFE8EEF7),
    surfaceVariant = CfsCard,
    onSurfaceVariant = Color(0xFFB9C6DA)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0B6FD6),
    background = Color(0xFFF4F7FC),
    surface = Color.White,
    surfaceVariant = Color(0xFFE3EBF7)
)

enum class Screen { Dashboard, Editor, Projects, Exports, Templates, Settings, Help, Privacy, Terms }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CFSApp() }
    }
}

fun formatMs(ms: Long): String {
    if (ms < 0) return "0:00"
    val totalSec = ms / 1000
    return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}

fun formatDate(time: Long): String =
    SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(time))

@Composable
fun CFSApp() {
    val context = LocalContext.current
    val store = remember { Store(context) }
    val projects = remember { mutableStateListOf<Project>().apply { addAll(store.loadProjects()) } }
    val exports = remember { mutableStateListOf<ExportRecord>().apply { addAll(store.loadExports()) } }
    var darkTheme by remember { mutableStateOf(store.darkTheme) }
    var defaultResolution by remember { mutableStateOf(store.defaultResolution) }
    var screen by remember { mutableStateOf(Screen.Dashboard) }
    var currentId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var pendingTemplate by remember { mutableStateOf<Template?>(null) }
    var pendingName by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }

    fun saveProjects() = store.saveProjects(projects)
    fun saveExports() = store.saveExports(exports)

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            message = "No video selected"
            return@rememberLauncherForActivityResult
        }
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: Exception) {
            // Some providers do not grant persistable permission; the Uri still
            // works for this session.
        }
        var displayName = ""
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) displayName = cursor.getString(idx) ?: ""
            }
        } catch (e: Exception) {
            displayName = ""
        }
        val baseName = displayName.substringBeforeLast('.').ifBlank { "Imported Video" }
        val project = Project(
            name = pendingName.ifBlank { baseName },
            uriString = uri.toString(),
            resolution = defaultResolution
        )
        pendingTemplate?.applyTo(project)
        pendingTemplate = null
        pendingName = ""
        projects.add(0, project)
        saveProjects()
        currentId = project.id
        screen = Screen.Editor
        message = "Project created: ${project.name}"
    }

    fun pickVideo() = picker.launch(arrayOf("video/*"))

    MaterialTheme(colorScheme = if (darkTheme) DarkScheme else LightScheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (screen != Screen.Dashboard) {
                        TextButton(onClick = {
                            screen = if (screen == Screen.Privacy || screen == Screen.Terms) {
                                Screen.Settings
                            } else Screen.Dashboard
                        }) { Text("< Back") }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "CFS Studio",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = CfsBlue
                        )
                        Text(
                            "Copyright Free Studio - Video Editor",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (message.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                            .background(CfsCard, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(message, modifier = Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = { message = "" }) { Text("OK") }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (screen) {
                        Screen.Dashboard -> DashboardScreen(
                            projects = projects,
                            onCreate = { newProjectName = ""; showCreateDialog = true },
                            onImport = { pendingName = ""; pickVideo() },
                            onOpen = { currentId = it.id; screen = Screen.Editor },
                            onDelete = { p ->
                                projects.remove(p); saveProjects()
                                message = "Deleted project: ${p.name}"
                            },
                            onNavigate = { screen = it }
                        )
                        Screen.Editor -> {
                            val project = projects.firstOrNull { it.id == currentId }
                            if (project == null) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("No project open. Create or import a video first.")
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { screen = Screen.Dashboard }) {
                                        Text("Go to Dashboard")
                                    }
                                }
                            } else {
                                EditorScreen(
                                    project = project,
                                    onSave = {
                                        project.updatedAt = System.currentTimeMillis()
                                        saveProjects()
                                    },
                                    onExportDone = { record ->
                                        exports.add(0, record); saveExports()
                                    },
                                    showMessage = { message = it }
                                )
                            }
                        }
                        Screen.Projects -> ProjectsScreen(
                            projects = projects,
                            onOpen = { currentId = it.id; screen = Screen.Editor },
                            onDelete = { p ->
                                projects.remove(p); saveProjects()
                                message = "Deleted project: ${p.name}"
                            }
                        )
                        Screen.Exports -> ExportsScreen(
                            exports = exports,
                            onDelete = { r ->
                                exports.remove(r); saveExports()
                                message = "Removed from history: ${r.fileName}"
                            },
                            showMessage = { message = it }
                        )
                        Screen.Templates -> TemplatesScreen(
                            hasOpenProject = currentId != null &&
                                projects.any { it.id == currentId },
                            onApply = { template ->
                                val open = projects.firstOrNull { it.id == currentId }
                                if (open != null) {
                                    template.applyTo(open)
                                    open.updatedAt = System.currentTimeMillis()
                                    saveProjects()
                                    screen = Screen.Editor
                                    message = "Template applied: ${template.name}"
                                } else {
                                    pendingTemplate = template
                                    message = "Template '${template.name}' selected. Now pick a video."
                                    pickVideo()
                                }
                            }
                        )
                        Screen.Settings -> SettingsScreen(
                            darkTheme = darkTheme,
                            onDarkTheme = { darkTheme = it; store.darkTheme = it },
                            defaultResolution = defaultResolution,
                            onDefaultResolution = {
                                defaultResolution = it; store.defaultResolution = it
                            },
                            onNavigate = { screen = it }
                        )
                        Screen.Help -> HelpScreen()
                        Screen.Privacy -> TextScreen("Privacy Policy", PrivacyText)
                        Screen.Terms -> TextScreen("Terms of Use", TermsText)
                    }
                }
            }
        }

        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                title = { Text("Create New Project") },
                text = {
                    Column {
                        Text("Give your project a name, then pick a video from your phone.")
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            label = { Text("Project name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        pendingName = newProjectName.trim()
                        showCreateDialog = false
                        pickVideo()
                    }) { Text("Pick Video") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
fun MenuCard(title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CfsBlue)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ProjectRow(project: Project, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(project.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "Updated ${formatDate(project.updatedAt)} - ${project.aspect} - ${project.filter} - ${project.resolution}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onOpen) { Text("Open") }
            TextButton(onClick = onDelete) { Text("Delete", color = Color(0xFFFF6B6B)) }
        }
    }
}

@Composable
fun DashboardScreen(
    projects: List<Project>,
    onCreate: () -> Unit,
    onImport: () -> Unit,
    onOpen: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onNavigate: (Screen) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Create copyright-free videos", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "Trim, speed, filters, text and export - all on your phone.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MenuCard("Create New Project", "Name it and pick a video", Modifier.weight(1f), onCreate)
                MenuCard("Import Video", "From gallery or files", Modifier.weight(1f), onImport)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MenuCard("Templates", "Ready-made looks and sizes", Modifier.weight(1f)) {
                    onNavigate(Screen.Templates)
                }
                MenuCard("Export History", "Your finished videos", Modifier.weight(1f)) {
                    onNavigate(Screen.Exports)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MenuCard("Settings", "Theme and export defaults", Modifier.weight(1f)) {
                    onNavigate(Screen.Settings)
                }
                MenuCard("Help", "How to use CFS Studio", Modifier.weight(1f)) {
                    onNavigate(Screen.Help)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent Projects", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                if (projects.isNotEmpty()) {
                    TextButton(onClick = { onNavigate(Screen.Projects) }) { Text("See all") }
                }
            }
            if (projects.isEmpty()) {
                Text(
                    "No projects yet. Tap Create New Project or Import Video to start.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(projects.take(5), key = { it.id }) { project ->
            ProjectRow(project, onOpen = { onOpen(project) }, onDelete = { onDelete(project) })
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun ProjectsScreen(
    projects: List<Project>,
    onOpen: (Project) -> Unit,
    onDelete: (Project) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("All Projects (${projects.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        if (projects.isEmpty()) {
            item { Text("No projects saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(projects, key = { it.id }) { project ->
            ProjectRow(project, onOpen = { onOpen(project) }, onDelete = { onDelete(project) })
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun ExportsScreen(
    exports: List<ExportRecord>,
    onDelete: (ExportRecord) -> Unit,
    showMessage: (String) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Export History (${exports.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Exported videos are saved in Movies/CFSStudio on your phone.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (exports.isEmpty()) {
            item {
                Text(
                    "Nothing exported yet. Open a project and tap Export Video.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(exports, key = { it.id }) { record ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(record.fileName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "${record.projectName} - ${record.status} - ${formatDate(record.createdAt)}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(record.uriString), "video/mp4")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            showMessage("Could not open video: ${e.message}")
                        }
                    }) { Text("Play") }
                    TextButton(onClick = { onDelete(record) }) {
                        Text("Remove", color = Color(0xFFFF6B6B))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun TemplatesScreen(hasOpenProject: Boolean, onApply: (Template) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Templates", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                if (hasOpenProject) {
                    "Tap a template to apply its size, filter and text to your open project."
                } else {
                    "Tap a template, then pick a video - the settings are applied automatically."
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(Templates, key = { it.name }) { template ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onApply(template) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(template.name, fontWeight = FontWeight.Bold, color = CfsBlue)
                    Text(template.description, fontSize = 13.sp)
                    Text(
                        "Aspect ${template.aspect} - Filter ${template.filter} - ${template.resolution}" +
                            if (template.overlayText.isNotBlank()) " - Text: ${template.overlayText}" else "",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            if (option == selected) {
                Button(
                    onClick = { onSelect(option) },
                    colors = ButtonDefaults.buttonColors(containerColor = CfsBlue)
                ) { Text(option, fontSize = 13.sp) }
            } else {
                OutlinedButton(onClick = { onSelect(option) }) {
                    Text(option, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onDarkTheme: (Boolean) -> Unit,
    defaultResolution: String,
    onDefaultResolution: (String) -> Unit,
    onNavigate: (Screen) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dark theme (black & blue)", fontWeight = FontWeight.SemiBold)
                Text(
                    "Turn off for a light theme",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = darkTheme, onCheckedChange = onDarkTheme)
        }
        Column {
            Text("Default export resolution", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(listOf("Original", "720p", "1080p"), defaultResolution, onDefaultResolution)
        }
        Spacer(Modifier.height(4.dp))
        Text("About", fontWeight = FontWeight.Bold, color = CfsBlue)
        Text(
            "CFS Studio (Copyright Free Studio)\nVersion 1.0\n" +
                "A simple on-device video editor. Your videos never leave your phone: " +
                "editing and exporting happen locally, and exports are saved to Movies/CFSStudio.",
            fontSize = 13.sp
        )
        OutlinedButton(onClick = { onNavigate(Screen.Privacy) }, modifier = Modifier.fillMaxWidth()) {
            Text("Privacy Policy")
        }
        OutlinedButton(onClick = { onNavigate(Screen.Terms) }, modifier = Modifier.fillMaxWidth()) {
            Text("Terms of Use")
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun TextScreen(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(body, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun HelpScreen() {
    TextScreen(
        "Help",
        """
        1. Create or import
        Tap Create New Project (give it a name) or Import Video, then pick a video from your gallery or files.

        2. Edit
        Use play/pause and the seek bar to preview. Drag the trim sliders, or tap "Set start/end at current position". Choose speed, rotation, aspect ratio and a filter. Brightness, contrast and saturation sliders fine-tune the look. Filters and adjustments are applied when you export.

        3. Text and subtitles
        Type a title overlay and/or a subtitle line. Both are shown in the preview and burned into the exported video.

        4. Audio
        Set the volume or mute the video completely.

        5. Export
        Pick Original, 720p or 1080p and tap Export Video. Progress is shown while it renders, and you can cancel. The finished MP4 is saved in Movies/CFSStudio and listed under Export History.

        6. Projects
        Projects are saved automatically on this phone and appear under Recent Projects, so you can reopen and continue editing later.

        Tips
        - 9:16 is best for Shorts/Reels, 16:9 for YouTube.
        - 720p exports faster and uses less space than 1080p.
        - Only edit videos you own or have permission to use.
        """.trimIndent()
    )
}

private val PrivacyText = """
CFS Studio works entirely on your device.

- Videos you import are read only through the file picker you use to select them. The app does not upload your videos, projects or exports to any server.
- Projects and export history are stored locally on your phone and can be deleted at any time from the app.
- Exported videos are saved to the Movies/CFSStudio folder on your device, where other apps with media access may be able to see them.
- The app contains no ads and no analytics or tracking SDKs.

If you uninstall the app, its local project data is removed. Exported videos in Movies/CFSStudio remain on your device until you delete them.
""".trimIndent()

private val TermsText = """
By using CFS Studio you agree to the following:

- Only import, edit and export videos that you own or have the legal right to use. "Copyright free" describes the purpose of the app; it does not grant you rights to other people's content.
- You are responsible for the content you create and publish with the app.
- The app is provided "as is", without warranties of any kind. Export results can vary by device and source video format.
- Do not use the app for unlawful purposes.
""".trimIndent()

@Composable
fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = CfsBlue, fontSize = 15.sp)
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Column {
        Row {
            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(valueText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range
        )
    }
}

@Composable
fun EditorScreen(
    project: Project,
    onSave: () -> Unit,
    onExportDone: (ExportRecord) -> Unit,
    showMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var tick by remember(project.id) { mutableIntStateOf(0) }
    fun changed(save: Boolean = true) {
        tick++
        if (save) onSave()
    }
    // Read tick so mutations of the project object trigger recomposition.
    @Suppress("UNUSED_EXPRESSION") tick

    val player = remember(project.id, project.uriString) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(project.uriString)))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var durationMs by remember(project.id) { mutableLongStateOf(0L) }
    var positionMs by remember(project.id) { mutableLongStateOf(0L) }
    var isPlaying by remember(project.id) { mutableStateOf(false) }
    var videoRatio by remember(project.id) { mutableFloatStateOf(16f / 9f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    videoRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player) {
        while (true) {
            if (player.duration > 0) durationMs = player.duration
            positionMs = player.currentPosition.coerceAtLeast(0L)
            isPlaying = player.isPlaying
            delay(400)
        }
    }

    // Keep preview speed/volume in sync with project settings.
    LaunchedEffect(project.speed, project.muted, project.volume, tick) {
        player.setPlaybackSpeed(project.speed)
        player.volume = if (project.muted) 0f else project.volume
    }

    var exporting by remember(project.id) { mutableStateOf(false) }
    var exportProgress by remember(project.id) { mutableIntStateOf(0) }
    var exportHandle by remember(project.id) { mutableStateOf<ExportHandle?>(null) }
    var exportStatus by remember(project.id) { mutableStateOf("") }

    val previewRatio = Exporter.aspectRatio(project.aspect) ?: videoRatio
    val trimEndDisplay = if (project.trimEndMs > 0) project.trimEndMs else durationMs

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = project.name,
                onValueChange = { project.name = it; changed() },
                label = { Text("Project name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Preview
        item {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(previewRatio.coerceIn(0.4f, 2.6f))
                    .background(Color.Black, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        rotationZ = project.rotation.toFloat()
                        val sideways = project.rotation % 180 != 0
                        val s = if (sideways) 0.62f else 1f
                        scaleX = s
                        scaleY = s
                    }
                )
                if (project.overlayText.isNotBlank()) {
                    Text(
                        project.overlayText,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.TopCenter)
                            .padding(top = 14.dp, start = 12.dp, end = 12.dp)
                            .background(Color(0x8C000000), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (project.subtitleText.isNotBlank()) {
                    Text(
                        project.subtitleText,
                        color = Color.White,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp, start = 12.dp, end = 12.dp)
                            .background(Color(0x8C000000), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Transport controls
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatMs(positionMs), fontSize = 13.sp)
                    Slider(
                        value = if (durationMs > 0) {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f,
                        onValueChange = { fraction ->
                            if (durationMs > 0) {
                                val target = (fraction * durationMs).toLong()
                                positionMs = target
                                player.seekTo(target)
                            }
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text(formatMs(durationMs), fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = {
                        player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0L))
                    }) { Text("-10s") }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { if (player.isPlaying) player.pause() else player.play() },
                        colors = ButtonDefaults.buttonColors(containerColor = CfsBlue)
                    ) { Text(if (isPlaying) "Pause" else "Play") }
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(onClick = {
                        val max = if (durationMs > 0) durationMs else player.currentPosition + 10_000
                        player.seekTo((player.currentPosition + 10_000).coerceAtMost(max))
                    }) { Text("+10s") }
                }
            }
        }

        // Trim
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("Trim")
                if (durationMs > 0) {
                    LabeledSlider(
                        label = "Start",
                        value = project.trimStartMs.toFloat(),
                        valueText = formatMs(project.trimStartMs),
                        range = 0f..durationMs.toFloat(),
                        onChange = { v ->
                            val end = if (project.trimEndMs > 0) project.trimEndMs else durationMs
                            project.trimStartMs = v.toLong().coerceIn(0L, (end - 500).coerceAtLeast(0L))
                            changed(save = false)
                        },
                        onFinished = {
                            player.seekTo(project.trimStartMs)
                            changed()
                        }
                    )
                    LabeledSlider(
                        label = "End",
                        value = trimEndDisplay.toFloat(),
                        valueText = formatMs(trimEndDisplay),
                        range = 0f..durationMs.toFloat(),
                        onChange = { v ->
                            project.trimEndMs =
                                v.toLong().coerceIn(project.trimStartMs + 500, durationMs)
                            changed(save = false)
                        },
                        onFinished = { changed() }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val end = if (project.trimEndMs > 0) project.trimEndMs else durationMs
                            project.trimStartMs =
                                player.currentPosition.coerceIn(0L, (end - 500).coerceAtLeast(0L))
                            changed()
                        }) { Text("Set start here", fontSize = 12.sp) }
                        OutlinedButton(onClick = {
                            project.trimEndMs = player.currentPosition
                                .coerceIn(project.trimStartMs + 500, durationMs)
                            changed()
                        }) { Text("Set end here", fontSize = 12.sp) }
                        OutlinedButton(onClick = {
                            project.trimStartMs = 0L
                            project.trimEndMs = 0L
                            changed()
                        }) { Text("Reset trim", fontSize = 12.sp) }
                    }
                    val clipMs = (trimEndDisplay - project.trimStartMs).coerceAtLeast(0L)
                    Text(
                        "Clip length: ${formatMs(clipMs)}" +
                            if (project.speed != 1f) {
                                " (about ${formatMs((clipMs / project.speed).toLong())} at ${project.speed}x)"
                            } else "",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Loading video...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Speed
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Speed")
                ChoiceChips(
                    listOf("0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"),
                    selected = when (project.speed) {
                        0.5f -> "0.5x"; 0.75f -> "0.75x"; 1.25f -> "1.25x"
                        1.5f -> "1.5x"; 2f -> "2x"; else -> "1x"
                    },
                    onSelect = { label ->
                        project.speed = label.removeSuffix("x").toFloat()
                        changed()
                    }
                )
            }
        }

        // Aspect + rotation
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Aspect Ratio")
                ChoiceChips(
                    listOf("Original", "16:9", "9:16", "1:1", "4:3", "3:4", "21:9"),
                    selected = project.aspect,
                    onSelect = { project.aspect = it; changed() }
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Rotation: ${project.rotation} degrees",
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp
                    )
                    OutlinedButton(onClick = {
                        project.rotation = (project.rotation + 90) % 360
                        changed()
                    }) { Text("Rotate 90") }
                }
            }
        }

        // Filters + adjustments
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Filter")
                ChoiceChips(
                    listOf("None", "Vivid", "Grayscale", "Sepia", "Warm", "Cool", "Invert"),
                    selected = project.filter,
                    onSelect = { project.filter = it; changed() }
                )
                Text(
                    "Filters and adjustments are applied during export.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LabeledSlider(
                    "Brightness", project.brightness,
                    String.format(Locale.US, "%.2f", project.brightness), -0.5f..0.5f,
                    onChange = { project.brightness = it; changed(save = false) },
                    onFinished = { changed() }
                )
                LabeledSlider(
                    "Contrast", project.contrast,
                    String.format(Locale.US, "%.2f", project.contrast), -0.5f..0.5f,
                    onChange = { project.contrast = it; changed(save = false) },
                    onFinished = { changed() }
                )
                LabeledSlider(
                    "Saturation", project.saturation,
                    String.format(Locale.US, "%.2f", project.saturation), -1f..1f,
                    onChange = { project.saturation = it; changed(save = false) },
                    onFinished = { changed() }
                )
            }
        }

        // Text
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Text")
                OutlinedTextField(
                    value = project.overlayText,
                    onValueChange = { project.overlayText = it; changed() },
                    label = { Text("Title overlay (top)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = project.subtitleText,
                    onValueChange = { project.subtitleText = it; changed() },
                    label = { Text("Subtitle line (bottom)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Audio
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Audio")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mute audio", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(
                        checked = project.muted,
                        onCheckedChange = { project.muted = it; changed() }
                    )
                }
                LabeledSlider(
                    "Volume", project.volume,
                    "${(project.volume * 100).toInt()}%", 0f..1f,
                    onChange = { project.volume = it; changed(save = false) },
                    onFinished = { changed() }
                )
            }
        }

        // Export
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Export")
                ChoiceChips(
                    listOf("Original", "720p", "1080p"),
                    selected = project.resolution,
                    onSelect = { project.resolution = it; changed() }
                )
                if (exporting) {
                    LinearProgressIndicator(
                        progress = { exportProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Exporting... $exportProgress%", fontSize = 13.sp)
                    OutlinedButton(
                        onClick = { exportHandle?.cancel() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Cancel Export", color = Color(0xFFFF6B6B)) }
                } else {
                    Button(
                        onClick = {
                            onSave()
                            player.pause()
                            exporting = true
                            exportProgress = 0
                            exportStatus = ""
                            exportHandle = Exporter.export(
                                context = context,
                                project = project,
                                onProgress = { exportProgress = it },
                                onDone = { fileName, uriString ->
                                    exporting = false
                                    exportProgress = 100
                                    exportStatus =
                                        "Saved to Movies/CFSStudio/$fileName"
                                    onExportDone(
                                        ExportRecord(
                                            projectName = project.name,
                                            fileName = fileName,
                                            uriString = uriString
                                        )
                                    )
                                    showMessage("Export complete: $fileName")
                                },
                                onError = { error ->
                                    exporting = false
                                    exportStatus = error
                                    showMessage(error)
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CfsBlue),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Export Video", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
                if (exportStatus.isNotBlank()) {
                    Text(exportStatus, fontSize = 13.sp, color = CfsBlue)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
