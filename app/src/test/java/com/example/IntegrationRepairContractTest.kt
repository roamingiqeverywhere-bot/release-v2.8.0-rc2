package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.data.media.CloudinaryMediaService
import com.example.data.media.MediaCategory
import com.example.data.media.MediaStorageException
import com.example.data.media.MediaUploadRequest
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IntegrationRepairContractTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        RoamingRepository.logout()
    }

    @After
    fun tearDown() {
        RoamingRepository.packages.removeAll { it.id == "pkg_backend_1" }
        BackendClient.reset()
        RoamingRepository.logout()
    }

    private fun jsonResponse(request: okhttp3.Request, code: Int, json: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(json.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
    }

    @Test
    fun `phase 1 - login registration session restore and 401 expiry clear persisted JWT`() = runBlocking {
        var meStatus = 200
        var meRole = "CUSTOMER"
        var capturedAuthHeader = ""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                capturedAuthHeader = req.header("Authorization") ?: ""
                when {
                    path.endsWith("/api/v1/auth/register") -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","user_id":"user_reg_1","email":"new@roamingiq.in","full_name":"New Traveler","role":"CUSTOMER","token":"jwt_reg_123"}"""
                    )
                    path.endsWith("/api/v1/auth/login") -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","user_id":"user_cust_1","email":"cust@roamingiq.in","full_name":"Cust One","role":"CUSTOMER","token":"jwt_cust_456"}"""
                    )
                    path.endsWith("/api/v1/auth/admin/login") -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","user_id":"admin_1","email":"admin@roamingiq.in","full_name":"Central Admin","role":"ADMIN","token":"jwt_admin_789"}"""
                    )
                    path.endsWith("/api/v1/auth/me") -> {
                        if (meStatus == 200) {
                            jsonResponse(
                                req, 200,
                                """{"status":"AUTHENTICATED","user":{"user_id":"admin_1","email":"admin@roamingiq.in","full_name":"Central Admin","role":"$meRole","is_admin":true,"account_status":"ACTIVE"}}"""
                            )
                        } else {
                            jsonResponse(req, meStatus, """{"detail":"Session expired or revoked"}""")
                        }
                    }
                    path.endsWith("/api/v1/bookings") -> jsonResponse(req, 401, """{"detail":"Invalid token"}""")
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val (regOk, _) = RoamingRepository.registerCustomerBackend("new@roamingiq.in", "secret123", "New Traveler", "9999999999")
        assertTrue(regOk)
        assertEquals("jwt_reg_123", AuthSessionStore.getToken())
        assertEquals("CUSTOMER", RoamingRepository.currentSessionRole)

        val (loginOk, _) = RoamingRepository.loginCustomerBackend("cust@roamingiq.in", "secret123")
        assertTrue(loginOk)
        assertEquals("jwt_cust_456", AuthSessionStore.getToken())

        val (adminOk, _) = RoamingRepository.loginAdminBackend("admin@roamingiq.in", "adminpass")
        assertTrue(adminOk)
        assertEquals("ADMIN", AuthSessionStore.loadSession()?.role)

        // App restart simulation: clear in-memory token, reload from AuthSessionStore, verify via /auth/me
        meRole = "ADMIN"
        RoamingRepository.backendAuthToken = null
        val restored = RoamingRepository.restoreSessionBackend()
        assertTrue(restored.isSuccess)
        assertEquals("ADMIN", restored.getOrNull())
        assertEquals("Bearer jwt_admin_789", capturedAuthHeader)

        // 401 on /auth/me clears persisted session
        meStatus = 401
        val expiredRestore = RoamingRepository.restoreSessionBackend()
        assertTrue(expiredRestore.isFailure)
        assertNull(AuthSessionStore.getToken())
        assertEquals("GUEST", RoamingRepository.currentSessionRole)

        // 401 on protected endpoint clears session & emits sessionExpiredEvents
        RoamingRepository.setAuthenticatedTestSession("user_cust_1", "cust@roamingiq.in", "Cust One", "CUSTOMER", null, "stale_jwt")
        val beforeEvt = RoamingRepository.sessionExpiredEvents.value
        val bookingsRes = RoamingRepository.fetchBookingsFromBackend()
        assertTrue(bookingsRes.isFailure)
        assertNull(AuthSessionStore.getToken())
        assertEquals("GUEST", RoamingRepository.currentSessionRole)
        assertTrue(RoamingRepository.sessionExpiredEvents.value > beforeEvt)
    }

    @Test
    fun `phase 2 - packages bookings invoice gate and cancellation integrate with backend`() = runBlocking {
        var invoiceUnlocked = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/packages" -> jsonResponse(
                        req, 200,
                        """{"packages":[{"id":"pkg_backend_1","title":"Konkan Coastal Explorer","destination":"Konkan","category":"Beaches","price_inr":9999,"discounted_price_inr":8499,"duration_days":3,"duration_nights":2,"status":"PUBLISHED","departures":[{"departure_date":"2026-12-28","available_slots":8,"total_capacity":20,"status":"OPEN"}]}],"total":1}"""
                    )
                    path == "/api/v1/packages/pkg_backend_1" -> jsonResponse(
                        req, 200,
                        """{"id":"pkg_backend_1","title":"Konkan Coastal Explorer","destination":"Konkan","category":"Beaches","description":"Live package detail","price_inr":9999,"discounted_price_inr":8499,"duration_days":3,"duration_nights":2,"highlights":["Beach stay"],"inclusions":["Meals"],"exclusions":["Flights"],"departures":[{"departure_date":"2026-12-28","available_slots":8,"total_capacity":20,"status":"OPEN"}]}"""
                    )
                    path == "/api/v1/bookings" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","booking_id":"RIQ_BK_9001","reference_number":"REF-PKG-9001","booking_status":"REQUESTED","message":"Recorded"}"""
                    )
                    path == "/api/v1/bookings" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """[{"id":"RIQ_BK_9001","user_id":"user_c1","operator_id":"op_packages","item_id":"pkg_backend_1","item_title":"Konkan Coastal Explorer","category":"PACKAGE","amount_paid_inr":8499,"status":"REQUESTED","date":"2026-12-28","reference_number":"REF-PKG-9001","guest_name":"Akash Wanve","passenger_count":1,"payment_mode":"UNPAID","created_at":1000.0}]"""
                    )
                    path == "/api/v1/bookings/RIQ_BK_9001" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"id":"RIQ_BK_9001","user_id":"user_c1","operator_id":"op_packages","item_id":"pkg_backend_1","item_title":"Konkan Coastal Explorer","category":"PACKAGE","amount_paid_inr":8499,"status":"CONFIRMED","date":"2026-12-28","reference_number":"REF-PKG-9001","guest_name":"Akash Wanve","passenger_count":1,"payment_mode":"DIRECT_UPI","created_at":1000.0}"""
                    )
                    path == "/api/v1/bookings/RIQ_BK_9001/invoice" -> {
                        if (!invoiceUnlocked) {
                            jsonResponse(req, 403, """{"detail":"Invoice unavailable while booking status is REQUESTED"}""")
                        } else {
                            jsonResponse(
                                req, 200,
                                """{"status":"SUCCESS","invoice":{"id":"inv_1","invoice_number":"RIQ-INV-RIQ_BK_9001","booking_id":"RIQ_BK_9001","user_id":"user_c1","customer_name":"Akash Wanve","item_title":"Konkan Coastal Explorer","category":"PACKAGE","base_amount_inr":8094,"tax_amount_inr":405,"fee_amount_inr":0,"total_amount_inr":8499,"payment_status":"PAID","issued_at":1700000000.0}}"""
                            )
                        }
                    }
                    path == "/api/v1/bookings/RIQ_BK_9001/status" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","booking_id":"RIQ_BK_9001","previous_status":"CONFIRMED","new_status":"CANCELLED","message":"Cancelled"}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_c1", "c1@roamingiq.in", "Akash Wanve")

        val pkgList = RoamingRepository.fetchPackagesFromBackend()
        assertTrue(pkgList.isSuccess)
        assertEquals("pkg_backend_1", pkgList.getOrThrow().first().id)

        val pkgDetail = RoamingRepository.fetchPackageDetailFromBackend("pkg_backend_1")
        assertTrue(pkgDetail.isSuccess)
        assertEquals("Live package detail", pkgDetail.getOrThrow().description)

        val created = RoamingRepository.createPackageBookingWithBackend(
            packageId = "pkg_backend_1",
            itemTitle = "Konkan Coastal Explorer",
            operatorId = "op_packages",
            travelDate = "2026-12-28",
            passengerCount = 1,
            guestName = "Akash Wanve",
            guestPhone = "9876543210",
            amountInr = 8499
        )
        assertTrue(created.isSuccess)
        assertEquals("RIQ_BK_9001", created.getOrThrow().bookingId)
        assertEquals("REQUESTED", created.getOrThrow().status)

        val fetchedList = RoamingRepository.fetchBookingsFromBackend()
        assertTrue(fetchedList.isSuccess)
        assertTrue(fetchedList.getOrThrow().any { it.bookingId == "RIQ_BK_9001" })

        val detail = RoamingRepository.fetchBookingDetailFromBackend("RIQ_BK_9001")
        assertTrue(detail.isSuccess)
        assertEquals("CONFIRMED", detail.getOrThrow().status)

        // Invoice must fail closed while unpaid (403)
        val deniedInv = RoamingRepository.fetchBookingInvoiceFromBackend("RIQ_BK_9001")
        assertTrue(deniedInv.isFailure)

        // Invoice succeeds once backend marks booking paid
        invoiceUnlocked = true
        val paidInv = RoamingRepository.fetchBookingInvoiceFromBackend("RIQ_BK_9001")
        assertTrue(paidInv.isSuccess)
        assertEquals("RIQ-INV-RIQ_BK_9001", paidInv.getOrThrow().invoiceNumber)
        assertEquals("PAID", paidInv.getOrThrow().paymentStatus)

        val cancelled = RoamingRepository.cancelBookingWithBackend("RIQ_BK_9001", "Change of plans")
        assertTrue(cancelled.isSuccess)
        assertEquals("CANCELLED", RoamingRepository.bookings.find { it.bookingId == "RIQ_BK_9001" }?.status)
    }

    @Test
    fun `phase 3 - direct UPI initiate stays pending client verification fails closed and backend reconciliation syncs state`() = runBlocking {
        var webhookConfiguredOnBackend = false
        var alreadyReconciled = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/payments/direct-upi/initiate" -> jsonResponse(
                        req, 200,
                        """{"status":"AWAITING_UPI_VERIFICATION","transaction_id":"UPI-LIVE-777","booking_id":"BK_UPI_1","upi_id":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":6499,"reference_number":"REF-UPI-1","message":"Recorded"}"""
                    )
                    path == "/api/v1/payments/direct-upi/transactions" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","reconciliation_configured":$webhookConfiguredOnBackend,"transactions":[{"id":"UPI-LIVE-777","booking_id":"BK_UPI_1","user_id":"user_c1","customer_name":"Akash Wanve","upi_id":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":6499,"reference_number":"REF-UPI-1","status":"AWAITING_UPI_VERIFICATION","initiated_by":"user_c1","created_at":1000.0}]}"""
                    )
                    path == "/api/v1/payments/direct-upi/reconcile" -> {
                        val buffer = okio.Buffer()
                        req.body?.writeTo(buffer)
                        val bodyJson = org.json.JSONObject(buffer.readUtf8())
                        val sig = req.header("X-Bank-Signature") ?: ""
                        val txnId = bodyJson.optString("transaction_id")
                        val amount = bodyJson.optInt("credited_amount_inr")
                        val merchantVpa = bodyJson.optString("merchant_upi_id")
                        when {
                            !webhookConfiguredOnBackend -> jsonResponse(
                                req, 503,
                                """{"detail":"BLOCKED: Authoritative bank reconciliation mechanism is not configured (BANK_RECONCILIATION_SECRET missing). Payment remains AWAITING_UPI_VERIFICATION."}"""
                            )
                            sig != "valid_hmac" -> jsonResponse(
                                req, 401,
                                """{"detail":"Invalid bank reconciliation signature."}"""
                            )
                            txnId != "UPI-LIVE-777" -> jsonResponse(
                                req, 404,
                                """{"detail":"Direct UPI transaction not found."}"""
                            )
                            merchantVpa != "roamingiq@ptyes" -> jsonResponse(
                                req, 400,
                                """{"detail":"Merchant UPI ID mismatch: credited VPA '$merchantVpa' does not match expected 'roamingiq@ptyes'."}"""
                            )
                            amount != 6499 -> jsonResponse(
                                req, 400,
                                """{"detail":"Credited amount mismatch: credited INR $amount does not exactly match pending order amount INR 6499."}"""
                            )
                            alreadyReconciled -> jsonResponse(
                                req, 409,
                                """{"detail":"Duplicate or replayed settlement event rejected: Transaction 'UPI-LIVE-777' has already been reconciled."}"""
                            )
                            else -> {
                                alreadyReconciled = true
                                jsonResponse(
                                    req, 200,
                                    """{"status":"VERIFIED","transaction_id":"UPI-LIVE-777","booking_id":"BK_UPI_1","utr_number":"UTR99887766","confirmed_by":"BANK_RECONCILIATION_WEBHOOK","message":"Verified","invoice":{"id":"inv_BK_UPI_1","invoice_number":"RIQ-INV-BK_UPI_1","booking_id":"BK_UPI_1","user_id":"user_c1","customer_name":"Akash Wanve","item_title":"Goa Group Trip","category":"PACKAGE","base_amount_inr":6189,"tax_amount_inr":310,"fee_amount_inr":0,"total_amount_inr":6499,"payment_status":"PAID"},"ledger_entry":{"id":"ldg_UPI-LIVE-777","booking_id":"BK_UPI_1","payment_method":"DIRECT_UPI","amount_inr":6499,"transaction_type":"CREDIT","reference_id":"UTR99887766","actor_id":"BANK_RECONCILIATION_WEBHOOK"}}"""
                                )
                            }
                        }
                    }
                    path == "/api/v1/payments/financial-ledger" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","reconciliation_configured":true,"entries":[{"id":"ldg_UPI-LIVE-777","booking_id":"BK_UPI_1","transaction_id":"UPI-LIVE-777","payment_method":"DIRECT_UPI","amount_inr":6499,"transaction_type":"CREDIT","reference_id":"UTR99887766","initiated_by":"user_c1","confirmed_by":"BANK_RECONCILIATION_WEBHOOK","created_at":1000.0}]}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_c1", "c1@roamingiq.in", "Akash Wanve")
        RoamingRepository.bookings.clear()
        RoamingRepository.packageInvoices.clear()
        RoamingRepository.financialLedger.clear()

        val booking = BookingRecord(
            bookingId = "BK_UPI_1",
            userId = "user_c1",
            itemTitle = "Goa Group Trip",
            category = "PACKAGE",
            amountPaidInr = 6499,
            status = "REQUESTED",
            date = "2026-12-20",
            referenceNumber = "REF-UPI-1",
            operatorId = "op_packages",
            guestName = "Akash Wanve"
        )
        RoamingRepository.bookings.add(booking)
        val initRes = RoamingRepository.initiateDirectUpiWithBackend(booking)
        assertTrue(initRes.isSuccess)
        val txn = initRes.getOrThrow()
        assertEquals("UPI-LIVE-777", txn.transactionId)
        assertEquals("roamingiq@ptyes", txn.upiIdUsed)
        assertEquals("AWAITING_VERIFICATION", txn.status)
        assertEquals("AWAITING_UPI_VERIFICATION", booking.status)

        // Client/Admin UI confirm bypass must fail closed
        val (clientVerifyOk, verifyMsg) = RoamingRepository.verifyDirectUpiPayment("UPI-LIVE-777", "UTR99887766", actorRole = "ADMIN")
        assertFalse(clientVerifyOk)
        assertTrue(verifyMsg.contains("BLOCKED", ignoreCase = true) || verifyMsg.contains("disabled", ignoreCase = true))

        // Customer and Operator roles cannot call reconcileDirectUpiWithBackend
        val custReconcile = RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499)
        assertTrue(custReconcile.isFailure)
        RoamingRepository.setAuthenticatedTestSession("op_1", "op@roamingiq.in", "Op One", "OPERATOR", "op_packages", "jwt_op_1")
        val opReconcile = RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499)
        assertTrue(opReconcile.isFailure)

        // Switch to Admin role: when BANK_RECONCILIATION_SECRET is unconfigured, backend returns 503 BLOCKED
        RoamingRepository.setAuthenticatedTestSession("admin_1", "admin@roamingiq.in", "Central Admin", "ADMIN", null, "jwt_admin_789")
        val blockedReconcile = RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499)
        assertTrue(blockedReconcile.isFailure)
        assertTrue(blockedReconcile.exceptionOrNull()?.message?.contains("BLOCKED") == true)
        assertEquals("AWAITING_UPI_VERIFICATION", booking.status)

        webhookConfiguredOnBackend = true

        // Wrong signature, wrong amount, wrong merchant VPA, and wrong transaction ID must be rejected
        assertTrue(RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499, bankSignature = "bad_sig").isFailure)
        assertTrue(RoamingRepository.reconcileDirectUpiWithBackend("UPI-WRONG", "UTR99887766", 6499, bankSignature = "valid_hmac").isFailure)
        assertTrue(RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499, merchantUpiId = "impostor@okhdfcbank", bankSignature = "valid_hmac").isFailure)
        assertTrue(RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 5000, bankSignature = "valid_hmac").isFailure)
        assertEquals("AWAITING_UPI_VERIFICATION", booking.status)

        // When authoritative bank reconciliation succeeds on backend, booking, invoice, and ledger synchronize
        val verifiedReconcile = RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499, bankSignature = "valid_hmac")
        assertTrue(verifiedReconcile.isSuccess)
        assertEquals("CONFIRMED", booking.status)
        assertEquals("PAID", RoamingRepository.packageInvoices.find { it.bookingId == "BK_UPI_1" }?.paymentStatus)
        assertEquals(1, RoamingRepository.financialLedger.count { it.bookingId == "BK_UPI_1" })

        // Replayed settlement event must be rejected with 409 Conflict and must not duplicate ledger entries
        val replayedReconcile = RoamingRepository.reconcileDirectUpiWithBackend("UPI-LIVE-777", "UTR99887766", 6499, bankSignature = "valid_hmac")
        assertTrue(replayedReconcile.isFailure)
        assertEquals(1, RoamingRepository.financialLedger.count { it.bookingId == "BK_UPI_1" })

        // Fetching financial ledger from backend populates repository state
        val ledgerRes = RoamingRepository.fetchFinancialLedgerFromBackend()
        assertTrue(ledgerRes.isSuccess)
        assertEquals("ldg_UPI-LIVE-777", ledgerRes.getOrThrow().first().id)
    }

    @Test
    fun `phase 4 - cloudinary fails closed with BLOCKED when unconfigured and base64 URIs are rejected`() = runBlocking {
        val unconfiguredService = CloudinaryMediaService(cloudName = "")
        val uploadAttempt = unconfiguredService.uploadImage(
            MediaUploadRequest(
                fileBytes = byteArrayOf(1, 2, 3, 4),
                originalFileName = "photo.jpg",
                mimeType = "image/jpeg",
                category = MediaCategory.COMMUNITY_POST,
                uploaderUserId = "user_c1",
                uploaderRole = "CUSTOMER",
                entityId = "post_1"
            )
        )
        assertTrue(uploadAttempt.isFailure)
        assertTrue(uploadAttempt.exceptionOrNull() is MediaStorageException.ConfigurationError)
        assertTrue(uploadAttempt.exceptionOrNull()?.message?.contains("BLOCKED") == true)

        val base64Reject = FirestoreRepository.uploadImageToStorage(
            context = context,
            propertyId = "stay_1",
            operatorId = "op_1",
            imageUriStr = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==",
            onProgress = {}
        )
        assertTrue(base64Reject.isFailure)
        assertTrue(base64Reject.exceptionOrNull()?.message?.contains("Base64", ignoreCase = true) == true)
    }
}
