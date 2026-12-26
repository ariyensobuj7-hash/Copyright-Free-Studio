package com.cfsstudio.videoeditor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore.Images.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun saveFrame(context: Context, video: Uri, atMs: Long): String = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, video)
        val frame = checkNotNull(retriever.getFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST))
        val values = ContentValues().apply {
            put(Media.DISPLAY_NAME, "cfs_${System.currentTimeMillis()}.jpg")
            put(Media.MIME_TYPE, "image/jpeg")
            put(Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CFS Studio")
        }
        val resolver = context.contentResolver
        val target = checkNotNull(resolver.insert(Media.EXTERNAL_CONTENT_URI, values))
        checkNotNull(resolver.openOutputStream(target)).use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        "Photo saved to Pictures/CFS Studio"
    } catch (e: Exception) {
        "Could not save photo: ${e.message}"
    } finally {
        retriever.release()
    }
}
