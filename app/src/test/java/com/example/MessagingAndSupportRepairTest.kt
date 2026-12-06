package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.DirectChatScreen
import com.example.ui.screens.OperatorPortalScreen
import com.example.ui.screens.SupportCenterScreen
import com.example.ui.screens.SupportChatDialog
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test suite for RoamingIQ 2.5.0 Messaging & Support Repair.
 * Uses the EXACT integer-boolean JSON shapes (0/1) returned by the live FastAPI/PostgreSQL backend
 * as well as native booleans (true/false) to verify Moshi parsing, direct chat, customer support,
 * admin support, operator support, refresh, unread count sync, and history persistence.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessagingAndSupportRepairTest {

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

    private fun readBody(req: Request): String {
        val buffer = Buffer()
        req.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun setAuthenticatedSession(userId: String, name: String, email: String, role: String, operatorId: String? = null) {
        RoamingRepository.currentSessionUser = RoamingRepository.UserProfileData(
            userId = userId,
            displayName = name,
            username = "@$userId",
            bio = "",
            photoUrl = "",
            email = email
        )
        RoamingRepository.currentSessionRole = role
        RoamingRepository.backendAuthToken = "test_jwt_$userId"
        RoamingRepository.currentOperatorId = operatorId
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
        RoamingRepository.supportConversations.clear()
    }

    @After
    fun tearDown() {
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
        RoamingRepository.supportConversations.clear()
    }

    @Test
    fun `01 moshi parses live backend integer 0 and 1 booleans for direct chat send and history retrieval`() = runBlocking {
        setAuthenticatedSession("usr_alice", "Alice Traveler", "alice@roamingiq.in", "CUSTOMER")
        val capturedSendBodies = mutableListOf<String>()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "POST" && req.url.encodedPath == "/api/v1/chat/messages" -> {
                        capturedSendBodies.add(readBody(req))
                        // Exact integer JSON returned by live production chat_community.py
                        jsonResp(
                            req,
                            200,
                            """
                            {
                              "status": "SUCCESS",
                              "conversation_id": "conv_live99",
                              "message": {
                                "id": "msg_101",
                                "conversation_id": "conv_live99",
                                "sender_id": "usr_alice",
                                "sender_name": "Alice Traveler",
                                "receiver_id": "usr_bob",
                                "message_text": "See you at Goa airport!",
                                "media_url": "",
                                "timestamp": 1732000000.0,
                                "is_delivered": 1,
                                "is_read": 0
                              }
                            }
                            """.trimIndent()
                        )
                    }
                    req.method == "GET" && req.url.encodedPath == "/api/v1/chat/conversations/conv_live99/messages" -> {
                        jsonResp(
                            req,
                            200,
                            """
                            {
                              "messages": [
                                {
                                  "id": "msg_101",
                                  "conversation_id": "conv_live99",
                                  "sender_id": "usr_alice",
                                  "sender_name": "Alice Traveler",
                                  "receiver_id": "usr_bob",
                                  "message_text": "See you at Goa airport!",
                                  "media_url": "",
                                  "timestamp": 1732000000.0,
                                  "is_delivered": 1,
                                  "is_read": 1
                                },
                                {
                                  "id": "msg_102",
                                  "conversation_id": "conv_live99",
                                  "sender_id": "usr_bob",
                                  "sender_name": "Bob Explorer",
                                  "receiver_id": "usr_alice",
                                  "message_text": "Landed safely, heading to Baga!",
                                  "media_url": "",
                                  "timestamp": 1732000060.0,
                                  "is_delivered": true,
                                  "is_read": false
                                }
                              ],
                              "total": 2
                            }
                            """.trimIndent()
                        )
                    }
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", client)

        val sendRes = RoamingRepository.sendDirectChatMessageWithBackend(
            receiverId = "usr_bob",
            messageText = "See you at Goa airport!",
            mediaUrl = null
        )
        assertTrue("Direct chat send must parse integer is_delivered=1/is_read=0 without crashing: ${sendRes.exceptionOrNull()}", sendRes.isSuccess)
        val (convId, sentMsg) = sendRes.getOrThrow()
        assertEquals("conv_live99", convId)
        assertEquals("msg_101", sentMsg.id)
        assertTrue(sentMsg.isDelivered)
        assertFalse(sentMsg.isRead)
        assertFalse("Text-only direct chat must not send media_url", capturedSendBodies.single().contains("https://"))

        val historyRes = RoamingRepository.fetchConversationMessagesFromBackend("conv_live99")
        assertTrue("History fetch must parse both integer 0/1 and native booleans: ${historyRes.exceptionOrNull()}", historyRes.isSuccess)
        val history = historyRes.getOrThrow()
        assertEquals(2, history.size)
        assertTrue(history[0].isDelivered)
        assertTrue(history[0].isRead)
        assertTrue(history[0].isOutgoing)
        assertTrue(history[1].isDelivered)
        assertFalse(history[1].isRead)
        assertFalse(history[1].isOutgoing)
    }

    @Test
    fun `02 moshi parses live backend integer 0 and 1 booleans for support threads and notifications`() = runBlocking {
        setAuthenticatedSession("usr_alice", "Alice Traveler", "alice@roamingiq.in", "CUSTOMER")

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when (req.url.encodedPath) {
                    "/api/v1/support/threads" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "threads": [
                            {
                              "id": "sup_live01",
                              "user_id": "usr_alice",
                              "user_name": "Alice Traveler",
                              "user_email": "alice@roamingiq.in",
                              "subject": "Airport pickup timing",
                              "category": "BOOKING",
                              "status": "WAITING_FOR_CUSTOMER",
                              "assigned_to": "RoamingIQ Support Team",
                              "messages_count": 2,
                              "created_at": 1732000000.0,
                              "updated_at": 1732000100.0
                            }
                          ],
                          "total": 1
                        }
                        """.trimIndent()
                    )
                    "/api/v1/support/threads/sup_live01" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "thread": {
                            "id": "sup_live01",
                            "user_id": "usr_alice",
                            "user_name": "Alice Traveler",
                            "user_email": "alice@roamingiq.in",
                            "subject": "Airport pickup timing",
                            "category": "BOOKING",
                            "status": "WAITING_FOR_CUSTOMER",
                            "created_at": 1732000000.0,
                            "updated_at": 1732000100.0
                          },
                          "messages": [
                            {
                              "id": "smsg_1",
                              "thread_id": "sup_live01",
                              "sender_role": "CUSTOMER",
                              "sender_id": "usr_alice",
                              "sender_name": "Alice Traveler",
                              "message_text": "What time is pickup?",
                              "attachment_url": "",
                              "is_internal_note": 0,
                              "created_at": 1732000000.0
                            },
                            {
                              "id": "smsg_2",
                              "thread_id": "sup_live01",
                              "sender_role": "ADMIN",
                              "sender_id": "adm_1",
                              "sender_name": "Admin Ops",
                              "message_text": "Internal escalation note",
                              "attachment_url": "",
                              "is_internal_note": 1,
                              "created_at": 1732000050.0
                            }
                          ]
                        }
                        """.trimIndent()
                    )
                    "/api/v1/notifications/me" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "notifications": [
                            {
                              "id": "notif_1",
                              "title": "Support Reply",
                              "body": "Your pickup is confirmed for 8:00 AM",
                              "category": "SUPPORT",
                              "is_read": 0,
                              "created_at": 1732000100.0
                            },
                            {
                              "id": "notif_2",
                              "title": "New message from Bob",
                              "body": "Landed safely!",
                              "category": "MESSAGE",
                              "is_read": 1,
                              "created_at": 1732000120.0
                            }
                          ],
                          "unread_count": 1
                        }
                        """.trimIndent()
                    )
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", client)

        val listRes = RoamingRepository.fetchSupportThreadsFromBackend()
        assertTrue(listRes.isSuccess)
        val listed = listRes.getOrThrow().single()
        assertEquals("sup_live01", listed.conversationId)
        assertEquals("Alice Traveler", listed.customerName)
        assertEquals(2, listed.messageCount)

        val detailRes = RoamingRepository.fetchSupportThreadDetailFromBackend("sup_live01")
        assertTrue("Support thread detail must parse integer is_internal_note 0/1: ${detailRes.exceptionOrNull()}", detailRes.isSuccess)
        val detail = detailRes.getOrThrow()
        assertEquals(2, detail.messages.size)
        assertFalse(detail.messages[0].isPrivateNote)
        assertTrue(detail.messages[1].isPrivateNote)

        val notifRes = RoamingRepository.fetchNotificationsFromBackend()
        assertTrue("Notifications must parse integer is_read 0/1: ${notifRes.exceptionOrNull()}", notifRes.isSuccess)
        val notifs = notifRes.getOrThrow()
        assertEquals(2, notifs.size)
        assertFalse(notifs[0].isReadOrFalse())
        assertTrue(notifs[1].isReadOrFalse())
    }

    private fun BackendNotificationItemDto.isReadOrFalse(): Boolean = this.is_read

    @Test
    fun `03 direct chat screen clears unread count on open sends text-only message and refreshes incoming replies`() {
        setAuthenticatedSession("usr_alice", "Alice Traveler", "alice@roamingiq.in", "CUSTOMER")
        var messageFetchCount = 0
        val serverMessages = mutableListOf(
            """{"id":"m1","conversation_id":"conv_1","sender_id":"usr_bob","sender_name":"Bob Explorer","receiver_id":"usr_alice","message_text":"Are you joining the cruise?","media_url":"","timestamp":1732000000.0,"is_delivered":1,"is_read":0}"""
        )
        var unreadOnServer = 2

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "GET" && req.url.encodedPath == "/api/v1/chat/conversations" -> {
                        jsonResp(
                            req,
                            200,
                            """{"conversations":[{"id":"conv_1","other_user_id":"usr_bob","other_user_name":"Bob Explorer","other_user_avatar":"","last_message":"Are you joining the cruise?","last_time":1732000000.0,"unread_count":$unreadOnServer}]}"""
                        )
                    }
                    req.method == "GET" && req.url.encodedPath == "/api/v1/chat/conversations/conv_1/messages" -> {
                        messageFetchCount++
                        unreadOnServer = 0
                        if (messageFetchCount >= 2) {
                            if (serverMessages.none { it.contains("m_bob_reply") }) {
                                serverMessages.add(
                                    """{"id":"m_bob_reply","conversation_id":"conv_1","sender_id":"usr_bob","sender_name":"Bob Explorer","receiver_id":"usr_alice","message_text":"Awesome, meet at pier 3!","media_url":"","timestamp":1732000200.0,"is_delivered":1,"is_read":1}"""
                                )
                            }
                        }
                        jsonResp(req, 200, """{"messages":[${serverMessages.joinToString(",")}],"total":${serverMessages.size}}""")
                    }
                    req.method == "POST" && req.url.encodedPath == "/api/v1/chat/messages" -> {
                        val msgJson = """{"id":"m_alice_sent","conversation_id":"conv_1","sender_id":"usr_alice","sender_name":"Alice Traveler","receiver_id":"usr_bob","message_text":"Yes, see you at 5 PM!","media_url":"","timestamp":1732000100.0,"is_delivered":1,"is_read":0}"""
                        serverMessages.add(msgJson)
                        jsonResp(req, 200, """{"status":"SUCCESS","conversation_id":"conv_1","message":$msgJson}""")
                    }
                    else -> jsonResp(req, 200, """{"status":"ok"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", client)

        composeTestRule.setContent {
            MyApplicationTheme {
                DirectChatScreen(onBack = {})
            }
        }

        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithTag("conv_card_conv_1").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_list_refresh_button").assertIsDisplayed()

        // Open conversation -> fetches messages and resets unread badge
        composeTestRule.onNodeWithTag("conv_card_conv_1").performClick()
        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithText("Are you joining the cruise?").fetchSemanticsNodes().isNotEmpty()
        }

        // Send text-only message
        composeTestRule.onNodeWithTag("direct_chat_message_input").performTextInput("Yes, see you at 5 PM!")
        composeTestRule.onNodeWithTag("direct_chat_send_button").performClick()
        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithText("Yes, see you at 5 PM!").fetchSemanticsNodes().isNotEmpty()
        }

        // Manual refresh fetches Bob's new incoming reply
        composeTestRule.onNodeWithTag("direct_chat_thread_refresh").performClick()
        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithText("Awesome, meet at pier 3!").fetchSemanticsNodes().isNotEmpty()
        }

        // Return to list -> unread badge 2 is gone!
        composeTestRule.onNodeWithTag("direct_chat_thread_back").performClick()
        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithTag("conv_card_conv_1").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithText("2").assertCountEquals(0)
    }

    @Test
    fun `04 customer support center has zero hardcoded conv_01 seed creates real server thread and hides admin internal notes`() {
        assertTrue("supportConversations must not be pre-seeded with fake conv_01", RoamingRepository.supportConversations.isEmpty())
        setAuthenticatedSession("usr_alice", "Alice Traveler", "alice@roamingiq.in", "CUSTOMER")

        var createdThreadId: String? = null
        val threadsJson = mutableListOf<String>()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "GET" && req.url.encodedPath == "/api/v1/support/threads" -> {
                        jsonResp(req, 200, """{"threads":[${threadsJson.joinToString(",")}],"total":${threadsJson.size}}""")
                    }
                    req.method == "POST" && req.url.encodedPath == "/api/v1/support/threads" -> {
                        createdThreadId = "sup_real77"
                        threadsJson.add(
                            """{"id":"sup_real77","user_id":"usr_alice","user_name":"Alice Traveler","user_email":"alice@roamingiq.in","subject":"Hotel check-in help","category":"GENERAL","status":"OPEN","messages_count":1,"created_at":1732000000.0,"updated_at":1732000000.0}"""
                        )
                        jsonResp(req, 200, """{"status":"SUCCESS","thread_id":"sup_real77","message":"Support request submitted"}""")
                    }
                    req.method == "GET" && req.url.encodedPath == "/api/v1/support/threads/sup_real77" -> {
                        jsonResp(
                            req,
                            200,
                            """
                            {
                              "thread": {"id":"sup_real77","user_id":"usr_alice","user_name":"Alice Traveler","subject":"Hotel check-in help","status":"WAITING_FOR_CUSTOMER"},
                              "messages": [
                                {"id":"sm1","thread_id":"sup_real77","sender_role":"CUSTOMER","sender_id":"usr_alice","sender_name":"Alice Traveler","message_text":"Can I check in early?","is_internal_note":0,"created_at":1732000000.0},
                                {"id":"sm2","thread_id":"sup_real77","sender_role":"ADMIN","sender_id":"adm_1","sender_name":"Admin Staff","message_text":"SECRET INTERNAL NOTE","is_internal_note":1,"created_at":1732000010.0},
                                {"id":"sm3","thread_id":"sup_real77","sender_role":"ADMIN","sender_id":"adm_1","sender_name":"RoamingIQ Support","message_text":"Early check-in confirmed at 11 AM!","is_internal_note":0,"created_at":1732000020.0}
                              ]
                            }
                            """.trimIndent()
                        )
                    }
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", client)

        composeTestRule.setContent {
            MyApplicationTheme {
                SupportCenterScreen(onBack = {})
            }
        }

        // Starts empty — no conv_01 or sup_gen!
        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithTag("support_inbox_empty_card").fetchSemanticsNodes().isNotEmpty()
        }

        // Create genuine server support thread
        composeTestRule.onNodeWithTag("new_support_thread_button").performClick()
        composeTestRule.onNodeWithTag("new_support_subject_input").performTextInput("Hotel check-in help")
        composeTestRule.onNodeWithTag("new_support_message_input").performTextInput("Can I check in early?")
        composeTestRule.onNodeWithTag("submit_new_support_thread_button").performClick()

        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithText("Early check-in confirmed at 11 AM!").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("sup_real77", createdThreadId)
        composeTestRule.onNodeWithText("Can I check in early?").assertIsDisplayed()
        // Private admin note MUST remain hidden from customer
        composeTestRule.onAllNodesWithText("SECRET INTERNAL NOTE").assertCountEquals(0)
    }

    @Test
    fun `05 admin support reply sends WAITING_FOR_CUSTOMER and admin-initiated thread passes target_user_id`() = runBlocking {
        setAuthenticatedSession("adm_01", "RoamingIQ Admin", "admin@roamingiq.in", "ADMIN")
        var createPayload = ""
        var replyPayload = ""

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "POST" && req.url.encodedPath == "/api/v1/support/threads" -> {
                        createPayload = readBody(req)
                        jsonResp(req, 200, """{"status":"SUCCESS","thread_id":"sup_adm99","message":"Support request submitted"}""")
                    }
                    req.method == "POST" && req.url.encodedPath == "/api/v1/support/threads/sup_adm99/reply" -> {
                        replyPayload = readBody(req)
                        jsonResp(req, 200, """{"status":"SUCCESS","message_id":"smsg_adm1","updated_status":"WAITING_FOR_CUSTOMER"}""")
                    }
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", client)

        val created = RoamingRepository.createSupportThreadWithBackend(
            subject = "Booking #BK100 Follow-up",
            message = "Your driver details are ready.",
            category = "BOOKING",
            bookingId = "BK100",
            targetUserId = "usr_customer_42"
        )
        assertTrue(created.isSuccess)
        assertEquals("sup_adm99", created.getOrThrow().conversationId)
        assertEquals("usr_customer_42", created.getOrThrow().userId)
        assertTrue("Admin-initiated thread must send target_user_id to backend", createPayload.contains("usr_customer_42"))

        val reply = RoamingRepository.replySupportThreadWithBackend(
            threadId = "sup_adm99",
            messageText = "Driver contact: +91 90000 00000",
            isInternalNote = false,
            newStatus = "WAITING_FOR_CUSTOMER"
        )
        assertTrue(reply.isSuccess)
        assertTrue(replyPayload.contains("WAITING_FOR_CUSTOMER"))
        assertEquals("WAITING_FOR_CUSTOMER", RoamingRepository.supportConversations.first { it.conversationId == "sup_adm99" }.status)
    }

    @Test
    fun `06 operator portal support tab creates OPERATOR_SUPPORT thread and hides admin internal notes`() {
        setAuthenticatedSession("usr_op_1", "Goa Beach Villa", "operator@roamingiq.in", "OPERATOR", operatorId = "op_beachhouse")
        var createPayload = ""
        val threadsJson = mutableListOf<String>()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "GET" && req.url.encodedPath == "/api/v1/bookings/operator" -> jsonResp(req, 200, "[]")
                    req.method == "GET" && req.url.encodedPath == "/api/v1/settlements/operator" -> jsonResp(
                        req,
                        200,
                        """{"commission_rate_percent":10,"platform_commission_inr":0,"net_payable_inr":0,"settlement_status":"UPCOMING","next_payout_cycle":"Monthly"}"""
                    )
                    req.method == "GET" && req.url.encodedPath == "/api/v1/support/threads" -> {
                        jsonResp(req, 200, """{"threads":[${threadsJson.joinToString(",")}],"total":${threadsJson.size}}""")
                    }
                    req.method == "POST" && req.url.encodedPath == "/api/v1/support/threads" -> {
                        createPayload = readBody(req)
                        threadsJson.add(
                            """{"id":"sup_op55","user_id":"usr_op_1","user_name":"Goa Beach Villa","subject":"Payout reconciliation","category":"OPERATOR_SUPPORT","status":"OPEN","messages_count":1,"created_at":1732000000.0,"updated_at":1732000000.0}"""
                        )
                        jsonResp(req, 200, """{"status":"SUCCESS","thread_id":"sup_op55","message":"Support request submitted"}""")
                    }
                    req.method == "GET" && req.url.encodedPath == "/api/v1/support/threads/sup_op55" -> {
                        jsonResp(
                            req,
                            200,
                            """
                            {
                              "thread": {"id":"sup_op55","user_id":"usr_op_1","user_name":"Goa Beach Villa","subject":"Payout reconciliation","status":"WAITING_FOR_CUSTOMER"},
                              "messages": [
                                {"id":"om1","thread_id":"sup_op55","sender_role":"OPERATOR","sender_id":"usr_op_1","sender_name":"Goa Beach Villa","message_text":"Please verify October payout.","is_internal_note":0,"created_at":1732000000.0},
                                {"id":"om2","thread_id":"sup_op55","sender_role":"ADMIN","sender_id":"adm_1","sender_name":"Finance Admin","message_text":"INTERNAL FINANCE AUDIT","is_internal_note":1,"created_at":1732000010.0},
                                {"id":"om3","thread_id":"sup_op55","sender_role":"ADMIN","sender_id":"adm_1","sender_name":"RoamingIQ Support","message_text":"Payout batch scheduled for Friday.","is_internal_note":0,"created_at":1732000020.0}
                              ]
                            }
                            """.trimIndent()
                        )
                    }
                    else -> jsonResp(req, 200, """{"status":"ok"}""")
                }
            }
            .build()
        BackendClient.configureForTesting("https://roamingiq-backend-824410808428.asia-south1.run.app", client)

        composeTestRule.setContent {
            MyApplicationTheme {
                OperatorPortalScreen(onBack = {})
            }
        }

        // Scroll to and click 5th Support tab
        composeTestRule.onNodeWithTag("operator_tabs_row").performScrollToNode(hasTestTag("operator_tab_Support"))
        composeTestRule.onNodeWithTag("operator_tab_Support").performClick()
        composeTestRule.onNodeWithTag("operator_portal_list").performScrollToNode(hasTestTag("operator_new_support_button"))
        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithTag("operator_new_support_button").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("operator_new_support_button").performClick()
        composeTestRule.onNodeWithTag("operator_support_subject_input").performTextInput("Payout reconciliation")
        composeTestRule.onNodeWithTag("operator_support_message_input").performTextInput("Please verify October payout.")
        composeTestRule.onNodeWithTag("operator_support_submit_button").performClick()

        composeTestRule.waitUntil(5000) {
            composeTestRule.onAllNodesWithText("Payout batch scheduled for Friday.").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("Operator support thread must use OPERATOR_SUPPORT category", createPayload.contains("OPERATOR_SUPPORT"))
        composeTestRule.onNodeWithText("Please verify October payout.").assertIsDisplayed()
        // Private admin note MUST be hidden from Operator
        composeTestRule.onAllNodesWithText("INTERNAL FINANCE AUDIT").assertCountEquals(0)
    }
}
