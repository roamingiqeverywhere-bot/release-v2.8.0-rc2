package com.example.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Result data class for an optimized/compressed image.
 */
data class CompressedImageResult(
    val compressedBytes: ByteArray,
    val width: Int,
    val height: Int,
    val sha256Hash: String,
    val mimeType: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val compressionRatio: Float
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as CompressedImageResult
        return sha256Hash == other.sha256Hash &&
                compressedBytes.contentEquals(other.compressedBytes)
    }

    override fun hashCode(): Int {
        var result = sha256Hash.hashCode()
        result = 31 * result + compressedBytes.contentHashCode()
        return result
    }
}

/**
 * High-performance, memory-safe client-side image compression and resizing utility.
 * Reduces raw mobile photos (4–12 MB) down to lightweight WebP/JPEG assets (50–200 KB)
 * before network upload, preserving 95%+ of free-tier storage and bandwidth.
 */
object ImageCompressor {

    /**
     * Compresses and resizes raw image bytes for a specific MediaCategory.
     */
    fun compressForCategory(
        inputBytes: ByteArray,
        category: MediaCategory,
        quality: Int = 80
    ): CompressedImageResult {
        return compressImage(
            inputBytes = inputBytes,
            targetMaxWidth = category.targetMaxWidth,
            targetMaxHeight = category.targetMaxHeight,
            quality = quality,
            maxOutputSizeBytes = category.maxFileSizeBytes
        )
    }

    /**
     * Memory-safe downscale and compression of raw image bytes.
     */
    fun compressImage(
        inputBytes: ByteArray,
        targetMaxWidth: Int = 1280,
        targetMaxHeight: Int = 720,
        quality: Int = 80,
        maxOutputSizeBytes: Long = 2 * 1024 * 1024L
    ): CompressedImageResult {
        require(inputBytes.isNotEmpty()) { "Input image bytes cannot be empty" }
        val originalSize = inputBytes.size.toLong()

        // 1. Decode bounds first to prevent OutOfMemoryError on large camera images
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size, boundsOptions)

        val origWidth = max(boundsOptions.outWidth, 1)
        val origHeight = max(boundsOptions.outHeight, 1)

        // 2. Calculate inSampleSize
        val sampleSize = calculateInSampleSize(origWidth, origHeight, targetMaxWidth, targetMaxHeight)

        // 3. Decode scaled bitmap
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampledBitmap = BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size, decodeOptions)
            ?: throw IllegalArgumentException("Failed to decode image bytes into a valid bitmap.")

        // 4. Calculate exact aspect-ratio preserving dimensions
        val widthRatio = targetMaxWidth.toFloat() / sampledBitmap.width
        val heightRatio = targetMaxHeight.toFloat() / sampledBitmap.height
        val scaleFactor = min(1.0f, min(widthRatio, heightRatio))

        val finalWidth = max(1, (sampledBitmap.width * scaleFactor).roundToInt())
        val finalHeight = max(1, (sampledBitmap.height * scaleFactor).roundToInt())

        val scaledBitmap = if (finalWidth != sampledBitmap.width || finalHeight != sampledBitmap.height) {
            val resized = Bitmap.createScaledBitmap(sampledBitmap, finalWidth, finalHeight, true)
            if (resized != sampledBitmap) {
                sampledBitmap.recycle()
            }
            resized
        } else {
            sampledBitmap
        }

        // 5. Compress to WebP (falls back to JPEG if WebP is unsupported)
        var currentQuality = quality.coerceIn(10, 100)
        var outputBytes: ByteArray
        var mimeType: String

        val compressFormat = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        val outStream = ByteArrayOutputStream()
        val success = scaledBitmap.compress(compressFormat, currentQuality, outStream)

        if (success) {
            outputBytes = outStream.toByteArray()
            mimeType = "image/webp"
        } else {
            // Fallback to JPEG if device format fails
            outStream.reset()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, currentQuality, outStream)
            outputBytes = outStream.toByteArray()
            mimeType = "image/jpeg"
        }

        // Adaptive quality reduction if compressed size still exceeds limit
        while (outputBytes.size > maxOutputSizeBytes && currentQuality > 30) {
            currentQuality -= 15
            outStream.reset()
            val formatToUse = if (mimeType == "image/webp") compressFormat else Bitmap.CompressFormat.JPEG
            scaledBitmap.compress(formatToUse, currentQuality, outStream)
            outputBytes = outStream.toByteArray()
        }

        val actualWidth = scaledBitmap.width
        val actualHeight = scaledBitmap.height
        scaledBitmap.recycle()

        // 6. Compute SHA-256 for duplicate prevention
        val sha256 = computeSha256(outputBytes)
        val ratio = if (originalSize > 0) outputBytes.size.toFloat() / originalSize.toFloat() else 1.0f

        return CompressedImageResult(
            compressedBytes = outputBytes,
            width = actualWidth,
            height = actualHeight,
            sha256Hash = sha256,
            mimeType = mimeType,
            originalSizeBytes = originalSize,
            compressedSizeBytes = outputBytes.size.toLong(),
            compressionRatio = ratio
        )
    }

    /**
     * Calculates the power of 2 sample size to downsample during initial decode.
     */
    fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }

    /**
     * Computes SHA-256 hash string for deduplication and integrity check.
     */
    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(bytes)
        return hash.joinToString("") { "%02x".format(it) }
    }
}
