package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.DirectUpiPaymentDialog
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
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
class EnvironmentSeparationAndPreviewParityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        FirestoreRepository.legacyBookingsOverrideForTesting = null
        RoamingRepository.initializeWithContext(context)
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
        RoamingRepository.logout()
    }

    @After
    fun tearDown() {
        FirestoreRepository.legacyBookingsOverrideForTesting = null
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
        RoamingRepository.logout()
    }

    @Test
    fun `demo mode isolates transient session disables persistence and simulates bookings safely`() = runBlocking {
        RoamingRepository.enterDemoMode()

        assertEquals(AppEnvironment.DEMO, RoamingRepository.activeEnvironment)
        assertEquals("DEMO_EXPLORER", RoamingRepository.currentSessionRole)
        assertNull("Demo session must never persist JWT to disk", AuthSessionStore.loadSession())
        assertNull("Demo token must never be populated", AuthSessionStore.getToken())
        assertFalse("Demo explorer cannot pass Admin auth", RoamingRepository.validateServerAuthorization("ADMIN", "demo_explorer", "APPROVE", null))
        assertFalse("Demo explorer cannot pass Operator auth", RoamingRepository.validateServerAuthorization("OPERATOR", "demo_explorer", "CREATE", null))
        assertFalse("Firestore writes must be blocked in DEMO", FirestoreRepository.isWritePermittedForEnvironment(AppEnvironment.DEMO))

        val bookingRes = RoamingRepository.createBookingWithBackend(
            itemId = "pkg_goa_1",
            itemTitle = "Goa Sun & Heritage Trail",
            category = "PACKAGE",
            operatorId = "op_goa",
            travelDate = "2026-12-20",
            quantity = 2,
            guestName = "Demo Guest",
            amountInr = 14999
        )
        assertTrue(bookingRes.isSuccess)
        val simBooking = bookingRes.getOrNull()!!
        assertTrue(simBooking.bookingId.startsWith("DEMO-"))
        assertEquals("SIMULATED", simBooking.status)
        assertEquals("SIMULATED_NO_PAYMENT", simBooking.paymentMode)
        assertNotEquals("RIQ506713", simBooking.referenceNumber)

        // Ensure legacy real customer bookings (e.g., RIQ506713) are completely blocked in DEMO
        FirestoreRepository.legacyBookingsOverrideForTesting = listOf(
            BookingRecord(
                bookingId = "RIQ506713",
                userId = "real_customer_1",
                itemTitle = "Real Customer Booking",
                category = "PACKAGE",
                amountPaidInr = 25000,
                status = "CONFIRMED",
                date = "2026-11-15",
                referenceNumber = "RIQ506713"
            )
        )
        val legacyInDemo = FirestoreRepository.fetchLegacyBookingsReadOnly()
        assertTrue("DEMO mode must never access real/legacy customer bookings", legacyInDemo.isEmpty())
    }

    @Test
    fun `demo mode blocks all real Direct UPI initiation and reconciliation paths`() = runBlocking {
        RoamingRepository.enterDemoMode()

        val simBooking = BookingRecord(
            bookingId = "DEMO-BK-999",
            userId = "demo_explorer",
            itemTitle = "Sample Demo Package",
            category = "PACKAGE",
            amountPaidInr = 12000,
            status = "SIMULATED",
            date = "2026-12-10",
            referenceNumber = "DEMO-REF-999"
        )

        var threwOnLocalUpi = false
        try {
            RoamingRepository.initiateDirectUpiPayment(simBooking, "upi_01")
        } catch (_: IllegalStateException) {
            threwOnLocalUpi = true
        }
        assertTrue("initiateDirectUpiPayment must throw IllegalStateException in DEMO", threwOnLocalUpi)

        val backendInit = RoamingRepository.initiateDirectUpiWithBackend(simBooking)
        assertTrue("initiateDirectUpiWithBackend must fail closed in DEMO", backendInit.isFailure)

        val backendReconcile = RoamingRepository.reconcileDirectUpiWithBackend(
            transactionId = "UPI-TEST-1",
            utrNumber = "423456789012",
            creditedAmountInr = 12000
        )
        assertTrue("reconcileDirectUpiWithBackend must fail closed in DEMO", backendReconcile.isFailure)
    }

    @Test
    fun `preview and production maintain isolated sessions and Firestore collections`() {
        // Store a Production session
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.setAuthenticatedTestSession(
            userId = "prod_user_1",
            email = "prod@roamingiq.in",
            fullName = "Production Traveler",
            role = "CUSTOMER",
            operatorId = null,
            token = "prod_jwt_token_111"
        )
        assertEquals("prod_jwt_token_111", AuthSessionStore.getToken())

        // Switch to PREVIEW -> Production token must be scrubbed and invisible
        RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
        assertNull(RoamingRepository.backendAuthToken)
        assertNull(RoamingRepository.currentSessionUser)
        assertNull(AuthSessionStore.getToken())

        // Store a distinct Preview session
        RoamingRepository.setAuthenticatedTestSession(
            userId = "preview_tester_2",
            email = "tester@roamingiq.in",
            fullName = "Preview Tester",
            role = "CUSTOMER",
            operatorId = null,
            token = "preview_jwt_token_222"
        )
        assertEquals("preview_jwt_token_222", AuthSessionStore.getToken())

        // Switch to DEMO -> Preview token must be scrubbed
        RoamingRepository.enterDemoMode()
        assertNull(RoamingRepository.backendAuthToken)
        assertNull(AuthSessionStore.getToken())

        // Switching back to PRODUCTION with clearSession = false restores only PRODUCTION's isolated store
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = false)
        assertEquals("prod_jwt_token_111", AuthSessionStore.getToken())

        // Firestore collections stay strictly namespaced per environment
        assertEquals("preview_bookings", FirestoreRepository.resolveCollectionName("bookings", AppEnvironment.PREVIEW))
        assertEquals("preview_bookings", FirestoreRepository.resolveCollectionName("preview_bookings", AppEnvironment.PREVIEW))
        assertEquals("bookings", FirestoreRepository.resolveCollectionName("bookings", AppEnvironment.PRODUCTION))
        assertEquals("demo_readonly_bookings", FirestoreRepository.resolveCollectionName("bookings", AppEnvironment.DEMO))
    }

    @Test
    fun `legacy v1 branding colors are normalized to RoamingIQ 2_1 theme parity defaults`() {
        val staleV1 = AppBranding(
            brandName = "RoamingIQ",
            tagline = "Your Trip. Your Budget. Our Plan.",
            primaryColorHex = "#FF6B18",
            secondaryColorHex = "#20D6C7",
            backgroundColorHex = "#0A2540",
            cardColorHex = "#112A45",
            headingText = "Welcome to RoamingIQ",
            brandingVersion = 1
        )

        val normalized = FirestoreRepository.normalizeBrandingForLatestTheme(staleV1)
        assertEquals("#F28C28", normalized.primaryColorHex)
        assertEquals("#153F3A", normalized.secondaryColorHex)
        assertEquals("#172B3A", normalized.backgroundColorHex)
        assertEquals("#1E3547", normalized.cardColorHex)
        assertEquals("Travel Smarter. Explore More.", normalized.tagline)
        assertTrue(normalized.brandingVersion >= 2)
    }

    @Test
    fun `home feed renders DEMO and PREVIEW environment badges cleanly without crashing`() {
        RoamingRepository.enterDemoMode()

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeFeedScreen(
                    onNavigateToActivities = {},
                    onNavigateToPackages = {},
                    onNavigateToItinerary = {},
                    onNavigateToCustomTrip = {},
                    onNavigateToCommunity = {},
                    onNavigateToBookings = {},
                    onNavigateToExplore = {},
                    onNavigateToProfile = {},
                    onSelectDestination = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("environment_indicator_badge").assertExists()
        composeTestRule.onNodeWithText("DEMO").assertExists()

        // Switch dynamically to PREVIEW Sandbox and verify badge updates cleanly
        composeTestRule.runOnUiThread {
            RoamingRepository.enterPreviewMode()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("environment_indicator_badge").assertExists()
        composeTestRule.onNodeWithText("PREVIEW").assertExists()
    }

    @Test
    fun `DirectUpiPaymentDialog blocks real UPI actions in DEMO mode`() {
        RoamingRepository.enterDemoMode()
        val demoBooking = BookingRecord(
            bookingId = "DEMO-BK-777",
            userId = "demo_explorer",
            itemTitle = "Konkan Explorer (Sample)",
            category = "PACKAGE",
            amountPaidInr = 12500,
            status = "SIMULATED",
            date = "2026-12-20",
            referenceNumber = "DEMO-REF-777"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                DirectUpiPaymentDialog(
                    booking = demoBooking,
                    onPaymentSubmitted = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("demo_payment_blocked_banner").assertExists()
        composeTestRule.onNodeWithTag("pay_with_google_pay_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("pay_with_razorpay_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("direct_upi_utr_input").assertDoesNotExist()
    }

    @Test
    fun `gateway endpoints exclude invented hostnames and fail closed without fake bookings`() = runBlocking {
        BackendClient.reset()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)

        assertEquals(
            "PRODUCTION_BASE_URL must default to the deployed Cloud Run URL",
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            BackendClient.PRODUCTION_BASE_URL
        )
        assertFalse(
            "PRODUCTION_BASE_URL must not contain unverified invented workers.dev subdomain",
            BackendClient.PRODUCTION_BASE_URL.contains("roamingiq-worker-gateway.roamingiq.workers.dev", ignoreCase = true)
        )
        assertTrue(
            "Default Cloud Run production backend endpoint must report configured",
            BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION)
        )
        assertFalse(
            "Preview must remain unconfigured by default and isolated from Production",
            BackendClient.isBackendEndpointConfigured(AppEnvironment.PREVIEW)
        )

        // When Backend Gateway URL is explicitly unconfigured, createBookingWithBackend must FAIL CLOSED in PRODUCTION
        // and never create a silent fake BK-... booking
        BackendClient.setBuildConfigUrlOverrideForTesting(AppEnvironment.PRODUCTION, "")
        assertFalse(
            "Unconfigured backend endpoint must report false",
            BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION)
        )
        val beforeCount = RoamingRepository.bookingsFlow.value.size
        val prodBookingAttempt = RoamingRepository.createBookingWithBackend(
            itemId = "pkg_goa_1",
            itemTitle = "Goa Sun & Heritage Trail",
            category = "PACKAGE",
            operatorId = "op_goa",
            travelDate = "2026-12-20",
            quantity = 2,
            guestName = "Prod Customer",
            amountInr = 14999
        )
        assertTrue("Production booking must fail closed when backend is unreachable/unconfigured", prodBookingAttempt.isFailure)
        assertEquals("No fake local booking may be added on backend failure", beforeCount, RoamingRepository.bookingsFlow.value.size)

        // Admin Central login must also fail closed with clear gateway diagnostic
        val (adminOk, adminMsg) = RoamingRepository.loginAdminBackend("admin@roamingiq.in", "AdminPass123")
        assertFalse("Admin login must fail closed when Worker gateway is unconfigured", adminOk)
        assertTrue(
            adminMsg.contains("Backend Gateway URL is not configured")
        )

        // Setting runtime Worker gateway URL scopes properly to the target environment
        BackendClient.setRuntimeGatewayUrl("https://roamingiq-worker-gateway.verified-acct.workers.dev", AppEnvironment.PRODUCTION)
        assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))
        assertFalse(BackendClient.isBackendEndpointConfigured(AppEnvironment.PREVIEW))
        BackendClient.setRuntimeGatewayUrl("", AppEnvironment.PRODUCTION)

        // Direct UPI client-side verification must always fail closed
        val (ok, msg) = RoamingRepository.verifyDirectUpiPayment("UPI-TXN-100", "412345678901", "Test", "ADMIN")
        assertFalse("Client-side Direct UPI verification must be blocked", ok)
        assertTrue(msg.contains("BLOCKED"))

        // Missing optional credentials must never crash repository or BuildConfig inspection
        assertTrue(BuildConfig.GOOGLE_MAPS_API_KEY.isEmpty())
        assertTrue(BuildConfig.CLOUDINARY_UPLOAD_PRESET.isEmpty())
        assertTrue(BuildConfig.RAZORPAY_KEY_ID.isEmpty())
        assertTrue(RoamingRepository.packagesFlow.value.isNotEmpty())
        assertTrue(RoamingRepository.activitiesFlow.value.isNotEmpty())
    }

    @Test
    fun `cold start resets DEMO to default non-DEMO environment and LoginScreen renders clean email password form`() {
        RoamingRepository.enterDemoMode()
        assertEquals(AppEnvironment.DEMO, RoamingRepository.activeEnvironment)

        // Re-initializing with context (simulating fresh app launch) must exit DEMO mode automatically
        RoamingRepository.initializeWithContext(context)
        assertNotEquals("App must not start in DEMO mode on launch", AppEnvironment.DEMO, RoamingRepository.activeEnvironment)
        assertEquals(AppEnvironment.PRODUCTION, RoamingRepository.activeEnvironment)

        composeTestRule.setContent {
            MyApplicationTheme {
                com.example.ui.screens.LoginScreen(
                    onLoginSuccess = {},
                    onNavigateToRegister = {},
                    onNavigateToForgot = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("login_email_input").assertExists()
        composeTestRule.onNodeWithTag("login_password_input").assertExists()
        composeTestRule.onNodeWithTag("login_submit_button").assertExists()
        // RoamingIQ 2.5.0: No demo or preview controls exposed in Production mode
        composeTestRule.onNodeWithTag("explore_demo_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("env_chip_preview").assertDoesNotExist()
    }
}
