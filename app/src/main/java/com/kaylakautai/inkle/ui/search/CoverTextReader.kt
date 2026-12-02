package com.kaylakautai.inkle.ui.search

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.kaylakautai.inkle.coroutines.CoroutineDispatcherProvider
import com.kaylakautai.inkle.ui.addbook.OcrLine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads the text on a photo of a book cover. An interface so the ViewModel can be tested without
 * ML Kit.
 */
interface CoverTextReader {
    /** The lines of text in [photo]. The photo is deleted afterwards if the app took it. */
    suspend fun read(photo: Uri): List<OcrLine>
}

/** ML Kit text recognition (Latin script), unbundled: the model is delivered by Play services. */
class MlKitCoverTextReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: CoroutineDispatcherProvider
) : CoverTextReader {

    override suspend fun read(photo: Uri): List<OcrLine> = try {
        withContext(dispatchers.getIo()) {
            val image = InputImage.fromFilePath(context, photo)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                recognizer.recognize(image)
            } finally {
                recognizer.close()
            }
        }
    } finally {
        // The photo is only for reading the text: it never stays on the device.
        CoverPhotos.delete(context, photo)
    }

    private suspend fun com.google.mlkit.vision.text.TextRecognizer.recognize(image: InputImage): List<OcrLine> =
        suspendCancellableCoroutine { continuation ->
            process(image)
                .addOnSuccessListener { text ->
                    continuation.resume(
                        text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                            line.boundingBox?.let { OcrLine(line.text, it.height(), it.top) }
                        }
                    )
                }
                .addOnFailureListener { continuation.resumeWithException(it) }
        }
}

/** The camera's photo is written to the app's cache through a FileProvider, so no permission is needed. */
internal object CoverPhotos {
    private const val DIRECTORY = "cover"

    private fun authority(context: Context) = "${context.packageName}.fileprovider"

    /** An empty file for the camera app to write into. Photos left behind by earlier scans are removed. */
    fun newPhotoUri(context: Context): Uri {
        val directory = File(context.cacheDir, DIRECTORY).apply { mkdirs() }
        directory.listFiles()?.forEach { it.delete() }
        val file = File.createTempFile("cover_", ".jpg", directory)
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    /** Deletes [photo] if it is one of ours. A photo picked from the gallery is never touched. */
    fun delete(context: Context, photo: Uri) {
        if (photo.authority == authority(context)) {
            runCatching { context.contentResolver.delete(photo, null, null) }
        }
    }
}
