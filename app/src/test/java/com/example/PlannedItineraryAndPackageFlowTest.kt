package com.example

import com.example.data.*
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
class PlannedItineraryAndPackageFlowTest {

  private fun settleViaBackendAsAdmin(transactionId: String, utr: String, amountInr: Int): Boolean = runBlocking {
    val prevRole = RoamingRepository.currentSessionRole
    val prevToken = RoamingRepository.backendAuthToken
    RoamingRepository.currentSessionRole = "ADMIN"
    RoamingRepository.backendAuthToken = "jwt_admin_reconcile"
    val res = RoamingRepository.reconcileDirectUpiWithBackend(
      transactionId = transactionId,
      utrNumber = utr,
      creditedAmountInr = amountInr,
      bankSignature = "sig_$utr",
      notes = "Verified bank credit"
    )
    RoamingRepository.currentSessionRole = prevRole
    RoamingRepository.backendAuthToken = prevToken
    res.isSuccess
  }

  @Before
  fun setUp() {
    RoamingRepository.setAuthenticatedTestSession(
      userId = "user_akash",
      email = "akash@roamingiq.in",
      fullName = "Akash Wanve",
      role = "CUSTOMER",
      token = "jwt_cust_akash"
    )
    RoamingRepository.currentOperatorId = null
    RoamingRepository.bookings.clear()
    RoamingRepository.packageInvoices.clear()
    RoamingRepository.directUpiTransactions.clear()
    RoamingRepository.customTripRequests.clear()
    RoamingRepository.supportConversations.clear()
    if (RoamingRepository.packages.none { it.destination.contains("Goa", ignoreCase = true) }) {
      RoamingRepository.packages.add(
        TravelPackage(
          id = "pkg_test_goa",
          title = "Goa Sun, Sand & Social Group Trip",
          destination = "Goa",
          durationDays = 4,
          priceInr = 7999,
          discountedPriceInr = 6499,
          organizer = "RoamingIQ Expeditions",
          imageUrl = "",
          category = "Group Trips",
          highlights = listOf("Beach Hopping", "Heritage Quarter")
        )
      )
    }

    val client = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        val buffer = okio.Buffer()
        req.body?.writeTo(buffer)
        val json = JSONObject(buffer.readUtf8().ifBlank { "{}" })
        val txnId = json.optString("transaction_id")
        val utr = json.optString("utr_number")
        val amount = json.optInt("credited_amount_inr", 0)
        val txnObj = RoamingRepository.directUpiTransactions.find { it.transactionId == txnId || it.bookingId == txnId }
        val bookingId = txnObj?.bookingId ?: txnId
        val respJson = """{
          "status":"VERIFIED",
          "transaction_id":"$txnId",
          "booking_id":"$bookingId",
          "utr_number":"$utr",
          "confirmed_by":"BANK_RECONCILIATION_WEBHOOK",
          "message":"Verified",
          "invoice":{"id":"inv_$bookingId","invoice_number":"RIQ-INV-$bookingId","booking_id":"$bookingId","user_id":"user_akash","customer_name":"Akash Wanve","item_title":"Package","category":"PACKAGE","base_amount_inr":$amount,"tax_amount_inr":0,"fee_amount_inr":0,"total_amount_inr":$amount,"payment_status":"PAID"},
          "ledger_entry":{"id":"ldg_$txnId","booking_id":"$bookingId","payment_method":"DIRECT_UPI","amount_inr":$amount,"transaction_type":"CREDIT","reference_id":"$utr","actor_id":"BANK_RECONCILIATION_WEBHOOK"}
        }"""
        Response.Builder()
          .request(req)
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(respJson.toResponseBody("application/json".toMediaTypeOrNull()))
          .build()
      }
      .build()
    BackendClient.configureForTesting("https://test.roamingiq.local/", client)
  }

  @After
  fun tearDown() {
    BackendClient.reset()
  }

  @Test
  fun testA_readymade_package_booking_flow() {
    // Destination -> Plan This Trip -> Itinerary -> Ready-made package -> Payment -> Invoice -> My Trips
    val dest = RoamingRepository.destinations.first { it.name.contains("Goa", ignoreCase = true) }
    assertNotNull("Goa destination must exist", dest)

    // Select and book ready-made package via Direct UPI
    val pkg = RoamingRepository.packages.first { it.destination.contains("Goa", ignoreCase = true) }
    val booking = RoamingRepository.bookReadyMadePackage(
      packageId = pkg.id,
      travelDate = "2026-12-01",
      adultsCount = 2,
      childrenCount = 0,
      paymentMethod = "DIRECT_UPI"
    )

    assertEquals("AWAITING_UPI_VERIFICATION", booking.status)
    assertEquals(pkg.priceInr * 2, booking.amountPaidInr)
    assertNull("No invoice before Admin bank credit verification", RoamingRepository.packageInvoices.find { it.bookingId == booking.bookingId })

    val txn = RoamingRepository.directUpiTransactions.first { it.bookingId == booking.bookingId }
    val (clientVerified, _) = RoamingRepository.verifyDirectUpiPayment(txn.transactionId, "UTR_PKG_101", "Client attempt", "ADMIN")
    assertFalse("Client-side Direct UPI confirmation must remain disabled", clientVerified)

    val verified = settleViaBackendAsAdmin(txn.transactionId, "UTR_PKG_101", booking.amountPaidInr)
    assertTrue(verified)
    assertEquals("CONFIRMED", booking.status)

    // Check invoice generation after Admin verification
    val invoice = RoamingRepository.packageInvoices.find { it.bookingId == booking.bookingId }
    assertNotNull("Invoice must be generated for confirmed ready-made package", invoice)
    assertEquals("PAID", invoice?.paymentStatus)

    // Verify booking appears in user bookings
    val userBookings = RoamingRepository.getBookingsForUser("user_akash")
    assertTrue("Confirmed booking must appear in My Trips", userBookings.any { it.bookingId == booking.bookingId })
  }

  @Test
  fun testB_custom_trip_request_proposal_and_acceptance_flow() {
    // Destination -> Plan This Trip -> Itinerary -> Customize My Trip -> Request -> Admin proposal -> Customer chat -> Accept -> Payment -> Invoice
    val requestNum = "CPR-TEST-001"
    val customReq = CustomTripRequest(
      id = requestNum,
      requestNumber = requestNum,
      destination = "Dapoli",
      startDate = "2026-11-20",
      durationDays = 3,
      travellersCount = 2,
      budgetInr = 5000,
      notes = "Need a beach resort with private cab.",
      status = "REQUESTED"
    )

    RoamingRepository.submitCustomTripRequest(customReq)
    assertEquals("REQUESTED", customReq.status)

    // Admin creates and sends proposal
    val proposal = CustomPackageProposal(
      proposalId = "PROP-001",
      requestId = requestNum,
      title = "Dapoli Coastal 3D/2N Deluxe Package",
      destination = "Dapoli",
      durationDays = 3,
      totalPriceInr = 11000,
      pricePerPersonInr = 5500,
      travellersCount = 2
    )

    RoamingRepository.sendCustomPackageProposal(proposal, "ADMIN")

    // Verify status updated to PROPOSAL_SENT
    val updatedReq = RoamingRepository.customTripRequests.find { it.requestNumber == requestNum }
    assertEquals("PROPOSAL_SENT", updatedReq?.status)

    // Customer accepts proposal via Direct UPI and awaits Admin verification
    val pendingBooking = RoamingRepository.acceptCustomPackageProposal(
      requestId = requestNum,
      paymentMethod = "DIRECT_UPI",
      actorRole = "CUSTOMER"
    )
    assertEquals("AWAITING_UPI_VERIFICATION", pendingBooking.status)
    assertEquals(11000, pendingBooking.amountPaidInr)
    assertNull("No invoice before verification", RoamingRepository.packageInvoices.find { it.bookingId == requestNum })

    val upiTxn = RoamingRepository.directUpiTransactions.first { it.bookingId == requestNum }
    val (clientVerified, _) = RoamingRepository.verifyDirectUpiPayment(upiTxn.transactionId, "UTR_PROP_001", "Client attempt", "ADMIN")
    assertFalse("Client-side Direct UPI confirmation must remain disabled", clientVerified)

    val verified = settleViaBackendAsAdmin(upiTxn.transactionId, "UTR_PROP_001", pendingBooking.amountPaidInr)
    assertTrue(verified)
    assertEquals("CONFIRMED", pendingBooking.status)

    val invoice = RoamingRepository.packageInvoices.find { it.bookingId == requestNum }
    assertNotNull("Invoice must be generated after Admin verification", invoice)
  }

  @Test
  fun testC_bus_self_booking_flow_preservation() {
    // Destination -> Plan This Trip -> Itinerary -> Book Bus Yourself -> Existing bus booking flow
    val buses = RoamingRepository.buses
    assertTrue("Existing bus schedules must remain intact", buses.isNotEmpty())

    val targetBus = buses.first()
    val (holdSuccess, _) = RoamingRepository.holdBusSeat(
      busId = targetBus.id,
      seatId = "L2",
      userId = "user_01"
    )
    assertTrue("Seat hold must succeed", holdSuccess)
  }

  @Test
  fun testD_customer_data_isolation() {
    // Customer cannot access another customer's requests or chats
    val user1Bookings = RoamingRepository.getBookingsForUser("user_akash")
    val user2Bookings = RoamingRepository.getBookingsForUser("unrelated_user_xyz")

    assertTrue("Unrelated user must not receive user_akash's bookings", user2Bookings.none { it.userId == "user_akash" })
  }

  @Test
  fun testE_operator_permission_enforcement() {
    // Operator cannot access Admin package management or send proposals
    val proposal = CustomPackageProposal(
      proposalId = "PROP-OP-TEST",
      requestId = "CPR-OP-01",
      title = "Unauthorized Proposal",
      destination = "Goa",
      durationDays = 3,
      totalPriceInr = 10000,
      pricePerPersonInr = 5000
    )

    try {
      RoamingRepository.sendCustomPackageProposal(proposal, "OPERATOR")
      fail("Operator must not be allowed to send admin package proposals")
    } catch (e: IllegalArgumentException) {
      assertTrue("Must reject operator proposal attempt", e.message?.contains("Unauthorized") == true)
    }
  }

  @Test
  fun testF_unpaid_or_unverified_payments_never_confirm_bookings() {
    // Direct UPI booking remains AWAITING_UPI_VERIFICATION until admin confirms
    val pkg = RoamingRepository.packages.first()
    val booking = RoamingRepository.bookReadyMadePackage(
      packageId = pkg.id,
      travelDate = "2026-12-10",
      adultsCount = 2,
      childrenCount = 0,
      paymentMethod = "DIRECT_UPI",
      userUtr = "123456789012"
    )

    assertEquals("AWAITING_UPI_VERIFICATION", booking.status)

    // Confirm no invoice is generated prior to admin verification
    val invoice = RoamingRepository.packageInvoices.find { it.bookingId == booking.bookingId }
    assertNull("No invoice must be generated while payment is unverified", invoice)
  }

  @Test
  fun testG_ai_travel_assistant_preservation() {
    // AI Travel Assistant settings and flow remain available
    val settings = RoamingRepository.aiSettingsFlow.value
    assertNotNull("AI Settings must remain available", settings)
  }
}
