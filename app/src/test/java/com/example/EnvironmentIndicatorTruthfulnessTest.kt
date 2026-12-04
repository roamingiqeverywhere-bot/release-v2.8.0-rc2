package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EnvironmentIndicatorTruthfulnessTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
    }

    @After
    fun tearDown() {
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
    }

    private fun jsonResp(req: Request, code: Int, json: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun `01 resolveEnvironmentDisplayState enforces strict truth across Production Preview and Demo`() {
        // Production unconfigured -> Backend Unavailable
        val prodUnconf = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PRODUCTION,
            isEndpointConfigured = false,
            healthResult = null,
            isAuthenticated = false
        )
        assertFalse(prodUnconf.isProductionVerified)
        assertTrue(prodUnconf.isBackendUnavailable)
        assertEquals("BACKEND UNAVAILABLE", prodUnconf.statusChipText)

        // Production configured but health failed -> Backend Unavailable even if authenticated flag is true
        val failedHealth = BackendHealthCheckResult(
            environment = AppEnvironment.PRODUCTION,
            configuredUrl = "https://prod.example-gateway.workers.dev",
            isConfigured = true,
            isHttps = true,
            dnsResolved = true,
            resolvedHostIp = "1.2.3.4",
            reachable = false,
            httpStatusCode = 503,
            statusMessage = "degraded"
        )
        val prodUnhealthyEvenIfAuth = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PRODUCTION,
            isEndpointConfigured = true,
            healthResult = failedHealth,
            isAuthenticated = true
        )
        assertFalse("Unhealthy backend must NEVER mark Production as verified", prodUnhealthyEvenIfAuth.isProductionVerified)
        assertTrue(prodUnhealthyEvenIfAuth.isBackendUnavailable)
        assertEquals("BACKEND UNAVAILABLE", prodUnhealthyEvenIfAuth.statusChipText)

        // Production healthy but unauthenticated -> Sign In Required (NOT Verified)
        val healthyProd = failedHealth.copy(reachable = true, httpStatusCode = 200, statusMessage = "ok")
        val prodHealthyNoAuth = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PRODUCTION,
            isEndpointConfigured = true,
            healthResult = healthyProd,
            isAuthenticated = false
        )
        assertFalse("Unauthenticated Production must NOT display as verified", prodHealthyNoAuth.isProductionVerified)
        assertFalse(prodHealthyNoAuth.isBackendUnavailable)
        assertEquals("SIGN IN REQUIRED", prodHealthyNoAuth.statusChipText)

        // Production healthy AND authenticated -> Verified
        val prodVerified = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PRODUCTION,
            isEndpointConfigured = true,
            healthResult = healthyProd,
            isAuthenticated = true
        )
        assertTrue(prodVerified.isProductionVerified)
        assertFalse(prodVerified.isBackendUnavailable)
        assertEquals("VERIFIED", prodVerified.statusChipText)

        // Preview unavailable vs online -> always clearly Preview
        val previewOffline = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PREVIEW,
            isEndpointConfigured = false,
            healthResult = null,
            isAuthenticated = false
        )
        assertTrue(previewOffline.isPreview)
        assertTrue(previewOffline.isBackendUnavailable)
        assertFalse(previewOffline.isProductionVerified)
        assertTrue(previewOffline.subtitle.contains("Preview", ignoreCase = true))

        val previewOnline = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PREVIEW,
            isEndpointConfigured = true,
            healthResult = healthyProd.copy(environment = AppEnvironment.PREVIEW),
            isAuthenticated = true
        )
        assertTrue(previewOnline.isPreview)
        assertFalse(previewOnline.isProductionVerified)
        assertEquals("PREVIEW SANDBOX", previewOnline.statusChipText)

        // Demo -> Simulated, never real auth
        val demoState = resolveEnvironmentDisplayState(
            environment = AppEnvironment.DEMO,
            isEndpointConfigured = true,
            healthResult = healthyProd,
            isAuthenticated = true
        )
        assertTrue(demoState.isDemo)
        assertFalse(demoState.isProductionVerified)
        assertTrue(demoState.statusChipText.contains("NOT REAL AUTH", ignoreCase = true))
        assertTrue(demoState.subtitle.contains("Simulated", ignoreCase = true))
    }

    @Test
    fun `02 UI EnvironmentStatusBanner and ProfileScreen react accurately from Unavailable to Production Verified and Logout`() {
        var healthUp = false
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when (req.url.encodedPath) {
                    "/api/v1/health" -> {
                        if (healthUp) {
                            jsonResp(req, 200, """{"status":"ok","environment":"production","ready":true}""")
                        } else {
                            jsonResp(req, 503, """{"status":"degraded_missing_upstream","ready":false,"detail":"UPSTREAM_API_BASE missing"}""")
                        }
                    }
                    "/api/v1/auth/login" -> {
                        jsonResp(
                            req,
                            200,
                            """{"status":"SUCCESS","user_id":"usr_live_1","email":"live@roamingiq.in","full_name":"Live Traveler","role":"CUSTOMER","token":"eyJ_live_jwt"}"""
                        )
                    }
                    else -> jsonResp(req, 404, """{"detail":"not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://gateway.test.workers.dev", mockClient)
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)

        composeTestRule.setContent {
            MyApplicationTheme {
                ProfileScreen(
                    onBack = {},
                    onNavigateToHome = {},
                    onNavigateToExplore = {},
                    onNavigateToPlan = {},
                    onNavigateToCommunity = {},
                    onNavigateToTrips = {},
                    onNavigateToMembership = {},
                    onNavigateToSupport = {},
                    onLogout = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Step 1: Health not checked / failed -> BACKEND UNAVAILABLE
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("BACKEND UNAVAILABLE")
        composeTestRule.onNodeWithText("Production (Backend Unavailable)", substring = true).assertExists()

        // Probe failing 503 health -> still BACKEND UNAVAILABLE
        runBlocking { BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("BACKEND UNAVAILABLE")

        // Step 2: Health becomes 200 OK before auth -> SIGN IN REQUIRED (NOT VERIFIED)
        healthUp = true
        runBlocking { BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("SIGN IN REQUIRED")
        composeTestRule.onNodeWithText("Production (Unverified Session)", substring = true).assertExists()

        // Step 3: Real auth succeeds alongside healthy backend -> VERIFIED
        val (ok, _) = runBlocking { RoamingRepository.loginCustomerBackend("live@roamingiq.in", "StrongPass#123") }
        assertTrue(ok)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("VERIFIED")
        composeTestRule.onNodeWithText("Production Verified Traveler", substring = true).assertExists()

        // Step 4: Logout clears verified status immediately
        composeTestRule.runOnUiThread {
            RoamingRepository.logout()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("SIGN IN REQUIRED")
    }

    @Test
    fun `03 BookingsScreen displays Demo warning and never presents Demo as real bookings`() {
        RoamingRepository.enterDemoMode()

        composeTestRule.setContent {
            MyApplicationTheme {
                BookingsScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("environment_indicator_badge").assertExists()
        composeTestRule.onNodeWithText("DEMO").assertExists()
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("SIMULATED • NOT REAL AUTH")
        composeTestRule.onNodeWithTag("demo_bookings_notice_banner").assertExists()
        composeTestRule.onNodeWithText("Simulated Demo (Not Real Booking)").assertExists()
    }

    @Test
    fun `04 OperatorLoginScreen and LoginScreen display Backend Unavailable honestly`() {
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)

        composeTestRule.setContent {
            MyApplicationTheme {
                OperatorLoginScreen(onBack = {}, onOperatorSuccess = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("environment_indicator_badge").assertExists()
        composeTestRule.onNodeWithText("PRODUCTION").assertExists()
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("BACKEND UNAVAILABLE")
    }
}
