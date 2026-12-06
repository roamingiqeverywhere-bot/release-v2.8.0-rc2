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
    fun `01 customer checkout renders unified multi-UPI options dynamic QR copy buttons UTR submission and omits Razorpay`() {
        val booking = sampleBooking()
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

        composeTestRule.onNodeWithTag("google_pay_only_option").assertExists()
        composeTestRule.onNodeWithTag("pay_with_google_pay_button").assertExists().assertIsEnabled()
        composeTestRule.onAllNodesWithText("roamingiq@dbs", substring = true).onFirst().assertExists()
        composeTestRule.onAllNodesWithText("AKASH NANDKUMAR WANVE", substring = true).onFirst().assertExists()

        // Multi-UPI app options, dynamic QR, copy controls, and UTR submission must exist
        composeTestRule.onNodeWithTag("upi_method_BHIM").assertExists()
        composeTestRule.onNodeWithTag("upi_method_GPAY").assertExists()
        composeTestRule.onNodeWithTag("upi_method_PHONEPE").assertExists()
        composeTestRule.onNodeWithTag("upi_method_PAYTM").assertExists()
        composeTestRule.onNodeWithTag("upi_method_QR_UPI").assertExists()
        composeTestRule.onNodeWithTag("dynamic_upi_qr_canvas").assertExists()
        composeTestRule.onNodeWithTag("copy_upi_id_button").assertExists()
        composeTestRule.onNodeWithTag("copy_amount_button").assertExists()
        composeTestRule.onNodeWithTag("copy_reference_button").assertExists()
        composeTestRule.onNodeWithTag("customer_utr_input").assertExists()
        composeTestRule.onNodeWithTag("submit_utr_button").assertExists()

        // Legacy Razorpay gateway button must not exist
        composeTestRule.onNodeWithTag("pay_with_razorpay_button").assertDoesNotExist()
    }

    @Test
    fun `02 Google Pay unavailable shows exact installation error and does not fallback to generic UPI`() {
        GooglePayDirectUpiManager.googlePayAvailabilityOverride = { false }
        var initiateCalled = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                if (chain.request().url.encodedPath == "/api/payments/upi/initiate") {
                    initiateCalled = true
                }
                jsonResponse(chain.request(), 404, """{"detail":"Not called"}""")
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val booking = sampleBooking("BK-GPAY-UNAVAIL")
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

        composeTestRule.onNodeWithTag("pay_with_google_pay_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("google_pay_unavailable_banner").assertExists()
        composeTestRule.onNodeWithText(GooglePayDirectUpiManager.NOT_INSTALLED_MESSAGE).assertExists()
        assertTrue(GooglePayDirectUpiManager.flowState.value is GooglePayFlowState.GooglePayUnavailable)
        assertFalse("Must fail before initiating or launching any fallback chooser", initiateCalled)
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
    fun `06 initiate and response keep booking pending verification and NEVER confirm from client callback`() = runBlocking {
        var settledByAdmin = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/payments/upi/initiate" -> jsonResponse(
                        req, 200,
                        """{"status":"INITIATED","verification_status":"INITIATED","booking_status":"PAYMENT_PENDING","payment_id":"PAY-GPAY-01","transaction_id":"PAY-GPAY-01","booking_id":"BK-GPAY-06","transaction_ref":"RIQBK06A","reference_number":"RIQBK06A","merchant_vpa":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":999,"currency":"INR","payment_app":"GOOGLE_PAY","payment_app_package":"com.google.android.apps.nbu.paisa.user","upi_intent_uri":"upi://pay?pa=roamingiq@ptyes&pn=RoamingIQ&tr=RIQBK06A&tn=RoamingIQ%20BK-GPAY-06&am=999&cu=INR","verification_automated":false,"message":"Initiated"}"""
                    )
                    path == "/api/payments/upi/response" -> jsonResponse(
                        req, 200,
                        """{"payment_id":"PAY-GPAY-01","transaction_id":"PAY-GPAY-01","booking_id":"BK-GPAY-06","transaction_ref":"RIQBK06A","merchant_vpa":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":999,"currency":"INR","upi_txn_id":"UPI99001122","gpay_response_status":"SUCCESS","verification_status":"PENDING_VERIFICATION","booking_status":"AWAITING_UPI_VERIFICATION","message":"Pending verification"}"""
                    )
                    path == "/api/payments/PAY-GPAY-01/status" -> {
                        val vs = if (settledByAdmin) "SUCCESS" else "PENDING_VERIFICATION"
                        val bs = if (settledByAdmin) "PAID" else "AWAITING_UPI_VERIFICATION"
                        val inv = if (settledByAdmin) "\"RIQ-INV-BK-GPAY-06\"" else "null"
                        jsonResponse(
                            req, 200,
                            """{"payment_id":"PAY-GPAY-01","transaction_id":"PAY-GPAY-01","booking_id":"BK-GPAY-06","transaction_ref":"RIQBK06A","merchant_vpa":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":999,"currency":"INR","upi_txn_id":"UPI99001122","verification_status":"$vs","booking_status":"$bs","invoice_number":$inv}"""
                        )
                    }
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val booking = sampleBooking("BK-GPAY-06", category = "ITINERARY", amountInr = 999)
        val initRes = RoamingRepository.initiateGooglePayUpiWithBackend(booking)
        assertTrue(initRes.isSuccess)
        val initiated = initRes.getOrThrow()
        assertEquals("roamingiq@ptyes", initiated.upiIdUsed)
        assertEquals("RIQBK06A", initiated.transactionRef)
        assertEquals("INITIATED", initiated.verificationStatus)
        assertTrue(initiated.upiIntentUri.contains("pa=roamingiq@ptyes"))

        // Even if Google Pay ActivityResult says SUCCESS, booking MUST NOT become PAID
        val respRes = RoamingRepository.submitGooglePayUpiResponseWithBackend(
            paymentId = initiated.transactionId,
            transactionRef = initiated.transactionRef,
            parsed = ParsedGooglePayResponse(status = "SUCCESS", txnId = "UPI99001122", txnRef = "RIQBK06A")
        )
        assertTrue(respRes.isSuccess)
        val afterResp = respRes.getOrThrow()
        assertEquals("PENDING_VERIFICATION", afterResp.verificationStatus)
        assertEquals("AWAITING_UPI_VERIFICATION", RoamingRepository.bookings.find { it.bookingId == "BK-GPAY-06" }?.status)
        assertTrue(RoamingRepository.itineraryAccessEntitlements.none { it.itineraryId == "dest_goa_01" })

        // Pre-settlement server status check stays PENDING_VERIFICATION
        val preStatus = RoamingRepository.fetchGooglePayPaymentStatusWithBackend("PAY-GPAY-01").getOrThrow()
        assertEquals("PENDING_VERIFICATION", preStatus.verificationStatus)
        assertTrue(RoamingRepository.itineraryAccessEntitlements.none { it.itineraryId == "dest_goa_01" })

        // Once server marks SUCCESS + PAID, status refresh unlocks entitlement
        settledByAdmin = true
        val postStatus = RoamingRepository.fetchGooglePayPaymentStatusWithBackend("PAY-GPAY-01").getOrThrow()
        assertEquals("SUCCESS", postStatus.verificationStatus)
        assertEquals("PAID", RoamingRepository.bookings.find { it.bookingId == "BK-GPAY-06" }?.status)
        assertTrue(RoamingRepository.itineraryAccessEntitlements.any { it.itineraryId == "dest_goa_01" })
    }

    @Test
    fun `07 admin reconciliation rejects missing evidence and confirms booking ledger invoice with evidence plus audit history`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/admin/payments/upi" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","merchant_vpa":"roamingiq@ptyes","payee_name":"RoamingIQ","payment_app_package":"com.google.android.apps.nbu.paisa.user","reconciliation_configured":false,"transactions":[{"payment_id":"PAY-ADM-1","transaction_id":"PAY-ADM-1","booking_id":"BK-ADM-1","user_id":"usr_1","customer_name":"Rhea Sharma","transaction_ref":"TRADM1","merchant_vpa":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":6400,"currency":"INR","upi_txn_id":"UPI555111","gpay_response_status":"SUCCESS","verification_status":"PENDING_VERIFICATION","booking_status":"AWAITING_UPI_VERIFICATION"}],"legacy_razorpay_orders":[{"order_id":"order_legacy_99","booking_id":"BK-OLD-1","user_id":"usr_1","gateway":"RAZORPAY","amount_inr":4500,"currency":"INR","status":"PAID","payment_id":"pay_legacy_99","mode":"LIVE","created_at":1700000000.0}]}"""
                    )
                    path == "/api/admin/payments/PAY-ADM-1/reconcile" -> jsonResponse(
                        req, 200,
                        """{"payment_id":"PAY-ADM-1","transaction_id":"PAY-ADM-1","booking_id":"BK-ADM-1","transaction_ref":"TRADM1","verification_status":"SUCCESS","booking_status":"PAID","upi_txn_id":"UPI555111","utr_number":"UPI555111","reconciliation_evidence":"HDFC stmt RRN UPI555111","verified_by":"admin_01","message":"Verified","invoice":{"id":"inv_1","invoice_number":"RIQ-INV-BK-ADM-1","booking_id":"BK-ADM-1","user_id":"usr_1","customer_name":"Rhea Sharma","item_title":"Goa Stay","category":"STAY","base_amount_inr":6000,"tax_amount_inr":400,"fee_amount_inr":0,"total_amount_inr":6400,"payment_status":"PAID"},"ledger_entry":{"id":"ldg_1","booking_id":"BK-ADM-1","payment_method":"DIRECT_UPI","amount_inr":6400,"transaction_type":"CREDIT","reference_id":"UPI555111","actor_id":"admin_01"}}"""
                    )
                    path == "/api/admin/payments/PAY-ADM-1/audit-history" -> jsonResponse(
                        req, 200,
                        """{"payment_id":"PAY-ADM-1","audit_logs":[{"id":"aud_1","payment_id":"PAY-ADM-1","booking_id":"BK-ADM-1","actor_id":"admin_01","actor_role":"ADMIN","event_type":"ADMIN_RECONCILED_APPROVE","previous_status":"PENDING_VERIFICATION","new_status":"SUCCESS","details_json":"{\"evidence\":\"HDFC stmt RRN UPI555111\"}","created_at":1700000100.0}]}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("admin_01", "admin@roamingiq.in", "Admin", "ADMIN", token = "jwt_admin")
        RoamingRepository.bookings.add(sampleBooking("BK-ADM-1"))

        val queueRes = RoamingRepository.fetchAdminGooglePayQueueWithBackend().getOrThrow()
        assertEquals(1, queueRes.transactions.size)
        assertEquals(1, queueRes.legacy_razorpay_orders.size)
        assertEquals(1, RoamingRepository.legacyRazorpayOrdersFlow.value.size)

        // Blank verification evidence must fail before hitting network
        val missingEvidenceRes = RoamingRepository.reconcileAdminGooglePayWithBackend(
            paymentId = "PAY-ADM-1",
            action = "APPROVE",
            verificationEvidence = ""
        )
        assertTrue(missingEvidenceRes.isFailure)

        val approveRes = RoamingRepository.reconcileAdminGooglePayWithBackend(
            paymentId = "PAY-ADM-1",
            action = "APPROVE",
            verificationEvidence = "HDFC stmt RRN UPI555111",
            utrNumber = "UPI555111",
            creditedAmountInr = 6400
        )
        assertTrue(approveRes.isSuccess)
        assertEquals("SUCCESS", RoamingRepository.directUpiTransactions.first().verificationStatus)
        assertTrue(RoamingRepository.financialLedger.any { it.bookingId == "BK-ADM-1" && it.referenceId == "UPI555111" })

        val auditRes = RoamingRepository.fetchAdminPaymentAuditHistoryWithBackend("PAY-ADM-1").getOrThrow()
        assertEquals(1, auditRes.size)
        assertEquals("ADMIN_RECONCILED_APPROVE", auditRes.first().eventType)
    }

    @Test
    fun `08 demo mode fails closed for Google Pay repository initiation`() = runBlocking {
        RoamingRepository.enterDemoMode()
        val res = RoamingRepository.initiateGooglePayUpiWithBackend(sampleBooking("BK-DEMO-1"))
        assertTrue(res.isFailure)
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

