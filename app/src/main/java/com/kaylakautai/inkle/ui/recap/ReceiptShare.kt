package com.kaylakautai.inkle.ui.recap

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.kaylakautai.inkle.ui.search.CoverPhotos
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/**
 * Shares the receipt as a picture. The picture is written to the app's cache and handed to the
 * share sheet through the FileProvider, so no storage permission is needed and nothing is kept
 * after the next share (the OS also clears the cache). Thin Android calls; the one rule worth
 * testing is [fileNameFor].
 */
internal object ReceiptShare {
    private const val DIRECTORY = "receipt"
    private const val GALLERY_FOLDER = "Inkle"

    /** Page margin around the slip, as a share of its width, so the torn edges aren't cropped tight. */
    private const val MARGIN_SHARE = 0.06f

    /** "inkle-receipt-2026-12.png" for a month, "inkle-receipt-2026.png" for a year. */
    fun fileNameFor(period: RecapPeriod): String {
        val month = period.month?.let { "-%02d".format(it) }.orEmpty()
        return "inkle-receipt-${period.year}$month.png"
    }

    /**
     * Writes [receipt] onto a page of [pageColor] and returns its content Uri. Any receipt
     * picture from an earlier share is removed first.
     */
    suspend fun writeImage(
        context: Context,
        receipt: Bitmap,
        fileName: String,
        pageColor: Int,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Uri = withContext(dispatcher) {
        val directory = File(context.cacheDir, DIRECTORY).apply { mkdirs() }
        directory.listFiles()?.forEach { it.delete() }

        val page = onPage(receipt, pageColor)
        val file = File(directory, fileName)
        file.outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
        page.recycle()
        FileProvider.getUriForFile(context, CoverPhotos.authority(context), file)
    }

    /**
     * Saves [receipt] on a page of [pageColor] into the Pictures/Inkle folder, so it shows in the
     * gallery. Needs no permission on Android 10 and up, which is why callers offer it only there:
     * older Android would need a storage permission. A half-written entry is removed on failure.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveToGallery(
        context: Context,
        receipt: Bitmap,
        fileName: String,
        pageColor: Int,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) = withContext(dispatcher) {
        val resolver = context.contentResolver
        val details = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_FOLDER")
            // Hidden from other apps until it's fully written.
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val image = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, details)
            ?: throw IOException("Couldn't create the gallery entry")
        val page = onPage(receipt, pageColor)
        try {
            val stream = resolver.openOutputStream(image) ?: throw IOException("Couldn't open the gallery entry")
            stream.use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
            details.clear()
            details.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(image, details, null, null)
        } catch (e: Exception) {
            resolver.delete(image, null, null)
            throw e
        } finally {
            page.recycle()
        }
    }

    /** [receipt] centred on a page of [pageColor], with a margin so the torn edges aren't cropped tight. */
    private fun onPage(receipt: Bitmap, pageColor: Int): Bitmap {
        // A captured layer can be hardware backed, which can't be drawn onto another bitmap.
        val source = if (receipt.config == Bitmap.Config.HARDWARE) {
            receipt.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            receipt
        }
        val margin = (source.width * MARGIN_SHARE).roundToInt()
        val page = createBitmap(source.width + 2 * margin, source.height + 2 * margin)
        Canvas(page).apply {
            drawColor(pageColor)
            drawBitmap(source, margin.toFloat(), margin.toFloat(), null)
        }
        return page
    }

    /** Opens the share sheet for the picture at [image]. */
    fun open(context: Context, image: Uri, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, image)
            // The clip is what lets the chooser pass the read grant on to the app picked.
            clipData = ClipData.newRawUri("", image)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }
}
