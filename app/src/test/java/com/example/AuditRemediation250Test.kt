package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.getDestinationCoordinates
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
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
class AuditRemediation250Test {

    private lateinit var context: Context
    private var savedDestinations: List<Destination> = emptyList()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        RoamingRepository.logout()
        savedDestinations = RoamingRepository.destinations.map { it.copy() }
    }

    @After
    fun tearDown() {
        if (savedDestinations.isNotEmpty()) {
            RoamingRepository.destinations.clear()
            RoamingRepository.destinations.addAll(savedDestinations)
        }
        BackendClient.reset()
        RoamingRepository.logout()
    }

    private fun jsonResponse(request: Request, code: Int, json: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(json.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
    }

    @Test
    fun `destination coordinates prefer backend database latitude and longitude over fallback lookup`() {
        val dbDest = Destination(
            id = "dest_sahyadri",
            name = "Sahyadri Valley Reserve",
            state = "Maharashtra",
            tagline = "Western Ghats",
            description = "Eco trails",
            bestTimeToVisit = "Oct - Feb",
            imageUrl = "",
            attractions = emptyList(),
            sampleBudgetPerDay = 2500,
            latitude = 18.5204,
            longitude = 73.6567
        )
        val coords = getDestinationCoordinates(dbDest)
        assertEquals(18.5204, coords.latitude, 0.0001)
        assertEquals(73.6567, coords.longitude, 0.0001)
    }

    @Test
    fun `community post creation fails honestly when backend errors instead of faking firestore success`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                jsonResponse(req, 500, """{"detail":"Database temporarily unavailable"}""")
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_c1", "c1@roamingiq.in", "Akash Wanve")

        val postResult = RoamingRepository.createCommunityPostWithBackend(
            caption = "Should fail cleanly when API returns 500",
            mediaUrls = emptyList()
        )
        assertTrue("Expected failure when backend returns 500", postResult.isFailure)

        val feedResult = RoamingRepository.fetchCommunityPostsFromBackend()
        assertTrue("Expected honest failure when feed API returns 500", feedResult.isFailure)
    }

    @Test
    fun `destinations coordinates fcm token lifecycle and refunds integrate with fastapi endpoints`() = runBlocking {
        val recordedCalls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                recordedCalls.add("${req.method} $path")
                when {
                    path == "/api/v1/destinations" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """[{"id":"dest_malabar","name":"Malabar Backwater Trail","state":"Kerala","latitude":11.2588,"longitude":75.7804,"overview":"Canals and spice gardens","best_seasons":"Nov - Mar","categories":["Backwaters"],"cover_image_url":"https://res.cloudinary.com/demo/image/upload/malabar.jpg","status":"PUBLISHED","is_published":true}]"""
                    )
                    path == "/api/v1/notifications/register-token" && req.method == "POST" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/notifications/unregister-token" && req.method == "POST" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/payments/refunds/request" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"REQUESTED","refund_id":"RFND-1001","booking_id":"BK-501","booking_status":"REFUND_PENDING","refund":{"id":"RFND-1001","booking_id":"BK-501","user_id":"user_c1","amount_inr":1500,"status":"REQUESTED","reason":"Schedule change"}}"""
                    )
                    path == "/api/v1/payments/refunds" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","refunds":[{"id":"RFND-1001","booking_id":"BK-501","user_id":"user_c1","amount_inr":1500,"status":"REQUESTED","reason":"Schedule change"}]}"""
                    )
                    path == "/api/v1/payments/refunds/RFND-1001/process" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"REFUNDED","refund_id":"RFND-1001","booking_id":"BK-501","booking_status":"REFUNDED","gateway_refund_id":"RZP_RFND_1001"}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_c1", "c1@roamingiq.in", "Akash Wanve")

        val dests = RoamingRepository.fetchDestinationsFromBackend().getOrThrow()
        val malabar = dests.first { it.id == "dest_malabar" }
        assertEquals(11.2588, malabar.latitude ?: 0.0, 0.0001)
        assertEquals(75.7804, malabar.longitude ?: 0.0, 0.0001)
        assertEquals("https://res.cloudinary.com/demo/image/upload/malabar.jpg", malabar.imageUrl)

        assertTrue(RoamingRepository.registerFcmTokenWithBackend("fcm_tok_android_1").isSuccess)
        assertTrue(RoamingRepository.unregisterFcmTokenWithBackend().isSuccess)

        val rfReq = RoamingRepository.requestRefundWithBackend("BK-501", "Schedule change", 1500).getOrThrow()
        assertEquals("RFND-1001", rfReq.refund_id)
        assertEquals("REFUND_PENDING", rfReq.booking_status)

        val rfList = RoamingRepository.fetchRefundsFromBackend().getOrThrow()
        assertEquals(1, rfList.size)
        assertEquals("RFND-1001", rfList.first().id)

        RoamingRepository.setAuthenticatedTestSession("user_admin_001", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_admin")
        val rfDone = RoamingRepository.processRefundWithBackend("RFND-1001", "COMPLETE", "RZP_RFND_1001", "Settled").getOrThrow()
        assertEquals("REFUNDED", rfDone.status)
        assertEquals("REFUNDED", rfDone.booking_status)

        assertTrue(recordedCalls.contains("POST /api/v1/notifications/register-token"))
        assertTrue(recordedCalls.contains("POST /api/v1/payments/refunds/request"))
        assertTrue(recordedCalls.contains("POST /api/v1/payments/refunds/RFND-1001/process"))
    }
}
