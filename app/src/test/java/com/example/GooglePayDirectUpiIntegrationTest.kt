package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.DirectUpiPaymentDialog
import com.example.ui.screens.OperatorPortalScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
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
class GooglePayDirectUpiIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    private fun jsonResponse(req: okhttp3.Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()

    private fun sampleBooking(
        id: String = "BK-GPAY-101",
        category: String = "STAY",
        amountInr: Int = 6400
    ) = BookingRecord(
        bookingId = id,
        userId = "usr_cust_gpay",
        itemTitle = "Ocean Crest Beach Resort",
        category = category,
        amountPaidInr = amountInr,
        status = "PAYMENT_PENDING",
        date = "2026-12-10",
        referenceNumber = id,
        operatorId = "op_stays",
        guestName = "Rhea Sharma",
        itemId = if (category == "ITINERARY") "dest_goa_01" else "stay_01",
        paymentMode = "GOOGLE_PAY_DIRECT_UPI"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        GooglePayDirectUpiManager.resetForTesting()
        RoamingRepository.initializeWithContext(context)
        RoamingRepository.setActiveUpiConfigForTesting(
            BackendActiveUpiConfigResponse(
                live_payments_enabled = true,
                supported_apps = listOf(
                    BackendSupportedUpiAppDto("BHIM", "BHIM / Any UPI App", "in.org.npci.upiapp", true),
                    BackendSupportedUpiAppDto("GPAY", "Google Pay", "com.google.android.apps.nbu.paisa.user", true),
                    BackendSupportedUpiAppDto("PHONEPE", "PhonePe", "com.phonepe.app", true),
                    BackendSupportedUpiAppDto("PAYTM", "Paytm", "net.one97.paytm", true),
                    BackendSupportedUpiAppDto("QR_UPI", "Dynamic UPI QR & Copy VPA", "", true)
                )
            )
        )
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.setAuthenticatedTestSession(
            userId = "usr_cust_gpay",
            email = "rhea@roamingiq.in",
            fullName = "Rhea Sharma",
            role = "CUSTOMER",
            token = "jwt_gpay_cust"
        )
        RoamingRepository.bookings.clear()
        RoamingRepository.directUpiTransactions.clear()
        RoamingRepository.financialLedger.clear()
        RoamingRepository.itineraryAccessEntitlements.clear()
    }

    @After
    fun tearDown() {
        GooglePayDirectUpiManager.resetForTesting()
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
    }

    @Test
    fun `01 customer checkout renders PayPur secure checkout and omits Direct UPI QR manual UTR Google Pay and Razorpay`() {
        val booking = sampleBooking().copy(paymentMode = "PAYPUR")
        composeTestRule.setContent {
            MyApplicationTheme {
                DirectUpiPaymentDialog(
                    booking = booking,
                    onPaymentSubmitted = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("paypur_initiate_button").assertExists().assertIsEnabled()
        composeTestRule.onNodeWithTag("paypur_backend_status_text").assertExists()
        composeTestRule.onAllNodesWithText("PayPur", substring = true).onFirst().assertExists()

        // Retired Direct UPI / Google Pay / QR / manual UTR / Razorpay controls must not exist
        composeTestRule.onNodeWithTag("google_pay_only_option").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pay_with_google_pay_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("upi_method_GPAY").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dynamic_upi_qr_canvas").assertDoesNotExist()
        composeTestRule.onNodeWithTag("copy_upi_id_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("customer_utr_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("submit_utr_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pay_with_razorpay_button").assertDoesNotExist()
    }

    @Test
    fun `02 PayPur backend unavailable surfaces authoritative error banner and never displays success`() {
        var paypurInitiateCalled = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                if (chain.request().url.encodedPath == "/api/v1/payments/paypur/initiate") {
                    paypurInitiateCalled = true
                    jsonResponse(chain.request(), 503, """{"detail":"PayPur gateway is disabled (PAYPUR_ENABLED=false)."}""")
                } else {
                    jsonResponse(chain.request(), 410, """{"detail":"Retired gateway"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val booking = sampleBooking("BK-PAYPUR-503").copy(paymentMode = "PAYPUR")
        composeTestRule.setContent {
            MyApplicationTheme {
                DirectUpiPaymentDialog(
                    booking = booking,
                    onPaymentSubmitted = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("paypur_initiate_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            paypurInitiateCalled &&
                composeTestRule.onAllNodesWithTag("paypur_error_banner").fetchSemanticsNodes().isNotEmpty()
        }

        assertTrue("PayPur backend initiate endpoint must be invoked", paypurInitiateCalled)
        composeTestRule.onNodeWithTag("paypur_error_banner").assertExists()
        composeTestRule.onNodeWithText("Payment Verified").assertDoesNotExist()
    }

    @Test
    fun `03 explicit Intent targets Google Pay package and canonical roamingiq@dbs URI without invented mc`() {
        val uri1 = GooglePayDirectUpiManager.buildUpiUri(
            transactionRef = "RIQ101A",
            transactionNote = "RoamingIQ BK-101",
            amountInr = 6400
        )
        val uri2 = GooglePayDirectUpiManager.buildUpiUri(
            transactionRef = "RIQ101B",
            transactionNote = "RoamingIQ BK-101",
            amountInr = 6400
        )

        assertEquals("upi", uri1.scheme)
        assertEquals("pay", uri1.host)
        assertEquals("roamingiq@dbs", uri1.getQueryParameter("pa"))
        assertEquals("AKASH NANDKUMAR WANVE", uri1.getQueryParameter("pn"))
        assertEquals("6400", uri1.getQueryParameter("am"))
        assertEquals("INR", uri1.getQueryParameter("cu"))
        assertEquals("RIQ101A", uri1.getQueryParameter("tr"))
        assertNull("Unverified merchant category code (mc) must not be invented", uri1.getQueryParameter("mc"))
        assertNotEquals("Each retry attempt must carry a unique tr", uri1.getQueryParameter("tr"), uri2.getQueryParameter("tr"))

        val explicitIntent = GooglePayDirectUpiManager.createGooglePayIntent(uri1.toString())
        assertEquals(Intent.ACTION_VIEW, explicitIntent.action)
        assertEquals("com.google.android.apps.nbu.paisa.user", explicitIntent.`package`)
        assertEquals(uri1, explicitIntent.data)
    }

    @Test
    fun `04 parseUpiActivityResponse handles SUCCESS SUBMITTED CANCELLED FAILURE and strips sensitive extras`() {
        val successIntent = Intent().apply {
            putExtra("response", "txnId=UPI99887766&responseCode=00&Status=SUCCESS&txnRef=RIQ101A&ApprovalRefNo=APR4455&token=should_not_appear")
        }
        val parsedSuccess = GooglePayDirectUpiManager.parseUpiActivityResponse(successIntent, Activity.RESULT_OK)
        assertEquals("SUCCESS", parsedSuccess.status)
        assertEquals("UPI99887766", parsedSuccess.txnId)
        assertEquals("RIQ101A", parsedSuccess.txnRef)
        assertEquals("APR4455", parsedSuccess.approvalRefNo)
        assertFalse(parsedSuccess.sanitizedSummary.contains("should_not_appear"))

        val submittedIntent = Intent().apply {
            putExtra("response", "txnId=UPI112233&Status=Submitted&txnRef=RIQ101A")
        }
        assertEquals("SUBMITTED", GooglePayDirectUpiManager.parseUpiActivityResponse(submittedIntent, Activity.RESULT_OK).status)

        val cancelledEmpty = GooglePayDirectUpiManager.parseUpiActivityResponse(null, Activity.RESULT_CANCELED)
        assertEquals("CANCELLED", cancelledEmpty.status)

        val failureIntent = Intent().apply {
            putExtra("response", "Status=FAILURE&responseCode=Z9&txnRef=RIQ101A")
        }
        assertEquals("FAILURE", GooglePayDirectUpiManager.parseUpiActivityResponse(failureIntent, Activity.RESULT_OK).status)
    }

    @Test
    fun `05 double-tap launch guard prevents concurrent Google Pay launches for same booking`() {
        assertTrue(GooglePayDirectUpiManager.tryAcquireLaunchGuard("BK-LOCK-1"))
        assertFalse("Concurrent tap must be blocked while launch guard is held", GooglePayDirectUpiManager.tryAcquireLaunchGuard("BK-LOCK-1"))
        GooglePayDirectUpiManager.releaseLaunchGuard("BK-LOCK-1")
        assertTrue(GooglePayDirectUpiManager.tryAcquireLaunchGuard("BK-LOCK-1"))
    }

    @Test
    fun `06 retired Direct UPI fails closed while PayPur initiate and status polling require server verification`() = runBlocking {
        var settledByBackend = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/payments/paypur/initiate" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","order_id":"pp_ord_06","booking_id":"BK-PAYPUR-06","pay_url":"https://upi.paypur.in/pay/pp_ord_06","amount":"999.00","amount_inr":999,"gateway":"PAYPUR"}"""
                    )
                    path == "/api/v1/payments/paypur/status/pp_ord_06" -> {
                        val st = if (settledByBackend) "SUCCESS" else "INITIATED"
                        val vs = if (settledByBackend) "VERIFIED" else "PENDING_VERIFICATION"
                        jsonResponse(
                            req, 200,
                            """{"status":"$st","verification_status":"$vs","order_id":"pp_ord_06","txn_id":"txn_pp_06","booking_id":"BK-PAYPUR-06","amount_inr":999.0}"""
                        )
                    }
                    path == "/api/v1/bookings" -> {
                        val bs = if (settledByBackend) "PAID" else "PAYMENT_PENDING"
                        jsonResponse(
                            req, 200,
                            """[{"id":"BK-PAYPUR-06","user_id":"usr_cust_gpay","item_title":"Goa Itinerary","category":"ITINERARY","amount_paid_inr":999,"status":"$bs","date":"2026-12-10","reference_number":"BK-PAYPUR-06","operator_id":"op_roamingiq","guest_name":"Rhea Sharma","item_id":"dest_goa_01","passenger_count":1,"payment_mode":"PAYPUR"}]"""
                        )
                    }
                    else -> jsonResponse(req, 410, """{"detail":"Retired gateway"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val booking = sampleBooking("BK-PAYPUR-06", category = "ITINERARY", amountInr = 999).copy(paymentMode = "PAYPUR")
        RoamingRepository.bookings.add(booking)

        // Retired Direct UPI initiation must fail closed
        val legacyRes = RoamingRepository.initiateGooglePayUpiWithBackend(booking)
        assertTrue(legacyRes.isFailure)

        // Authoritative PayPur initiation returns order_id & pay_url without marking booking PAID client-side
        val initRes = RoamingRepository.initiatePayPurPaymentWithBackend(booking)
        assertTrue(initRes.isSuccess)
        val initiated = initRes.getOrThrow()
        assertEquals("pp_ord_06", initiated.order_id)
        assertEquals("https://upi.paypur.in/pay/pp_ord_06", initiated.pay_url)
        assertEquals("PAYMENT_PENDING", RoamingRepository.bookings.find { it.bookingId == "BK-PAYPUR-06" }?.status)

        // Pre-settlement backend status remains PENDING_VERIFICATION
        val preStatus = RoamingRepository.fetchPayPurStatusWithBackend("pp_ord_06").getOrThrow()
        assertEquals("PENDING_VERIFICATION", preStatus.verification_status)
        assertEquals("PAYMENT_PENDING", RoamingRepository.bookings.find { it.bookingId == "BK-PAYPUR-06" }?.status)

        // Once backend confirms settlement, status refresh updates booking from server
        settledByBackend = true
        val postStatus = RoamingRepository.fetchPayPurStatusWithBackend("pp_ord_06").getOrThrow()
        assertEquals("SUCCESS", postStatus.status)
        assertEquals("VERIFIED", postStatus.verification_status)
        assertEquals("PAID", RoamingRepository.bookings.find { it.bookingId == "BK-PAYPUR-06" }?.status)
    }

    @Test
    fun `07 retired Direct UPI admin reconcile fails closed while PayPur admin governance and historical archive work`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/admin/payments/paypur/config" -> jsonResponse(
                        req, 200,
                        """{"primary_gateway":"PAYPUR","paypur_enabled":false,"payu_enabled":false,"api_key_configured":true,"signing_secret_configured":true,"masked_api_key":"pp_t****9999","base_url":"https://upi.paypur.in","fallback_direct_upi_enabled":false,"legacy_razorpay_read_only":true}"""
                    )
                    path == "/api/v1/admin/payments/paypur/transactions" -> jsonResponse(
                        req, 200,
                        """{"transactions":[{"id":"pp_tx_1","order_id":"pp_ord_adm_1","txn_id":"txn_adm_1","booking_id":"BK-ADM-1","user_id":"usr_1","amount_inr":6400.0,"currency":"INR","product_info":"Goa Stay","status":"INITIATED","verification_status":"PENDING_VERIFICATION","created_at":1700000000.0,"updated_at":1700000000.0}],"count":1}"""
                    )
                    path == "/api/v1/admin/payments/paypur/pp_ord_adm_1/reconcile" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","order_id":"pp_ord_adm_1","txn_id":"txn_adm_1","booking_id":"BK-ADM-1","booking_status":"PAID","duplicate_prevented":false}"""
                    )
                    path == "/api/v1/payments/direct-upi/transactions" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","transactions":[{"id":"HIST-UPI-1","booking_id":"BK-OLD-1","user_id":"usr_1","customer_name":"Rhea Sharma","upi_id":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":4500,"reference_number":"REF-OLD","utr_number":"UTR445566778899","status":"VERIFIED","initiated_by":"usr_1","created_at":1700000000.0}]}"""
                    )
                    path == "/api/v1/payments/financial-ledger" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","entries":[{"id":"ldg_pp_1","booking_id":"BK-ADM-1","transaction_id":"pp_ord_adm_1","payment_method":"PAYPUR","amount_inr":6400,"transaction_type":"CREDIT","reference_id":"txn_adm_1","initiated_by":"usr_1","confirmed_by":"admin_01","created_at":1700000100.0}]}"""
                    )
                    else -> jsonResponse(req, 410, """{"detail":"Retired endpoint"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("admin_01", "admin@roamingiq.in", "Admin", "ADMIN", token = "jwt_admin")

        // Retired Direct UPI write actions must fail closed
        assertTrue(RoamingRepository.reconcileAdminGooglePayWithBackend("PAY-OLD", "APPROVE", "stmt ref 12345").isFailure)
        assertTrue(RoamingRepository.updateAdminUpiConfigWithBackend("x@y", "Test").isFailure)

        // Historical Direct UPI archive remains readable in read-only mode
        val histRes = RoamingRepository.fetchAdminGooglePayQueueWithBackend()
        assertTrue(histRes.isSuccess)
        assertEquals(1, RoamingRepository.directUpiTransactions.size)

        // PayPur admin governance & reconciliation work authoritatively
        val cfg = RoamingRepository.fetchAdminPayPurConfigWithBackend().getOrThrow()
        assertEquals("PAYPUR", cfg.primary_gateway)
        assertFalse(cfg.paypur_enabled)
        assertFalse(cfg.fallback_direct_upi_enabled)

        val txns = RoamingRepository.fetchAdminPayPurTransactionsWithBackend().getOrThrow()
        assertEquals(1, txns.transactions.size)

        val rec = RoamingRepository.reconcileAdminPayPurWithBackend("pp_ord_adm_1").getOrThrow()
        assertEquals("SUCCESS", rec.status)
        assertEquals("PAID", rec.booking_status)

        val auditRes = RoamingRepository.fetchAdminPaymentAuditHistoryWithBackend("BK-ADM-1").getOrThrow()
        assertEquals(1, auditRes.size)
        assertEquals("PAYPUR_CREDIT", auditRes.first().eventType)
    }

    @Test
    fun `08 demo mode fails closed for PayPur and retired Direct UPI repository initiation`() = runBlocking {
        RoamingRepository.enterDemoMode()
        val booking = sampleBooking("BK-DEMO-1").copy(paymentMode = "PAYPUR")
        assertTrue(RoamingRepository.initiatePayPurPaymentWithBackend(booking).isFailure)
        assertTrue(RoamingRepository.initiateGooglePayUpiWithBackend(booking).isFailure)
    }

    @Test
    fun `09 operator portal hides Accept Booking and avoids Total Paid label on unverified Google Pay bookings`() {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when (path) {
                    "/api/v1/operators/me/bookings" -> jsonResponse(
                        req,
                        200,
                        """[{"id":"BK-OP-WAIT","user_id":"usr_cust_1","item_title":"Unverified Villa Stay","category":"STAY","amount_paid_inr":6400,"status":"AWAITING_UPI_VERIFICATION","date":"2026-12-20","reference_number":"BK-OP-WAIT","operator_id":"op_stays","guest_name":"Rhea Sharma","item_id":"stay_01","passenger_count":2,"payment_mode":"GOOGLE_PAY_DIRECT_UPI"}]"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"ok"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession(
            userId = "usr_op_01",
            email = "op@roamingiq.in",
            fullName = "Ocean Crest Host",
            role = "OPERATOR",
            operatorId = "op_stays",
            token = "jwt_op_01"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                OperatorPortalScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("operator_tab_Bookings").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("operator_portal_list").performScrollToNode(hasTestTag("operator_booking_BK-OP-WAIT"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Unverified Villa Stay").assertExists()
        composeTestRule.onNodeWithText("Total Paid by Guest", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Booking Amount", substring = true).assertExists()
        composeTestRule.onNodeWithText("Pending Verification", substring = true).assertExists()
        composeTestRule.onNodeWithText("Accept Booking").assertDoesNotExist()
    }

    @Test
    fun `10 multi-UPI intent generation supports GPay PhonePe Paytm BHIM and generic Intent chooser`() {
        val uri = GooglePayDirectUpiManager.buildUpiUri(
            merchantVpa = "roamingiq@dbs",
            payeeName = "AKASH NANDKUMAR WANVE",
            transactionRef = "RIQMULTI10",
            transactionNote = "RoamingIQ eSIM Order",
            amountInr = 1499
        ).toString()

        val gpayIntent = GooglePayDirectUpiManager.createUpiIntent(uri, "GPAY")
        assertEquals(Intent.ACTION_VIEW, gpayIntent.action)
        assertEquals("com.google.android.apps.nbu.paisa.user", gpayIntent.`package`)
        assertEquals(Uri.parse(uri), gpayIntent.data)

        val phonePeIntent = GooglePayDirectUpiManager.createUpiIntent(uri, "PHONEPE")
        assertEquals("com.phonepe.app", phonePeIntent.`package`)
        assertEquals(Uri.parse(uri), phonePeIntent.data)

        val paytmIntent = GooglePayDirectUpiManager.createUpiIntent(uri, "PAYTM")
        assertEquals("net.one97.paytm", paytmIntent.`package`)
        assertEquals(Uri.parse(uri), paytmIntent.data)

        val bhimDirectIntent = GooglePayDirectUpiManager.createUpiIntent(uri, "BHIM_DIRECT")
        assertEquals("in.org.npci.upiapp", bhimDirectIntent.`package`)
        assertEquals(Uri.parse(uri), bhimDirectIntent.data)

        val chooserIntent = GooglePayDirectUpiManager.createLaunchIntentWithChooserFallback(context, uri, "BHIM")
        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        @Suppress("DEPRECATION")
        val target = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(target)
        assertEquals(Intent.ACTION_VIEW, target?.action)
        assertEquals(Uri.parse(uri), target?.data)
        assertNull("Generic UPI chooser intent must not hardcode a single package", target?.`package`)
    }

    @Test
    fun `11 dynamic UPI QR code matrix encodes complete upi pay URI with active VPA amount and reference`() {
        val uri1 = GooglePayDirectUpiManager.buildUpiUri(
            merchantVpa = "roamingiq@dbs",
            payeeName = "AKASH NANDKUMAR WANVE",
            transactionRef = "RIQQR001",
            transactionNote = "RoamingIQ Order 1",
            amountInr = 1499
        ).toString()
        val uri2 = GooglePayDirectUpiManager.buildUpiUri(
            merchantVpa = "roamingiq@dbs",
            payeeName = "AKASH NANDKUMAR WANVE",
            transactionRef = "RIQQR002",
            transactionNote = "RoamingIQ Order 2",
            amountInr = 2499
        ).toString()
        val qr1 = GooglePayDirectUpiManager.generateUpiQrMatrix(uri1)
        val qr2 = GooglePayDirectUpiManager.generateUpiQrMatrix(uri2)
        assertTrue("QR matrix size must be a valid ISO QR dimension (>= 21)", qr1.size >= 21)
        assertEquals(qr1.size, qr1[0].size)
        // Top-left finder pattern corner (0,0) is always dark (true) in ISO/IEC 18004
        assertTrue(qr1[0][0])
        assertTrue(qr1[0][6])
        assertTrue(qr1[6][0])
        // Different orders must produce distinct QR matrices (never static/decorative)
        var differs = false
        for (r in qr1.indices) {
            for (c in qr1[r].indices) {
                if (r < qr2.size && c < qr2[r].size && qr1[r][c] != qr2[r][c]) {
                    differs = true
                    break
                }
            }
        }
        assertTrue("Dynamic QR matrix must change across different order references/amounts", differs)
    }

    @Test
    fun `12 MerchantUpiObserverService filters non-whitelisted apps rejects OTP PIN password and extracts credit amount and 12-digit UTR`() {
        val whitelisted = setOf(
            "com.dbs.in.digitalbank",
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app"
        )

        // 1. Non-whitelisted package ignored
        val nonWhitelisted = MerchantUpiObserverService.parseAndFilterNotification(
            packageName = "com.whatsapp",
            title = "Payment alert",
            text = "Rs. 1499 credited to your account via UPI Ref 633445566778",
            allowedPackages = whitelisted
        )
        assertNull(nonWhitelisted)

        // 2. OTP / UPI PIN / Password strictly rejected
        val otpNotif = MerchantUpiObserverService.parseAndFilterNotification(
            packageName = "com.dbs.in.digitalbank",
            title = "DBS Bank OTP",
            text = "Your OTP for Rs. 1499 credit transaction is 448812. Do not share OTP or UPI PIN.",
            allowedPackages = whitelisted
        )
        assertNull("OTP and PIN notifications must never be collected", otpNotif)

        // 3. Valid incoming credit notification extracted accurately
        val creditNotif = MerchantUpiObserverService.parseAndFilterNotification(
            packageName = "com.dbs.in.digitalbank",
            title = "DBS Bank Alert",
            text = "INR 1,499.00 credited to A/c XX4411 via UPI Ref 633445566778.",
            observedAtEpochSec = 1733000000.0,
            allowedPackages = whitelisted
        )
        assertNotNull(creditNotif)
        assertEquals("com.dbs.in.digitalbank", creditNotif?.bankPackage)
        assertEquals(1499, creditNotif?.amountInr)
        assertEquals("633445566778", creditNotif?.utrNumber)
    }
}

