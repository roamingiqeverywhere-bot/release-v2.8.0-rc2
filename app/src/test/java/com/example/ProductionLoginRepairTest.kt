package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.LoginScreen
import com.example.ui.theme.MyApplicationTheme
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionLoginRepairTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private var server: HttpServer? = null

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
        server?.stop(0)
        server = null
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
        RoamingRepository.logout()
    }

    private fun respondJson(exchange: HttpExchange, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    @Test
    fun `01 validateBackendUrl and normalizeGatewayUrl reject API keys secrets DB URIs and placeholders cleanly`() {
        val fakeGoogleKey = "AIzaSyDummYKeyForValidationUnitTest123456"
        val keyCheck = BackendClient.validateBackendUrl(fakeGoogleKey, AppEnvironment.PRODUCTION)
        assertFalse("Google API key must be rejected as backend URL", keyCheck.isValid)
        assertTrue(keyCheck.errorMessage.contains("Google API key", ignoreCase = true))
        assertFalse("Error message must not expose full API key", keyCheck.errorMessage.contains(fakeGoogleKey))
        assertEquals("", BackendClient.normalizeGatewayUrl(fakeGoogleKey, AppEnvironment.PRODUCTION))

        val dbCheck = BackendClient.validateBackendUrl("postgresql://user:pass@host.neon.tech/neondb", AppEnvironment.PRODUCTION)
        assertFalse("Database DSN must be rejected", dbCheck.isValid)
        assertFalse("Error must not expose DB password", dbCheck.errorMessage.contains("pass@host"))

        val jwtCheck = BackendClient.validateBackendUrl("eyJhbGciOiJIUzI1NiJ9.payload.sig", AppEnvironment.PRODUCTION)
        assertFalse("JWT must be rejected as URL", jwtCheck.isValid)

        val tokenCheck = BackendClient.validateBackendUrl("cf_test_token_123456", AppEnvironment.PRODUCTION)
        assertFalse("API token must be rejected", tokenCheck.isValid)

        val whitespaceCheck = BackendClient.validateBackendUrl("https://roamingiq-worker.acct.workers.dev /test", AppEnvironment.PRODUCTION)
        assertFalse("Whitespace in URL must be rejected", whitespaceCheck.isValid)

        val placeholderCheck = BackendClient.validateBackendUrl("https://roamingiq.example.com", AppEnvironment.PRODUCTION)
        assertFalse("Placeholder domain must be rejected", placeholderCheck.isValid)

        val workersApexCheck = BackendClient.validateBackendUrl("https://workers.dev", AppEnvironment.PRODUCTION)
        assertFalse("Apex workers.dev without subdomain must be rejected", workersApexCheck.isValid)

        // Production must strictly reject http:// and loopback hosts
        assertFalse(BackendClient.validateBackendUrl("http://roamingiq-worker.acct.workers.dev", AppEnvironment.PRODUCTION).isValid)
        assertFalse(BackendClient.validateBackendUrl("http://127.0.0.1:8080", AppEnvironment.PRODUCTION).isValid)
        assertFalse(BackendClient.validateBackendUrl("https://127.0.0.1:8080", AppEnvironment.PRODUCTION).isValid)
        assertFalse(BackendClient.validateBackendUrl("http://localhost:8080", AppEnvironment.PRODUCTION).isValid)
        assertFalse(BackendClient.validateBackendUrl("http://10.0.2.2:8080", AppEnvironment.PRODUCTION).isValid)

        // Preview allows explicit loopback HTTP for controlled local testing, while rejecting non-loopback http://
        assertTrue(BackendClient.validateBackendUrl("http://127.0.0.1:8080/api/v1/", AppEnvironment.PREVIEW).isValid)
        assertFalse(BackendClient.validateBackendUrl("http://public.example.org", AppEnvironment.PREVIEW).isValid)

        // Production must strictly accept the deployed Cloud Run HTTPS URL without requiring workers.dev
        val cloudRunCheck = BackendClient.validateBackendUrl(
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            AppEnvironment.PRODUCTION
        )
        assertTrue("Deployed Cloud Run HTTPS URL must be accepted in Production", cloudRunCheck.isValid)
        assertEquals(
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            cloudRunCheck.normalizedUrl
        )
        assertEquals("", cloudRunCheck.errorMessage)

        assertEquals(
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            BackendClient.normalizeGatewayUrl("https://roamingiq-backend-824410808428.asia-south1.run.app/api/v1/", AppEnvironment.PRODUCTION)
        )
        assertEquals(
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            BackendClient.normalizeGatewayUrl("https://roamingiq-backend-824410808428.asia-south1.run.app/health", AppEnvironment.PRODUCTION)
        )
        assertEquals(
            "https://roamingiq-worker-gateway.acct.workers.dev",
            BackendClient.normalizeGatewayUrl("https://roamingiq-worker-gateway.acct.workers.dev/api/v1/", AppEnvironment.PRODUCTION)
        )
        assertEquals("", BackendClient.normalizeGatewayUrl("   "))
    }

    @Test
    fun `02 runtime rejection never crashes Retrofit with scheme exception and keeps Production Preview independent`() {
        runBlocking {
            // Default BuildConfig Production URL must be configured out of the box to Cloud Run
            assertEquals(
                "https://roamingiq-backend-824410808428.asia-south1.run.app",
                BuildConfig.API_BASE_URL
            )
            assertEquals(
                "https://roamingiq-backend-824410808428.asia-south1.run.app",
                BackendClient.getConfiguredBaseUrl(AppEnvironment.PRODUCTION)
            )
            assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))
            assertFalse(BackendClient.isBackendEndpointConfigured(AppEnvironment.PREVIEW))

            val fakeGoogleKey = "AIzaSyDummYKeyForRetrofitGuard987654"
            val setRes = BackendClient.trySetRuntimeGatewayUrl(fakeGoogleKey, AppEnvironment.PRODUCTION)
            assertFalse("trySetRuntimeGatewayUrl must reject Google API key", setRes.isValid)
            assertFalse(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))
            assertEquals("", BackendClient.PRODUCTION_BASE_URL)

            // Calling getApi() must NOT throw IllegalArgumentException for missing scheme; Interceptor returns safe diagnostic
            val api = BackendClient.getApi()
            assertNotNull(api)

            val health = BackendClient.verifyBackendConnectivity(customUrl = fakeGoogleKey, env = AppEnvironment.PRODUCTION)
            assertFalse(health.isConfigured)
            assertFalse(health.reachable)
            assertTrue(health.statusMessage.contains("Google API key", ignoreCase = true))
            assertFalse(health.statusMessage.contains(fakeGoogleKey))

            val (loginOk, loginMsg) = RoamingRepository.loginCustomerBackend("customer@roamingiq.in", "SecretPass#123")
            assertFalse("Login must fail closed when URL was rejected as API key", loginOk)
            assertTrue(loginMsg.contains("Google API key", ignoreCase = true))
            assertFalse(loginMsg.contains(fakeGoogleKey))

            // Verify BuildConfig contains no secret-like values in API URLs or Cloudinary cloud name
            assertFalse(BuildConfig.API_BASE_URL.startsWith("AIza", ignoreCase = true))
            assertFalse(BuildConfig.PREVIEW_API_BASE_URL.startsWith("AIza", ignoreCase = true))
            assertTrue(Regex("^[a-z0-9][a-z0-9_-]{1,38}[a-z0-9]$").matches(BuildConfig.CLOUDINARY_CLOUD_NAME))

            // Production and Preview must stay completely independent
            BackendClient.setRuntimeGatewayUrl("https://prod-gateway.verified.workers.dev", AppEnvironment.PRODUCTION)
            assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))
            assertFalse(
                "Setting Production gateway must never implicitly configure Preview",
                BackendClient.isBackendEndpointConfigured(AppEnvironment.PREVIEW)
            )

            // Resetting runtime override restores the build-time Cloud Run URL
            BackendClient.setRuntimeGatewayUrl("", AppEnvironment.PRODUCTION)
            assertFalse(BackendClient.hasRuntimeGatewayOverride(AppEnvironment.PRODUCTION))
            assertEquals(
                "https://roamingiq-backend-824410808428.asia-south1.run.app",
                BackendClient.getConfiguredBaseUrl(AppEnvironment.PRODUCTION)
            )
            assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))
        }
    }

    @Test
    fun `03 unconfigured production login fails closed and Gateway Settings rejects invalid secrets in UI`() {
        BackendClient.setBuildConfigUrlOverrideForTesting(AppEnvironment.PRODUCTION, "")
        runBlocking {
            assertFalse(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))

            val (ok, msg) = RoamingRepository.loginCustomerBackend("customer@roamingiq.in", "SecretPass#123")
            assertFalse("Unconfigured production login must fail closed", ok)
            assertTrue(
                msg.contains("not configured", ignoreCase = true) ||
                    msg.contains("Rejected", ignoreCase = true) ||
                    msg.contains("Backend Gateway", ignoreCase = true)
            )
            assertNull("No session token may exist after failed login", AuthSessionStore.getToken())
        }

        composeTestRule.setContent {
            MyApplicationTheme {
                LoginScreen(
                    onLoginSuccess = {},
                    onNavigateToRegister = {},
                    onNavigateToForgot = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("login_gateway_settings_button").assertExists()
        composeTestRule.onNodeWithText("Set Gateway").assertExists()
        composeTestRule.onNodeWithTag("login_email_input").performScrollTo().performTextInput("customer@roamingiq.in")
        composeTestRule.onNodeWithTag("login_password_input").performScrollTo().performTextInput("SecretPass#123")
        composeTestRule.onNodeWithTag("login_submit_button").performScrollTo().performClick()

        composeTestRule.waitUntil(timeoutMillis = 8000) {
            composeTestRule.onAllNodesWithTag("login_error_banner").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("login_error_gateway_button").performScrollTo().assertExists()
        composeTestRule.onNodeWithTag("login_retry_button").performScrollTo().assertExists()

        // Open Gateway Settings dialog via recovery button & verify AIzaSy input is rejected safely
        composeTestRule.onNodeWithTag("login_error_gateway_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gateway_settings_url_input").assertExists()
        composeTestRule.onNodeWithTag("gateway_settings_url_input").performTextInput("AIzaSyBadKeyEnteredInUi12345")
        composeTestRule.onNodeWithTag("gateway_settings_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("gateway_settings_status_banner").assertExists()
        assertFalse(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))

        // Saving a syntactically valid URL without a live 200 /api/v1/health response must NOT report "Gateway OK"
        BackendClient.setRuntimeGatewayUrl("https://unverified-gateway.sample-acct.workers.dev", AppEnvironment.PRODUCTION)
        assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))
        assertFalse(BackendClient.isRemoteGatewayHealthy(AppEnvironment.PRODUCTION))
    }

    @Test
    fun `04 preview loopback HTTP register login me session persistence across restart and invalid token handling`() {
        runBlocking {
            val accounts = mutableMapOf<String, Triple<String, String, String>>()
            var tokenActive = true
            val issuedToken = "eyJhbGciOiJIUzI1NiJ9.real_loopback_jwt.sig"

            val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            http.executor = Executors.newSingleThreadExecutor()
            http.createContext("/") { ex ->
                val path = ex.requestURI.path
                val bodyStr = ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
                val authHeader = ex.requestHeaders.getFirst("Authorization") ?: ""
                when {
                    path == "/api/v1/health" && ex.requestMethod == "GET" -> {
                        respondJson(ex, 200, """{"status":"ok","environment":"preview","ready":true}""")
                    }
                    path == "/api/v1/auth/register" && ex.requestMethod == "POST" -> {
                        val json = JSONObject(bodyStr)
                        val email = json.getString("email").trim().lowercase()
                        val password = json.getString("password")
                        val fullName = json.getString("full_name")
                        if (accounts.containsKey(email)) {
                            respondJson(ex, 409, """{"detail":"An account with this email already exists"}""")
                        } else {
                            val uid = "user_preview_001"
                            accounts[email] = Triple(uid, password, fullName)
                            respondJson(
                                ex, 200,
                                """{"status":"SUCCESS","user_id":"$uid","email":"$email","full_name":"$fullName","role":"CUSTOMER","token":"$issuedToken"}"""
                            )
                        }
                    }
                    path == "/api/v1/auth/login" && ex.requestMethod == "POST" -> {
                        val json = JSONObject(bodyStr)
                        val email = json.getString("email").trim().lowercase()
                        val password = json.getString("password")
                        val record = accounts[email]
                        if (record == null || record.second != password) {
                            respondJson(ex, 401, """{"detail":"Invalid email or password"}""")
                        } else {
                            respondJson(
                                ex, 200,
                                """{"status":"SUCCESS","user_id":"${record.first}","email":"$email","full_name":"${record.third}","role":"CUSTOMER","token":"$issuedToken"}"""
                            )
                        }
                    }
                    path == "/api/v1/auth/me" && ex.requestMethod == "GET" -> {
                        if (tokenActive && authHeader == "Bearer $issuedToken") {
                            respondJson(
                                ex, 200,
                                """{"status":"AUTHENTICATED","user":{"user_id":"user_preview_001","email":"preview.traveler@roamingiq.in","full_name":"Preview Traveler","role":"CUSTOMER","account_status":"ACTIVE"}}"""
                            )
                        } else {
                            respondJson(ex, 401, """{"detail":"Invalid or expired authentication token"}""")
                        }
                    }
                    else -> respondJson(ex, 404, """{"detail":"Not found"}""")
                }
            }
            http.start()
            server = http

            // Run controlled loopback integration strictly under PREVIEW (Production rejects loopback HTTP)
            RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
            val loopbackUrl = "http://127.0.0.1:${http.address.port}"
            BackendClient.setRuntimeGatewayUrl(loopbackUrl, AppEnvironment.PREVIEW)

            // Confirm Production remains isolated on its Cloud Run default when Preview loopback is configured
            assertFalse(BackendClient.hasRuntimeGatewayOverride(AppEnvironment.PRODUCTION))
            assertEquals(
                "https://roamingiq-backend-824410808428.asia-south1.run.app",
                BackendClient.getConfiguredBaseUrl(AppEnvironment.PRODUCTION)
            )
            assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))

            // 1. Connectivity health probe succeeds
            val health = BackendClient.verifyBackendConnectivity(env = AppEnvironment.PREVIEW)
            assertTrue(health.reachable)
            assertEquals(200, health.httpStatusCode)

            // 2. Register new account on Preview loopback
            val (regOk, regMsg) = RoamingRepository.registerCustomerBackend(
                email = "preview.traveler@roamingiq.in",
                password = "StrongPass#2026",
                fullName = "Preview Traveler",
                phone = "+919822001122"
            )
            assertTrue("Register should succeed: $regMsg", regOk)
            assertEquals(issuedToken, AuthSessionStore.getToken())

            // 3. Logout & test invalid password rejected
            RoamingRepository.logout()
            assertNull(AuthSessionStore.getToken())
            val (badOk, badMsg) = RoamingRepository.loginCustomerBackend("preview.traveler@roamingiq.in", "WrongPass!")
            assertFalse(badOk)
            assertTrue(badMsg.contains("Invalid email or password"))

            // 4. Valid login persists session in Preview
            val (loginOk, loginMsg) = RoamingRepository.loginCustomerBackend("preview.traveler@roamingiq.in", "StrongPass#2026")
            assertTrue("Login should succeed: $loginMsg", loginOk)
            assertEquals(issuedToken, AuthSessionStore.getToken())
            assertEquals("CUSTOMER", RoamingRepository.currentSessionRole)

            // 5. Simulate fresh app launch into Preview -> restoreSessionBackend hits /auth/me
            RoamingRepository.backendAuthToken = null
            RoamingRepository.currentSessionUser = null
            RoamingRepository.currentSessionRole = "GUEST"
            RoamingRepository.initializeWithContext(context)
            RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = false)
            val restored = RoamingRepository.restoreSessionBackend()
            assertTrue("Session must restore on app restart", restored.isSuccess)
            assertEquals("CUSTOMER", restored.getOrNull())
            assertEquals("Preview Traveler", RoamingRepository.currentSessionUser?.displayName)

            // 6. Demo mode stays strictly isolated from Preview session
            RoamingRepository.enterDemoMode()
            assertNull(AuthSessionStore.getToken())
            RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = false)
            assertEquals(issuedToken, AuthSessionStore.getToken())

            // 7. Simulate expired/revoked JWT on /auth/me -> must clear persisted session
            tokenActive = false
            val expiredRestore = RoamingRepository.restoreSessionBackend()
            assertTrue(expiredRestore.isFailure)
            assertNull("Expired JWT must be cleared from AuthSessionStore", AuthSessionStore.getToken())
            assertEquals("GUEST", RoamingRepository.currentSessionRole)
        }
    }

    @Test
    fun `05 admin superadmin and operator registration approval login workflow regression`() {
        runBlocking {
            data class StaffAccount(
                val id: String,
                val email: String,
                val password: String,
                val role: String,
                var status: String,
                val name: String
            )
            val adminAccounts = mutableMapOf(
                "admin@roamingiq.in" to StaffAccount(
                    id = "user_admin_01",
                    email = "admin@roamingiq.in",
                    password = "AdminPassword#2026",
                    role = "ADMIN",
                    status = "ACTIVE",
                    name = "Central Admin"
                ),
                "founder@roamingiq.in" to StaffAccount(
                    id = "user_superadmin_01",
                    email = "founder@roamingiq.in",
                    password = "SuperPassword#2026",
                    role = "SUPERADMIN",
                    status = "ACTIVE",
                    name = "Platform Founder"
                ),
                "suspended@roamingiq.in" to StaffAccount(
                    id = "user_admin_susp",
                    email = "suspended@roamingiq.in",
                    password = "SuspendedPass#2026",
                    role = "ADMIN",
                    status = "SUSPENDED",
                    name = "Suspended Admin"
                )
            )
            val operatorAccounts = mutableMapOf<String, StaffAccount>()

            val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            http.executor = Executors.newSingleThreadExecutor()
            http.createContext("/") { ex ->
                val path = ex.requestURI.path
                val bodyStr = ex.requestBody.bufferedReader(Charsets.UTF_8).readText()
                val authHeader = ex.requestHeaders.getFirst("Authorization") ?: ""
                when {
                    path == "/api/v1/health" && ex.requestMethod == "GET" -> {
                        respondJson(ex, 200, """{"status":"ok","environment":"preview","ready":true}""")
                    }
                    path == "/api/v1/auth/admin/login" && ex.requestMethod == "POST" -> {
                        val json = JSONObject(bodyStr)
                        val email = json.getString("email").trim().lowercase()
                        val password = json.getString("password")
                        val acc = adminAccounts[email]
                        if (acc == null || acc.password != password) {
                            respondJson(ex, 401, """{"detail":"Invalid administrator credentials"}""")
                        } else if (acc.status != "ACTIVE") {
                            respondJson(ex, 403, """{"detail":"Administrator account has been suspended or deactivated."}""")
                        } else {
                            respondJson(
                                ex,
                                200,
                                """{"status":"SUCCESS","user_id":"${acc.id}","email":"${acc.email}","full_name":"${acc.name}","role":"${acc.role}","token":"jwt_${acc.role.lowercase()}_${acc.id}"}"""
                            )
                        }
                    }
                    path == "/api/v1/auth/operator/register" && ex.requestMethod == "POST" -> {
                        val json = JSONObject(bodyStr)
                        val email = json.getString("contact_email").trim().lowercase()
                        val pwd = json.getString("password")
                        val biz = json.getString("business_name")
                        val opId = "op_konkan_01"
                        operatorAccounts[email] = StaffAccount(
                            id = opId,
                            email = email,
                            password = pwd,
                            role = "OPERATOR",
                            status = "SUBMITTED",
                            name = biz
                        )
                        respondJson(
                            ex,
                            200,
                            """{"status":"SUBMITTED","operator_id":"$opId","business_name":"$biz","contact_email":"$email","message":"Operator application submitted and awaiting administrator approval."}"""
                        )
                    }
                    path == "/api/v1/auth/operator/login" && ex.requestMethod == "POST" -> {
                        val json = JSONObject(bodyStr)
                        val emailOrId = json.getString("email").trim().lowercase()
                        val pwd = json.getString("password")
                        val op = operatorAccounts[emailOrId] ?: operatorAccounts.values.find { it.id.lowercase() == emailOrId }
                        if (op == null) {
                            respondJson(ex, 401, """{"detail":"Operator account not found for '$emailOrId'"}""")
                        } else if (op.password != pwd) {
                            respondJson(ex, 401, """{"detail":"Invalid operator password"}""")
                        } else if (op.status != "APPROVED") {
                            respondJson(
                                ex,
                                403,
                                """{"detail":"Operator account status is '${op.status}'. Requires administrator verification before portal access."}"""
                            )
                        } else {
                            respondJson(
                                ex,
                                200,
                                """{"status":"SUCCESS","user_id":"${op.id}","operator_id":"${op.id}","business_name":"${op.name}","full_name":"${op.name}","category":"Bus Operator","email":"${op.email}","role":"OPERATOR","token":"jwt_op_${op.id}"}"""
                            )
                        }
                    }
                    path.startsWith("/api/v1/admin/operators/") && path.endsWith("/status") && ex.requestMethod == "POST" -> {
                        if (!authHeader.startsWith("Bearer jwt_admin_") && !authHeader.startsWith("Bearer jwt_superadmin_")) {
                            respondJson(ex, 403, """{"detail":"Admin permission required"}""")
                        } else {
                            val opId = path.removePrefix("/api/v1/admin/operators/").removeSuffix("/status")
                            val json = JSONObject(bodyStr)
                            val newStatus = json.getString("status").uppercase()
                            val op = operatorAccounts.values.find { it.id == opId }
                            if (op == null) {
                                respondJson(ex, 404, """{"detail":"Operator not found"}""")
                            } else {
                                op.status = newStatus
                                respondJson(ex, 200, """{"status":"SUCCESS","operator_id":"$opId","new_status":"$newStatus"}""")
                            }
                        }
                    }
                    path == "/api/v1/auth/firebase/exchange" && ex.requestMethod == "POST" -> {
                        val json = JSONObject(bodyStr)
                        val idTok = json.getString("id_token")
                        if (idTok.isBlank()) {
                            respondJson(ex, 401, """{"detail":"Firebase session is invalid or expired"}""")
                        } else {
                            respondJson(
                                ex,
                                200,
                                """{"status":"SUCCESS","user_id":"user_fb_101","email":"customer.fb@roamingiq.in","full_name":"Firebase Traveler","role":"CUSTOMER","token":"jwt_customer_fb_101"}"""
                            )
                        }
                    }
                    else -> respondJson(ex, 404, """{"detail":"Not found"}""")
                }
            }
            http.start()
            server = http

            RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
            BackendClient.setRuntimeGatewayUrl("http://127.0.0.1:${http.address.port}", AppEnvironment.PREVIEW)

            // 1. Missing Admin rejection
            val (missingOk, missingMsg) = RoamingRepository.loginAdminBackend("unknown@roamingiq.in", "AdminPassword#2026")
            assertFalse(missingOk)
            assertTrue(missingMsg.contains("Invalid administrator credentials", ignoreCase = true))

            // 2. Invalid Admin password rejection
            val (badAdminOk, badAdminMsg) = RoamingRepository.loginAdminBackend("admin@roamingiq.in", "WrongPassword")
            assertFalse(badAdminOk)
            assertTrue(badAdminMsg.contains("Invalid administrator credentials", ignoreCase = true))

            // 3. Suspended Admin rejection
            val (suspOk, suspMsg) = RoamingRepository.loginAdminBackend("suspended@roamingiq.in", "SuspendedPass#2026")
            assertFalse(suspOk)
            assertTrue(suspMsg.contains("suspended", ignoreCase = true))

            // 4. Super Admin login success
            val (superOk, _) = RoamingRepository.loginAdminBackend("founder@roamingiq.in", "SuperPassword#2026")
            assertTrue(superOk)
            assertEquals("SUPERADMIN", RoamingRepository.currentSessionRole)
            assertTrue(RoamingRepository.validateServerAuthorization("SUPERADMIN", "user_superadmin_01", "ADMIN_DASHBOARD", null))

            // 5. Admin login success
            RoamingRepository.logout()
            val (adminOk, _) = RoamingRepository.loginAdminBackend("admin@roamingiq.in", "AdminPassword#2026")
            assertTrue(adminOk)
            assertEquals("ADMIN", RoamingRepository.currentSessionRole)
            assertEquals("jwt_admin_user_admin_01", AuthSessionStore.getToken())

            // 6. Operator registration defaults to SUBMITTED (no active operator session yet)
            val (opRegOk, _, registeredOpId) = RoamingRepository.registerOperatorBackend(
                businessName = "Konkan Express Coaches",
                category = "Bus Operator",
                contactName = "Sandeep Naik",
                contactEmail = "partner@konkanexpress.in",
                password = "OperatorSecret#2026"
            )
            assertTrue(opRegOk)
            assertEquals("op_konkan_01", registeredOpId)

            // 7. Operator login rejected before approval (SUBMITTED -> 403)
            val (unapprovedOk, unapprovedMsg, _) = RoamingRepository.loginOperatorBackend(
                "partner@konkanexpress.in",
                "OperatorSecret#2026"
            )
            assertFalse(unapprovedOk)
            assertTrue(unapprovedMsg.contains("SUBMITTED", ignoreCase = true))

            // 8. Operator invalid password rejected (401)
            val (badOpOk, badOpMsg, _) = RoamingRepository.loginOperatorBackend(
                "partner@konkanexpress.in",
                "WrongOperatorPass"
            )
            assertFalse(badOpOk)
            assertTrue(badOpMsg.contains("Invalid operator password", ignoreCase = true))

            // 9. Admin approves the operator via backend workflow
            val approveRes = RoamingRepository.updateOperatorStatusWithBackend(
                operatorId = "op_konkan_01",
                targetStatus = "APPROVED",
                reason = "Verified transport permit"
            )
            assertTrue("Admin approval should succeed", approveRes.isSuccess)
            assertEquals("APPROVED", approveRes.getOrNull())

            // 10. Operator login succeeds after approval
            RoamingRepository.logout()
            val (opLoginOk, _, loggedInOpId) = RoamingRepository.loginOperatorBackend(
                "partner@konkanexpress.in",
                "OperatorSecret#2026"
            )
            assertTrue(opLoginOk)
            assertEquals("op_konkan_01", loggedInOpId)
            assertEquals("OPERATOR", RoamingRepository.currentSessionRole)
            assertEquals("op_konkan_01", RoamingRepository.currentOperatorId)
            assertTrue(
                RoamingRepository.validateServerAuthorization("OPERATOR", "op_konkan_01", "MANAGE_PROPERTY", null)
            )

            // 11. Customer Firebase authentication exchange regression
            RoamingRepository.logout()
            val (fbOk, _) = RoamingRepository.exchangeFirebaseTokenBackend(
                idToken = "mock_firebase_id_token_101",
                fullName = "Firebase Traveler"
            )
            assertTrue(fbOk)
            assertEquals("CUSTOMER", RoamingRepository.currentSessionRole)
            assertEquals("jwt_customer_fb_101", AuthSessionStore.getToken())
        }
    }
}
