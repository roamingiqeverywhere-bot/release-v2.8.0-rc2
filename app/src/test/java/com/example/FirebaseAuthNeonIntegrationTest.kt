package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseAuthNeonIntegrationTest {

    private lateinit var context: Context
    private var server: HttpServer? = null
    private var serverPort: Int = 0

    // Capture received requests for assertion
    private var lastExchangeRequestBody: String? = null
    private var lastDirectLoginRequestBody: String? = null
    private var lastDirectRegisterRequestBody: String? = null
    private var lastAdminLoginRequestBody: String? = null
    private var lastOperatorLoginRequestBody: String? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackendClient.reset()
        RoamingRepository.initializeWithContext(context)
        AuthSessionStore.init(context, AppEnvironment.PREVIEW)
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
        RoamingRepository.logout()
        FirestoreRepository.idTokenOverrideForTesting = null
        lastExchangeRequestBody = null
        lastDirectLoginRequestBody = null
        lastDirectRegisterRequestBody = null
        lastAdminLoginRequestBody = null
        lastOperatorLoginRequestBody = null

        // Start mock HTTP server for testing backend endpoints
        server = HttpServer.create(InetSocketAddress(0), 0)
        serverPort = server!!.address.port

        server!!.createContext("/api/v1/auth/login") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            lastDirectLoginRequestBody = body
            val json = JSONObject(body)
            val email = json.optString("email", "customer@roamingiq.in")
            val responseJson = """
            {
                "token": "fastapi_direct_login_jwt_789",
                "access_token": "fastapi_direct_login_jwt_789",
                "token_type": "bearer",
                "role": "CUSTOMER",
                "user_id": "neon_usr_direct_12345",
                "full_name": "Direct FastAPI Customer",
                "email": "$email",
                "status": "SUCCESS"
            }
            """.trimIndent()
            respondJson(exchange, 200, responseJson)
        }

        server!!.createContext("/api/v1/auth/register") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            lastDirectRegisterRequestBody = body
            val json = JSONObject(body)
            val email = json.optString("email", "deepak@roamingiq.in")
            val fullName = json.optString("full_name", "Deepak Patel")
            val responseJson = """
            {
                "token": "fastapi_direct_register_jwt_111",
                "access_token": "fastapi_direct_register_jwt_111",
                "token_type": "bearer",
                "role": "CUSTOMER",
                "user_id": "neon_usr_reg_54321",
                "full_name": "$fullName",
                "email": "$email",
                "status": "SUCCESS"
            }
            """.trimIndent()
            respondJson(exchange, 200, responseJson)
        }

        server!!.createContext("/api/v1/auth/firebase/exchange") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            lastExchangeRequestBody = body
            val json = JSONObject(body)
            val idToken = json.optString("id_token")

            if (idToken.isBlank() || idToken == "invalid_token" || idToken == "expired_token") {
                respondJson(exchange, 401, """{"detail":"Firebase session is invalid or expired"}""")
            } else {
                val fullName = json.optString("full_name", "Test Customer")
                val responseJson = """
                {
                    "token": "fastapi_jwt_token_for_${idToken.take(12)}",
                    "access_token": "fastapi_jwt_token_for_${idToken.take(12)}",
                    "token_type": "bearer",
                    "role": "CUSTOMER",
                    "user_id": "neon_usr_12345",
                    "full_name": "$fullName",
                    "email": "customer@roamingiq.in",
                    "status": "SUCCESS"
                }
                """.trimIndent()
                respondJson(exchange, 200, responseJson)
            }
        }

        server!!.createContext("/api/v1/auth/admin/login") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            lastAdminLoginRequestBody = body
            val responseJson = """
            {
                "token": "fastapi_admin_jwt_9999",
                "access_token": "fastapi_admin_jwt_9999",
                "token_type": "bearer",
                "role": "ADMIN",
                "user_id": "neon_admin_1",
                "full_name": "System Administrator",
                "email": "admin@roamingiq.in",
                "status": "SUCCESS"
            }
            """.trimIndent()
            respondJson(exchange, 200, responseJson)
        }

        server!!.createContext("/api/v1/auth/operator/login") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            lastOperatorLoginRequestBody = body
            val responseJson = """
            {
                "token": "fastapi_operator_jwt_8888",
                "access_token": "fastapi_operator_jwt_8888",
                "token_type": "bearer",
                "role": "OPERATOR",
                "user_id": "neon_op_1",
                "operator_id": "op_fb_test",
                "business_name": "Partner Resort",
                "full_name": "Partner Host",
                "email": "partner@roamingiq.in",
                "status": "SUCCESS"
            }
            """.trimIndent()
            respondJson(exchange, 200, responseJson)
        }

        server!!.executor = Executors.newCachedThreadPool()
        server!!.start()

        BackendClient.configureForTesting("http://127.0.0.1:$serverPort")
    }

    @After
    fun tearDown() {
        FirestoreRepository.idTokenOverrideForTesting = null
        server?.stop(0)
        server = null
        BackendClient.reset()
        AuthSessionStore.clearAllEnvironments()
        RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
        RoamingRepository.logout()
    }

    private fun respondJson(exchange: HttpExchange, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    @Test
    fun `01 production URL constant matches Cloud Run backend deployment`() {
        assertEquals(
            "https://roamingiq-backend-824410808428.asia-south1.run.app",
            BackendClient.DEFAULT_PRODUCTION_URL
        )
        assertEquals(
            BackendClient.DEFAULT_PRODUCTION_URL,
            BackendClient.getDefaultProductionUrl()
        )
    }

    @Test
    fun `02 BackendFirebaseExchangeRequest data class retains id_token and optional profile fields`() {
        val req = BackendFirebaseExchangeRequest(
            id_token = "fb_tok_abc_123",
            full_name = "Kavita Rao",
            phone = "+919876500000"
        )
        assertEquals("fb_tok_abc_123", req.id_token)
        assertEquals("Kavita Rao", req.full_name)
        assertEquals("+919876500000", req.phone)

        val minimalReq = BackendFirebaseExchangeRequest(id_token = "fb_tok_xyz")
        assertEquals("fb_tok_xyz", minimalReq.id_token)
        assertNull(minimalReq.full_name)
        assertNull(minimalReq.phone)
    }

    @Test
    fun `03 exchangeFirebaseToken direct API call exchanges token and parses FastAPI auth response`() {
        runBlocking {
            val api = BackendClient.getApi()
            val response = api.exchangeFirebaseToken(
                BackendFirebaseExchangeRequest(
                    id_token = "valid_firebase_test_token_123",
                    full_name = "Rahul Verma"
                )
            )

            assertNotNull(response)
            assertEquals("CUSTOMER", response.role)
            assertEquals("neon_usr_12345", response.user_id)
            assertEquals("fastapi_jwt_token_for_valid_fireba", response.token)
            assertNotNull(lastExchangeRequestBody)
            val sentJson = JSONObject(lastExchangeRequestBody!!)
            assertEquals("valid_firebase_test_token_123", sentJson.getString("id_token"))
            assertEquals("Rahul Verma", sentJson.getString("full_name"))
        }
    }

    @Test
    fun `04 exchangeFirebaseTokenBackend updates AuthSessionStore with FastAPI JWT and customer role`() {
        runBlocking {
            val (success, msg) = RoamingRepository.exchangeFirebaseTokenBackend(
                idToken = "valid_firebase_test_token_456",
                fullName = "Meera Nair",
                phone = "+919876543210"
            )

            assertTrue("Token exchange should succeed: $msg", success)
            assertEquals("Welcome back, Meera Nair!", msg)

            // AuthSessionStore must store the returned FastAPI JWT and user info
            val token = AuthSessionStore.getToken()
            assertNotNull("AuthSessionStore must contain FastAPI JWT", token)
            assertTrue(token!!.startsWith("fastapi_jwt_token_for_"))
            val session = AuthSessionStore.loadSession()
            assertNotNull("Session must be loaded", session)
            assertEquals("CUSTOMER", session?.role)
            assertEquals("neon_usr_12345", session?.userId)
            assertEquals("Meera Nair", session?.fullName)
        }
    }

    @Test
    fun `05 exchangeFirebaseTokenBackend fails cleanly on invalid Firebase token`() {
        runBlocking {
            val (success, msg) = RoamingRepository.exchangeFirebaseTokenBackend(
                idToken = "invalid_token"
            )

            assertFalse("Invalid token should fail exchange", success)
            assertTrue("Message should indicate invalid/expired token: $msg", msg.contains("invalid or expired", ignoreCase = true) || msg.contains("401"))
            assertNull("No session token should be stored on failure", AuthSessionStore.getToken())
        }
    }

    @Test
    fun `06 loginCustomerBackend uses FastAPI directly as sole auth authority even if Firebase is present`() {
        runBlocking {
            // Even if a Firebase token override is present, DIR-01 requires FastAPI /auth/login directly
            FirestoreRepository.idTokenOverrideForTesting = "mock_firebase_id_token_test_user_789"

            val (success, msg) = RoamingRepository.loginCustomerBackend(
                email = "customer@roamingiq.in",
                password = "SecretPassword#2026"
            )

            assertTrue("Direct FastAPI login should succeed: $msg", success)
            val sessionToken = AuthSessionStore.getToken()
            assertEquals("fastapi_direct_login_jwt_789", sessionToken)
            val session = AuthSessionStore.loadSession()
            assertEquals("CUSTOMER", session?.role)
            assertNull("Firebase exchange must NOT be called during standard customer login", lastExchangeRequestBody)
            assertNotNull("Direct FastAPI /auth/login must receive the request", lastDirectLoginRequestBody)
            val reqJson = JSONObject(lastDirectLoginRequestBody!!)
            assertEquals("customer@roamingiq.in", reqJson.getString("email"))
        }
    }

    @Test
    fun `07 registerCustomerBackend uses FastAPI directly as sole auth authority even if Firebase is present`() {
        runBlocking {
            FirestoreRepository.idTokenOverrideForTesting = "mock_firebase_id_token_reg_111"

            val (success, msg) = RoamingRepository.registerCustomerBackend(
                email = "deepak@roamingiq.in",
                password = "DeepakPass#2026",
                fullName = "Deepak Patel",
                phone = "+919999988888"
            )

            assertTrue("Direct FastAPI registration should succeed: $msg", success)
            val sessionToken = AuthSessionStore.getToken()
            assertEquals("fastapi_direct_register_jwt_111", sessionToken)
            val session = AuthSessionStore.loadSession()
            assertEquals("CUSTOMER", session?.role)
            assertNull("Firebase exchange must NOT be called during standard registration", lastExchangeRequestBody)
            assertNotNull("Direct FastAPI /auth/register must receive the request", lastDirectRegisterRequestBody)
            val reqJson = JSONObject(lastDirectRegisterRequestBody!!)
            assertEquals("deepak@roamingiq.in", reqJson.getString("email"))
            assertEquals("Deepak Patel", reqJson.getString("full_name"))
        }
    }

    @Test
    fun `08 admin and operator login flows remain preserved and untouched`() {
        runBlocking {
            // Admin login
            val (adminOk, adminMsg) = RoamingRepository.loginAdminBackend("admin@roamingiq.in", "AdminPass#2026")
            assertTrue("Admin login should succeed: $adminMsg", adminOk)
            val adminSession = AuthSessionStore.loadSession()
            assertEquals("ADMIN", adminSession?.role)
            assertEquals("fastapi_admin_jwt_9999", AuthSessionStore.getToken())
            assertNotNull("Admin login request body must be captured", lastAdminLoginRequestBody)

            // Operator login
            val (opOk, opMsg, _) = RoamingRepository.loginOperatorBackend("partner@roamingiq.in", "PartnerPass#2026")
            assertTrue("Operator login should succeed: $opMsg", opOk)
            val opSession = AuthSessionStore.loadSession()
            assertEquals("OPERATOR", opSession?.role)
            assertEquals("fastapi_operator_jwt_8888", AuthSessionStore.getToken())
            assertNotNull("Operator login request body must be captured", lastOperatorLoginRequestBody)
        }
    }

    @Test
    fun `09 session persistence survives reload and is cleanly cleared on logout`() {
        runBlocking {
            FirestoreRepository.idTokenOverrideForTesting = "mock_firebase_session_persistence_tok"

            val (loginOk, _) = RoamingRepository.loginCustomerBackend("persist@roamingiq.in", "PersistPass#2026")
            assertTrue("Login should succeed", loginOk)

            // Session is persisted in AuthSessionStore
            assertNotNull("Token must be present", AuthSessionStore.getToken())
            val session = AuthSessionStore.loadSession()
            assertNotNull(session)
            assertEquals("CUSTOMER", session?.role)

            // Re-initializing AuthSessionStore from context simulates app process reload
            AuthSessionStore.init(context, AppEnvironment.PREVIEW)
            val reloaded = AuthSessionStore.loadSession()
            assertNotNull("Session must survive re-initialization", reloaded)
            assertEquals("CUSTOMER", reloaded?.role)

            // Logging out clears session completely
            RoamingRepository.logout()
            assertNull("Token must be null after logout", AuthSessionStore.getToken())
            assertNull("Session must be null after logout", AuthSessionStore.loadSession())
        }
    }

    @Test
    fun `10 expired or revoked Firebase token is rejected and leaves session unpopulated`() {
        runBlocking {
            val (success, msg) = RoamingRepository.exchangeFirebaseTokenBackend(
                idToken = "expired_token"
            )

            assertFalse("Expired token must fail exchange", success)
            assertTrue("Error message must describe expired session: $msg", msg.contains("invalid or expired", ignoreCase = true) || msg.contains("401"))
            assertNull("No session token may be created for expired token", AuthSessionStore.getToken())
            assertNull("No session may exist in store", AuthSessionStore.loadSession())
        }
    }

    @Test
    fun `11 Cloud Run production URL is configured by default and passes validation and health check`() {
        runBlocking {
            BackendClient.reset()
            val cloudRunUrl = "https://roamingiq-backend-824410808428.asia-south1.run.app"

            // 1. Default BuildConfig & BackendClient resolution for Production uses Cloud Run URL
            assertEquals(cloudRunUrl, BuildConfig.API_BASE_URL)
            assertEquals(cloudRunUrl, BuildConfig.DEFAULT_PRODUCTION_URL)
            assertEquals(cloudRunUrl, BackendClient.getConfiguredBaseUrl(AppEnvironment.PRODUCTION))
            assertEquals(cloudRunUrl, BackendClient.PRODUCTION_BASE_URL)
            assertTrue(BackendClient.isBackendEndpointConfigured(AppEnvironment.PRODUCTION))

            // 2. Preview remains isolated and unconfigured by default
            assertEquals("", BackendClient.getConfiguredBaseUrl(AppEnvironment.PREVIEW))
            assertFalse(BackendClient.isBackendEndpointConfigured(AppEnvironment.PREVIEW))

            // 3. Validate Cloud Run URL directly
            val validation = BackendClient.validateBackendUrl(cloudRunUrl, AppEnvironment.PRODUCTION)
            assertTrue(validation.isValid)
            assertEquals(cloudRunUrl, validation.normalizedUrl)
            assertEquals("", validation.errorMessage)

            // 4. Verify health check against Cloud Run hostname (/api/v1/health and /health fallback)
            var useFallbackHealthRoute = false
            val probedUrls = mutableListOf<String>()
            val mockCloudRunClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    probedUrls.add(req.url.toString())
                    val code = when {
                        req.url.encodedPath == "/api/v1/health" && !useFallbackHealthRoute -> 200
                        req.url.encodedPath == "/api/v1/health" && useFallbackHealthRoute -> 404
                        req.url.encodedPath == "/health" -> 200
                        else -> 404
                    }
                    val body = if (code == 200) {
                        """{"status":"ok","service":"roamingiq-backend","environment":"production","ready":true}"""
                    } else {
                        """{"detail":"Not Found"}"""
                    }
                    okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Not Found")
                        .header("Content-Type", "application/json")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            BackendClient.configureForTesting(cloudRunUrl, mockCloudRunClient)
            val primaryHealth = BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION)
            assertTrue(primaryHealth.isConfigured)
            assertTrue(primaryHealth.isHttps)
            assertTrue(primaryHealth.reachable)
            assertEquals(200, primaryHealth.httpStatusCode)
            assertTrue(probedUrls.contains("$cloudRunUrl/api/v1/health"))

            // Fallback to /health when /api/v1/health returns 404
            probedUrls.clear()
            useFallbackHealthRoute = true
            val fallbackHealth = BackendClient.verifyBackendConnectivity(env = AppEnvironment.PRODUCTION)
            assertTrue(fallbackHealth.reachable)
            assertEquals(200, fallbackHealth.httpStatusCode)
            assertEquals(listOf("$cloudRunUrl/api/v1/health", "$cloudRunUrl/health"), probedUrls)
        }
    }
}

