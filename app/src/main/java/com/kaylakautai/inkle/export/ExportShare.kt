package com.kaylakautai.inkle.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.kaylakautai.inkle.ui.search.CoverPhotos
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Gets an export out of the app, two ways. Shared: the files are written to the app's cache and
 * handed to the share sheet through the FileProvider, so no storage permission is needed and
 * nothing leaves the device until the reader picks where it goes. Saved: written to the
 * Downloads folder. Either way the content is built, and tested, in [buildReadingExport]; these
 * are thin Android calls.
 */
internal object ExportShare {
    private const val DIRECTORY = "export"
    private const val DOWNLOADS_FOLDER = "Inkle"

    /** The two files as (name, text), books first. */
    private fun ReadingExport.files() = listOf(
        booksFileName to booksCsv,
        sessionsFileName to sessionsCsv
    )

    /** Writes [export]'s two files to the cache and returns their content Uris, books first. */
    suspend fun writeFiles(
        context: Context,
        export: ReadingExport,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): List<Uri> = withContext(dispatcher) {
        val directory = File(context.cacheDir, DIRECTORY).apply { mkdirs() }
        directory.listFiles()?.forEach { it.delete() }
        export.files().map { (name, text) ->
            val file = File(directory, name)
            file.writeText(text, Charsets.UTF_8)
            FileProvider.getUriForFile(context, CoverPhotos.authority(context), file)
        }
    }

    /** Opens the share sheet for [files]. */
    fun open(context: Context, files: List<Uri>, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/csv"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files))
            // The clip is what lets the chooser pass the read grant on to the app picked.
            clipData = ClipData.newRawUri("", files.first()).also { clip ->
                files.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }

    /**
     * Saves [export]'s two files into Downloads/Inkle, where the Files app and a computer see
     * them. Needs no permission on Android 10 and up, which is why callers offer it only there:
     * older Android would need a storage permission. If either file can't be written, the one
     * that was is removed again, so a save is both files or neither.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveToDownloads(
        context: Context,
        export: ReadingExport,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) = withContext(dispatcher) {
        val resolver = context.contentResolver
        val saved = mutableListOf<Uri>()
        try {
            export.files().forEach { (name, text) ->
                val details = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_FOLDER")
                    // Hidden from other apps until it's fully written.
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val file = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, details)
                    ?: throw IOException("Couldn't create $name in Downloads")
                saved += file
                val stream = resolver.openOutputStream(file) ?: throw IOException("Couldn't open $name")
                stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                details.clear()
                details.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(file, details, null, null)
            }
        } catch (e: Exception) {
            saved.forEach { runCatching { resolver.delete(it, null, null) } }
            throw e
        }
    }
}
