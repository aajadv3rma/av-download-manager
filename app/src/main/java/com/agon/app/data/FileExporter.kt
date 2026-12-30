package com.agon.app.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Moves finished files out of private storage into Download/AV Download Manager. */
class FileExporter(private val context: Context) {
    data class Saved(val uri: String, val location: String, val name: String)

    companion object {
        const val FOLDER = "AV Download Manager"
        fun mimeOf(name: String): String =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
    }

    suspend fun export(source: File, name: String): Saved = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) toMediaStore(source, name) else toFolder(source, name)
        } catch (e: IOException) {
            throw StorageException("Couldn't save to Downloads. Check your free space, then resume.")
        }
    }

    private suspend fun toMediaStore(source: File, name: String): Saved {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) error("MediaStore downloads need Android 10")
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("insert failed")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("open failed")).use { out -> source.inputStream().use { copy(it, out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        val finalName = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: name
        return Saved(uri.toString(), "Download/$FOLDER", finalName)
    }

    @Suppress("DEPRECATION")
    private suspend fun toFolder(source: File, name: String): Saved {
        val public = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        val dir = if (public) File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
        else File(context.getExternalFilesDir(null) ?: context.filesDir, "Downloads")
        if (!dir.exists() && !dir.mkdirs()) throw IOException("mkdirs failed")
        var target = File(dir, name)
        var n = 1
        while (target.exists()) {
            val ext = name.substringAfterLast('.', "")
            val base = if (ext.isEmpty()) name else name.dropLast(ext.length + 1)
            target = File(dir, "$base (${n++})" + if (ext.isEmpty()) "" else ".$ext")
        }
        try {
            target.outputStream().use { out -> source.inputStream().use { copy(it, out) } }
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", target)
        return Saved(uri.toString(), if (public) "Download/$FOLDER" else "App storage", target.name)
    }

    private suspend fun copy(input: InputStream, out: OutputStream) {
        val buffer = ByteArray(256 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
    }

    fun exists(uri: String): Boolean =
        runCatching { context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false }.getOrDefault(false)

    fun delete(uri: String): Boolean = runCatching { context.contentResolver.delete(Uri.parse(uri), null, null) > 0 }.getOrDefault(false)
}
