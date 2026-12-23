package com.example.tether.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Utility for downscaling and compressing images for off-grid mesh transmission
 * (< 20 KB raw bytes) and managing local image files in internal storage.
 */
object ImageUtil {

    private const val TAG = "ImageUtil"
    private const val MEDIA_DIR_NAME = "chat_media"
    const val MAX_IMAGE_BYTES = 18_000

    /**
     * Downscales and compresses an image from [uri] so its raw compressed byte array
     * is strictly under [maxBytes] (default 20 KB), ensuring it fits safely inside
     * Nearby Connections' 32 KB payload limit after Base64 encoding + AES-256-GCM encryption.
     */
    fun compressUriToWebPBytes(
        context: Context,
        uri: Uri,
        maxBytes: Int = MAX_IMAGE_BYTES
    ): ByteArray? {
        return try {
            val contentResolver = context.contentResolver

            // 1. Decode image bounds only
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            val origWidth = options.outWidth
            val origHeight = options.outHeight
            if (origWidth <= 0 || origHeight <= 0) return null

            // 2. Target max dimensions & quality steps
            val targetDimensions = intArrayOf(480, 360, 240, 180, 120)
            val qualities = intArrayOf(65, 45, 30, 20, 10)

            for (maxDim in targetDimensions) {
                var sampleSize = 1
                while ((origWidth / sampleSize) > maxDim || (origHeight / sampleSize) > maxDim) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                }

                val baseBitmap = contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: continue

                val currentW = baseBitmap.width
                val currentH = baseBitmap.height
                val maxCurr = maxOf(currentW, currentH)
                val scale = if (maxCurr > maxDim) maxDim.toFloat() / maxCurr else 1.0f

                val scaledBitmap = if (scale < 1.0f) {
                    val newW = (currentW * scale).toInt().coerceAtLeast(1)
                    val newH = (currentH * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(baseBitmap, newW, newH, true).also {
                        if (it != baseBitmap) baseBitmap.recycle()
                    }
                } else {
                    baseBitmap
                }

                for (quality in qualities) {
                    val baos = ByteArrayOutputStream()
                    val format = getCompressFormat()
                    scaledBitmap.compress(format, quality, baos)
                    val bytes = baos.toByteArray()

                    if (bytes.size <= maxBytes) {
                        scaledBitmap.recycle()
                        return bytes
                    }
                }
                scaledBitmap.recycle()
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "Error compressing image from URI: $uri", e)
            null
        }
    }

    /**
     * Saves raw image bytes to `context.filesDir/chat_media/<fileId>.webp`
     * and returns the absolute file path.
     */
    fun saveImageBytesToDisk(
        context: Context,
        imageBytes: ByteArray,
        fileId: String = UUID.randomUUID().toString()
    ): String? {
        return try {
            val mediaDir = File(context.filesDir, MEDIA_DIR_NAME)
            if (!mediaDir.exists()) {
                mediaDir.mkdirs()
            }
            val file = File(mediaDir, "$fileId.webp")
            FileOutputStream(file).use { out ->
                out.write(imageBytes)
                out.flush()
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Error saving image bytes to disk", e)
            null
        }
    }

    /**
     * Safe bitmap decoder from local disk path.
     */
    fun loadBitmapFromPath(path: String): Bitmap? {
        return try {
            val file = File(path)
            if (!file.exists()) null else BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            Log.e(TAG, "Error loading bitmap from path: $path", e)
            null
        }
    }

    /**
     * Deletes a media file from disk if it exists.
     */
    fun deleteImageFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return try {
            val file = File(path)
            if (file.exists()) file.delete() else false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Deletes cached media files in `context.filesDir/chat_media/` older than [maxAgeDays] days.
     */
    fun cleanupOldMedia(context: Context, maxAgeDays: Int = 7): Int {
        return try {
            val mediaDir = File(context.filesDir, MEDIA_DIR_NAME)
            if (!mediaDir.exists()) return 0
            val cutoffMs = System.currentTimeMillis() - (maxAgeDays * 24L * 60L * 60L * 1000L)
            var deletedCount = 0
            mediaDir.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoffMs) {
                    if (file.delete()) deletedCount++
                }
            }
            deletedCount
        } catch (e: Exception) {
            Log.w(TAG, "Error cleaning up old media", e)
            0
        }
    }

    @Suppress("DEPRECATION")
    private fun getCompressFormat(): Bitmap.CompressFormat {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
    }
}
