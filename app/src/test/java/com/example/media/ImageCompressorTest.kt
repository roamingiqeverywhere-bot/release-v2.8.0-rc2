package com.example.media

import android.graphics.Bitmap
import com.example.data.media.ImageCompressor
import com.example.data.media.MediaCategory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ImageCompressorTest {

    private fun createTestImageBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        val bytes = stream.toByteArray()
        bitmap.recycle()
        return bytes
    }

    @Test
    fun testCompressImageDownscalesLargeDimensionsPreservingAspectRatio() {
        val rawBytes = createTestImageBytes(2000, 1000) // 2:1 aspect ratio
        val result = ImageCompressor.compressImage(
            inputBytes = rawBytes,
            targetMaxWidth = 1280,
            targetMaxHeight = 720,
            quality = 80
        )

        assertNotNull(result)
        assertTrue("Output bytes should be non-empty", result.compressedBytes.isNotEmpty())
        assertTrue("Width should be <= target max width", result.width <= 1280)
        assertTrue("Height should be <= target max height", result.height <= 720)
        // Check aspect ratio preservation: 2000/1000 = 2.0. So for max 1280x720, width=1280 -> height=640
        assertEquals(1280, result.width)
        assertEquals(640, result.height)
        assertTrue("MimeType should be webp or jpeg", result.mimeType.contains("webp") || result.mimeType.contains("jpeg"))
    }

    @Test
    fun testCompressForUserAvatarCategory() {
        val rawBytes = createTestImageBytes(1000, 1000)
        val result = ImageCompressor.compressForCategory(rawBytes, MediaCategory.USER_AVATAR)

        assertNotNull(result)
        assertEquals(MediaCategory.USER_AVATAR.targetMaxWidth, result.width)
        assertEquals(MediaCategory.USER_AVATAR.targetMaxHeight, result.height)
        assertTrue("Compressed size must be <= category limit", result.compressedSizeBytes <= MediaCategory.USER_AVATAR.maxFileSizeBytes)
    }

    @Test
    fun testCalculateInSampleSize() {
        // Raw: 4000x3000, Target: 1000x750 -> sample size should be 4
        val sampleSize = ImageCompressor.calculateInSampleSize(4000, 3000, 1000, 750)
        assertEquals(4, sampleSize)

        // Raw: 800x600, Target: 1280x720 -> already smaller, sample size 1
        val sampleSizeSmall = ImageCompressor.calculateInSampleSize(800, 600, 1280, 720)
        assertEquals(1, sampleSizeSmall)
    }

    @Test
    fun testComputeSha256Determinism() {
        val data = "RoamingIQ_Cloudinary_Test_Data".toByteArray()
        val hash1 = ImageCompressor.computeSha256(data)
        val hash2 = ImageCompressor.computeSha256(data)

        assertEquals(hash1, hash2)
        assertEquals(64, hash1.length) // 64 hex characters for SHA-256
    }

    @Test(expected = IllegalArgumentException::class)
    fun testCompressEmptyBytesThrowsIllegalArgumentException() {
        ImageCompressor.compressImage(ByteArray(0))
    }
}
