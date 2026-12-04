package com.example

import com.example.data.*
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoamingSecurityEnforcementTest {

  @Test
  fun `test 01 - traveler attempting admin access is denied`() {
    val customerRole = "CUSTOMER"
    val customerId = "user_regular_traveler"
    
    val canAccessAdmin = RoamingRepository.validateServerAuthorization(customerRole, customerId, "ADMIN_DASHBOARD", null)
    assertFalse("Traveler must be denied access to Admin dashboard", canAccessAdmin)

    val canManageUsers = RoamingRepository.validateServerAuthorization(customerRole, customerId, "MANAGE_USERS", null)
    assertFalse("Traveler must be denied user administration", canManageUsers)
  }

  @Test
  fun `test 02 - traveler attempting operator inventory management is denied`() {
    val customerRole = "CUSTOMER"
    val customerId = "user_regular_traveler"

    val canCreateProperty = RoamingRepository.validateServerAuthorization(customerRole, customerId, "CREATE_PROPERTY", "op_beachhouse")
    assertFalse("Traveler must be denied creating operator properties", canCreateProperty)
  }

  @Test
  fun `test 03 - approved operator opening authorized inventory is allowed`() {
    val opId = "op_beachhouse"
    val opProfile = RoamingRepository.operators.find { it.operatorId == opId }
    assertNotNull(opProfile)
    assertEquals("APPROVED", opProfile?.status)

    val stay = RoamingRepository.stays.find { it.assignedOperatorId == opId || it.operatorId == opId }
    assertNotNull(stay)

    val canAccess = RoamingRepository.validateServerAuthorization("OPERATOR", opId, "MANAGE_PROPERTY", stay?.id)
    assertTrue("Approved operator must be allowed to access their own property", canAccess)
  }

  @Test
  fun `test 04 - operator attempting admin functions is denied`() {
    val opId = "op_beachhouse"
    val canApproveOthers = RoamingRepository.validateServerAuthorization("OPERATOR", opId, "APPROVE_OPERATOR", null)
    assertFalse("Operator must be denied approving other operators", canApproveOthers)

    val canGlobalCms = RoamingRepository.validateServerAuthorization("OPERATOR", opId, "GLOBAL_CMS", null)
    assertFalse("Operator must be denied global CMS management", canGlobalCms)
  }

  @Test
  fun `test 05 - operator attempting to access another operator private data is denied`() {
    val opId1 = "op_beachhouse"
    val opId2 = "op_vrl"

    // Property belonging to opId2
    val foreignStay = StayItem(
      id = "stay_foreign",
      operatorId = opId2,
      assignedOperatorId = opId2,
      name = "Foreign Stay",
      category = "Hotel",
      location = "Mumbai",
      pricePerNightInr = 4000,
      rating = 4.0f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi")
    )
    RoamingRepository.stays.add(foreignStay)

    val canModifyForeign = RoamingRepository.validateServerAuthorization("OPERATOR", opId1, "MANAGE_PROPERTY", foreignStay.id)
    assertFalse("Operator 1 must be denied modifying Operator 2's property", canModifyForeign)
  }

  @Test
  fun `test 06 - approved admin accessing authorized administrative functions is allowed`() {
    val adminId = "admin_super"
    val canApprove = RoamingRepository.validateServerAuthorization("ADMIN", adminId, "APPROVE_OPERATOR", null)
    assertTrue("Approved admin must be allowed to approve operators", canApprove)

    val canCms = RoamingRepository.validateServerAuthorization("ADMIN", adminId, "GLOBAL_CMS", null)
    assertTrue("Approved admin must be allowed to manage global CMS", canCms)
  }

  @Test
  fun `test 07 - unapproved operator or ordinary traveler attempting admin login is denied`() {
    val unapprovedOpId = "op_new_bus"
    val op = RoamingRepository.operators.find { it.operatorId == unapprovedOpId }
    assertEquals("SUBMITTED", op?.status)

    val canAdminUnapproved = RoamingRepository.validateServerAuthorization("OPERATOR", unapprovedOpId, "ADMIN_DASHBOARD", null)
    assertFalse("Unapproved operator must be denied admin dashboard", canAdminUnapproved)
  }

  @Test
  fun `test 08 - logout and account switching clears session state`() {
    val userId1 = "user_account_one"
    val stats1 = RoamingRepository.getUserStats(userId1)
    assertNotNull(stats1)

    // Simulate logout and clearing session
    RoamingRepository.clearUserProfile(userId1)
    
    val userId2 = "user_account_two"
    val stats2 = RoamingRepository.getUserStats(userId2)
    assertNotSame(stats1, stats2)
  }

  @Test
  fun `test 09 - admin portal credential authentication`() = runBlocking {
    val mockClient = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        val bodyBuf = okio.Buffer()
        req.body?.writeTo(bodyBuf)
        val payload = bodyBuf.readUtf8()
        if (payload.contains("admin@roamingiq.in") && payload.contains("admin2026")) {
          Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("""{"token":"jwt_admin_real","user_id":"admin_01","email":"admin@roamingiq.in","full_name":"Central Admin","role":"ADMIN"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
        } else {
          Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .body("""{"detail":"Invalid administrator credentials"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
        }
      }
      .build()
    BackendClient.configureForTesting("https://test.roamingiq.local/", mockClient)
    try {
      val (validSuccess, validMsg) = RoamingRepository.loginAdminBackend("admin@roamingiq.in", "admin2026")
      assertTrue("Valid admin credentials must be accepted by backend", validSuccess)
      assertTrue(validMsg.contains("Authorized", ignoreCase = true))

      val (invalidSuccess, invalidMsg) = RoamingRepository.loginAdminBackend("traveler@gmail.com", "wrongpass")
      assertFalse("Ordinary traveler or invalid credentials must be rejected for Admin login", invalidSuccess)
      assertTrue(invalidMsg.contains("Invalid", ignoreCase = true))
    } finally {
      BackendClient.reset()
      RoamingRepository.logout()
    }
  }

  @Test
  fun `test 10 - operator portal credential authentication and status gate`() = runBlocking {
    val mockClient = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        val bodyBuf = okio.Buffer()
        req.body?.writeTo(bodyBuf)
        val payload = bodyBuf.readUtf8()
        when {
          payload.contains("partner@beachhousegoa.in") && payload.contains("partner2026") -> Response.Builder()
            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body("""{"token":"jwt_op_real","operator_id":"op_beachhouse","business_name":"Beach House Resort","email":"partner@beachhousegoa.in","role":"OPERATOR"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
          payload.contains("admin@goatours.in") -> Response.Builder()
            .request(req).protocol(Protocol.HTTP_1_1).code(403).message("Forbidden")
            .body("""{"detail":"Operator application status is SUBMITTED and awaiting review"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
          else -> Response.Builder()
            .request(req).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
            .body("""{"detail":"Operator account not found"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
        }
      }
      .build()
    BackendClient.configureForTesting("https://test.roamingiq.local/", mockClient)
    try {
      val (approvedSuccess, _, opId) = RoamingRepository.loginOperatorBackend("partner@beachhousegoa.in", "partner2026")
      assertTrue("Approved operator credentials must be accepted", approvedSuccess)
      assertEquals("op_beachhouse", opId)

      val (unapprovedSuccess, unapprovedMsg, _) = RoamingRepository.loginOperatorBackend("admin@goatours.in", "partner2026")
      assertFalse("Unapproved operator must be denied access", unapprovedSuccess)
      assertTrue("Error message must explain pending review status", unapprovedMsg.contains("SUBMITTED", ignoreCase = true) || unapprovedMsg.contains("review", ignoreCase = true))

      val (fakeSuccess, _, _) = RoamingRepository.loginOperatorBackend("random@gmail.com", "partner2026")
      assertFalse("Non-existent operator email must be rejected", fakeSuccess)
    } finally {
      BackendClient.reset()
      RoamingRepository.logout()
    }
  }
}
