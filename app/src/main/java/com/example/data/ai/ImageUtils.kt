package com.example.data.ai

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.DocumentAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ImageUtils"
private const val MAX_IMAGE_DIMENSION = 1024
private const val MAX_DOCUMENT_BYTES = 12L * 1024L * 1024L
private const val MAX_TEXT_CHARS = 24_000

object ImageUtils {

    suspend fun persistAndScaleImage(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                val bitmap = decodeScaledBitmap(context, sourceUri) ?: return@withContext null
                val folder = File(context.filesDir, "attachments").apply { mkdirs() }
                val destFile = File(folder, "img_${UUID.randomUUID()}.jpg")
                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                }
                bitmap.recycle()
                Uri.fromFile(destFile).toString()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist picked image", e)
                null
            }
        }

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val photoFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
    }

    suspend fun saveGeneratedBitmap(context: Context, bitmap: Bitmap): String? =
        withContext(Dispatchers.IO) {
            try {
                val folder = File(context.filesDir, "generated_images").apply { mkdirs() }
                val destFile = File(folder, "astra_opus_${System.currentTimeMillis()}.png")
                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                destFile.absolutePath
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save generated image", e)
                null
            }
        }

    suspend fun exportImageToGallery(context: Context, filePath: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val file = File(filePath)
                if (!file.exists()) return@withContext false

                val filename = "AstraOpus_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AstraOpus")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val uri = resolver.insert(collection, values) ?: return@withContext false

                resolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                } ?: return@withContext false

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to export image to gallery", e)
                false
            }
        }

    fun shareImageFile(context: Context, filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Bagikan Gambar"))
    }

    suspend fun loadBitmapFromUri(context: Context, uriString: String?): Bitmap? =
        withContext(Dispatchers.IO) {
            if (uriString.isNullOrBlank()) return@withContext null
            try {
                decodeScaledBitmap(context, Uri.parse(uriString))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load bitmap for AI inference", e)
                null
            }
        }

    suspend fun readDocumentAttachment(context: Context, uri: Uri): DocumentAttachment? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                var displayName = "dokumen"
                var fileSize = -1L
                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                    }
                }
                if (fileSize > MAX_DOCUMENT_BYTES) return@withContext null

                val mimeType = resolver.getType(uri) ?: guessMimeFromName(displayName)
                val isPdf = mimeType == "application/pdf" || displayName.lowercase().endsWith(".pdf")

                if (isPdf) {
                    val folder = File(context.filesDir, "attachments").apply { mkdirs() }
                    val copy = File(folder, "doc_${UUID.randomUUID()}.pdf")
                    var total = 0L
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(copy).use { output ->
                            val buf = ByteArray(8192)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                total += read
                                if (total > MAX_DOCUMENT_BYTES) {
                                    copy.delete()
                                    return@withContext null
                                }
                                output.write(buf, 0, read)
                            }
                        }
                    } ?: return@withContext null

                    DocumentAttachment(
                        uriString = Uri.fromFile(copy).toString(),
                        displayName = displayName,
                        mimeType = "application/pdf",
                        isPdf = true
                    )
                } else {
                    val text = resolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val chars = CharArray(MAX_TEXT_CHARS)
                        val read = reader.read(chars)
                        if (read > 0) String(chars, 0, read) else ""
                    } ?: return@withContext null

                    DocumentAttachment(
                        uriString = uri.toString(),
                        displayName = displayName,
                        mimeType = mimeType,
                        isPdf = false,
                        textContent = text
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read document attachment", e)
                null
            }
        }

    suspend fun readPdfBytes(context: Context, uriString: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            if (uriString.isNullOrBlank()) return@withContext null
            try {
                val uri = Uri.parse(uriString)
                val out = ByteArrayOutputStream()
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        if (out.size() + read > MAX_DOCUMENT_BYTES) return@withContext null
                        out.write(buf, 0, read)
                    }
                } ?: return@withContext null
                out.toByteArray()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read PDF bytes", e)
                null
            }
        }

    private fun guessMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".csv") -> "text/csv"
            lower.endsWith(".md") -> "text/markdown"
            else -> "text/plain"
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: return null

        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null

        var sampleSize = 1
        while (max(rawWidth / sampleSize, rawHeight / sampleSize) > MAX_IMAGE_DIMENSION * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val largest = max(sampled.width, sampled.height)
        if (largest <= MAX_IMAGE_DIMENSION) {
            return sampled
        }

        val scale = MAX_IMAGE_DIMENSION.toFloat() / largest.toFloat()
        val targetWidth = (sampled.width * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (sampled.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(sampled, targetWidth, targetHeight, true)
        if (scaled != sampled) {
            sampled.recycle()
        }
        return scaled
    }
}
