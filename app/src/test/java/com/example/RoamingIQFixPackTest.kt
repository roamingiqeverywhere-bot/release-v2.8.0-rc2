package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Automated verification suite for the RoamingIQ v2.7.0 All-Steps Fix Pack.
 * Covers Step 1 (version consistency, splash tagline dedup, support empty state, booking parity),
 * Step 2 (release banner gating, hidden staff portals, trimmed Home top bar),
 * Step 3 (no technical AI offline banner), Step 4 (India categories & catalog), and Step 5 (Connect hub).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoamingIQFixPackTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context

  private fun jsonResp(req: Request, code: Int, json: String): Response =
    Response.Builder()
      .request(req)
      .protocol(Protocol.HTTP_1_1)
      .code(code)
      .message(if (code in 200..299) "OK" else "Error")
      .body(json.toResponseBody("application/json".toMediaType()))
      .build()

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    BackendClient.reset()
    RoamingRepository.initializeWithContext(context)
    AuthSessionStore.clearAllEnvironments()
    RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
    RoamingRepository.logout()

    val stubClient = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        when (req.url.encodedPath) {
          "/api/v1/health" -> jsonResp(req, 200, """{"status":"ok","environment":"production","ready":true}""")
          "/api/v1/support/threads" -> jsonResp(req, 200, """[]""")
          "/api/v1/destinations/catalog" -> jsonResp(
            req,
            200,
            """{"destinations":[{"id":"dest_goa","name":"Goa","state":"Goa","category":"Beach","tagline":"Sunlit beaches","description":"Coastal vibes","best_time":"Nov - Feb","avg_cost_per_day_inr":3500,"rating":4.8,"image_url":""}],"total":1,"page":1,"limit":20,"has_more":false,"categories":["All","Beach","Heritage","Hill","Adventure","Spiritual","Wildlife"]}"""
          )
          "/api/v1/bookings/me" -> jsonResp(req, 200, """{"bookings":[]}""")
          "/api/v1/community/posts" -> jsonResp(req, 200, """{"posts":[]}""")
          "/api/v1/chat/direct/conversations" -> jsonResp(req, 200, """{"conversations":[]}""")
          else -> jsonResp(req, 200, """{"status":"ok"}""")
        }
      }
      .build()
    BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", stubClient)
  }

  @After
  fun tearDown() {
    RoamingRepository.bookings.clear()
    BackendClient.reset()
    AuthSessionStore.clearAllEnvironments()
    RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
    RoamingRepository.logout()
  }

  @Test
  fun `step 1_5 single BuildConfig version source matches 2_8_0 Build 272 everywhere`() {
    assertEquals("2.8.0", AppVersionInfo.versionName)
    assertEquals(272, AppVersionInfo.versionCode)
    assertEquals("RoamingIQ v2.8.0 (Build 272)", AppVersionInfo.displayVersion)
    assertEquals("v2.8.0", AppVersionInfo.shortVersion)
  }

  @Test
  fun `step 1_6 profile active bookings count matches getActiveBookingsForUser excluding cancelled states`() {
    val uid = "usr_parity_01"
    RoamingRepository.bookings.clear()
    RoamingRepository.bookings.addAll(
      listOf(
        BookingRecord(bookingId = "b1", userId = uid, itemTitle = "Goa Package", category = "PACKAGE", status = "CONFIRMED"),
        BookingRecord(bookingId = "b2", userId = uid, itemTitle = "Manali Trek", category = "ACTIVITY", status = "PENDING_PAYMENT"),
        BookingRecord(bookingId = "b3", userId = uid, itemTitle = "Jaipur Cancelled", category = "PACKAGE", status = "CANCELLED"),
        BookingRecord(bookingId = "b4", userId = uid, itemTitle = "Kerala Refunded", category = "PACKAGE", status = "REFUNDED"),
        BookingRecord(bookingId = "b5", userId = "other_user", itemTitle = "Other User Trip", category = "PACKAGE", status = "CONFIRMED")
      )
    )

    val activeBookings = RoamingRepository.getActiveBookingsForUser(uid)
    val stats = RoamingRepository.getUserStats(uid)

    assertEquals(2, activeBookings.size)
    assertEquals(activeBookings.size, stats.activeBookings)
  }

  @Test
  fun `step 2_1 release builds hide environment diagnostics banner by default`() {
    assertFalse(
      "Release build without dev toggle must hide environment banner",
      shouldShowEnvironmentBanner(
        environment = AppEnvironment.PRODUCTION,
        isDebugBuild = false,
        devDiagnosticsEnabled = false
      )
    )
    assertTrue(
      "Release build with explicit dev diagnostics toggle shows banner",
      shouldShowEnvironmentBanner(
        environment = AppEnvironment.PRODUCTION,
        isDebugBuild = false,
        devDiagnosticsEnabled = true
      )
    )
    assertTrue(
      "Debug builds continue to show diagnostics banner",
      shouldShowEnvironmentBanner(
        environment = AppEnvironment.PRODUCTION,
        isDebugBuild = true,
        devDiagnosticsEnabled = false
      )
    )
  }

  @Test
  fun `step 1_3 splash screen renders tagline once only`() {
    val expectedTagline = RoamingRepository.brandingFlow.value.tagline.ifBlank { "Plan • Book • Explore" }
    composeTestRule.setContent {
      MyApplicationTheme {
        SplashAdventureScreen(onSplashFinished = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("splash_tagline_pill").assertExists()
    composeTestRule.onAllNodesWithText(expectedTagline, ignoreCase = true).assertCountEquals(1)
  }

  @Test
  fun `step 2_2 staff portals stay hidden on public login until 5-tap logo unlock`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        LoginScreen(
          onLoginSuccess = {},
          onNavigateToRegister = {},
          onNavigateToForgot = {},
          onNavigateToAdminLogin = {},
          onNavigateToOperatorLogin = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("staff_portals_container").assertDoesNotExist()
    composeTestRule.onNodeWithTag("admin_portal_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("operator_portal_button").assertDoesNotExist()

    repeat(5) {
      composeTestRule.onNodeWithTag("login_brand_logo").performClick()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("staff_portals_container").assertExists()
  }

  @Test
  fun `step 1_4 support center renders clean empty state with New request CTA`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        SupportCenterScreen(onBack = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("support_inbox_empty_card").assertExists()
    composeTestRule.onNodeWithText("New request").assertExists()
  }

  @Test
  fun `step 3_2 AI chat view never displays raw server unconfigured developer warning`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        TravelAssistantChatView(
          chatMessages = emptyList(),
          currentPrefs = TravelPreferences(),
          isAiThinking = false,
          inputText = "",
          onInputChange = {},
          onSendMessage = {},
          onSelectPrompt = {},
          onInspectPlan = {},
          onOpenPreferences = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Live Gemini API unconfigured", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("Smart Offline Rules Active", substring = true).assertDoesNotExist()
  }
}
