package com.example.media

import com.example.data.media.CloudinaryMediaService
import com.example.data.media.MediaCategory
import com.example.data.media.MediaStorageException
import com.example.data.media.MediaUploadRequest
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudinaryMediaServiceTest {

    private lateinit var mockInterceptor: MockCloudinaryInterceptor
    private lateinit var okHttpClient: OkHttpClient
    private lateinit var mediaService: CloudinaryMediaService

    class MockCloudinaryInterceptor : Interceptor {
        var callCount = 0
        var shouldFailWithIoException: Boolean = false
        var failTimesBeforeSuccess: Int = 0
        var mockStatusCode: Int = 200
        var mockErrorMessage: String? = null
        var lastCapturedPreset: String? = null

        override fun intercept(chain: Interceptor.Chain): Response {
            callCount++
            val request = chain.request()

            if (failTimesBeforeSuccess > 0) {
                failTimesBeforeSuccess--
                throw IOException("Simulated transient socket reset")
            }

            if (shouldFailWithIoException) {
                throw IOException("Simulated persistent network outage")
            }

            if (mockStatusCode != 200) {
                val errorBody = mockErrorMessage ?: """{"error":{"message":"Invalid upload preset"}}"""
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(mockStatusCode)
                    .message("Error")
                    .body(errorBody.toResponseBody("application/json".toMediaTypeOrNull()))
                    .build()
            }

            val json = """
                {
                  "public_id": "roamingiq/sample_asset_id_999",
                  "secure_url": "https://res.cloudinary.com/faiap5dl/image/upload/v1700000000/roamingiq/sample_asset_id_999.webp",
                  "format": "webp",
                  "bytes": 45000,
                  "width": 1280,
                  "height": 720
                }
            """.trimIndent()

            return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(json.toResponseBody("application/json".toMediaTypeOrNull()))
                .build()
        }
    }

    @Before
    fun setUp() {
        mockInterceptor = MockCloudinaryInterceptor()
        okHttpClient = OkHttpClient.Builder()
            .addInterceptor(mockInterceptor)
            .build()
        mediaService = CloudinaryMediaService(client = okHttpClient, cloudName = "faiap5dl")
    }

    @Test
    fun testProfilePictureUploadSuccess() = runBlocking {
        var progressReported = 0f
        val request = MediaUploadRequest(
            fileBytes = "avatar_raw_bytes_user1".toByteArray(),
            originalFileName = "avatar.webp",
            mimeType = "image/webp",
            category = MediaCategory.USER_AVATAR,
            uploaderUserId = "user_42",
            uploaderRole = "CUSTOMER",
            entityId = "user_42"
        )

        val result = mediaService.uploadImage(request) { prog -> progressReported = prog }

        assertTrue(result.isSuccess)
        val uploadResult = result.getOrThrow()
        assertEquals("roamingiq/sample_asset_id_999", uploadResult.publicId)
        assertTrue(uploadResult.secureUrl.startsWith("https://res.cloudinary.com/"))
        assertEquals(MediaCategory.USER_AVATAR, uploadResult.category)
        assertEquals(1.0f, progressReported, 0.01f)
        assertEquals(1, mockInterceptor.callCount)
    }

    @Test
    fun testAdminDestinationImageUploadSuccess() = runBlocking {
        val request = MediaUploadRequest(
            fileBytes = "dest_gallery_bytes_test".toByteArray(),
            originalFileName = "lonavala_point.webp",
            mimeType = "image/webp",
            category = MediaCategory.DESTINATION_GALLERY,
            uploaderUserId = "admin_01",
            uploaderRole = "ADMIN",
            entityId = "dest_lonavala"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isSuccess)
        val uploadResult = result.getOrThrow()
        assertEquals(MediaCategory.DESTINATION_GALLERY, uploadResult.category)
        assertEquals(1, mockInterceptor.callCount)
    }

    @Test
    fun testOperatorPropertyImageUploadSuccess() = runBlocking {
        val request = MediaUploadRequest(
            fileBytes = "property_room_bytes_test".toByteArray(),
            originalFileName = "deluxe_villa.webp",
            mimeType = "image/webp",
            category = MediaCategory.OPERATOR_PROPERTY,
            uploaderUserId = "operator_88",
            uploaderRole = "OPERATOR",
            entityId = "prop_taj_01"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isSuccess)
        val uploadResult = result.getOrThrow()
        assertEquals(MediaCategory.OPERATOR_PROPERTY, uploadResult.category)
        assertEquals(1, mockInterceptor.callCount)
    }

    @Test
    fun testCommunityImageUploadSuccess() = runBlocking {
        val request = MediaUploadRequest(
            fileBytes = "community_scenic_photo_bytes".toByteArray(),
            originalFileName = "sunset_trek.webp",
            mimeType = "image/webp",
            category = MediaCategory.COMMUNITY_POST,
            uploaderUserId = "traveler_99",
            uploaderRole = "CUSTOMER",
            entityId = "post_trek_1"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isSuccess)
        val uploadResult = result.getOrThrow()
        assertEquals(MediaCategory.COMMUNITY_POST, uploadResult.category)
        assertEquals(1, mockInterceptor.callCount)
    }

    @Test
    fun testUnauthorizedUploadRejectionNonAdminAttemptingCms() = runBlocking {
        val request = MediaUploadRequest(
            fileBytes = "malicious_branding_bytes".toByteArray(),
            originalFileName = "hacked_logo.png",
            category = MediaCategory.CMS_BRANDING,
            uploaderUserId = "unauthorized_user",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertEquals(0, mockInterceptor.callCount) // Must be rejected before network call
    }

    @Test
    fun testUnauthorizedUploadRejectionNonAdminAttemptingDestination() = runBlocking {
        val request = MediaUploadRequest(
            fileBytes = "unauthorized_dest_bytes".toByteArray(),
            originalFileName = "unauthorized.jpg",
            category = MediaCategory.DESTINATION_GALLERY,
            uploaderUserId = "regular_user",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertEquals(0, mockInterceptor.callCount)
    }

    @Test
    fun testUnauthorizedUploadRejectionCustomerAttemptingOperatorProperty() = runBlocking {
        val request = MediaUploadRequest(
            fileBytes = "unauthorized_property_bytes".toByteArray(),
            originalFileName = "fake_hotel.jpg",
            category = MediaCategory.OPERATOR_PROPERTY,
            uploaderUserId = "regular_customer",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertEquals(0, mockInterceptor.callCount)
    }

    @Test
    fun testNetworkFailureTransientRecoveryWithSingleRetry() = runBlocking {
        mockInterceptor.failTimesBeforeSuccess = 1 // Fails attempt 1, succeeds on attempt 2

        val request = MediaUploadRequest(
            fileBytes = "retry_test_bytes".toByteArray(),
            originalFileName = "retry_image.webp",
            category = MediaCategory.USER_AVATAR,
            uploaderUserId = "user_retry",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue("Upload should recover after 1 transient retry", result.isSuccess)
        assertEquals(2, mockInterceptor.callCount)
    }

    @Test
    fun testNetworkFailurePersistentExhaustsRetries() = runBlocking {
        mockInterceptor.shouldFailWithIoException = true

        val request = MediaUploadRequest(
            fileBytes = "fail_test_bytes".toByteArray(),
            originalFileName = "fail_image.webp",
            category = MediaCategory.USER_AVATAR,
            uploaderUserId = "user_fail",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(2, mockInterceptor.callCount) // Max 2 attempts
    }

    @Test
    fun testDeduplicationCacheReturnsCachedResultWithoutNetworkCall() = runBlocking {
        val fileBytes = "identical_dedup_test_bytes".toByteArray()
        val request1 = MediaUploadRequest(
            fileBytes = fileBytes,
            originalFileName = "img_one.webp",
            category = MediaCategory.COMMUNITY_POST,
            uploaderUserId = "user_1",
            uploaderRole = "CUSTOMER"
        )
        val request2 = MediaUploadRequest(
            fileBytes = fileBytes,
            originalFileName = "img_two.webp",
            category = MediaCategory.COMMUNITY_POST,
            uploaderUserId = "user_2",
            uploaderRole = "CUSTOMER"
        )

        val result1 = mediaService.uploadImage(request1)
        assertTrue(result1.isSuccess)
        assertEquals(1, mockInterceptor.callCount)

        // Second upload of identical content should hit cache
        val result2 = mediaService.uploadImage(request2)
        assertTrue(result2.isSuccess)
        assertEquals("Should not make network call for duplicate content", 1, mockInterceptor.callCount)
        assertEquals(result1.getOrThrow().sha256Hash, result2.getOrThrow().sha256Hash)
    }



    @Test
    fun testExistingExternalImageUrlsPreservedUntouched() {
        val unsplashUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=1200&q=80"
        val transformed = mediaService.getTransformedUrl(unsplashUrl, width = 600, height = 400)
        assertEquals("External non-Cloudinary URL must be returned untouched", unsplashUrl, transformed)

        val pexelsUrl = "https://images.pexels.com/photos/417074/pexels-photo-417074.jpeg"
        val transformedPexels = mediaService.getTransformedUrl(pexelsUrl, width = 300)
        assertEquals(pexelsUrl, transformedPexels)
    }

    @Test
    fun testCloudinaryUrlTransformationInjection() {
        val cloudinaryUrl = "https://res.cloudinary.com/faiap5dl/image/upload/v1700000000/roamingiq/destinations/mumbai.webp"
        val transformed = mediaService.getTransformedUrl(cloudinaryUrl, width = 800, height = 600)
        assertTrue(transformed.contains("f_auto"))
        assertTrue(transformed.contains("q_auto"))
        assertTrue(transformed.contains("w_800"))
        assertTrue(transformed.contains("h_600"))
    }

    @Test
    fun testQuotaExhaustionGracefulHandling() = runBlocking {
        mockInterceptor.mockStatusCode = 420
        mockInterceptor.mockErrorMessage = """{"error":{"message":"Monthly quota of 25 credits exceeded"}}"""

        val request = MediaUploadRequest(
            fileBytes = "avatar_bytes".toByteArray(),
            originalFileName = "avatar.webp",
            category = MediaCategory.USER_AVATAR,
            uploaderUserId = "user_quota",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("Exception should be QuotaExceeded", ex is MediaStorageException.QuotaExceeded)
        assertTrue(ex?.message?.contains("quota") == true)
    }

    @Test
    fun testConfigurationErrorGracefulHandling() = runBlocking {
        mockInterceptor.mockStatusCode = 400
        mockInterceptor.mockErrorMessage = """{"error":{"message":"Upload preset not found"}}"""

        val request = MediaUploadRequest(
            fileBytes = "prop_bytes".toByteArray(),
            originalFileName = "property.webp",
            category = MediaCategory.OPERATOR_PROPERTY,
            uploaderUserId = "operator_1",
            uploaderRole = "OPERATOR"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("Exception should be ConfigurationError", ex is MediaStorageException.ConfigurationError)
        assertTrue(ex?.message?.contains("Upload preset") == true)
    }

    @Test
    fun testNetworkInterruptionGracefulHandling() = runBlocking {
        mockInterceptor.shouldFailWithIoException = true

        val request = MediaUploadRequest(
            fileBytes = "network_bytes".toByteArray(),
            originalFileName = "network.webp",
            category = MediaCategory.COMMUNITY_POST,
            uploaderUserId = "user_net",
            uploaderRole = "CUSTOMER"
        )

        val result = mediaService.uploadImage(request)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("Exception should be NetworkInterruption", ex is MediaStorageException.NetworkInterruption)
        assertTrue(ex?.message?.contains("network connectivity") == true)
    }

    @Test
    fun testCommunityVideoUploadSuccess() = runBlocking {
        var progressReported = 0f
        val videoBytes = ByteArray(1024 * 512) { 1 } // 512 KB test video
        val result = mediaService.uploadVideo(
            fileBytes = videoBytes,
            fileName = "trip_video.mp4",
            uploaderUserId = "user_video_1",
            uploaderRole = "CUSTOMER",
            onProgress = { progress -> progressReported = progress }
        )

        assertTrue("Video upload should succeed", result.isSuccess)
        val uploadResult = result.getOrNull()
        assertNotNull(uploadResult)
        assertEquals("https://res.cloudinary.com/faiap5dl/image/upload/v1700000000/roamingiq/sample_asset_id_999.webp", uploadResult?.secureUrl)
        assertEquals(1.0f, progressReported)
    }

    @Test
    fun testCommunityVideoSizeLimitExceeded() = runBlocking {
        // Exceed 25 MB limit
        val oversizedBytes = ByteArray((26 * 1024 * 1024L).toInt()) { 1 }
        val result = mediaService.uploadVideo(
            fileBytes = oversizedBytes,
            fileName = "huge_movie.mp4",
            uploaderUserId = "user_video_2",
            uploaderRole = "CUSTOMER"
        )

        assertTrue("Oversized video upload must fail", result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(result.exceptionOrNull()?.message?.contains("25 MB limit") == true)
    }
}
