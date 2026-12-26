package com.cfsstudio.videoeditor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Project(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var uriString: String,
    val createdAt: Long = System.currentTimeMillis(),
    var updatedAt: Long = System.currentTimeMillis(),
    var trimStartMs: Long = 0L,
    var trimEndMs: Long = 0L, // 0 = end of video
    var speed: Float = 1f,
    var rotation: Int = 0,
    var aspect: String = "Original",
    var filter: String = "None",
    var brightness: Float = 0f,
    var contrast: Float = 0f,
    var saturation: Float = 0f,
    var volume: Float = 1f,
    var muted: Boolean = false,
    var overlayText: String = "",
    var subtitleText: String = "",
    var resolution: String = "720p"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("uri", uriString)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
        put("trimStartMs", trimStartMs); put("trimEndMs", trimEndMs)
        put("speed", speed.toDouble()); put("rotation", rotation)
        put("aspect", aspect); put("filter", filter)
        put("brightness", brightness.toDouble()); put("contrast", contrast.toDouble())
        put("saturation", saturation.toDouble()); put("volume", volume.toDouble())
        put("muted", muted); put("overlayText", overlayText)
        put("subtitleText", subtitleText); put("resolution", resolution)
    }

    companion object {
        fun fromJson(o: JSONObject): Project = Project(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name", "Untitled"),
            uriString = o.optString("uri", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            trimStartMs = o.optLong("trimStartMs", 0L),
            trimEndMs = o.optLong("trimEndMs", 0L),
            speed = o.optDouble("speed", 1.0).toFloat(),
            rotation = o.optInt("rotation", 0),
            aspect = o.optString("aspect", "Original"),
            filter = o.optString("filter", "None"),
            brightness = o.optDouble("brightness", 0.0).toFloat(),
            contrast = o.optDouble("contrast", 0.0).toFloat(),
            saturation = o.optDouble("saturation", 0.0).toFloat(),
            volume = o.optDouble("volume", 1.0).toFloat(),
            muted = o.optBoolean("muted", false),
            overlayText = o.optString("overlayText", ""),
            subtitleText = o.optString("subtitleText", ""),
            resolution = o.optString("resolution", "720p")
        )
    }
}

data class ExportRecord(
    val id: String = UUID.randomUUID().toString(),
    val projectName: String,
    val fileName: String,
    val uriString: String,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "Completed"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("projectName", projectName); put("fileName", fileName)
        put("uri", uriString); put("createdAt", createdAt); put("status", status)
    }

    companion object {
        fun fromJson(o: JSONObject): ExportRecord = ExportRecord(
            id = o.optString("id", UUID.randomUUID().toString()),
            projectName = o.optString("projectName", ""),
            fileName = o.optString("fileName", ""),
            uriString = o.optString("uri", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            status = o.optString("status", "Completed")
        )
    }
}

data class Template(
    val name: String,
    val description: String,
    val aspect: String,
    val filter: String,
    val overlayText: String,
    val resolution: String
) {
    fun applyTo(p: Project) {
        p.aspect = aspect
        p.filter = filter
        if (overlayText.isNotBlank()) p.overlayText = overlayText
        p.resolution = resolution
    }
}

val Templates = listOf(
    Template("YouTube 16:9", "Landscape, vivid colours, 1080p", "16:9", "Vivid", "", "1080p"),
    Template("Shorts / Reels 9:16", "Vertical video for Shorts and Reels", "9:16", "Vivid", "", "1080p"),
    Template("Square Post 1:1", "Square crop for social posts", "1:1", "None", "", "720p"),
    Template("Cinematic 21:9", "Wide cinematic look with warm tones", "21:9", "Warm", "", "1080p"),
    Template("Classic Mono", "Black and white film look", "4:3", "Grayscale", "", "720p"),
    Template("Title Card", "Adds a title text overlay, 16:9", "16:9", "None", "My Video Title", "720p")
)

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("cfs_studio", Context.MODE_PRIVATE)

    fun loadProjects(): MutableList<Project> {
        val raw = prefs.getString("projects", null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { Project.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun saveProjects(projects: List<Project>) {
        val arr = JSONArray()
        projects.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("projects", arr.toString()).apply()
    }

    fun loadExports(): MutableList<ExportRecord> {
        val raw = prefs.getString("exports", null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { ExportRecord.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun saveExports(exports: List<ExportRecord>) {
        val arr = JSONArray()
        exports.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("exports", arr.toString()).apply()
    }

    var darkTheme: Boolean
        get() = prefs.getBoolean("darkTheme", true)
        set(value) = prefs.edit().putBoolean("darkTheme", value).apply()

    var defaultResolution: String
        get() = prefs.getString("defaultResolution", "720p") ?: "720p"
        set(value) = prefs.edit().putString("defaultResolution", value).apply()
}
