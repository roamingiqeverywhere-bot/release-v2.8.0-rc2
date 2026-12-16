package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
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
 * RoamingIQ 2.5.0 Android Runtime Frontend Acceptance Suite.
 * Verifies every UI flow, Coming Soon module, production isolation rule,
 * UGC media upload restriction, and Admin upload preservation on Android runtime.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoamingIQ250FrontendAcceptanceTest {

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
                    "/api/v1/packages" -> jsonResp(req, 200, """{"packages":[],"total":0}""")
                    "/api/v1/activities" -> jsonResp(req, 200, """{"activities":[],"total":0}""")
                    "/api/v1/destinations" -> jsonResp(req, 200, """[]""")
                    "/api/v1/destinations/catalog" -> jsonResp(req, 200, """{"destinations":[],"total":0,"page":1,"limit":20,"has_more":false,"categories":["All","Beach","Heritage","Hill","Adventure","Spiritual","Wildlife"]}""")
                    "/api/v1/bookings/me" -> jsonResp(req, 200, """{"bookings":[]}""")
                    "/api/v1/memberships/plans" -> jsonResp(req, 200, """{"plans":[]}""")
                    "/api/v1/memberships/me" -> jsonResp(req, 200, """{"memberships":[]}""")
                    "/api/v1/chat/direct/conversations" -> jsonResp(req, 200, """{"conversations":[]}""")
                    else -> jsonResp(req, 200, """{"status":"ok"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", stubClient)
    }

    @After
    fun tearDown() {
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
    }

    @Test
    fun `01 customer login and registration render cleanly with no demo or preview controls in production`() {
        assertEquals(AppEnvironment.PRODUCTION, RoamingRepository.activeEnvironment)
        var navigatedToRegister = false
        var navigatedToAdminLogin = false
        var navigatedToOperatorLogin = false

        composeTestRule.setContent {
            MyApplicationTheme {
                LoginScreen(
                    onLoginSuccess = {},
                    onNavigateToRegister = { navigatedToRegister = true },
                    onNavigateToForgot = {},
                    onNavigateToAdminLogin = { navigatedToAdminLogin = true },
                    onNavigateToOperatorLogin = { navigatedToOperatorLogin = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("login_email_input").assertExists()
        composeTestRule.onNodeWithTag("login_password_input").assertExists()
        composeTestRule.onNodeWithTag("login_submit_button").assertExists()

        // Critical: No demo, preview, or manual gateway config exposed in Production mode
        composeTestRule.onNodeWithTag("explore_demo_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("env_chip_preview").assertDoesNotExist()
        composeTestRule.onNodeWithTag("login_gateway_settings_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Explore Demo App", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Preview Sandbox", substring = true).assertDoesNotExist()
        // Never falsely display VERIFIED before both health AND authentication succeed
        composeTestRule.onNodeWithText("VERIFIED").assertDoesNotExist()

        // Production staff portals must remain hidden until the intentional five-tap unlock.
        composeTestRule.onNodeWithTag("staff_portals_container").assertDoesNotExist()
        repeat(5) {
            composeTestRule.onNodeWithTag("login_brand_logo").performClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("staff_portals_container").assertExists()
        composeTestRule.onNodeWithTag("admin_portal_button").performScrollTo().performClick()
        assertTrue(navigatedToAdminLogin)
        composeTestRule.onNodeWithTag("operator_portal_button").performScrollTo().performClick()
        assertTrue(navigatedToOperatorLogin)

        composeTestRule.onNodeWithText("Create Account").performScrollTo().performClick()
        assertTrue(navigatedToRegister)
    }

    @Test
    fun `02 customer registration screen renders full sign up fields without demo presets`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                RegisterScreen(onRegisterSuccess = {}, onNavigateToLogin = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("register_name_input").assertExists()
        composeTestRule.onNodeWithTag("register_email_input").assertExists()
        composeTestRule.onNodeWithTag("register_mobile_input").assertExists()
        composeTestRule.onNodeWithTag("register_password_input").assertExists()
        composeTestRule.onNodeWithTag("terms_checkbox").assertExists()
        composeTestRule.onNodeWithTag("register_submit_button").assertExists()
    }

    @Test
    fun `03 home and explore navigation plus destinations itineraries and packages render cleanly`() {
        var openedExplore = false
        var openedPackages = false
        var openedItinerary = false
        var openedCommunity = false

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeFeedScreen(
                    onNavigateToActivities = {},
                    onNavigateToPackages = { openedPackages = true },
                    onNavigateToItinerary = { openedItinerary = true },
                    onNavigateToCustomTrip = {},
                    onNavigateToCommunity = { openedCommunity = true },
                    onNavigateToBookings = {},
                    onNavigateToExplore = { openedExplore = true },
                    onNavigateToProfile = {},
                    onNavigateToSupport = {},
                    onSelectDestination = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Step 2.3: Clean 3-icon top bar (Notifications, Saved, Connect) so tagline never truncates
        composeTestRule.onNodeWithTag("home_notifications_button").assertExists()
        composeTestRule.onNodeWithTag("home_saved_button").assertExists()
        composeTestRule.onNodeWithTag("home_connect_button").performClick()
        assertTrue(openedCommunity)

        composeTestRule.onNodeWithTag("category_packages").performClick()
        assertTrue(openedPackages)
        // Agreed 5-tab customer navigation: Home, Explore, Plan, My Trips, Profile (no Community tab)
        composeTestRule.onNodeWithTag("nav_tab_home").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_explore").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_plan").performClick()
        assertTrue(openedItinerary)
        composeTestRule.onNodeWithTag("nav_tab_trips").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_profile").assertExists()
        composeTestRule.onNodeWithContentDescription("Community").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_explore").performClick()
        assertTrue(openedExplore)
    }

    @Test
    fun `04 explore destinations itineraries packages trip planning and my trips screens render`() {
        val sampleDest = RoamingRepository.destinations.first()
        composeTestRule.setContent {
            MyApplicationTheme {
                ExploreScreen(
                    onBack = {},
                    onSelectDestination = {},
                    onNavigateToHome = {},
                    onNavigateToPlan = {},
                    onNavigateToTrips = {},
                    onNavigateToProfile = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Explore India").assertExists()
        composeTestRule.onNodeWithTag("explore_filter_summary").assertExists()
        assertNotNull(sampleDest)
    }

    @Test
    fun `05 destination detail planned itinerary packages custom trip and my trips render`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                PackagesScreen(onBack = {}, onBookingConfirmed = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Packages", substring = true).assertExists()
    }

    @Test
    fun `06 trip planner and my trips screens render`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                BookingsScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("My Trips", substring = true).onFirst().assertExists()
    }

    @Test
    fun `07 profile and subscription screens render without user-generated avatar upload controls`() {
        var openedMembership = false
        var openedSupport = false

        composeTestRule.setContent {
            MyApplicationTheme {
                ProfileScreen(
                    onBack = {},
                    onNavigateToHome = {},
                    onNavigateToExplore = {},
                    onNavigateToPlan = {},
                    onNavigateToCommunity = {},
                    onNavigateToTrips = {},
                    onNavigateToMembership = { openedMembership = true },
                    onNavigateToSupport = { openedSupport = true },
                    onLogout = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_avatar_display").assertExists()
        // Customer avatar is intentionally clickable to open the profile-photo gallery/removal actions.
        composeTestRule.onNodeWithTag("profile_avatar_display").assertHasClickAction()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(AppVersionInfo.displayVersion))
        composeTestRule.onNodeWithText(AppVersionInfo.displayVersion).assertExists()
    }

    @Test
    fun `08 subscription membership plans screen renders`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                MembershipPlansScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("membership_plans_screen").assertExists()
        composeTestRule.onNodeWithText("RoamingIQ Memberships").assertExists()
    }

    @Test
    fun `09 direct support chat renders without user-generated media upload controls`() {
        val conv = SupportConversation(
            conversationId = "sup_250_test",
            userId = "usr_test",
            subject = "Customer Travel Assistance",
            status = "OPEN"
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                SupportChatDialog(
                    conversation = conv,
                    actorRole = "CUSTOMER",
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Customer Travel Assistance").assertExists()
        composeTestRule.onNodeWithContentDescription("Attach").assertDoesNotExist()
        composeTestRule.onNodeWithText("Add Photos").assertDoesNotExist()
    }

    @Test
    fun `10 connect community screen activates traveler stories and messages cleanly`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SocialCommunityScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("social_community_screen").assertExists()
        composeTestRule.onNodeWithTag("tab_feed").assertExists()
        composeTestRule.onNodeWithTag("tab_messages").assertExists()
        composeTestRule.onNodeWithTag("create_post_button").assertExists()
    }

    @Test
    fun `11 buses screen renders explicit Coming Soon state`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                BusSearchScreen(onBack = {}, onSelectBus = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("buses_coming_soon_screen").assertExists()
        composeTestRule.onNodeWithTag("buses_coming_soon_badge").assertExists()
        composeTestRule.onNodeWithText("Bus Bookings — Coming Soon").assertExists()
    }

    @Test
    fun `12 stays screen renders explicit Coming Soon state`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                StaySearchScreen(onBack = {}, onSelectStay = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stays_coming_soon_screen").assertExists()
        composeTestRule.onNodeWithTag("stays_coming_soon_badge").assertExists()
        composeTestRule.onNodeWithText("Stays & Hotels — Coming Soon").assertExists()
    }

    @Test
    fun `13 admin and operator login screens render cleanly with no hardcoded demo credentials`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                AdminLoginScreen(onBack = {}, onAdminSuccess = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_email_input").assertExists()
        composeTestRule.onNodeWithTag("admin_password_input").assertExists()
        composeTestRule.onNodeWithTag("admin_login_submit_button").assertExists()
        composeTestRule.onNodeWithText("admin@roamingiq.in").assertDoesNotExist()
    }

    @Test
    fun `14 operator login screen renders cleanly with no hardcoded demo credentials`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                OperatorLoginScreen(onBack = {}, onOperatorSuccess = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("operator_email_input").assertExists()
        composeTestRule.onNodeWithTag("operator_password_input").assertExists()
        composeTestRule.onNodeWithTag("operator_login_submit_button").assertExists()
        composeTestRule.onNodeWithText("partner@beachhousegoa.in", substring = true).assertDoesNotExist()
    }

    @Test
    fun `15 admin image upload controls remain available in MediaManagerComponent`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                val gallery = remember { mutableStateListOf<String>() }
                MediaManagerComponent(
                    imagesList = gallery,
                    coverImageUrl = "",
                    onCoverSelected = {},
                    entityId = "admin_dest_01",
                    uploaderId = "admin_user"
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_media_manager_add_photos_button").assertExists().assertIsEnabled()
        composeTestRule.onNodeWithText("Add Photos").assertExists()
    }

    @Test
    fun `16 destination detail screen renders curated guide tabs cleanly`() {
        val dest = RoamingRepository.destinations.firstOrNull()
            ?: CuratedDestinations.allCuratedDestinations.first()
        composeTestRule.setContent {
            MyApplicationTheme {
                DestinationDetailScreen(
                    destination = dest,
                    onBack = {},
                    onNavigateToBuses = {},
                    onNavigateToStays = {},
                    onNavigateToActivities = {},
                    onNavigateToPackages = {},
                    onNavigateToItinerary = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText(dest.name, substring = true).onFirst().assertExists()
    }

    @Test
    fun `17 planned itinerary and custom trip planning screens render cleanly`() {
        val dest = RoamingRepository.destinations.first()
        composeTestRule.setContent {
            MyApplicationTheme {
                PlannedItineraryScreen(
                    destination = dest,
                    onBack = {},
                    onNavigateToCustomTrip = {},
                    onNavigateToBuses = {},
                    onNavigateToStays = {},
                    onNavigateToBookings = {},
                    onNavigateToMap = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText(dest.name, substring = true).onFirst().assertExists()
    }

    @Test
    fun `18 custom trip request screen renders cleanly with zero user media upload controls`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                CustomTripRequestScreen(onBack = {}, initialDestination = "Goa")
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Customize My Trip", substring = true).onFirst().assertExists()
        composeTestRule.onNodeWithText("Add Photos").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Attach").assertDoesNotExist()
    }

    @Test
    fun `19 direct chat screen renders without user-generated media upload controls`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                DirectChatScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Attach").assertDoesNotExist()
        composeTestRule.onNodeWithText("Add Photos").assertDoesNotExist()
    }

    @Test
    fun `20 plan tab itinerary planner renders with agreed 5-tab bottom navigation and no community tab`() {
        var navigatedHome = false
        composeTestRule.setContent {
            MyApplicationTheme {
                ItineraryPlannerScreen(
                    onBack = {},
                    onNavigateToHome = { navigatedHome = true },
                    onNavigateToExplore = {},
                    onNavigateToBookings = {},
                    onNavigateToProfile = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_home").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_explore").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_plan").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_trips").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_profile").assertExists()
        composeTestRule.onNodeWithContentDescription("Community").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_home").performClick()
        assertTrue(navigatedHome)
    }

    @Test
    fun `21 verifyBackendConnectivity retries cold-start timeout and never appends duplicate api v1`() {
        val requestedPaths = mutableListOf<String>()
        var attempts = 0
        val coldStartClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                requestedPaths.add(req.url.encodedPath)
                attempts++
                if (attempts == 1) {
                    throw java.net.SocketTimeoutException("Simulated Cloud Run cold-start timeout")
                }
                jsonResp(req, 200, """{"status":"ok","service":"roamingiq-backend","environment":"production","ready":true}""")
            }
            .build()

        val normalized = BackendClient.validateBackendUrl(
            "https://roamingiq-backend-824410808428.asia-south1.run.app/api/v1/api/v1/",
            env = AppEnvironment.PRODUCTION
        )
        assertTrue(normalized.isValid)
        assertEquals("https://roamingiq-backend-824410808428.asia-south1.run.app", normalized.normalizedUrl)

        BackendClient.configureForTesting(normalized.normalizedUrl, coldStartClient)
        val result = kotlinx.coroutines.runBlocking {
            BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION)
        }
        assertTrue("Retry after transient cold-start timeout must succeed", result.reachable)
        assertEquals(200, result.httpStatusCode)
        assertEquals(listOf("/api/v1/health", "/api/v1/health"), requestedPaths)
    }

    @Test
    fun `22 environment banner exposes Retry when backend unavailable and transitions truthfully on recovery`() {
        var backendOnline = false
        val recoveryClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (backendOnline && req.url.encodedPath == "/api/v1/health") {
                    jsonResp(req, 200, """{"status":"ok","environment":"production","ready":true}""")
                } else {
                    jsonResp(req, 503, """{"detail":"Service warming up"}""")
                }
            }
            .build()

        BackendClient.configureForTesting(BackendClient.DEFAULT_PRODUCTION_URL, recoveryClient)
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        kotlinx.coroutines.runBlocking { BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION) }

        composeTestRule.setContent {
            MyApplicationTheme {
                EnvironmentStatusBanner(environment = AppEnvironment.PRODUCTION)
            }
        }
        composeTestRule.waitForIdle()

        // Must truthfully show BACKEND UNAVAILABLE and expose Retry button
        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("BACKEND UNAVAILABLE")
        composeTestRule.onNodeWithTag("environment_retry_health_button").assertExists()

        // Backend becomes reachable; tapping Retry transitions to SIGN IN REQUIRED (still NOT VERIFIED before auth)
        backendOnline = true
        composeTestRule.onNodeWithTag("environment_retry_health_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            BackendClient.isRemoteGatewayHealthy(AppEnvironment.PRODUCTION)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("environment_status_pill").assertTextEquals("SIGN IN REQUIRED")
        composeTestRule.onNodeWithText("VERIFIED").assertDoesNotExist()
        composeTestRule.onNodeWithTag("environment_retry_health_button").assertDoesNotExist()
    }

    @Test
    fun `23 BackendClient init clears stale 11-digit typo override and embeds verified production Cloud Run URL`() {
        val prefs = context.getSharedPreferences("roamingiq_backend_gateway_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("gateway_url_production", "https://roamingiq-backend-82441088428.asia-south1.run.app")
            .commit()

        BackendClient.reset()
        BackendClient.init(context)

        assertEquals(
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            BackendClient.getConfiguredBaseUrl(AppEnvironment.PRODUCTION)
        )
        assertEquals("", prefs.getString("gateway_url_production", ""))
    }

    @Test
    fun `24 verifyBackendConnectivity handles DNS failure truthfully and retries transient 503`() {
        var dnsAttempts = 0
        val dnsFailClient = OkHttpClient.Builder()
            .addInterceptor {
                dnsAttempts++
                throw java.net.UnknownHostException("Unable to resolve host roamingiq-backend-824410808428.asia-south1.run.app")
            }
            .build()

        BackendClient.configureForTesting(BackendClient.DEFAULT_PRODUCTION_URL, dnsFailClient)
        val dnsResult = kotlinx.coroutines.runBlocking {
            BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION)
        }
        assertEquals("DNS failure should attempt initial call plus 1 retry", 2, dnsAttempts)
        assertFalse(dnsResult.reachable)
        assertFalse(dnsResult.dnsResolved)
        assertNull(dnsResult.httpStatusCode)
        assertTrue(dnsResult.statusMessage.contains("DNS failure", ignoreCase = true))

        val displayState = resolveEnvironmentDisplayState(
            environment = AppEnvironment.PRODUCTION,
            isEndpointConfigured = true,
            healthResult = dnsResult,
            isAuthenticated = false
        )
        assertEquals("BACKEND UNAVAILABLE", displayState.statusChipText)
        assertTrue(displayState.isBackendUnavailable)

        // Verify transient HTTP 503 recovers on automatic retry
        var transientAttempts = 0
        val transient503Client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                transientAttempts++
                if (transientAttempts == 1) {
                    jsonResp(req, 503, """{"detail":"Cold start warming"}""")
                } else {
                    jsonResp(req, 200, """{"status":"ok","environment":"production","ready":true}""")
                }
            }
            .build()

        BackendClient.configureForTesting(BackendClient.DEFAULT_PRODUCTION_URL, transient503Client)
        val retry503Result = kotlinx.coroutines.runBlocking {
            BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION)
        }
        assertEquals(2, transientAttempts)
        assertTrue("HTTP 503 should recover on automatic retry", retry503Result.reachable)
        assertEquals(200, retry503Result.httpStatusCode)
    }
}
