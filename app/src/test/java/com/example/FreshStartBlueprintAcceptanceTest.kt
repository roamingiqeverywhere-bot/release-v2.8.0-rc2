package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.Screen
import com.example.ui.screens.TripExpensesScreen
import com.example.ui.screens.adminKnowledgeManagerSection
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
import java.io.File

/**
 * Acceptance test suite for RoamingIQ Fresh Start Implementation Blueprint (Phases 3-7):
 * - F1: Admin Direct UPI Approve/Reject JWT endpoint
 * - F2: FileProvider manifest registration + file_paths.xml export URI resolution
 * - F3: Moderation canonical action normalization (DISMISS_REPORT, WARN, HIDE)
 * - F6: Admin Credit Wallet Ledger backend contract
 * - Phase 3: Strict 4-role media upload RBAC guards (SUPERADMIN, ADMIN, OPERATOR, CUSTOMER)
 * - Phase 5: Trip Expense Tracker & Split Calculator CRUD + Compose UI
 * - Phase 7: Admin Knowledge Base & PostgreSQL RAG Manager CRUD/Reindex/Preview + Compose UI
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FreshStartBlueprintAcceptanceTest {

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

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
    }

    @After
    fun tearDown() {
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
    }

    @Test
    fun `01 F2 FileProvider is registered in manifest and resolves export file URIs cleanly`() {
        val expectedAuthority = "${context.packageName}.fileprovider"
        val providerInfo = context.packageManager.resolveContentProvider(
            expectedAuthority,
            PackageManager.GET_META_DATA
        )
        assertNotNull("FileProvider must be registered in AndroidManifest.xml", providerInfo)
        assertEquals("androidx.core.content.FileProvider", providerInfo?.name)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val sampleCsv = File(exportDir, "roamingiq_test_export.csv").apply {
            writeText("id,amount\nBK1,4500\n")
        }
        val uri = FileProvider.getUriForFile(context, expectedAuthority, sampleCsv)
        assertNotNull(uri)
        assertEquals("content", uri.scheme)
        assertEquals(expectedAuthority, uri.authority)
        assertTrue(uri.toString().contains("roamingiq_test_export.csv"))
    }

    @Test
    fun `02 F1 Admin Direct UPI verify and reject uses authenticated admin-verify endpoint and syncs state`() {
        runBlocking {
        val capturedBodies = mutableListOf<String>()
        val capturedPaths = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedPaths.add(req.url.encodedPath)
                capturedBodies.add(readBody(req))
                assertTrue(req.header("Authorization")?.startsWith("Bearer ") == true)
                when {
                    req.url.encodedPath == "/api/v1/payments/direct-upi/dupi_accept_1/admin-verify" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "VERIFIED",
                          "transaction_id": "dupi_accept_1",
                          "booking_id": "BK_UPI_1",
                          "invoice_id": "INV_UPI_1",
                          "ledger_id": "LED_UPI_1",
                          "utr_number": "UTR9988776655",
                          "credited_amount_inr": 12500,
                          "reconciled_at": 1732000100.0
                        }
                        """.trimIndent()
                    )
                    req.url.encodedPath == "/api/v1/payments/direct-upi/dupi_reject_2/admin-verify" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "REJECTED",
                          "transaction_id": "dupi_reject_2",
                          "booking_id": "BK_UPI_2",
                          "utr_number": "UTR0000111122",
                          "credited_amount_inr": 0
                        }
                        """.trimIndent()
                    )
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("adm_1", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_adm")

        val approveRes = RoamingRepository.adminVerifyDirectUpiWithBackend(
            transactionId = "dupi_accept_1",
            action = "APPROVE",
            utrNumber = "UTR9988776655",
            creditedAmountInr = 12500,
            notes = "Matched bank statement"
        )
        assertTrue(approveRes.isSuccess)
        assertEquals("VERIFIED", approveRes.getOrThrow().status)
        assertEquals("BK_UPI_1", approveRes.getOrThrow().booking_id)
        assertEquals("UTR9988776655", approveRes.getOrThrow().utr_number)

        val rejectRes = RoamingRepository.adminVerifyDirectUpiWithBackend(
            transactionId = "dupi_reject_2",
            action = "REJECT",
            notes = "UTR mismatch"
        )
        assertTrue(rejectRes.isSuccess)
        assertEquals("REJECTED", rejectRes.getOrThrow().status)
        assertTrue(capturedPaths.contains("/api/v1/payments/direct-upi/dupi_accept_1/admin-verify"))
        assertTrue(capturedPaths.contains("/api/v1/payments/direct-upi/dupi_reject_2/admin-verify"))
        assertTrue(capturedBodies[0].contains("\"action\":\"APPROVE\""))
        assertTrue(capturedBodies[1].contains("\"action\":\"REJECT\""))
        }
    }

    @Test
    fun `03 F3 moderation normalizes legacy DISMISS and REMOVE to canonical backend actions and supports WARN`() {
        runBlocking {
        val sentActions = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val body = readBody(req)
                sentActions.add(body)
                jsonResp(req, 200, """{"status":"MODERATED","post_id":"post_1","action":"OK"}""")
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("adm_1", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_adm")

        assertTrue(RoamingRepository.moderateCommunityPostWithBackend("post_1", "DISMISS", "False alarm").isSuccess)
        assertTrue(RoamingRepository.moderateCommunityPostWithBackend("post_1", "REMOVE", "Spam").isSuccess)
        assertTrue(RoamingRepository.moderateCommunityPostWithBackend("post_1", "WARN", "Watch language").isSuccess)

        assertTrue(sentActions[0].contains("\"action\":\"DISMISS_REPORT\""))
        assertTrue(sentActions[1].contains("\"action\":\"HIDE\""))
        assertTrue(sentActions[2].contains("\"action\":\"WARN\""))
        }
    }

    @Test
    fun `04 F6 Admin Credit Wallet Ledger parses wallets and audit entries from backend`() {
        runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.url.encodedPath == "/api/v1/admin/credits/ledger") {
                    jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "OK",
                          "wallets": [
                            {
                              "user_id": "usr_1",
                              "full_name": "Aarav Sharma",
                              "email": "aarav@roamingiq.in",
                              "total_credits_granted": 15,
                              "used_credits": 5,
                              "available_credits": 10,
                              "updated_at": 1732000200.0
                            }
                          ],
                          "audit_logs": [
                            {
                              "id": "aud_1",
                              "actor_id": "adm_1",
                              "action": "CREDIT_GRANTED",
                              "details": "Admin bonus +10 credits",
                              "timestamp": 1732000200.0
                            }
                          ]
                        }
                        """.trimIndent()
                    )
                } else {
                    jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("adm_1", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_adm")

        val ledger = RoamingRepository.fetchAdminCreditsLedgerFromBackend().getOrThrow()
        assertEquals(1, ledger.wallets.size)
        assertEquals(10, ledger.wallets.first().available_credits)
        assertEquals("Aarav Sharma", ledger.wallets.first().full_name)
        assertEquals(1, ledger.audit_logs.size)
        assertEquals("CREDIT_GRANTED", ledger.audit_logs.first().action)
        }
    }

    @Test
    fun `05 Phase 3 strict 4-role media upload RBAC guards enforce customer block and operator listing ownership`() {
        runBlocking {
        RoamingRepository.stays.add(
            StayItem(
                id = "stay_goa_villa_1",
                operatorId = "op_goa_1",
                name = "Goa Sunset Villa",
                category = "Resort",
                location = "Anjuna, Goa",
                pricePerNightInr = 4500,
                rating = 4.7f,
                reviewsCount = 24,
                imageUrl = "",
                amenities = listOf("Wi-Fi", "AC"),
                assignedOperatorId = "op_goa_1"
            )
        )

        // CUSTOMER: blocked everywhere
        RoamingRepository.setAuthenticatedTestSession("usr_c1", "c1@roamingiq.in", "Traveler", "CUSTOMER", null, "jwt_c1")
        assertFalse(RoamingRepository.canCurrentUserUploadMedia("destinations"))
        assertFalse(RoamingRepository.canCurrentUserUploadMedia("stays", "stay_goa_villa_1"))
        val custUpload = RoamingRepository.uploadMediaViaBackend("pic.jpg", byteArrayOf(1, 2), "image/jpeg", "destinations")
        assertTrue(custUpload.isFailure)

        // OPERATOR: allowed ONLY on assigned stay with listingId, denied on destinations or unassigned listing
        RoamingRepository.setAuthenticatedTestSession("usr_op1", "op@roamingiq.in", "Op", "OPERATOR", "op_goa_1", "jwt_op1")
        assertTrue(RoamingRepository.canCurrentUserUploadMedia("stays", "stay_goa_villa_1"))
        assertFalse(RoamingRepository.canCurrentUserUploadMedia("destinations"))
        assertFalse(RoamingRepository.canCurrentUserUploadMedia("stays", null))
        val opMissingListing = RoamingRepository.uploadMediaViaBackend("room.jpg", byteArrayOf(1, 2), "image/jpeg", "stays", listingId = null)
        assertTrue(opMissingListing.isFailure)

        // ADMIN: allowed on approved folders, denied on arbitrary unknown folder
        RoamingRepository.setAuthenticatedTestSession("usr_adm", "adm@roamingiq.in", "Admin", "ADMIN", null, "jwt_adm")
        assertTrue(RoamingRepository.canCurrentUserUploadMedia("destinations"))
        assertTrue(RoamingRepository.canCurrentUserUploadMedia("packages"))
        assertFalse(RoamingRepository.canCurrentUserUploadMedia("private_system_secrets"))

        // SUPERADMIN: full media management
        RoamingRepository.setAuthenticatedTestSession("usr_sa", "sa@roamingiq.in", "SuperAdmin", "SUPERADMIN", null, "jwt_sa")
        assertTrue(RoamingRepository.canCurrentUserUploadMedia("private_system_secrets"))
        assertTrue(RoamingRepository.canCurrentUserUploadMedia("destinations"))
        }
    }

    @Test
    fun `06 Phase 5 Trip Expense Tracker CRUD split settlement and Compose UI rendering work end-to-end`() {
        runBlocking {
        val sampleExpenseJson = """
            {
              "id": "exp_1",
              "trip_id": "trip_goa",
              "user_id": "usr_c1",
              "title": "Baga Beach Seafood Dinner",
              "category": "Food",
              "amount_inr": 2400.0,
              "currency": "INR",
              "paid_by": "Aarav",
              "split_type": "EQUAL",
              "expense_date": "2026-11-20",
              "notes": "Split with friends",
              "splits": [
                {"id": "spl_1", "expense_id": "exp_1", "participant_name": "Aarav", "share_amount_inr": 1200.0, "is_settled": true},
                {"id": "spl_2", "expense_id": "exp_1", "participant_name": "Riya", "share_amount_inr": 1200.0, "is_settled": false}
              ]
            }
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "GET" && req.url.encodedPath == "/api/v1/expenses" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "OK",
                          "expenses": [$sampleExpenseJson],
                          "summary": {
                            "total_spend_inr": 2400.0,
                            "expense_count": 1,
                            "settled_amount_inr": 1200.0,
                            "pending_amount_inr": 1200.0,
                            "by_category": {"Food": 2400.0}
                          }
                        }
                        """.trimIndent()
                    )
                    req.method == "POST" && req.url.encodedPath == "/api/v1/expenses" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "CREATED",
                          "expense": {
                            "id": "exp_2",
                            "trip_id": "trip_goa",
                            "user_id": "usr_c1",
                            "title": "Scooter Rental",
                            "category": "Transport",
                            "amount_inr": 800.0,
                            "paid_by": "Aarav",
                            "splits": [
                              {"id": "spl_3", "expense_id": "exp_2", "participant_name": "Aarav", "share_amount_inr": 400.0, "is_settled": true},
                              {"id": "spl_4", "expense_id": "exp_2", "participant_name": "Riya", "share_amount_inr": 400.0, "is_settled": false}
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    req.method == "PUT" && req.url.encodedPath == "/api/v1/expenses/exp_1/splits/spl_2/settle" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "UPDATED",
                          "expense": {
                            "id": "exp_1",
                            "trip_id": "trip_goa",
                            "user_id": "usr_c1",
                            "title": "Baga Beach Seafood Dinner",
                            "category": "Food",
                            "amount_inr": 2400.0,
                            "paid_by": "Aarav",
                            "splits": [
                              {"id": "spl_1", "expense_id": "exp_1", "participant_name": "Aarav", "share_amount_inr": 1200.0, "is_settled": true},
                              {"id": "spl_2", "expense_id": "exp_1", "participant_name": "Riya", "share_amount_inr": 1200.0, "is_settled": true}
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    req.method == "DELETE" && req.url.encodedPath == "/api/v1/expenses/exp_2" -> jsonResp(
                        req, 200, """{"status":"DELETED","id":"exp_2"}"""
                    )
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("usr_c1", "c1@roamingiq.in", "Aarav", "CUSTOMER", null, "jwt_c1")

        assertEquals(Screen.TRIP_EXPENSES, Screen.valueOf("TRIP_EXPENSES"))

        val listed = RoamingRepository.fetchTripExpensesFromBackend().getOrThrow()
        assertEquals(2400.0, listed.summary.total_spend_inr, 0.01)
        assertEquals(1200.0, listed.summary.pending_amount_inr, 0.01)
        assertEquals(1, listed.expenses.size)

        val created = RoamingRepository.createTripExpenseWithBackend(
            BackendTripExpenseCreateRequest(
                trip_id = "trip_goa",
                title = "Scooter Rental",
                category = "Transport",
                amount_inr = 800.0,
                paid_by = "Aarav",
                participants = listOf(
                    BackendExpenseSplitInput(participant_name = "Aarav", is_settled = true),
                    BackendExpenseSplitInput(participant_name = "Riya", is_settled = false)
                )
            )
        ).getOrThrow()
        assertEquals("exp_2", created.id)
        assertEquals(2, created.splits.size)

        val settled = RoamingRepository.settleTripExpenseSplitWithBackend("exp_1", "spl_2", true).getOrThrow()
        assertTrue(settled.splits.first { it.id == "spl_2" }.is_settled)

        assertEquals("DELETED", RoamingRepository.deleteTripExpenseWithBackend("exp_2").getOrThrow())

        // Compose UI render test
        composeTestRule.setContent {
            MyApplicationTheme {
                TripExpensesScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Trip Expenses & Splits").assertExists()
        composeTestRule.onNodeWithTag("add_trip_expense_fab").assertExists()
        composeTestRule.onNodeWithTag("expenses_summary_card").assertExists()
        }
    }

    @Test
    fun `07 Phase 7 Admin Knowledge Base RAG CRUD reindex preview and Compose UI render cleanly`() {
        runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                when {
                    req.method == "GET" && req.url.encodedPath == "/api/v1/knowledge/documents" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "OK",
                          "count": 1,
                          "documents": [
                            {
                              "id": "kdoc_goa_1",
                              "title": "Goa Monsoon Travel Guide",
                              "region": "Goa",
                              "review_status": "VERIFIED",
                              "content": "Dudhsagar waterfalls and spice plantations thrive in monsoon.",
                              "tags": ["goa", "monsoon"],
                              "chunk_count": 2
                            }
                          ]
                        }
                        """.trimIndent()
                    )
                    req.method == "POST" && req.url.encodedPath == "/api/v1/knowledge/documents" -> jsonResp(
                        req,
                        200,
                        """{"ok":true,"status":"SAVED","id":"kdoc_hampi_2"}"""
                    )
                    req.method == "PUT" && req.url.encodedPath == "/api/v1/knowledge/documents/kdoc_goa_1/status" -> jsonResp(
                        req,
                        200,
                        """{"status":"UPDATED"}"""
                    )
                    req.method == "POST" && req.url.encodedPath == "/api/v1/knowledge/reindex" -> jsonResp(
                        req,
                        200,
                        """{"status":"REINDEXED","documents_reindexed":1,"chunks_created":2}"""
                    )
                    req.method == "GET" && req.url.encodedPath == "/api/v1/knowledge/rag-preview" -> jsonResp(
                        req,
                        200,
                        """
                        {
                          "status": "OK",
                          "query": "Goa monsoon",
                          "destination": "Goa",
                          "grounded": true,
                          "citations": [
                            {"id": "kdoc_goa_1", "title": "Goa Monsoon Travel Guide", "region": "Goa", "source_type": "admin_guide", "review_status": "VERIFIED"}
                          ]
                        }
                        """.trimIndent()
                    )
                    req.method == "DELETE" && req.url.encodedPath == "/api/v1/knowledge/documents/kdoc_hampi_2" -> jsonResp(
                        req, 200, """{"status":"DELETED","id":"kdoc_hampi_2"}"""
                    )
                    else -> jsonResp(req, 404, """{"detail":"Not found"}""")
                }
            }
            .build()

        BackendClient.configureForTesting("https://test.roamingiq.local/", client)
        RoamingRepository.setAuthenticatedTestSession("adm_1", "admin@roamingiq.in", "Admin", "ADMIN", null, "jwt_adm")

        val docs = RoamingRepository.fetchKnowledgeDocumentsFromBackend().getOrThrow()
        assertEquals(1, docs.size)
        assertEquals(2, docs.first().chunk_count)

        val savedId = RoamingRepository.upsertKnowledgeDocumentWithBackend(
            title = "Hampi Heritage Tips",
            content = "Start early at Virupaksha Temple.",
            region = "Hampi",
            tags = listOf("heritage", "karnataka")
        ).getOrThrow()
        assertEquals("kdoc_hampi_2", savedId)

        assertEquals("UPDATED", RoamingRepository.updateKnowledgeStatusWithBackend("kdoc_goa_1", "VERIFIED").getOrThrow())

        val reindexed = RoamingRepository.reindexKnowledgeBaseWithBackend().getOrThrow()
        assertEquals(1, reindexed.documents_reindexed)
        assertEquals(2, reindexed.chunks_created)

        val rag = RoamingRepository.previewKnowledgeRagFromBackend("Goa monsoon", "Goa").getOrThrow()
        assertTrue(rag.grounded)
        assertEquals(1, rag.citations.size)

        assertEquals("DELETED", RoamingRepository.deleteKnowledgeDocumentWithBackend("kdoc_hampi_2").getOrThrow())

        // Compose UI render test
        composeTestRule.setContent {
            MyApplicationTheme {
                LazyColumn {
                    adminKnowledgeManagerSection(
                        documents = docs,
                        isLoading = false,
                        ragPreview = rag,
                        ragQuery = "Goa monsoon",
                        onRagQueryChange = {},
                        onRunRagPreview = {},
                        onRefresh = {},
                        onReindexAll = {},
                        onAddDocument = { _, _, _, _ -> },
                        onUpdateStatus = { _, _ -> },
                        onDeleteDocument = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_knowledge_manager_card").assertExists()
        composeTestRule.onNodeWithText("PostgreSQL RAG Knowledge Base").assertExists()
        composeTestRule.onNodeWithTag("admin_kb_toggle_add_btn").assertExists()
        composeTestRule.onNodeWithTag("admin_kb_reindex_btn").assertExists()
        }
    }
}
