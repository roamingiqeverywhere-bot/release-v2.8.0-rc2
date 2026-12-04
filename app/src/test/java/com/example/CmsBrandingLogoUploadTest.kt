package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppBranding
import com.example.data.FirestoreRepository
import com.example.data.RoamingRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CmsBrandingLogoUploadTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    RoamingRepository.initializeWithContext(context)
  }

  @Test
  fun testDraftBrandingPersistenceForAllThreeLogos() {
    val mainLogo = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Fmain_logo%2Flogo_main.png?alt=media"
    val splashLogo = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Fsplash_logo%2Flogo_splash.png?alt=media"
    val loginLogo = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Flogin_logo%2Flogo_login.png?alt=media"

    val draft = AppBranding(
      brandName = "RoamingIQ Custom",
      tagline = "Explore Maharashtra Together",
      mainLogoUrl = mainLogo,
      splashLogoUrl = splashLogo,
      loginLogoUrl = loginLogo
    )

    // 1. Save Draft
    RoamingRepository.saveBrandingDraft(draft, context)

    // 2. Load Draft
    val loadedDraft = RoamingRepository.loadBrandingDraft(context)
    assertEquals(mainLogo, loadedDraft.mainLogoUrl)
    assertEquals(splashLogo, loadedDraft.splashLogoUrl)
    assertEquals(loginLogo, loadedDraft.loginLogoUrl)
    assertEquals("RoamingIQ Custom", loadedDraft.brandName)
  }

  @Test
  fun testPublishBrandingUpdatesFlowAndRestartCache() {
    val mainLogo = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Fmain_logo%2Fpublished_main.jpg?alt=media"
    val splashLogo = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Fsplash_logo%2Fpublished_splash.jpg?alt=media"
    val loginLogo = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Flogin_logo%2Fpublished_login.jpg?alt=media"

    val published = AppBranding(
      brandName = "RoamingIQ Live",
      tagline = "Your Trip. Your Budget.",
      mainLogoUrl = mainLogo,
      splashLogoUrl = splashLogo,
      loginLogoUrl = loginLogo
    )

    // 1. Publish Branding
    RoamingRepository.publishBranding(published, context)

    // 2. Flow immediately emits the published branding
    val currentFlowValue = RoamingRepository.brandingFlow.value
    assertEquals(mainLogo, currentFlowValue.mainLogoUrl)
    assertEquals(splashLogo, currentFlowValue.splashLogoUrl)
    assertEquals(loginLogo, currentFlowValue.loginLogoUrl)
    assertTrue(currentFlowValue.published)

    // 3. Simulate cold app restart: re-initialize with context
    RoamingRepository.initializeWithContext(context)
    assertEquals(mainLogo, RoamingRepository.branding.mainLogoUrl)
    assertEquals(splashLogo, RoamingRepository.branding.splashLogoUrl)
    assertEquals(loginLogo, RoamingRepository.branding.loginLogoUrl)
  }

  @Test
  fun testRestorePreviousBrandingRestoresAllLogos() {
    val originalMain = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Fmain_logo%2Foriginal.png?alt=media"
    val originalSplash = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Fsplash_logo%2Foriginal_splash.png?alt=media"
    val originalLogin = "https://firebasestorage.googleapis.com/v0/b/bucket/o/cms%2Fbranding%2Flogin_logo%2Foriginal_login.png?alt=media"

    val v1 = AppBranding(
      brandName = "V1",
      mainLogoUrl = originalMain,
      splashLogoUrl = originalSplash,
      loginLogoUrl = originalLogin
    )
    RoamingRepository.publishBranding(v1, context)

    val v2 = AppBranding(
      brandName = "V2",
      mainLogoUrl = "https://new.url/main.png",
      splashLogoUrl = "https://new.url/splash.png",
      loginLogoUrl = "https://new.url/login.png"
    )
    RoamingRepository.publishBranding(v2, context)

    // Restore previous
    RoamingRepository.restorePreviousBranding()
    assertEquals(originalMain, RoamingRepository.branding.mainLogoUrl)
    assertEquals(originalSplash, RoamingRepository.branding.splashLogoUrl)
    assertEquals(originalLogin, RoamingRepository.branding.loginLogoUrl)
  }

  @Test
  fun testUploadBrandingValidationWithEmptyUri() = runBlocking {
    val invalidUri = android.net.Uri.parse("file:///non_existent_file.jpg")
    val result = FirestoreRepository.uploadBrandingImageToStorage(context, "main_logo", invalidUri)
    assertTrue("Upload with non-existent file should fail gracefully", result.isFailure)
    val error = result.exceptionOrNull()
    assertNotNull(error)
  }
}
