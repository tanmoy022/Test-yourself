package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

data class OcrPageOutput(
    val rawText: String,
    val lineCount: Int,
    val blockCount: Int,
    val bitmapForVision: Bitmap?
)

/**
 * Real on-device OCR service backed by bundled ML Kit Text Recognition.
 * Corrects EXIF camera rotation plus user-applied manual rotation before recognition.
 */
class MlKitOcrService(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun loadOrientedBitmap(uri: Uri, manualRotationDegrees: Int, maxDimension: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                })
            } ?: return@withContext null

            val exifRotation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270
                        else -> 0
                    }
                } ?: 0
            }.getOrDefault(0)

            val totalRotation = (exifRotation + manualRotationDegrees) % 360
            if (totalRotation == 0) {
                decoded
            } else {
                val matrix = Matrix().apply { postRotate(totalRotation.toFloat()) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated !== decoded) decoded.recycle()
                rotated
            }
        }

    suspend fun recognizePage(uri: Uri, manualRotationDegrees: Int): OcrPageOutput {
        val bitmap = loadOrientedBitmap(uri, manualRotationDegrees)
            ?: throw IllegalStateException("Could not decode the selected image. Verify the file is a readable photo.")

        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

        val sortedBlocks = visionText.textBlocks.sortedWith(
            compareBy<com.google.mlkit.vision.text.Text.TextBlock> { it.boundingBox?.top ?: 0 }
                .thenBy { it.boundingBox?.left ?: 0 }
        )
        val rawText = sortedBlocks.joinToString("\n\n") { it.text.trim() }
        val lineCount = sortedBlocks.sumOf { it.lines.size }

        return OcrPageOutput(
            rawText = rawText,
            lineCount = lineCount,
            blockCount = sortedBlocks.size,
            bitmapForVision = bitmap
        )
    }
}
