package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2AuthFcmStorageTest {

    private lateinit var context: Context
    private var server: HttpServer? = null
    private var serverPort: Int = 0

    private val capturedPaths = CopyOnWriteArrayList<String>()
    private val capturedBodies = CopyOnWriteArrayList<Pair<String, String>>()
    private var failMeWith401 = false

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
        FcmNotificationManager.tokenProviderOverrideForTesting = null
        capturedPaths.clear()
        capturedBodies.clear()
        failMeWith401 = false

        server = HttpServer.create(InetSocketAddress(0), 0)
        serverPort = server!!.address.port

        server!!.createContext("/api/v1/auth/firebase/exchange") { exchange ->
            capturedPaths.add("POST /api/v1/auth/firebase/exchange")
            respondJson(exchange, 500, """{"detail":"Firebase Auth exchange MUST NOT be called in standard login/register"}""")
        }

        server!!.createContext("/api/v1/auth/register") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/auth/register")
            capturedBodies.add("/api/v1/auth/register" to body)
            val json = JSONObject(body)
            respondJson(
                exchange,
                200,
                """
                {
                  "token": "fastapi_jwt_reg_phase2",
                  "access_token": "fastapi_jwt_reg_phase2",
                  "token_type": "bearer",
                  "role": "CUSTOMER",
                  "user_id": "usr_p2_reg_1",
                  "full_name": "${json.optString("full_name", "Traveler")}",
                  "email": "${json.optString("email")}",
                  "status": "SUCCESS"
                }
                """.trimIndent()
            )
        }

        server!!.createContext("/api/v1/auth/login") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/auth/login")
            capturedBodies.add("/api/v1/auth/login" to body)
            val json = JSONObject(body)
            if (json.optString("password") != "CorrectPass#2026") {
                respondJson(exchange, 401, """{"detail":"Invalid email or password"}""")
            } else {
                respondJson(
                    exchange,
                    200,
                    """
                    {
                      "token": "fastapi_jwt_login_phase2",
                      "access_token": "fastapi_jwt_login_phase2",
                      "token_type": "bearer",
                      "role": "CUSTOMER",
                      "user_id": "usr_p2_login_1",
                      "full_name": "Aarav Deshmukh",
                      "email": "${json.optString("email")}",
                      "status": "SUCCESS"
                    }
                    """.trimIndent()
                )
            }
        }

        server!!.createContext("/api/v1/auth/me") { exchange ->
            capturedPaths.add("GET /api/v1/auth/me")
            if (failMeWith401) {
                respondJson(exchange, 401, """{"detail":"Session expired"}""")
            } else {
                respondJson(
                    exchange,
                    200,
                    """
                    {
                      "status": "SUCCESS",
                      "user": {
                        "user_id": "usr_p2_login_1",
                        "email": "aarav@roamingiq.in",
                        "full_name": "Aarav Deshmukh",
                        "role": "CUSTOMER"
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        server!!.createContext("/api/v1/auth/reset-password/confirm") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/auth/reset-password/confirm")
            capturedBodies.add("/api/v1/auth/reset-password/confirm" to body)
            respondJson(exchange, 200, """{"status":"SUCCESS","message":"Password updated successfully."}""")
        }

        server!!.createContext("/api/v1/auth/reset-password") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/auth/reset-password")
            capturedBodies.add("/api/v1/auth/reset-password" to body)
            respondJson(
                exchange,
                200,
                """{"status":"SUCCESS","email_dispatched":true,"message":"Reset instructions sent.","delivery_notice":"Reset email dispatched."}"""
            )
        }

        server!!.createContext("/api/v1/notifications/register-token") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/notifications/register-token")
            capturedBodies.add("/api/v1/notifications/register-token" to body)
            respondJson(exchange, 200, """{"status":"SUCCESS","message":"registered"}""")
        }

        server!!.createContext("/api/v1/notifications/refresh-token") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/notifications/refresh-token")
            capturedBodies.add("/api/v1/notifications/refresh-token" to body)
            respondJson(exchange, 200, """{"status":"SUCCESS","message":"refreshed"}""")
        }

        server!!.createContext("/api/v1/notifications/unregister-token") { exchange ->
            val body = exchange.requestBody.reader(Charsets.UTF_8).readText()
            capturedPaths.add("POST /api/v1/notifications/unregister-token")
            capturedBodies.add("/api/v1/notifications/unregister-token" to body)
            respondJson(exchange, 200, """{"status":"SUCCESS","message":"unregistered"}""")
        }

        server!!.createContext("/api/v1/storage/upload") { exchange ->
            capturedPaths.add("POST /api/v1/storage/upload")
            val auth = exchange.requestHeaders.getFirst("Authorization") ?: ""
            if (!auth.startsWith("Bearer ")) {
                respondJson(exchange, 401, """{"detail":"Unauthorized"}""")
            } else {
                respondJson(
                    exchange,
                    200,
                    """
                    {
                      "status": "SUCCESS",
                      "file": {
                        "id": "fso_android_test_01",
                        "object_path": "private/invoices/usr_p2_login_1/bk_100/fso_android_test_01_invoice.pdf",
                        "bucket": "gen-lang-client-0216358619.firebasestorage.app",
                        "category": "INVOICE",
                        "owner_user_id": "usr_p2_login_1",
                        "booking_id": "bk_100",
                        "filename": "invoice.pdf",
                        "content_type": "application/pdf",
                        "size_bytes": 24,
                        "storage_provider": "FIREBASE_STORAGE",
                        "visibility": "PRIVATE"
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        server!!.createContext("/api/v1/storage/files/fso_android_test_01/download-url") { exchange ->
            capturedPaths.add("GET /api/v1/storage/files/fso_android_test_01/download-url")
            respondJson(
                exchange,
                200,
                """
                {
                  "status": "SUCCESS",
                  "file_id": "fso_android_test_01",
                  "filename": "invoice.pdf",
                  "content_type": "application/pdf",
                  "size_bytes": 24,
                  "visibility": "PRIVATE",
                  "delivery_mode": "SIGNED_V4_URL",
                  "download_url": "https://storage.googleapis.com/gen-lang-client-0216358619.firebasestorage.app/private/invoices/usr_p2_login_1/bk_100/fso_android_test_01_invoice.pdf?X-Goog-Algorithm=GOOG4-RSA-SHA256",
                  "expires_in_seconds": 300
                }
                """.trimIndent()
            )
        }

        server!!.createContext("/api/v1/storage/files/fso_android_test_01") { exchange ->
            capturedPaths.add("${exchange.requestMethod} /api/v1/storage/files/fso_android_test_01")
            respondJson(exchange, 200, """{"status":"SUCCESS","message":"deleted"}""")
        }

        server!!.createContext("/api/v1/storage/files") { exchange ->
            capturedPaths.add("GET /api/v1/storage/files")
            respondJson(
                exchange,
                200,
                """
                {
                  "status": "SUCCESS",
                  "count": 1,
                  "files": [{
                    "id": "fso_android_test_01",
                    "object_path": "private/invoices/usr_p2_login_1/bk_100/fso_android_test_01_invoice.pdf",
                    "bucket": "gen-lang-client-0216358619.firebasestorage.app",
                    "category": "INVOICE",
                    "owner_user_id": "usr_p2_login_1",
                    "filename": "invoice.pdf",
                    "content_type": "application/pdf",
                    "size_bytes": 24,
                    "storage_provider": "FIREBASE_STORAGE",
                    "visibility": "PRIVATE"
                  }]
                }
                """.trimIndent()
            )
        }

        server!!.executor = Executors.newCachedThreadPool()
        server!!.start()
        BackendClient.configureForTesting("http://127.0.0.1:$serverPort")
    }

    @After
    fun tearDown() {
        FirestoreRepository.idTokenOverrideForTesting = null
        FcmNotificationManager.tokenProviderOverrideForTesting = null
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
    fun `01 DIR-01 auth lifecycle succeeds with Firebase configured and with Firebase disabled`() = runBlocking {
        for (firebaseConfigured in listOf(true, false)) {
            capturedPaths.clear()
            AuthSessionStore.clearAllEnvironments()
            RoamingRepository.logout()
            FirestoreRepository.idTokenOverrideForTesting = if (firebaseConfigured) "simulated_firebase_id_token" else null
            FcmNotificationManager.tokenProviderOverrideForTesting = if (firebaseConfigured) {
                { "fcm_tok_p2_configured_12345" }
            } else {
                { null }
            }

            // 1. Register directly via FastAPI
            val (regOk, _) = RoamingRepository.registerCustomerBackend(
                email = "newtraveler@roamingiq.in",
                password = "CorrectPass#2026",
                fullName = "Priya Kulkarni",
                phone = "+919822001122"
            )
            assertTrue("Registration must succeed (firebaseConfigured=$firebaseConfigured)", regOk)
            assertTrue(capturedPaths.contains("POST /api/v1/auth/register"))
            assertFalse("Firebase Auth exchange must NEVER be called", capturedPaths.contains("POST /api/v1/auth/firebase/exchange"))

            // 2. Logout
            RoamingRepository.logout()
            assertNull(AuthSessionStore.getToken())

            // 3. Invalid credentials rejected cleanly
            val (badOk, badMsg) = RoamingRepository.loginCustomerBackend("aarav@roamingiq.in", "WrongPassword!")
            assertFalse(badOk)
            assertTrue(badMsg.contains("Invalid", ignoreCase = true) || badMsg.contains("401"))
            assertNull(AuthSessionStore.getToken())

            // 4. Valid login directly via FastAPI
            val (loginOk, _) = RoamingRepository.loginCustomerBackend("aarav@roamingiq.in", "CorrectPass#2026")
            assertTrue("Login must succeed (firebaseConfigured=$firebaseConfigured)", loginOk)
            assertEquals("fastapi_jwt_login_phase2", AuthSessionStore.getToken())
            assertFalse(capturedPaths.contains("POST /api/v1/auth/firebase/exchange"))

            // 5. Session restore via /api/v1/auth/me
            val restored = RoamingRepository.restoreSessionBackend()
            assertTrue(restored.isSuccess)
            assertEquals("CUSTOMER", restored.getOrNull())

            // 6. Expired token clears session cleanly
            failMeWith401 = true
            val expired = RoamingRepository.restoreSessionBackend()
            assertTrue(expired.isFailure)
            assertNull("Expired token must clear session", AuthSessionStore.getToken())
            failMeWith401 = false

            // 7. Password recovery works directly via FastAPI
            val (resetOk, _) = RoamingRepository.requestPasswordResetBackend("aarav@roamingiq.in", "+919900112233")
            assertTrue(resetOk)
            val confirmRes = RoamingRepository.confirmPasswordResetBackend("reset_tok_123", "NewStrongPass#2026")
            assertTrue(confirmRes.isSuccess)
        }
    }

    @Test
    fun `02 FCM-02 channels permission token sync refresh foreground notification tap routing and logout cleanup`() = runBlocking {
        // 1. Verify all 4 Android O+ notification channels exist
        FcmNotificationManager.ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelIds = nm.notificationChannels.map { it.id }.toSet()
        assertTrue(channelIds.contains(FcmNotificationManager.CHANNEL_BOOKINGS))
        assertTrue(channelIds.contains(FcmNotificationManager.CHANNEL_MESSAGES))
        assertTrue(channelIds.contains(FcmNotificationManager.CHANNEL_SUPPORT))
        assertTrue(channelIds.contains(FcmNotificationManager.CHANNEL_GENERAL))

        // 2. Android 13+ permission helper & foreground message display
        assertTrue(FcmNotificationManager.requiresNotificationRuntimePermission())
        val shadowApp = Shadows.shadowOf(context as Application)
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(FcmNotificationManager.hasNotificationPermission(context))

        val service = Robolectric.buildService(RoamingIqFirebaseMessagingService::class.java).create().get()
        val posted = service.handleRemotePayload(
            title = "Booking Confirmed",
            body = "Your Goa package is confirmed.",
            data = mapOf("category" to "BOOKING", "notification_id" to "notif_101", "booking_id" to "bk_100")
        )
        assertTrue("Foreground FCM payload must post notification when permission granted", posted)
        val shadowNm = Shadows.shadowOf(nm)
        assertTrue("Posted notification must exist in NotificationManager", shadowNm.allNotifications.isNotEmpty())

        // 3. Tap intent navigation target extraction
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(FcmNotificationManager.EXTRA_NAV_TARGET, "BOOKINGS")
        }
        assertEquals("BOOKINGS", FcmNotificationManager.extractNavTargetFromIntent(tapIntent))
        assertEquals("CHAT", FcmNotificationManager.resolveNavTarget("MESSAGE"))
        assertEquals("SUPPORT_CHAT", FcmNotificationManager.resolveNavTarget("SUPPORT"))
        assertEquals("COMMUNITY", FcmNotificationManager.resolveNavTarget("COMMUNITY"))
        assertEquals("NOTIFICATIONS", FcmNotificationManager.resolveNavTarget("SYSTEM"))

        // 4. Post-auth FCM token registration, rotation refresh, and logout unregistration
        FcmNotificationManager.tokenProviderOverrideForTesting = { "fcm_tok_device_abc_987654321" }
        val (loginOk, _) = RoamingRepository.loginCustomerBackend("aarav@roamingiq.in", "CorrectPass#2026")
        assertTrue(loginOk)

        val syncRes = FcmNotificationManager.syncCurrentTokenIfAuthenticated(context)
        assertTrue(syncRes.isSuccess)
        assertTrue(capturedPaths.contains("POST /api/v1/notifications/register-token"))

        val refreshRes = FcmNotificationManager.handleNewToken(context, "fcm_tok_rotated_xyz_11223344")
        assertTrue(refreshRes.isSuccess)
        assertTrue(capturedPaths.contains("POST /api/v1/notifications/refresh-token"))

        val unregRes = RoamingRepository.unregisterFcmTokenWithBackend(
            fcmToken = "fcm_tok_rotated_xyz_11223344",
            deviceId = FcmNotificationManager.getOrCreateDeviceId(context)
        )
        assertTrue(unregRes.isSuccess)
        assertTrue(capturedPaths.contains("POST /api/v1/notifications/unregister-token"))

        // 5. Graceful fallback when Firebase Messaging throws/unavailable (must never crash)
        FcmNotificationManager.tokenProviderOverrideForTesting = { throw IllegalStateException("FirebaseApp not initialized") }
        val graceful = FcmNotificationManager.syncCurrentTokenIfAuthenticated(context)
        assertTrue("Missing Firebase config must fail gracefully without crashing", graceful.isSuccess)
    }

    @Test
    fun `03 STR-01 Android client uploads lists fetches signed download URL and deletes private Firebase Storage file`() = runBlocking {
        val (loginOk, _) = RoamingRepository.loginCustomerBackend("aarav@roamingiq.in", "CorrectPass#2026")
        assertTrue(loginOk)

        val uploadRes = RoamingRepository.uploadPrivateDocumentToBackend(
            filename = "invoice.pdf",
            contentType = "application/pdf",
            bytes = "%PDF-1.7\nhello\n%%EOF".toByteArray(),
            category = "INVOICE",
            bookingId = "bk_100"
        )
        assertTrue("Private document upload should succeed: ${uploadRes.exceptionOrNull()}", uploadRes.isSuccess)
        val uploaded = uploadRes.getOrThrow()
        assertEquals("fso_android_test_01", uploaded.id)
        assertEquals("PRIVATE", uploaded.visibility)
        assertEquals("FIREBASE_STORAGE", uploaded.storage_provider)

        val listRes = RoamingRepository.listPrivateDocumentsFromBackend(category = "INVOICE", bookingId = "bk_100")
        assertTrue(listRes.isSuccess)
        assertEquals(1, listRes.getOrThrow().size)

        val urlRes = RoamingRepository.getPrivateDocumentDownloadUrlFromBackend("fso_android_test_01", expiresInSeconds = 300)
        assertTrue(urlRes.isSuccess)
        assertTrue(urlRes.getOrThrow().download_url.contains("X-Goog-Algorithm=GOOG4-RSA-SHA256"))

        val delRes = RoamingRepository.deletePrivateDocumentFromBackend("fso_android_test_01")
        assertTrue(delRes.isSuccess)
    }
}
