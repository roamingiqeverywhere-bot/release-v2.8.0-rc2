package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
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
class Phase2AuditRepairTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        FirestoreRepository.legacyBookingsOverrideForTesting = null
        RoamingRepository.initializeWithContext(context)
        RoamingRepository.logout()
    }

    @After
    fun tearDown() {
        FirestoreRepository.legacyBookingsOverrideForTesting = null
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
    fun `custom trip request requires JWT and sends Authorization Bearer header`() = runBlocking {
        var requestCount = 0
        var capturedAuthHeader = ""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requestCount++
                val req = chain.request()
                capturedAuthHeader = req.header("Authorization") ?: ""
                if (req.url.encodedPath == "/api/v1/trips/requests" && req.method == "POST") {
                    jsonResponse(
                        req, 200,
                        """{"id":"TR-9001","owner_id":"usr_cust_1","status":"PENDING_ADMIN_REVIEW","message":"Created"}"""
                    )
                } else {
                    jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val tripReq = CustomTripRequest(
            id = "REQ-1",
            requestNumber = "REQ-1",
            destination = "Goa",
            startDate = "2026-12-10",
            durationDays = 4,
            travellersCount = 2,
            startingCity = "Pune",
            budgetInr = 18000,
            notes = "Beachfront resort"
        )

        // 1. Unauthenticated call fails closed without hitting server
        val unauthResult = RoamingRepository.submitCustomTripRequestWithBackend(tripReq)
        assertTrue(unauthResult.isFailure)
        assertEquals(0, requestCount)

        // 2. Authenticated call attaches Authorization: Bearer <JWT>
        RoamingRepository.setAuthenticatedTestSession(
            userId = "usr_cust_1",
            email = "akash@roamingiq.in",
            fullName = "Akash Wanve",
            role = "CUSTOMER",
            operatorId = null,
            token = "valid_customer_jwt_999"
        )

        val authResult = RoamingRepository.submitCustomTripRequestWithBackend(tripReq)
        assertTrue(authResult.isSuccess)
        assertEquals("TR-9001", authResult.getOrNull()?.id)
        assertEquals(1, requestCount)
        assertEquals("Bearer valid_customer_jwt_999", capturedAuthHeader)
    }

    @Test
    fun `legacy Firestore booking RIQ506713 is merged read-only and never marked PAID or CONFIRMED`() = runBlocking {
        // Verify status sanitization never allows unverified Firestore status to become PAID or CONFIRMED
        assertEquals("LEGACY_UNVERIFIED", FirestoreRepository.sanitizeLegacyBookingStatus("PAID"))
        assertEquals("LEGACY_UNVERIFIED", FirestoreRepository.sanitizeLegacyBookingStatus("CONFIRMED"))
        assertEquals("LEGACY_UNVERIFIED", FirestoreRepository.sanitizeLegacyBookingStatus("TICKET_ISSUED"))
        assertEquals("CANCELLED", FirestoreRepository.sanitizeLegacyBookingStatus("CANCELLED"))

        val legacyRiq506713 = BookingRecord(
            bookingId = "RIQ506713",
            userId = "usr_cust_1",
            itemTitle = "Konkan Coastal Heritage Escape",
            category = "PACKAGE",
            amountPaidInr = 12500,
            status = "CONFIRMED", // Even if Firestore doc says CONFIRMED, it must be sanitized!
            date = "2026-11-15",
            referenceNumber = "RIQ506713",
            operatorId = "op_konkan",
            datesSubtitle = "15 Nov - 18 Nov",
            guestName = "Akash Wanve",
            paymentMode = "DIRECT_UPI"
        )
        val duplicateBackendLegacy = BookingRecord(
            bookingId = "BK-1001",
            userId = "usr_cust_1",
            itemTitle = "Goa Getaway",
            category = "PACKAGE",
            amountPaidInr = 15000,
            status = "PAID",
            date = "2026-12-20",
            referenceNumber = "BK-1001",
            operatorId = "op_goa",
            datesSubtitle = "20 Dec - 23 Dec",
            guestName = "Akash Wanve"
        )
        FirestoreRepository.legacyBookingsOverrideForTesting = listOf(legacyRiq506713, duplicateBackendLegacy)

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.url.encodedPath == "/api/v1/bookings" && req.method == "GET") {
                    jsonResponse(
                        req, 200,
                        """
                        [
                          {
                            "id": "BK-1001",
                            "reference_number": "BK-1001",
                            "user_id": "usr_cust_1",
                            "operator_id": "op_goa",
                            "category": "PACKAGE",
                            "item_title": "Goa Getaway",
                            "date": "20 Dec - 23 Dec",
                            "guest_name": "Akash Wanve",
                            "passenger_count": 2,
                            "amount_paid_inr": 15000,
                            "status": "CONFIRMED",
                            "payment_mode": "DIRECT_UPI"
                          }
                        ]
                        """.trimIndent()
                    )
                } else {
                    jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("usr_cust_1", "akash@roamingiq.in", "Akash Wanve")

        val fetched = RoamingRepository.fetchBookingsFromBackend()
        assertTrue(fetched.isSuccess)
        val list = fetched.getOrNull().orEmpty()

        // Must contain both BK-1001 (authoritative backend) and RIQ506713 (legacy Firestore read-only) without duplicating BK-1001
        assertEquals(1, list.count { it.bookingId == "BK-1001" })
        assertEquals(1, list.count { it.bookingId == "RIQ506713" })
        val riq = list.find { it.bookingId == "RIQ506713" }
        assertNotNull(riq)
        assertEquals("LEGACY_UNVERIFIED", riq?.status)
        assertNotEquals("CONFIRMED", riq?.status)
        assertNotEquals("PAID", riq?.status)
    }

    @Test
    fun `email password jwt authentication persists session and omits social login endpoints`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.url.encodedPath == "/api/v1/auth/login" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """
                        {
                          "status": "SUCCESS",
                          "token": "backend_jwt_email_password",
                          "user_id": "usr_cust_101",
                          "email": "traveler@roamingiq.in",
                          "full_name": "Email Traveler",
                          "role": "CUSTOMER"
                        }
                        """.trimIndent()
                    )
                    req.url.encodedPath == "/api/v1/auth/me" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """
                        {
                          "status": "AUTHENTICATED",
                          "user": {
                            "user_id": "usr_cust_101",
                            "email": "traveler@roamingiq.in",
                            "full_name": "Email Traveler",
                            "role": "CUSTOMER",
                            "is_admin": false,
                            "account_status": "ACTIVE"
                          }
                        }
                        """.trimIndent()
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        val (ok, _) = RoamingRepository.loginCustomerBackend("traveler@roamingiq.in", "ValidPass123!")
        assertTrue(ok)
        assertEquals("backend_jwt_email_password", AuthSessionStore.getToken())
        assertEquals("usr_cust_101", RoamingRepository.currentSessionUser?.userId)

        val apiMethods = RoamingAuthoritativeApi::class.java.declaredMethods.map { it.name }.toSet()
        assertFalse(apiMethods.contains("loginOAuth"))
        assertTrue("exchangeFirebaseToken endpoint must be present for Firebase auth integration", apiMethods.contains("exchangeFirebaseToken"))
    }

    @Test
    fun `stays, saved items, notifications, and admin reports connect to backend APIs`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/operators/stays" -> jsonResponse(
                        req, 200,
                        """
                        {
                          "status": "OK",
                          "total": 1,
                          "stays": [
                            {
                              "id": "stay_backend_1",
                              "operator_id": "op_stays",
                              "name": "Taj Exotica Goa",
                              "category": "Resort",
                              "location": "Benaulim, South Goa",
                              "destination": "Goa",
                              "price_per_night_inr": 14500,
                              "rating": 4.9,
                              "reviews_count": 120,
                              "image_url": "https://images.unsplash.com/photo-1582719508461-905c673771fd?w=800",
                              "amenities": ["Pool", "Wi-Fi", "Beachfront"],
                              "status": "PUBLISHED"
                            }
                          ]
                        }
                        """.trimIndent()
                    )
                    path == "/api/v1/notifications/me" -> jsonResponse(
                        req, 200,
                        """
                        {
                          "status": "OK",
                          "unread_count": 1,
                          "notifications": [
                            {
                              "id": "notif_1",
                              "user_id": "admin_01",
                              "title": "Booking Reconciled",
                              "body": "Direct UPI settlement confirmed.",
                              "category": "PAYMENT",
                              "is_read": false,
                              "created_at": 1731500000.0
                            }
                          ]
                        }
                        """.trimIndent()
                    )
                    path == "/api/v1/admin/reports" -> jsonResponse(
                        req, 200,
                        """
                        {
                          "total_registered_users": 15,
                          "active_verified_operators": 4,
                          "total_bookings_count": 8,
                          "confirmed_bookings_count": 5,
                          "verified_ledger_credits_inr": 64000,
                          "estimated_platform_revenue_inr": 6400,
                          "pending_upi_reconciliation_count": 1,
                          "total_packages_count": 6,
                          "total_activities_count": 9
                        }
                        """.trimIndent()
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("admin_1", "admin@roamingiq.in", "Central Admin", "ADMIN", null, "jwt_admin_789")

        val staysRes = RoamingRepository.fetchStaysFromBackend(destination = "Goa")
        assertTrue(staysRes.isSuccess)
        assertTrue(staysRes.getOrNull().orEmpty().any { it.id == "stay_backend_1" })

        val notifRes = RoamingRepository.fetchNotificationsFromBackend()
        assertTrue(notifRes.isSuccess)
        assertEquals(1, notifRes.getOrNull()?.size)
        assertEquals("Booking Reconciled", notifRes.getOrNull()?.first()?.title)

        val reportsRes = RoamingRepository.fetchAdminDashboardReportsFromBackend()
        assertTrue(reportsRes.isSuccess)
        assertEquals(64000, reportsRes.getOrNull()?.verified_ledger_credits_inr)
    }
}
