package com.zuno.app.data

import androidx.annotation.RequiresApi
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

/** Writes files into the shared gallery: Movies/ZUNO, Pictures/ZUNO, Music/ZUNO. */
class MediaSaver(private val context: Context) {

    fun save(displayName: String, mime: String, write: (OutputStream) -> Unit): Uri {
        val (dir, collectionQ) = when {
            mime.startsWith("image") -> Environment.DIRECTORY_PICTURES to "images"
            mime.startsWith("audio") -> Environment.DIRECTORY_MUSIC to "audio"
            else -> Environment.DIRECTORY_MOVIES to "video"
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveScoped(displayName, mime, dir, collectionQ, write)
        else saveLegacy(displayName, mime, dir, write)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveScoped(name: String, mime: String, dir: String, kind: String, write: (OutputStream) -> Unit): Uri {
        val resolver = context.contentResolver
        val collection = when (kind) {
            "images" -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            "audio" -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/ZUNO")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Couldn't create the file in storage")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("Couldn't open storage")).use(write)
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(name: String, mime: String, dir: String, write: (OutputStream) -> Unit): Uri {
        val folder = File(Environment.getExternalStoragePublicDirectory(dir), "ZUNO").apply { mkdirs() }
        var file = File(folder, name)
        var n = 1
        while (file.exists()) file = File(folder, "${name.substringBeforeLast('.')}_${n++}.${name.substringAfterLast('.')}")
        try {
            FileOutputStream(file).use(write)
        } catch (t: Throwable) {
            file.delete()
            throw t
        }
        val collection = when {
            mime.startsWith("image") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            mime.startsWith("audio") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DATA, file.absolutePath)
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.SIZE, file.length())
            put(MediaStore.MediaColumns.DATE_ADDED, System.currentTimeMillis() / 1000)
        }
        return context.contentResolver.insert(collection, values) ?: Uri.fromFile(file)
    }

    /** Deletes a file ZUNO saved. Returns false if the system refuses (e.g. file no longer ours). */
    fun delete(uri: Uri): Boolean = try {
        context.contentResolver.delete(uri, null, null) > 0
    } catch (e: Exception) {
        // SecurityException, or IllegalArgumentException for an address the gallery doesn't know.
        false
    }
}
