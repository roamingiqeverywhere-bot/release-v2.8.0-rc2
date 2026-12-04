package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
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
class ArchitectureRepairIntegrationTest {

    private lateinit var context: Context

    private var savedOperators: List<OperatorProfile> = emptyList()
    private var savedMonthlyPlanSnapshot: List<Any>? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        RoamingRepository.logout()
        savedOperators = RoamingRepository.operators.map { it.copy() }
        val monthly = RoamingRepository.membershipPlans.find { it.id == "plan_monthly" }
        if (monthly != null) {
            savedMonthlyPlanSnapshot = listOf(
                monthly.name,
                monthly.priceInr,
                monthly.durationMonths,
                monthly.tripCredits,
                monthly.description,
                monthly.isLifetime,
                monthly.hasLifetimeLibraryEntitlement
            )
        }
    }

    @After
    fun tearDown() {
        RoamingRepository.activities.removeAll { it.id.startsWith("act_be_") }
        RoamingRepository.packages.removeAll { it.id.startsWith("pkg_be_") || it.id.startsWith("pkg_dup_") }
        RoamingRepository.bookings.removeAll { it.bookingId.startsWith("BK_OP_") || it.bookingId.startsWith("BK_ADM_") }
        RoamingRepository.customerMemberships.removeAll { it.id == "BK_MEM_1" }
        RoamingRepository.itineraryAccessEntitlements.removeAll { it.id == "ent_1" }
        RoamingRepository.supportConversations.removeAll { it.conversationId.startsWith("sup_be_") }
        if (savedOperators.isNotEmpty()) {
            RoamingRepository.operators.clear()
            RoamingRepository.operators.addAll(savedOperators)
        }
        val monthly = RoamingRepository.membershipPlans.find { it.id == "plan_monthly" }
        val snap = savedMonthlyPlanSnapshot
        if (monthly != null && snap != null) {
            monthly.name = snap[0] as String
            monthly.priceInr = snap[1] as Int
            monthly.durationMonths = snap[2] as Int
            monthly.tripCredits = snap[3] as Int
            monthly.description = snap[4] as String
            monthly.isLifetime = snap[5] as Boolean
            monthly.hasLifetimeLibraryEntitlement = snap[6] as Boolean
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
    fun `firestore resolves named database and refuses default`() {
        val resolved = FirestoreRepository.resolveDatabaseId(context)
        assertNotNull(resolved)
        assertNotEquals("(default)", resolved)
        assertEquals(FirestoreRepository.DEFAULT_NAMED_DATABASE_ID, resolved)
        assertEquals(FirestoreRepository.DEFAULT_NAMED_DATABASE_ID, FirestoreRepository.getConfiguredDatabaseId())
    }

    @Test
    fun `buildconfig exposes zero embedded production payment or third party secrets`() {
        assertTrue("RAZORPAY_KEY_ID must remain blank", BuildConfig.RAZORPAY_KEY_ID.isBlank())
        assertTrue("GOOGLE_MAPS_API_KEY must not be hardcoded in BuildConfig", BuildConfig.GOOGLE_MAPS_API_KEY.isBlank())
        assertTrue("CLOUDINARY_UPLOAD_PRESET must not embed unsigned preset by default", BuildConfig.CLOUDINARY_UPLOAD_PRESET.isBlank())
    }

    @Test
    fun `activities packages and custom trip requests integrate end to end with backend`() = runBlocking {
        val recordedCalls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                recordedCalls.add("${req.method} $path")
                when {
                    path == "/api/v1/activities" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"activities":[{"id":"act_be_1","title":"Scuba Grande Island","category":"Water Sports","location":"South Goa","destination":"Goa","duration":"4 Hours","price_inr":3500,"discounted_price_inr":2999,"rating":4.8,"difficulty":"Beginner","image_url":"https://res.cloudinary.com/demo/image/upload/scuba.jpg","description":"PADI guided dive","highlights":["Gear included"],"inclusions":["Boat transfer"],"is_group_booking":true,"is_standalone":true,"availability_type":"DAILY","available_slots":12,"status":"PUBLISHED"}]}"""
                    )
                    path == "/api/v1/activities" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","activity_id":"act_be_2"}"""
                    )
                    path == "/api/v1/activities/act_be_2" && req.method == "PUT" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","activity_id":"act_be_2"}"""
                    )
                    path == "/api/v1/activities/act_be_2" && req.method == "DELETE" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/packages" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","package_id":"pkg_be_1"}"""
                    )
                    path == "/api/v1/packages/pkg_be_1" && req.method == "PUT" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","package_id":"pkg_be_1"}"""
                    )
                    path == "/api/v1/packages/pkg_be_1/duplicate" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","new_package_id":"pkg_dup_1","title":"Hampi Weekend (Copy)"}"""
                    )
                    path == "/api/v1/packages/pkg_be_1" && req.method == "DELETE" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/trips/requests" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"id":"req_be_901","destination":"Spiti Valley","status":"REQUESTED"}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_admin_001", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_admin")

        val fetchedActs = RoamingRepository.fetchActivitiesFromBackend()
        assertTrue(fetchedActs.isSuccess)
        assertEquals("act_be_1", fetchedActs.getOrThrow().first().id)

        val newAct = ActivityItem(
            id = "tmp_act",
            title = "Dudhsagar Jeep Safari",
            category = "Adventure",
            location = "Mollem, Goa",
            duration = "5 Hours",
            priceInr = 2400,
            difficulty = "Easy",
            imageUrl = "https://res.cloudinary.com/demo/image/upload/safari.jpg",
            description = "Forest trail safari"
        )
        val createdAct = RoamingRepository.createOrUpdateActivityWithBackend(newAct, isEdit = false)
        assertTrue(createdAct.isSuccess)
        assertEquals("act_be_2", createdAct.getOrThrow().id)

        val updatedAct = RoamingRepository.createOrUpdateActivityWithBackend(createdAct.getOrThrow().copy(status = "VERIFIED"), isEdit = true)
        assertTrue(updatedAct.isSuccess)
        assertTrue(RoamingRepository.deleteActivityWithBackend("act_be_2").isSuccess)

        val newPkg = TravelPackage(
            id = "tmp_pkg",
            title = "Hampi Weekend",
            destination = "Hampi",
            durationDays = 3,
            priceInr = 6999,
            category = "Heritage",
            organizer = "RoamingIQ",
            imageUrl = "https://res.cloudinary.com/demo/image/upload/hampi.jpg"
        )
        val createdPkg = RoamingRepository.createOrUpdatePackageWithBackend(newPkg, isEdit = false)
        assertTrue(createdPkg.isSuccess)
        assertEquals("pkg_be_1", createdPkg.getOrThrow().id)

        val dupPkg = RoamingRepository.duplicatePackageWithBackend("pkg_be_1")
        assertTrue(dupPkg.isSuccess)
        assertEquals("pkg_dup_1", dupPkg.getOrThrow().id)
        assertEquals("DRAFT", dupPkg.getOrThrow().status)

        assertTrue(RoamingRepository.archivePackageWithBackend("pkg_be_1").isSuccess)

        val tripReq = RoamingRepository.submitCustomTripRequestWithBackend(
            CustomTripRequest(
                id = "local_req",
                requestNumber = "REQ-LOCAL",
                destination = "Spiti Valley",
                startDate = "2027-06-01",
                durationDays = 6,
                budgetInr = 25000
            )
        )
        assertTrue(tripReq.isSuccess)
        assertEquals("req_be_901", tripReq.getOrThrow().id)
        assertTrue(recordedCalls.contains("POST /api/v1/trips/requests"))
    }

    @Test
    fun `community chat and group trip flows integrate with backend and enforce confirmed booking gate`() = runBlocking {
        var groupAuthorized = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/community/posts" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"posts":[{"id":"post_be_1","user_id":"user_author_9","author_name":"Meera Rao","author_handle":"@meera","author_avatar":"","caption":"Sunrise at Arambol","media_urls":["https://res.cloudinary.com/demo/image/upload/arambol.jpg"],"post_type":"PHOTO","destination_tag":"Goa","likes_count":4,"comments_count":1,"is_liked":false,"is_saved":false,"is_verified_traveller":true,"created_at":1700000000.0}]}"""
                    )
                    path == "/api/v1/community/posts" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","post_id":"post_be_2","is_verified_traveller":true}"""
                    )
                    path == "/api/v1/community/posts/post_be_1/like" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","liked":true,"likes_count":5}"""
                    )
                    path == "/api/v1/community/posts/post_be_1/comments" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"comments":[{"id":"comm_1","author_name":"Kabir","comment_text":"Amazing view!","created_at":1700000100.0}]}"""
                    )
                    path == "/api/v1/community/posts/post_be_1/comments" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","comment":{"id":"comm_2","author_name":"Akash Wanve","comment_text":"Adding to wishlist","created_at":1700000200.0}}"""
                    )
                    path == "/api/v1/community/follow/user_author_9" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","following":true}"""
                    )
                    path == "/api/v1/community/report" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/community/block" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/chat/users/search" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"users":[{"user_id":"user_author_9","full_name":"Meera Rao","email":"meera@roamingiq.in"}]}"""
                    )
                    path == "/api/v1/chat/conversations" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"conversations":[{"id":"conv_9","other_user_id":"user_author_9","other_user_name":"Meera Rao","other_user_avatar":"","last_message":"See you in Goa!","last_time":1700000300.0,"unread_count":1}]}"""
                    )
                    path == "/api/v1/chat/conversations/conv_9/messages" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"messages":[{"id":"m_1","sender_id":"user_author_9","sender_name":"Meera Rao","receiver_id":"user_c1","message_text":"See you in Goa!","media_url":null,"timestamp":1700000300.0,"is_delivered":true,"is_read":false}]}"""
                    )
                    path == "/api/v1/chat/messages" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","conversation_id":"conv_9","message":{"id":"m_2","sender_id":"user_c1","sender_name":"Akash Wanve","receiver_id":"user_author_9","message_text":"Packing bags now","media_url":"https://res.cloudinary.com/demo/image/upload/bag.jpg","timestamp":1700000400.0,"is_delivered":true,"is_read":false}}"""
                    )
                    path == "/api/v1/chat/group-trips/pkg_goa_1" && req.method == "GET" -> {
                        if (!groupAuthorized) {
                            jsonResponse(req, 403, """{"detail":"Confirmed booking required to join this group trip."}""")
                        } else {
                            jsonResponse(
                                req, 200,
                                """{"package_id":"pkg_goa_1","trip_title":"Goa Sun & Sand","destination":"Goa","departure_date":"2026-12-20","max_capacity":20,"confirmed_count":11,"is_authorized_member":true,"members":[{"user_id":"user_c1","full_name":"Akash Wanve"}],"announcements":[{"id":"ann_1","title":"Meet at Madgaon","body":"Report 8 AM","created_at":1700000000.0}],"messages":[{"id":"gm_1","sender_id":"user_c1","sender_name":"Akash Wanve","message_text":"Excited!","created_at":1700000100.0}]}"""
                            )
                        }
                    }
                    path == "/api/v1/chat/group-trips/pkg_goa_1/messages" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","message":{"id":"gm_2","sender_id":"user_c1","sender_name":"Akash Wanve","message_text":"Bringing extra sunscreen","created_at":1700000500.0}}"""
                    )
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_c1", "c1@roamingiq.in", "Akash Wanve")

        val posts = RoamingRepository.fetchCommunityPostsFromBackend()
        assertTrue(posts.isSuccess)
        assertEquals("user_author_9", posts.getOrThrow().first().authorId)

        val liked = RoamingRepository.togglePostLikeWithBackend("post_be_1")
        assertTrue(liked.isSuccess)
        assertTrue(liked.getOrThrow().liked)
        assertEquals(5, liked.getOrThrow().likes_count)

        val comments = RoamingRepository.fetchPostCommentsFromBackend("post_be_1")
        assertTrue(comments.isSuccess)
        assertEquals(1, comments.getOrThrow().size)

        val addedComment = RoamingRepository.addPostCommentWithBackend("post_be_1", "Adding to wishlist")
        assertTrue(addedComment.isSuccess)
        assertEquals("comm_2", addedComment.getOrThrow().id)

        assertTrue(RoamingRepository.toggleFollowUserWithBackend("user_author_9", "@meera").getOrThrow())
        assertTrue(RoamingRepository.reportPostWithBackend("post_be_1", "Spam").isSuccess)
        assertTrue(RoamingRepository.blockUserWithBackend("user_author_9", "@meera").isSuccess)

        val createdPost = RoamingRepository.createCommunityPostWithBackend(
            caption = "Coorg morning coffee",
            mediaUrls = listOf("https://res.cloudinary.com/demo/image/upload/coorg.jpg"),
            postType = "PHOTO",
            destinationTag = "Coorg"
        )
        assertTrue(createdPost.isSuccess)
        assertEquals("post_be_2", createdPost.getOrThrow().id)

        val chatUsers = RoamingRepository.searchChatUsersFromBackend("Meera")
        assertTrue(chatUsers.isSuccess)
        assertEquals("user_author_9", chatUsers.getOrThrow().first().user_id)

        val convs = RoamingRepository.fetchConversationsFromBackend()
        assertTrue(convs.isSuccess)
        assertEquals("conv_9", convs.getOrThrow().first().id)

        val msgs = RoamingRepository.fetchConversationMessagesFromBackend("conv_9")
        assertTrue(msgs.isSuccess)
        assertEquals("m_1", msgs.getOrThrow().first().id)

        val sent = RoamingRepository.sendDirectChatMessageWithBackend(
            receiverId = "user_author_9",
            messageText = "Packing bags now",
            mediaUrl = "https://res.cloudinary.com/demo/image/upload/bag.jpg"
        )
        assertTrue(sent.isSuccess)
        assertEquals("conv_9", sent.getOrThrow().first)
        assertEquals("m_2", sent.getOrThrow().second.id)

        // Non-member fails closed on group trip community
        val blockedGroup = RoamingRepository.fetchGroupTripCommunityFromBackend("pkg_goa_1")
        assertTrue(blockedGroup.isFailure)

        // Confirmed member succeeds and can post
        groupAuthorized = true
        val okGroup = RoamingRepository.fetchGroupTripCommunityFromBackend("pkg_goa_1")
        assertTrue(okGroup.isSuccess)
        assertEquals(11, okGroup.getOrThrow().confirmedCount)
        val postedGroup = RoamingRepository.postGroupTripMessageWithBackend("pkg_goa_1", "Bringing extra sunscreen")
        assertTrue(postedGroup.isSuccess)
        assertEquals("gm_2", postedGroup.getOrThrow().id)
    }

    @Test
    fun `support memberships operator admin portals and multipart upload integrate with fail closed errors`() = runBlocking {
        var mediaShouldFail = true
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path == "/api/v1/support/threads" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"threads":[{"id":"sup_be_1","user_id":"user_c1","subject":"Seat change request","status":"OPEN"}]}"""
                    )
                    path == "/api/v1/support/threads" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","thread_id":"sup_be_2"}"""
                    )
                    path == "/api/v1/support/threads/sup_be_1" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """{"thread":{"id":"sup_be_1","user_id":"user_c1","subject":"Seat change request","status":"OPEN"},"messages":[{"id":"sm_1","sender_name":"Akash Wanve","sender_role":"CUSTOMER","message_text":"Need lower berth","is_internal_note":false,"created_at":1700000000.0}]}"""
                    )
                    path == "/api/v1/support/threads/sup_be_1/reply" && req.method == "POST" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","message_id":"sm_2","updated_status":"IN_PROGRESS"}"""
                    )
                    path == "/api/v1/support/threads/sup_be_1/status" && req.method == "PUT" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS"}"""
                    )
                    path == "/api/v1/payments/memberships/plans" -> jsonResponse(
                        req, 200,
                        """{"plans":[{"plan_id":"plan_monthly","title":"Monthly Explorer Plan","price_inr":499,"duration_days":30,"credits":3,"description":"30 days access"}]}"""
                    )
                    path == "/api/v1/payments/memberships/me" -> jsonResponse(
                        req, 200,
                        """{"user_id":"user_c1","active_entitlements":[{"id":"ent_1","booking_id":"BK_MEM_1","plan_id":"plan_monthly","status":"ACTIVE","granted_at":1700000000.0}],"membership_orders":[]}"""
                    )
                    path == "/api/v1/operators/me/bookings" && req.method == "GET" -> jsonResponse(
                        req, 200,
                        """[{"id":"BK_OP_1","user_id":"user_c1","operator_id":"op_vrl","item_id":"bus_1","item_title":"Pune -> Goa Sleeper","category":"BUS","amount_paid_inr":1450,"status":"AWAITING_UPI_VERIFICATION","date":"2026-12-29","reference_number":"REF-OP-1","guest_name":"Akash Wanve","passenger_count":1,"payment_mode":"DIRECT_UPI","created_at":1700000000.0}]"""
                    )
                    path == "/api/v1/operators/me/bookings/BK_OP_1/action" && req.method == "POST" -> {
                        val buf = okio.Buffer()
                        req.body?.writeTo(buf)
                        val bodyStr = buf.readUtf8()
                        if (bodyStr.contains("ACCEPT")) {
                            jsonResponse(req, 403, """{"detail":"Cannot accept a booking while payment is awaiting Direct UPI bank reconciliation."}""")
                        } else {
                            jsonResponse(req, 200, """{"status":"SUCCESS","booking_id":"BK_OP_1","new_status":"REJECTED"}""")
                        }
                    }
                    path == "/api/v1/operators/me/settlements" -> jsonResponse(
                        req, 200,
                        """{"operator_id":"op_vrl","commission_rate_percent":10,"total_gross_volume_inr":14500,"platform_commission_inr":1450,"net_payable_inr":13050,"settlement_status":"PAID","next_settlement_cycle":"Weekly Monday"}"""
                    )
                    path == "/api/v1/admin/bookings" -> jsonResponse(
                        req, 200,
                        """[{"id":"BK_ADM_1","user_id":"user_c1","operator_id":"op_vrl","item_id":"bus_1","item_title":"Admin Visible Booking","category":"BUS","amount_paid_inr":1450,"status":"REQUESTED","date":"2026-12-29","reference_number":"REF-ADM-1","guest_name":"Akash Wanve","passenger_count":1,"payment_mode":"UNPAID","created_at":1700000000.0}]"""
                    )
                    path == "/api/v1/admin/operators" -> jsonResponse(
                        req, 200,
                        """[{"id":"op_new_reg","business_name":"Konkan Voyagers","category":"Travel Operator","contact_name":"Sagar","contact_email":"sagar@konkan.in","status":"SUBMITTED","created_at":1700000000.0}]"""
                    )
                    path == "/api/v1/admin/operators/op_new_reg/status" -> jsonResponse(
                        req, 200,
                        """{"status":"SUCCESS","operator_id":"op_new_reg","new_status":"APPROVED"}"""
                    )
                    path == "/api/v1/admin/users" -> jsonResponse(
                        req, 200,
                        """[{"id":"user_c1","email":"c1@roamingiq.in","full_name":"Akash Wanve","phone":"9999999999","role":"CUSTOMER","status":"ACTIVE","created_at":1700000000.0}]"""
                    )
                    path == "/api/v1/media/upload" && req.method == "POST" -> {
                        if (mediaShouldFail) {
                            jsonResponse(req, 503, """{"detail":"BLOCKED: Cloudinary upload credentials not configured."}""")
                        } else {
                            jsonResponse(req, 200, """{"status":"SUCCESS","url":"https://res.cloudinary.com/demo/image/upload/v1/roamingiq/branding/logo.png","public_id":"roamingiq/branding/logo"}""")
                        }
                    }
                    else -> jsonResponse(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("user_c1", "c1@roamingiq.in", "Akash Wanve")

        // Support
        assertEquals("sup_be_1", RoamingRepository.fetchSupportThreadsFromBackend().getOrThrow().first().conversationId)
        assertEquals("sup_be_2", RoamingRepository.createSupportThreadWithBackend("Refund ETA", "When will refund settle?").getOrThrow().conversationId)
        assertEquals(1, RoamingRepository.fetchSupportThreadDetailFromBackend("sup_be_1").getOrThrow().messages.size)
        assertEquals("sm_2", RoamingRepository.replySupportThreadWithBackend("sup_be_1", "Noted").getOrThrow().messageId)
        assertTrue(RoamingRepository.updateSupportThreadStatusWithBackend("sup_be_1", "RESOLVED").getOrThrow())

        // Memberships
        val plans = RoamingRepository.fetchMembershipPlansFromBackend().getOrThrow()
        assertTrue(plans.any { it.id == "plan_monthly" && it.priceInr == 499 })
        val myMem = RoamingRepository.fetchMyMembershipsFromBackend().getOrThrow()
        assertEquals("ACTIVE", myMem.active_entitlements.first().status)

        // 4-Role RBAC: Customer accounts cannot upload media
        val customerBlocked = RoamingRepository.uploadMediaViaBackend("logo.png", byteArrayOf(1, 2, 3), "image/png", "branding")
        assertTrue(customerBlocked.isFailure)
        assertTrue(customerBlocked.exceptionOrNull()?.message?.contains("disabled for customer", ignoreCase = true) == true)

        // Admin media upload fails closed when backend returns 503 BLOCKED (never returns data: URI or fake URL)
        RoamingRepository.setAuthenticatedTestSession("user_admin_001", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_admin")
        val failedUpload = RoamingRepository.uploadMediaViaBackend("logo.png", byteArrayOf(1, 2, 3), "image/png", "branding")
        assertTrue(failedUpload.isFailure)
        assertTrue(failedUpload.exceptionOrNull()?.message?.contains("BLOCKED") == true)

        mediaShouldFail = false
        val okUpload = RoamingRepository.uploadMediaViaBackend("logo.png", byteArrayOf(1, 2, 3), "image/png", "branding")
        assertTrue(okUpload.isSuccess)
        assertTrue(okUpload.getOrThrow().startsWith("https://res.cloudinary.com/"))

        // Operator portal actions & settlement math from backend
        RoamingRepository.setAuthenticatedTestSession("op_vrl", "dispatch@vrltravels.in", "VRL", "OPERATOR", "op_vrl", "jwt_op")
        val opBookings = RoamingRepository.fetchOperatorBookingsFromBackend().getOrThrow()
        assertEquals("AWAITING_UPI_VERIFICATION", opBookings.first().status)
        val blockedAccept = RoamingRepository.performOperatorBookingActionWithBackend("BK_OP_1", "ACCEPT")
        assertTrue(blockedAccept.isFailure)
        val okReject = RoamingRepository.performOperatorBookingActionWithBackend("BK_OP_1", "REJECT", "No seats")
        assertEquals("REJECTED", okReject.getOrThrow())
        val settlements = RoamingRepository.fetchOperatorSettlementsFromBackend().getOrThrow()
        assertEquals(13050, settlements.net_payable_inr)

        // Admin portal endpoints
        RoamingRepository.setAuthenticatedTestSession("user_admin_001", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_admin")
        assertEquals("BK_ADM_1", RoamingRepository.fetchAdminBookingsFromBackend().getOrThrow().first().bookingId)
        assertEquals("SUBMITTED", RoamingRepository.fetchAdminOperatorsFromBackend().getOrThrow().first().status)
        assertEquals("APPROVED", RoamingRepository.updateOperatorStatusWithBackend("op_new_reg", "APPROVED", "Verified").getOrThrow())
        assertEquals("user_c1", RoamingRepository.fetchAdminUsersFromBackend().getOrThrow().first().id)
    }
}
