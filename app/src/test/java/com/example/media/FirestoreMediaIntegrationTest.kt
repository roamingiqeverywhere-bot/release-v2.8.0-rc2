package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppBranding
import com.example.data.DirectUpiTransaction
import com.example.data.FirestoreRepository
import com.example.data.RoamingRepository
import com.example.data.media.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirestoreMediaIntegrationTest {

    private lateinit var context: Context
    private lateinit var fakeMediaService: FakeMediaStorageService
    private lateinit var testImageFile: File

    class FakeMediaStorageService : MediaStorageService {
        var lastUploadRequest: MediaUploadRequest? = null
        var uploadCount = 0
        var shouldFail = false

        override suspend fun uploadImage(
            request: MediaUploadRequest,
            onProgress: ((Float) -> Unit)?
        ): Result<MediaUploadResult> {
            uploadCount++
            lastUploadRequest = request
            if (shouldFail) {
                return Result.failure(IOException("Simulated storage backend failure"))
            }
            onProgress?.invoke(1.0f)
            return Result.success(
                MediaUploadResult(
                    publicId = "${request.category.folder}/test_asset_${System.currentTimeMillis()}",
                    secureUrl = "https://res.cloudinary.com/roamingiq/image/upload/v1700000000/${request.category.folder}/test_asset.webp",
                    format = "webp",
                    bytes = request.fileBytes.size.toLong(),
                    width = 800,
                    height = 600,
                    category = request.category,
                    sha256Hash = "mock_sha256_hash"
                )
            )
        }

        override suspend fun uploadVideo(
            fileBytes: ByteArray,
            fileName: String,
            uploaderUserId: String,
            uploaderRole: String,
            onProgress: ((Float) -> Unit)?
        ): Result<MediaUploadResult> {
            return Result.failure(UnsupportedOperationException("Video upload is temporarily disabled."))
        }

        override suspend fun isAvailable(): Boolean = true

        override fun getTransformedUrl(
            originalUrl: String,
            width: Int?,
            height: Int?,
            quality: String
        ): String {
            if (!originalUrl.contains("res.cloudinary.com")) return originalUrl
            return "$originalUrl?w=$width"
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        RoamingRepository.initializeWithContext(context)
        FirestoreRepository.initContext(context)

        fakeMediaService = FakeMediaStorageService()
        MediaServiceFactory.setMediaServiceForTesting(fakeMediaService)

        // Create a local temporary test image file
        testImageFile = File(context.cacheDir, "test_input_image.png")
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        FileOutputStream(testImageFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
        }
        bitmap.recycle()
    }

    @After
    fun tearDown() {
        MediaServiceFactory.reset()
        if (testImageFile.exists()) {
            testImageFile.delete()
        }
    }

    @Test
    fun testExistingExternalUrlsPreservedWithoutStorageCall() = runBlocking {
        val existingUnsplash = "https://images.unsplash.com/photo-1544620347-c4fd4a3d5957"
        val result = FirestoreRepository.uploadImageToStorage("prop_1", "op_1", existingUnsplash) { _ -> }

        assertTrue(result.isSuccess)
        assertEquals(existingUnsplash, result.getOrThrow())
        assertEquals(0, fakeMediaService.uploadCount) // Zero storage calls for existing external URLs
    }

    @Test
    fun testExistingExternalUrlsInBrandingPreservedWithoutStorageCall() = runBlocking {
        val existingLogo = "https://images.unsplash.com/photo-branding-logo"
        val result = FirestoreRepository.uploadBrandingImageToStorage(context, "main_logo", Uri.parse(existingLogo))

        assertTrue(result.isSuccess)
        assertEquals(existingLogo, result.getOrThrow())
        assertEquals(0, fakeMediaService.uploadCount)
    }

    @Test
    fun testOperatorPropertyImageUploadFlow() = runBlocking {
        var progressCalled = false
        val uriStr = Uri.fromFile(testImageFile).toString()

        val result = FirestoreRepository.uploadImageToStorage(
            context = context,
            propertyId = "hotel_grand_01",
            operatorId = "operator_taj",
            imageUriStr = uriStr,
            onProgress = { prog -> if (prog > 0f) progressCalled = true }
        )

        assertTrue(result.isSuccess)
        val uploadUrl = result.getOrThrow()
        assertTrue(uploadUrl.startsWith("https://res.cloudinary.com/"))
        assertEquals(1, fakeMediaService.uploadCount)

        val captured = fakeMediaService.lastUploadRequest
        assertNotNull(captured)
        assertEquals(MediaCategory.OPERATOR_PROPERTY, captured?.category)
        assertEquals("operator_taj", captured?.uploaderUserId)
        assertEquals("OPERATOR", captured?.uploaderRole)
        assertEquals("hotel_grand_01", captured?.entityId)
        assertTrue(progressCalled)
    }

    @Test
    fun testAdminDestinationImageUploadFlow() = runBlocking {
        val uri = Uri.fromFile(testImageFile)
        val result = FirestoreRepository.uploadDestinationImage(
            context = context,
            destId = "dest_alibaug",
            adminId = "admin_master",
            imageUri = uri
        )

        assertTrue(result.isSuccess)
        assertEquals(1, fakeMediaService.uploadCount)

        val captured = fakeMediaService.lastUploadRequest
        assertNotNull(captured)
        assertEquals(MediaCategory.DESTINATION_GALLERY, captured?.category)
        assertEquals("admin_master", captured?.uploaderUserId)
        assertEquals("ADMIN", captured?.uploaderRole)
        assertEquals("dest_alibaug", captured?.entityId)
    }

    @Test
    fun testUserAvatarUploadFlow() = runBlocking {
        val uri = Uri.fromFile(testImageFile)
        val result = FirestoreRepository.uploadUserAvatar(
            context = context,
            userId = "traveler_55",
            imageUri = uri
        )

        assertTrue(result.isSuccess)
        assertEquals(1, fakeMediaService.uploadCount)

        val captured = fakeMediaService.lastUploadRequest
        assertNotNull(captured)
        assertEquals(MediaCategory.USER_AVATAR, captured?.category)
        assertEquals("traveler_55", captured?.uploaderUserId)
        assertEquals("CUSTOMER", captured?.uploaderRole)
        assertEquals("traveler_55", captured?.entityId)
    }

    @Test
    fun testCommunityImageUploadFlow() = runBlocking {
        val uri = Uri.fromFile(testImageFile)
        val result = FirestoreRepository.uploadCommunityImage(
            context = context,
            userId = "trekker_77",
            uploaderRole = "CUSTOMER",
            imageUri = uri,
            postTag = "post_kalsubai_01"
        )

        assertTrue(result.isSuccess)
        assertEquals(1, fakeMediaService.uploadCount)

        val captured = fakeMediaService.lastUploadRequest
        assertNotNull(captured)
        assertEquals(MediaCategory.COMMUNITY_POST, captured?.category)
        assertEquals("trekker_77", captured?.uploaderUserId)
        assertEquals("CUSTOMER", captured?.uploaderRole)
        assertEquals("post_kalsubai_01", captured?.entityId)
    }

    @Test
    fun testStorageFailureReturnsFailureResultGracefully() = runBlocking {
        fakeMediaService.shouldFail = true
        val uri = Uri.fromFile(testImageFile)

        val result = FirestoreRepository.uploadDestinationImage(
            context = context,
            destId = "dest_failed",
            adminId = "admin_master",
            imageUri = uri
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Simulated storage backend failure") == true)
    }

    @Test
    fun testFirestoreRegressionPreservesTransactionsAndBranding() {
        // Verify UPI Transaction model & integrity
        val sampleTxn = DirectUpiTransaction(
            transactionId = "tx_cloud_test_100",
            bookingId = "bk_999",
            customerId = "user_42",
            customerName = "Cloud Traveler",
            upiAccountId = "acc_01",
            upiIdUsed = "roaming@upi",
            payeeName = "RoamingIQ",
            amountInr = 1500,
            referenceNumber = "REF-100",
            userSubmittedUtr = "123456789012",
            status = "AWAITING_VERIFICATION",
            createdAt = "2026-11-03T10:00:00Z"
        )
        assertEquals("tx_cloud_test_100", sampleTxn.transactionId)
        assertEquals(1500, sampleTxn.amountInr)

        // Verify AppBranding model & local caching
        val branding = AppBranding(
            brandName = "RoamingIQ Verified",
            tagline = "Cloud Verified Travel",
            mainLogoUrl = "https://res.cloudinary.com/roamingiq/image/upload/v1/logo.webp"
        )
        RoamingRepository.saveBrandingDraft(branding, context)
        val loaded = RoamingRepository.loadBrandingDraft(context)
        assertEquals("RoamingIQ Verified", loaded.brandName)
        assertEquals("https://res.cloudinary.com/roamingiq/image/upload/v1/logo.webp", loaded.mainLogoUrl)
    }

    @Test
    fun testUploadedUrlsPersistAcrossAppRestart() {
        val uploadedMainLogo = "https://res.cloudinary.com/roamingiq/image/upload/v1/cms/main_logo.webp"
        val uploadedSplashLogo = "https://res.cloudinary.com/roamingiq/image/upload/v1/cms/splash_logo.webp"
        val uploadedLoginLogo = "https://res.cloudinary.com/roamingiq/image/upload/v1/cms/login_logo.webp"

        val updatedBranding = AppBranding(
            brandName = "RoamingIQ Production",
            mainLogoUrl = uploadedMainLogo,
            splashLogoUrl = uploadedSplashLogo,
            loginLogoUrl = uploadedLoginLogo
        )

        // Publish to trigger persistent cache write
        RoamingRepository.publishBranding(updatedBranding, context)

        // Simulate app restart by re-initializing from context
        RoamingRepository.initializeWithContext(context)

        val currentBranding = RoamingRepository.brandingFlow.value
        assertEquals("Main logo must persist across app restart", uploadedMainLogo, currentBranding.mainLogoUrl)
        assertEquals("Splash logo must persist across app restart", uploadedSplashLogo, currentBranding.splashLogoUrl)
        assertEquals("Login logo must persist across app restart", uploadedLoginLogo, currentBranding.loginLogoUrl)
        assertEquals("Brand name must persist across app restart", "RoamingIQ Production", currentBranding.brandName)
    }
}
