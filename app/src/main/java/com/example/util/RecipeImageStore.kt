package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Stores recipe dish photos strictly inside app-private storage (zero broad storage permissions).
 * Uses UUID filenames and safe bounded decoding to prevent path traversal or OOM issues.
 */
object RecipeImageStore {
    private const val DIR_NAME = "recipe_images"
    private const val MAX_STORED_DIM = 1024
    private const val MAX_INPUT_BYTES = 15 * 1024 * 1024
    private const val MAX_EMBED_DIM = 420
    private const val MAX_EMBED_BYTES = 55 * 1024

    private fun imagesDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    /**
     * Resolves an image path strictly within app-private recipe_images dir.
     */
    fun resolveSafeFile(context: Context, imagePath: String): File? {
        if (imagePath.isBlank()) return null
        return runCatching {
            val base = imagesDir(context).canonicalFile
            val candidate = if (imagePath.contains(File.separatorChar)) {
                File(imagePath).canonicalFile
            } else {
                File(base, imagePath).canonicalFile
            }
            if (candidate.path.startsWith(base.path + File.separator) && candidate.exists()) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun importFromPhotoPickerUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    require(total <= MAX_INPUT_BYTES) { "Selected image is too large (max 15 MB)." }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: error("Unable to read selected image.")

            saveDownscaledJpeg(context, rawBytes, MAX_STORED_DIM, 82)
        }
    }

    fun saveFromBase64Thumbnail(context: Context, base64: String): String? = runCatching {
        if (base64.isBlank() || base64.length > 140_000) return@runCatching null
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        if (bytes.isEmpty() || bytes.size > 100_000) return@runCatching null
        saveDownscaledJpeg(context, bytes, MAX_EMBED_DIM, 78)
    }.getOrNull()

    private fun saveDownscaledJpeg(context: Context, rawBytes: ByteArray, maxDim: Int, quality: Int): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Selected file is not a valid image." }

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: error("Could not decode image.")

        val scaled = scaleDownIfNeeded(decoded, maxDim)
        if (scaled !== decoded) decoded.recycle()

        val filename = "recipe_${UUID.randomUUID()}.jpg"
        val outFile = File(imagesDir(context), filename)
        outFile.outputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        scaled.recycle()
        return filename
    }

    fun encodeThumbnailBase64(context: Context, imagePath: String): String {
        val file = resolveSafeFile(context, imagePath) ?: return ""
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching ""
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EMBED_DIM)
            val bmp = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return@runCatching ""
            val scaled = scaleDownIfNeeded(bmp, MAX_EMBED_DIM)
            if (scaled !== bmp) bmp.recycle()

            var quality = 70
            var encoded = ByteArray(0)
            while (quality >= 30) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = out.toByteArray()
                if (encoded.size <= MAX_EMBED_BYTES) break
                quality -= 15
            }
            scaled.recycle()
            if (encoded.isNotEmpty() && encoded.size <= MAX_EMBED_BYTES) {
                Base64.encodeToString(encoded, Base64.NO_WRAP)
            } else {
                ""
            }
        }.getOrDefault("")
    }

    fun loadBitmap(context: Context, imagePath: String, maxDim: Int = 720): Bitmap? {
        val file = resolveSafeFile(context, imagePath) ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val bmp = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return@runCatching null
            val scaled = scaleDownIfNeeded(bmp, maxDim)
            if (scaled !== bmp) bmp.recycle()
            scaled
        }.getOrNull()
    }

    fun deleteImage(context: Context, imagePath: String) {
        resolveSafeFile(context, imagePath)?.delete()
    }

    private fun computeInSampleSize(width: Int, height: Int, reqMax: Int): Int {
        var sample = 1
        val largest = max(width, height)
        while ((largest / sample) > reqMax * 2) {
            sample *= 2
        }
        return sample
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val m = Matrix().apply { setScale(w.toFloat() / src.width, h.toFloat() / src.height) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }
}
