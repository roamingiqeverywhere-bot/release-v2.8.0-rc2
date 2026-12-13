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
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase25CompletenessTest {

    private lateinit var context: Context
    private var staysSnapshot: List<StayItem> = emptyList()
    private var knowledgeSnapshot: List<DestinationKnowledge> = emptyList()
    private var bookingsSnapshot: List<BookingRecord> = emptyList()
    private var announcementsSnapshot: List<CommunityAnnouncement> = emptyList()
    private var supportSnapshot: List<SupportConversation> = emptyList()
    private var customReqsSnapshot: List<CustomTripRequest> = emptyList()
    private var freeDestSnapshot: Set<String> = emptySet()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        staysSnapshot = RoamingRepository.stays.toList()
        knowledgeSnapshot = RoamingRepository.destinationKnowledgeBase.toList()
        bookingsSnapshot = RoamingRepository.bookings.toList()
        announcementsSnapshot = RoamingRepository.announcements.toList()
        supportSnapshot = RoamingRepository.supportConversations.toList()
        customReqsSnapshot = RoamingRepository.customTripRequests.toList()
        freeDestSnapshot = RoamingRepository.freeItineraryDestinationIds.toSet()

        RoamingRepository.logout()
        RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
        RoamingRepository.currentSessionUser = RoamingRepository.UserProfileData(
            userId = "usr_p25_cust",
            displayName = "P25 Traveler",
            username = "traveler.p25",
            bio = "",
            photoUrl = "",
            email = "traveler.p25@roamingiq.in"
        )
        RoamingRepository.currentSessionRole = "CUSTOMER"
        RoamingRepository.backendAuthToken = "jwt_p25_test_token"
    }

    @After
    fun tearDown() {
        RoamingRepository.stays.clear()
        RoamingRepository.stays.addAll(staysSnapshot)
        RoamingRepository.destinationKnowledgeBase.clear()
        RoamingRepository.destinationKnowledgeBase.addAll(knowledgeSnapshot)
        RoamingRepository.bookings.clear()
        RoamingRepository.bookings.addAll(bookingsSnapshot)
        RoamingRepository.announcements.clear()
        RoamingRepository.announcements.addAll(announcementsSnapshot)
        RoamingRepository.supportConversations.clear()
        RoamingRepository.supportConversations.addAll(supportSnapshot)
        RoamingRepository.customTripRequests.clear()
        RoamingRepository.customTripRequests.addAll(customReqsSnapshot)
        RoamingRepository.freeItineraryDestinationIds.clear()
        RoamingRepository.freeItineraryDestinationIds.addAll(freeDestSnapshot)
        RoamingRepository.destinations.forEach { d ->
            d.accessType = if (d.id in freeDestSnapshot) "FREE" else "INDIVIDUAL_PURCHASE"
        }
        RoamingRepository.customerMemberships.removeAll { it.userId == "usr_p25_cust" }
        RoamingRepository.itineraryAccessEntitlements.removeAll { it.userId == "usr_p25_cust" }
        RoamingRepository.tripCreditWallets.remove("usr_p25_cust")
        RoamingRepository.directUpiTransactions.removeAll { it.transactionId.startsWith("UPI-TXN-P25") }
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        BackendClient.reset()
        RoamingRepository.logout()
    }

    private fun jsonResponse(request: okhttp3.Request, code: Int, body: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
    }

    @Test
    fun `01 direct upi utr submission keeps booking awaiting verification until reconciled and unlocks itinerary on poll`() = runBlocking {
        var settled = false
        var submittedUtr = ""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                val body = buf.readUtf8()
                when {
                    path == "/api/v1/payments/direct-upi/initiate" -> jsonResponse(
                        req, 200,
                        """{"status":"INITIATED","transaction_id":"UPI-TXN-P25-1","booking_id":"BK-ITIN-P25-1","upi_id":"roamingiq@ptyes","payee_name":"RoamingIQ","amount_inr":999,"reference_number":"BK-ITIN-P25-1","message":"Initiated"}"""
                    )
                    path == "/api/v1/payments/direct-upi/UPI-TXN-P25-1/submit-utr" -> {
                        val json = JSONObject(body)
                        submittedUtr = json.optString("utr_number")
                        jsonResponse(
                            req, 200,
                            """{"status":"AWAITING_UPI_VERIFICATION","transaction_id":"UPI-TXN-P25-1","booking_id":"BK-ITIN-P25-1","utr_number":"$submittedUtr","booking_status":"AWAITING_UPI_VERIFICATION","message":"UTR received. Awaiting bank settlement."}"""
                        )
                    }
                    path == "/api/v1/payments/direct-upi/UPI-TXN-P25-1" -> {
                        val txnStatus = if (settled) "VERIFIED" else "AWAITING_UPI_VERIFICATION"
                        val bkStatus = if (settled) "PAID" else "AWAITING_UPI_VERIFICATION"
                        val verifiedBy = if (settled) "BANK_RECONCILIATION_WEBHOOK" else ""
                        val inv = if (settled) "\"INV-2026-P251\"" else "null"
                        jsonResponse(
                            req, 200,
                            """{"status":"OK","transaction_id":"UPI-TXN-P25-1","booking_id":"BK-ITIN-P25-1","transaction_status":"$txnStatus","booking_status":"$bkStatus","utr_number":"$submittedUtr","reference_number":"BK-ITIN-P25-1","amount_inr":999,"verified_by":"$verifiedBy","invoice_number":$inv,"reconciliation_configured":true}"""
                        )
                    }
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val booking = BookingRecord(
            bookingId = "BK-ITIN-P25-1",
            userId = "usr_p25_cust",
            category = "ITINERARY",
            itemId = "dest_goa_p25",
            itemTitle = "Goa Coastal Itinerary Unlock",
            amountPaidInr = 999,
            status = "AWAITING_PAYMENT",
            date = "2026-12-01",
            guestName = "P25 Traveler",
            referenceNumber = "BK-ITIN-P25-1"
        )
        val initRes = RoamingRepository.initiateDirectUpiWithBackend(booking, booking.itemTitle, "ITINERARY")
        assertTrue(initRes.isSuccess)

        // Invalid short UTR rejected client-side before network call
        val badUtr = RoamingRepository.submitDirectUpiUtrWithBackend("UPI-TXN-P25-1", "123")
        assertTrue(badUtr.isFailure)

        // Valid UTR keeps booking AWAITING_VERIFICATION (no instant payment bypass)
        val goodUtr = RoamingRepository.submitDirectUpiUtrWithBackend("UPI-TXN-P25-1", "430219849999")
        assertTrue(goodUtr.isSuccess)
        assertEquals("AWAITING_VERIFICATION", goodUtr.getOrNull()?.status)
        assertEquals("AWAITING_UPI_VERIFICATION", RoamingRepository.bookings.find { it.bookingId == "BK-ITIN-P25-1" }?.status)

        // Poll before bank settlement: stays awaiting verification & itinerary locked
        val prePoll = RoamingRepository.pollDirectUpiStatusWithBackend("UPI-TXN-P25-1")
        assertTrue(prePoll.isSuccess)
        assertEquals("AWAITING_UPI_VERIFICATION", prePoll.getOrNull()?.transaction_status)
        assertFalse(
            RoamingRepository.itineraryAccessEntitlements.any {
                it.userId == "usr_p25_cust" && it.itineraryId == "dest_goa_p25"
            }
        )

        // Simulate authoritative bank settlement -> poll marks PAID & unlocks itinerary entitlement
        settled = true
        val postPoll = RoamingRepository.pollDirectUpiStatusWithBackend("UPI-TXN-P25-1")
        assertTrue(postPoll.isSuccess)
        assertEquals("VERIFIED", postPoll.getOrNull()?.transaction_status)
        assertEquals("PAID", RoamingRepository.bookings.find { it.bookingId == "BK-ITIN-P25-1" }?.status)
        assertTrue(
            RoamingRepository.itineraryAccessEntitlements.any {
                it.userId == "usr_p25_cust" && it.itineraryId == "dest_goa_p25" && it.accessType == "INDIVIDUAL_PURCHASE"
            }
        )
    }

    @Test
    fun `02 password reset detailed status accurately reports smtp not configured and confirms token reset`() = runBlocking {
        var confirmedToken = ""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                val body = buf.readUtf8()
                when {
                    path == "/api/v1/auth/reset-password" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","smtp_configured":false,"email_dispatched":false,"delivery_status":"ACCEPTED","delivery_notice":"If the supplied details match an account, password reset instructions will be sent to its registered email.","message":"If the supplied details match an account, password reset instructions will be sent to its registered email."}"""
                    )
                    path == "/api/v1/auth/reset-password/confirm" -> {
                        val json = JSONObject(body)
                        confirmedToken = json.optString("token")
                        if (confirmedToken == "valid-reset-tok-1") {
                            jsonResponse(req, 200, """{"status":"SUCCESS","message":"Password updated successfully."}""")
                        } else {
                            jsonResponse(req, 400, """{"detail":"Invalid or expired reset token."}""")
                        }
                    }
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val resetRes = RoamingRepository.requestPasswordResetDetailed("traveler.p25@roamingiq.in", "+919876543210")
        assertTrue(resetRes.isSuccess)
        val resetDto = resetRes.getOrThrow()
        assertFalse(resetDto.smtp_configured)
        assertFalse(resetDto.email_dispatched)
        assertEquals("ACCEPTED", resetDto.delivery_status)

        val badConfirm = RoamingRepository.confirmPasswordResetBackend("wrong-token", "newpass123")
        assertTrue(badConfirm.isFailure)

        val goodConfirm = RoamingRepository.confirmPasswordResetBackend("valid-reset-tok-1", "newpass123")
        assertTrue(goodConfirm.isSuccess)
        assertEquals("Password updated successfully.", goodConfirm.getOrNull())
    }

    @Test
    fun `03 booking invoice fetch and persisted support thread creation`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/bookings/BK-INV-99/invoice" -> jsonResponse(
                        req, 200,
                        """{"status":"OK","invoice":{"id":"id_inv_99","invoice_number":"INV-2026-0099","booking_id":"BK-INV-99","user_id":"usr_p25_cust","customer_name":"P25 Traveler","item_title":"Konkan Heritage Tour","category":"PACKAGE","base_amount_inr":5000,"tax_amount_inr":900,"fee_amount_inr":100,"total_amount_inr":6000,"payment_status":"PAID","issued_at":1763200000.0}}"""
                    )
                    path == "/api/v1/support/threads" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","thread_id":"sup_thread_99","message":"Support thread created"}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val invRes = RoamingRepository.fetchBookingInvoiceFromBackend("BK-INV-99")
        assertTrue(invRes.isSuccess)
        val inv = invRes.getOrThrow()
        assertEquals("INV-2026-0099", inv.invoiceNumber)
        assertEquals(6000, inv.totalPaidInr)
        assertEquals("PAID", inv.paymentStatus)

        val threadRes = RoamingRepository.createSupportThreadWithBackend(
            subject = "Need GST breakdown for BK-INV-99",
            message = "Please verify GSTIN inclusion on invoice INV-2026-0099.",
            category = "BOOKING_HELP"
        )
        assertTrue(threadRes.isSuccess)
        assertEquals("sup_thread_99", threadRes.getOrNull()?.conversationId)
        assertTrue(RoamingRepository.supportConversations.any { it.conversationId == "sup_thread_99" })
    }

    @Test
    fun `04 direct chat group trip messages and community announcements persist from backend`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/chat/conversations" -> jsonResponse(
                        req, 200,
                        """{"conversations":[{"id":"conv_1","other_user_id":"usr_maya","other_user_name":"Maya Nair","other_user_avatar":"","last_message":"See you at Panaji ferry!","last_time":1763200100.0,"unread_count":1}]}"""
                    )
                    path == "/api/v1/chat/conversations/conv_1/messages" -> jsonResponse(
                        req, 200,
                        """{"messages":[{"id":"cmsg_1","conversation_id":"conv_1","sender_id":"usr_maya","sender_name":"Maya Nair","receiver_id":"usr_p25_cust","message_text":"See you at Panaji ferry!","timestamp":1763200100.0,"is_delivered":true,"is_read":true}],"total":1}"""
                    )
                    path == "/api/v1/chat/messages" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SENT","conversation_id":"conv_1","message":{"id":"cmsg_2","conversation_id":"conv_1","sender_id":"usr_p25_cust","sender_name":"P25 Traveler","receiver_id":"usr_maya","message_text":"On my way now","timestamp":1763200200.0,"is_delivered":true,"is_read":false}}"""
                    )
                    path == "/api/v1/chat/group-trips/pkg_1/messages" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SENT","message":{"id":"gmsg_10","sender_id":"usr_p25_cust","sender_name":"P25 Traveler","message_text":"Meet at bus gate 3","created_at":1763200300.0}}"""
                    )
                    path == "/api/v1/community/announcements" -> jsonResponse(
                        req, 200,
                        """{"status":"OK","announcements":[{"id":"ann_live_1","title":"Monsoon Advisory","content":"Konkan Coastal Express departs 15m early due to tide schedule.","author":"RoamingIQ Ops","created_at":1763200400.0}],"total":1}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val convs = RoamingRepository.fetchConversationsFromBackend()
        assertTrue(convs.isSuccess)
        assertEquals(1, convs.getOrThrow().size)
        assertEquals("Maya Nair", convs.getOrThrow().first().otherUserName)

        val msgs = RoamingRepository.fetchConversationMessagesFromBackend("conv_1")
        assertTrue(msgs.isSuccess)
        assertEquals("See you at Panaji ferry!", msgs.getOrThrow().first().messageText)

        val sent = RoamingRepository.sendDirectChatMessageWithBackend("usr_maya", "On my way now")
        assertTrue(sent.isSuccess)
        assertEquals("conv_1", sent.getOrThrow().first)
        assertEquals("cmsg_2", sent.getOrThrow().second.id)

        val groupSent = RoamingRepository.postGroupTripMessageWithBackend("pkg_1", "Meet at bus gate 3")
        assertTrue(groupSent.isSuccess)
        assertEquals("gmsg_10", groupSent.getOrNull()?.id)

        val anns = RoamingRepository.fetchCommunityAnnouncementsFromBackend()
        assertTrue(anns.isSuccess)
        assertEquals("Monsoon Advisory", anns.getOrThrow().first().title)
        assertTrue(RoamingRepository.announcements.any { it.announcementId == "ann_live_1" })
    }

    @Test
    fun `05 operator stay upsert persists room inventory and gallery across backend refresh`() = runBlocking {
        var persistedStayJson = ""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                val body = buf.readUtf8()
                when {
                    path == "/api/v1/operators/stays" && req.method == "POST" -> {
                        persistedStayJson = body
                        val payload = JSONObject(body)
                        val resp = JSONObject().apply {
                            put("status", "SUCCESS")
                            put("stay", JSONObject().apply {
                                put("id", payload.optString("id"))
                                put("operator_id", payload.optString("operator_id"))
                                put("name", payload.optString("name"))
                                put("category", payload.optString("category"))
                                put("location", payload.optString("location"))
                                put("destination", payload.optString("destination"))
                                put("price_per_night_inr", payload.optInt("price_per_night_inr"))
                                put("image_url", payload.optString("image_url"))
                                put("gallery", payload.optJSONArray("gallery") ?: JSONArray())
                                put("rooms", payload.optJSONArray("rooms") ?: JSONArray())
                                put("status", payload.optString("status"))
                            })
                        }
                        jsonResponse(req, 200, resp.toString())
                    }
                    path == "/api/v1/operators/stays" && req.method == "GET" -> {
                        val stayObj = JSONObject(persistedStayJson)
                        val listResp = JSONObject().apply {
                            put("status", "OK")
                            put("stays", JSONArray().put(stayObj))
                            put("total", 1)
                        }
                        jsonResponse(req, 200, listResp.toString())
                    }
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val updatedStay = StayItem(
            id = "stay_p25_1",
            operatorId = "op_stays_1",
            name = "Varkala Cliffside Retreat",
            category = "Resort",
            location = "Varkala, Kerala",
            pricePerNightInr = 4200,
            rating = 4.8f,
            imageUrl = "https://cdn.example.com/varkala_cover.jpg",
            images = listOf("https://cdn.example.com/varkala_cover.jpg", "https://cdn.example.com/varkala_pool.jpg"),
            amenities = listOf("Wi-Fi", "Pool", "AC"),
            rooms = mutableListOf(
                RoomOption("rm_1", "Ocean Suite", "2 Guests", "King Bed", 4200, listOf("AC", "Sea View"), availableCount = 7, roomTypeCategory = "SUITE")
            ),
            city = "Varkala"
        )
        val saveRes = RoamingRepository.upsertStayWithBackend(updatedStay)
        assertTrue(saveRes.isSuccess)

        // Wipe local cache & reload from backend
        RoamingRepository.stays.clear()
        val fetchRes = RoamingRepository.fetchStaysFromBackend()
        assertTrue(fetchRes.isSuccess)
        val reloaded = RoamingRepository.stays.find { it.id == "stay_p25_1" }
        assertNotNull(reloaded)
        assertEquals("https://cdn.example.com/varkala_cover.jpg", reloaded?.imageUrl)
        assertEquals(2, reloaded?.images?.size)
        assertEquals(7, reloaded?.rooms?.firstOrNull()?.availableCount)
    }

    @Test
    fun `06 admin trip proposal ai governance platform settings and monetization mutations`() = runBlocking {
        RoamingRepository.currentSessionRole = "ADMIN"
        var savedCommission = 10
        var savedCancelHours = 24
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                val body = buf.readUtf8()
                when {
                    path == "/api/v1/trips/requests" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"requests":[{"id":"treq_1","user_id":"usr_p25_cust","origin":"Pune","destination":"Coorg","duration_days":4,"travellers":2,"budget_inr":18000,"preferences":["Nature"],"notes":"Coffee estate stay","status":"PENDING","created_at":1763200000.0}]}"""
                    )
                    path == "/api/v1/trips/requests/treq_1/status" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","id":"treq_1","new_status":"QUOTED","message":"Updated"}"""
                    )
                    path == "/api/v1/trips/requests/treq_1/proposal" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","request_id":"treq_1","proposal":{"proposal_id":"prop_srv_1","title":"Coorg Estate Escape","total_price_inr":16500,"duration_days":4}}"""
                    )
                    path == "/api/v1/admin/status" -> jsonResponse(
                        req, 200,
                        """{"status":"OPERATIONAL","environment":"preview","provider_status":{"gemini_api_configured":true},"cache_stats":{"size":14},"prompt_version":"v2.5-grounded","rate_limit_per_minute":30}"""
                    )
                    path == "/api/v1/admin/usage" -> jsonResponse(
                        req, 200,
                        """{"total_events":42,"cache_hits":11,"cache_hit_rate":0.26}"""
                    )
                    path == "/api/v1/admin/usage/reset" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS","message":"AI quotas reset."}"""
                    )
                    path == "/api/v1/admin/cache/clear" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS","message":"AI cache cleared."}"""
                    )
                    path == "/api/v1/knowledge/documents/kb_1/status" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS","message":"FLAGGED"}"""
                    )
                    path == "/api/v1/admin/settings" && req.method == "PUT" -> {
                        val json = JSONObject(body)
                        savedCommission = json.optInt("commission_rate", 10)
                        savedCancelHours = json.optInt("cancellation_window_hours", 24)
                        jsonResponse(
                            req, 200,
                            """{"status":"SUCCESS","settings":{"commission_rate":$savedCommission,"cancellation_window_hours":$savedCancelHours,"supported_cities":["Pune","Goa"]},"message":"Saved"}"""
                        )
                    }
                    path == "/api/v1/admin/settings" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"status":"OK","settings":{"commission_rate":$savedCommission,"cancellation_window_hours":$savedCancelHours,"supported_cities":["Pune","Goa"]}}"""
                    )
                    path == "/api/v1/admin/free-itineraries" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS","count":2}"""
                    )
                    path == "/api/v1/admin/memberships/grant" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/admin/memberships/usr_p25_cust/cancel" -> jsonResponse(
                        req, 200, """{"status":"SUCCESS","message":"Membership cancelled"}"""
                    )
                    path == "/api/v1/admin/credits/adjust" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","user_id":"usr_p25_cust","total_credits_granted":8,"used_credits":1,"available_credits":7}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        // Trip requests & proposal
        val fetchedReqs = RoamingRepository.fetchTripRequestsFromBackend()
        assertTrue(fetchedReqs.isSuccess)
        assertEquals("treq_1", fetchedReqs.getOrThrow().first().id)

        val statusRes = RoamingRepository.updateTripRequestStatusWithBackend("treq_1", "QUOTED", "Reviewing stays")
        assertTrue(statusRes.isSuccess)
        assertEquals("QUOTED", statusRes.getOrNull())

        val propRes = RoamingRepository.sendTripProposalWithBackend(
            "treq_1",
            CustomPackageProposal(
                proposalId = "prop_local",
                requestId = "treq_1",
                title = "Coorg Estate Escape",
                destination = "Coorg",
                durationDays = 4,
                totalPriceInr = 16500,
                pricePerPersonInr = 8250,
                travellersCount = 2
            ),
            "Confirmed quote"
        )
        assertTrue(propRes.isSuccess)
        assertEquals("prop_srv_1", propRes.getOrNull()?.proposalId)

        // AI governance + knowledge
        val aiRes = RoamingRepository.fetchAdminStatusAndUsageFromBackend()
        assertTrue(aiRes.isSuccess)
        assertEquals(14, RoamingRepository.aiSettingsFlow.value.cachedItinerariesCount)
        assertEquals(42, RoamingRepository.aiSettingsFlow.value.requestCountThisSession)

        assertTrue(RoamingRepository.resetAiUsageWithBackend().isSuccess)
        assertTrue(RoamingRepository.clearAiCacheWithBackend().isSuccess)
        assertEquals(0, RoamingRepository.aiSettingsFlow.value.cachedItinerariesCount)

        RoamingRepository.destinationKnowledgeBase.add(
            DestinationKnowledge(
                id = "kb_1",
                name = "Goa",
                state = "Goa",
                overview = "Coastal paradise",
                historyCulture = "Indo-Portuguese heritage",
                topAttractions = listOf("Calangute Beach"),
                famousFoods = listOf("Fish Curry"),
                popularStayAreas = listOf("North Goa"),
                bestSeasons = "Nov-Feb",
                weatherNotes = "Warm tropical",
                localExperiences = listOf("Beach Sunset"),
                transportAccess = "NH66 / GOI Airport",
                safetyTips = listOf("Lifeguard Hours 6 AM to 7 PM"),
                sourceUrl = "https://roamingiq.in/guides/goa",
                licenseAttribution = "RoamingIQ Verified Guide"
            )
        )
        assertTrue(RoamingRepository.updateKnowledgeReviewStatusWithBackend("kb_1", "FLAGGED").isSuccess)
        assertEquals("FLAGGED", RoamingRepository.destinationKnowledgeBase.find { it.id == "kb_1" }?.reviewStatus)

        // Platform settings
        assertTrue(RoamingRepository.saveAdminSettingsWithBackend(15, 48).isSuccess)
        val reloadedSettings = RoamingRepository.fetchAdminSettingsFromBackend()
        assertTrue(reloadedSettings.isSuccess)
        assertEquals(15, reloadedSettings.getOrThrow().commission_rate)
        assertEquals(48, reloadedSettings.getOrThrow().cancellation_window_hours)

        // Monetization
        assertEquals(2, RoamingRepository.updateFreeItinerariesWithBackend(listOf("dest_1", "dest_2")).getOrNull())
        assertTrue(RoamingRepository.grantPromotionalMembershipWithBackend("usr_p25_cust", "plan_six_month", "VIP").isSuccess)
        assertTrue(RoamingRepository.cancelMembershipWithBackend("usr_p25_cust", "Requested").isSuccess)
        val credRes = RoamingRepository.adjustTripCreditsWithBackend("usr_p25_cust", 3, "Bonus credits")
        assertTrue(credRes.isSuccess)
        assertEquals(7, credRes.getOrNull()?.available_credits)
    }

    @Test
    fun `07 package favorites sync with backend saved_items endpoint and refresh saved state`() = runBlocking {
        var serverSaved = false
        val pkgId = RoamingRepository.packages.firstOrNull()?.id ?: "pkg_goa_1"
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/destinations/saved/toggle" && req.method == "POST" -> {
                        serverSaved = !serverSaved
                        jsonResponse(
                            req, 200,
                            """{"status":"SUCCESS","saved":$serverSaved,"item_id":"$pkgId","item_type":"PACKAGE","items":[]}"""
                        )
                    }
                    path == "/api/v1/destinations/saved/me" && req.method == "GET" -> {
                        val itemsJson = if (serverSaved) {
                            """[{"user_id":"usr_p25_cust","item_id":"$pkgId","item_type":"PACKAGE","title":"Test Pkg","subtitle":"Goa","image_url":"","price_label":"₹4999","created_at":1763200000.0}]"""
                        } else "[]"
                        jsonResponse(
                            req, 200,
                            """{"status":"SUCCESS","items":$itemsJson,"saved_destination_ids":[],"saved_place_ids":[],"saved_activity_ids":[]}"""
                        )
                    }
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://test.roamingiq.local/", client)

        val toggledOn = RoamingRepository.toggleSavedItemWithBackend(
            itemId = pkgId,
            itemType = "PACKAGE",
            title = "Test Pkg",
            subtitle = "Goa"
        )
        assertTrue(toggledOn.isSuccess)
        assertEquals(true, toggledOn.getOrNull())
        assertTrue(RoamingRepository.isPackageFavourited(pkgId))

        // Wipe local flag and confirm fetchSavedItemsFromBackend restores PACKAGE favorite
        RoamingRepository.savedPackageIds.clear()
        RoamingRepository.packages.replaceAll { it.copy(isFavourite = false) }
        val reloaded = RoamingRepository.fetchSavedItemsFromBackend()
        assertTrue(reloaded.isSuccess)
        assertTrue(RoamingRepository.isPackageFavourited(pkgId))
    }
}
