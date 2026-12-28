package com.leandromeda.rumo.receipt

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

/**
 * Handles local receipt image storage (camera + gallery), EXIF orientation normalization,
 * downscaling, and offline on-device ML Kit OCR.
 */
object ReceiptOcrManager {

    private const val MAX_IMAGE_DIM = 1800

    private fun receiptsDir(context: Context): File =
        File(context.filesDir, "receipts").apply { mkdirs() }

    fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
        val file = File(receiptsDir(context), "receipt_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    suspend fun copyAndNormalizeGalleryImage(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val destFile = File(receiptsDir(context), "receipt_${UUID.randomUUID()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Não foi possível ler a imagem selecionada.")
                normalizeImageFile(destFile)
                destFile.absolutePath
            }
        }

    suspend fun normalizeCapturedFile(file: File): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists() || file.length() == 0L) {
                    error("Foto da nota não encontrada.")
                }
                normalizeImageFile(file)
                file.absolutePath
            }
        }

    fun loadDisplayBitmap(filePath: String, maxDim: Int = 1200): Bitmap? {
        val file = File(filePath)
        if (!file.exists()) return null
        return runCatching { decodeSampledBitmap(file, maxDim) }.getOrNull()
    }

    suspend fun recognizeReceipt(filePath: String): Result<ParsedReceipt> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists()) error("Arquivo da nota não encontrado.")

                val bitmap = decodeSampledBitmap(file, MAX_IMAGE_DIM)
                    ?: error("Não foi possível decodificar a imagem da nota.")

                val inputImage = InputImage.fromBitmap(bitmap, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                val visionText = suspendCancellableCoroutine { cont ->
                    recognizer.process(inputImage)
                        .addOnSuccessListener { result ->
                            if (cont.isActive) cont.resume(result)
                        }
                        .addOnFailureListener { err ->
                            if (cont.isActive) cont.resumeWithException(err)
                        }
                }

                val boxes = buildList {
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val rect = line.boundingBox
                            if (rect != null && line.text.isNotBlank()) {
                                add(
                                    OcrLineBox(
                                        text = line.text,
                                        left = rect.left,
                                        top = rect.top,
                                        right = rect.right,
                                        bottom = rect.bottom
                                    )
                                )
                            }
                        }
                    }
                }

                if (boxes.isNotEmpty()) {
                    ReceiptParser.parseFromBoxes(boxes)
                } else {
                    ReceiptParser.parseFromText(visionText.text)
                }
            }
        }

    private fun normalizeImageFile(file: File) {
        val rotationDegrees = readExifRotation(file)
        val decoded = decodeSampledBitmap(file, MAX_IMAGE_DIM) ?: return

        val rotated = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it != decoded) decoded.recycle() }
        } else {
            decoded
        }

        FileOutputStream(file).use { out ->
            rotated.compress(Bitmap.CompressFormat.JPEG, 86, out)
        }
        rotated.recycle()
    }

    private fun readExifRotation(file: File): Float {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
    }

    private fun decodeSampledBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        val largest = max(rawW, rawH)
        while (largest / (sample * 2) >= maxDim) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    /**
     * Compresses a local receipt image into a compact WebP (~25-45 KB, readable for receipts)
     * encoded as Base64 for E2EE / Bluetooth synchronization when enabled by the trip creator.
     */
    fun encodeReceiptForSync(filePath: String): String? {
        val file = File(filePath)
        if (!file.exists()) return null
        return runCatching {
            val bitmap = decodeSampledBitmap(file, maxDim = 960) ?: return null
            val baos = java.io.ByteArrayOutputStream()
            val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            bitmap.compress(format, 58, baos)
            bitmap.recycle()
            java.util.Base64.getEncoder().encodeToString(baos.toByteArray())
        }.getOrNull()
    }

    /**
     * Decodes a synced Base64 WebP receipt image from a peer and stores it in local app storage.
     */
    fun saveSyncedReceiptBase64(context: Context, expenseId: String, base64: String): String? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = java.util.Base64.getDecoder().decode(base64)
            if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return null
            val safeId = expenseId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            val dest = File(receiptsDir(context), "synced_${safeId}.webp")
            FileOutputStream(dest).use { it.write(bytes) }
            dest.absolutePath
        }.getOrNull()
    }
}
