package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.example.security.VaultCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Arrays

/**
 * In-memory LRU bitmap cache for encrypted thumbnails and full-screen photos.
 * Decrypted pixels live strictly in RAM and are evicted immediately when the vault locks.
 */
class VaultMediaLoader(
    private val storageManager: VaultStorageManager,
    private val cryptoEngine: VaultCryptoEngine
) {
    private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceAtLeast(4096)

    private val thumbCache = object : LruCache<String, Bitmap>(maxCacheKb / 2) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val fullCache = object : LruCache<String, Bitmap>(maxCacheKb / 2) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun loadThumbnail(item: MediaItemEntity): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "t_${item.id}"
        thumbCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        val thumbName = item.thumbnailFileName
        val file = if (thumbName != null) storageManager.thumbFile(thumbName) else null
        if (file != null && file.exists()) {
            try {
                val bytes = cryptoEngine.decryptToBytes(file, maxBytes = 8L * 1024 * 1024)
                try {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        thumbCache.put(cacheKey, bmp)
                        return@withContext bmp
                    }
                } finally {
                    Arrays.fill(bytes, 0.toByte())
                }
            } catch (_: Exception) {
            }
        }

        // Fallback: decrypt downsampled photo directly if thumbnail is missing
        if (item.mediaType == MediaType.PHOTO) {
            return@withContext loadPhotoSampled(item, maxDimension = 380)?.also {
                thumbCache.put(cacheKey, it)
            }
        }
        null
    }

    suspend fun loadFullPhoto(item: MediaItemEntity, maxDimension: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "f_${item.id}_$maxDimension"
        fullCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        val bitmap = loadPhotoSampled(item, maxDimension)
        if (bitmap != null) {
            fullCache.put(cacheKey, bitmap)
        }
        bitmap
    }

    private fun loadPhotoSampled(item: MediaItemEntity, maxDimension: Int): Bitmap? {
        val blob = storageManager.blobFile(item.encryptedFileName)
        if (!blob.exists()) return null
        return try {
            val bytes = cryptoEngine.decryptToBytes(blob, maxBytes = 48L * 1024 * 1024)
            try {
                decodeWithExifRotation(bytes, maxDimension)
            } finally {
                Arrays.fill(bytes, 0.toByte())
            }
        } catch (_: Exception) {
            null
        }
    }

    fun clearMemoryCaches() {
        thumbCache.evictAll()
        fullCache.evictAll()
    }

    companion object {
        fun decodeWithExifRotation(bytes: ByteArray, maxDimension: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while (srcW / sample > maxDimension || srcH / sample > maxDimension) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

            val rotationDegrees = try {
                val exif = ExifInterface(ByteArrayInputStream(bytes))
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (_: Exception) {
                0f
            }

            if (rotationDegrees == 0f) return decoded
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated != decoded) decoded.recycle()
            return rotated
        }
    }
}
