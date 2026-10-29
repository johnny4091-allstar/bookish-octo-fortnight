package com.example.cookbook.data.io

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** File access for photos and JSON import/export, kept out of view models. */
@Singleton
class FileStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val authority = "${context.packageName}.fileprovider"
    private val photosDir get() = File(context.filesDir, "photos").apply { mkdirs() }

    /** Creates an empty file for the camera app to write into and returns its content URI. */
    fun newCameraPhoto(): Pair<Uri, String> {
        val file = File(photosDir, "${UUID.randomUUID()}.jpg")
        return FileProvider.getUriForFile(context, authority, file) to Uri.fromFile(file).toString()
    }

    /** Copies a picked image into app storage; Photo Picker grants are temporary. */
    suspend fun importPhoto(source: Uri): String = withContext(Dispatchers.IO) {
        val file = File(photosDir, "${UUID.randomUUID()}.jpg")
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Can't open image")
        input.use { inp -> file.outputStream().use { inp.copyTo(it) } }
        Uri.fromFile(file).toString()
    }

    /** Deletes a photo previously created by this class; other URIs are left alone. */
    fun deletePhoto(uri: String?) {
        if (uri == null) return
        val path = Uri.parse(uri).path ?: return
        val file = File(path)
        if (uri.startsWith("file:") && file.parentFile == photosDir) file.delete()
    }

    suspend fun readText(uri: Uri): String = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open file")
        input.bufferedReader().use { it.readText() }
    }

    suspend fun writeText(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write file")
        output.bufferedWriter().use { it.write(text) }
    }

    /** Writes text to a cache file and returns a shareable content URI. */
    suspend fun shareableFile(name: String, text: String): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, name)
        file.writeText(text)
        FileProvider.getUriForFile(context, authority, file)
    }
}
