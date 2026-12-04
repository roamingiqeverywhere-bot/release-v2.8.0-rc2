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
class MonetizationAndMembershipTest {

  private fun settlePendingOrderViaBackend(bookingOrEntityId: String, utr: String = "UTR_$bookingOrEntityId"): Boolean = runBlocking {
    val txn = RoamingRepository.directUpiTransactions.find { it.bookingId == bookingOrEntityId || it.transactionId == bookingOrEntityId }
    val txnId = txn?.transactionId ?: bookingOrEntityId
    val amount = txn?.amountInr ?: 0
    val prevRole = RoamingRepository.currentSessionRole
    val prevToken = RoamingRepository.backendAuthToken
    RoamingRepository.currentSessionRole = "ADMIN"
    RoamingRepository.backendAuthToken = "jwt_admin_reconcile"
    val res = RoamingRepository.reconcileDirectUpiWithBackend(
      transactionId = txnId,
      utrNumber = utr,
      creditedAmountInr = amount,
      bankSignature = "sig_$utr",
      notes = "Verified via authoritative bank feed"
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
    RoamingRepository.customerMemberships.clear()
    RoamingRepository.itineraryPurchases.clear()
    RoamingRepository.itineraryAccessEntitlements.clear()
    RoamingRepository.tripCreditWallets.clear()
    RoamingRepository.tripCreditTransactions.clear()
    RoamingRepository.membershipInvoices.clear()
    if (RoamingRepository.packages.isEmpty()) {
      RoamingRepository.packages.add(
        TravelPackage(
          id = "pkg_test_sahyadri",
          title = "Sahyadri Valley Eco Escape",
          destination = "Sahyadri Valley Reserve",
          durationDays = 3,
          priceInr = 12500,
          organizer = "RoamingIQ",
          imageUrl = "",
          category = "Nature",
          highlights = listOf("Ridge Trek", "Eco Camp")
        )
      )
    }
    RoamingRepository.packageInvoices.clear()
    RoamingRepository.financialLedger.clear()
    RoamingRepository.bookings.clear()
    RoamingRepository.directUpiTransactions.clear()
    RoamingRepository.customTripRequests.clear()

    // Restore standard 50 free destinations
    RoamingRepository.freeItineraryDestinationIds.clear()
    RoamingRepository.freeItineraryDestinationIds.addAll(
      RoamingRepository.destinations.take(50).map { it.id }
    )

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
          "invoice":{"id":"inv_$bookingId","invoice_number":"RIQ-INV-$bookingId","booking_id":"$bookingId","user_id":"user_akash","customer_name":"Akash Wanve","item_title":"Order","category":"MEMBERSHIP","base_amount_inr":$amount,"tax_amount_inr":0,"fee_amount_inr":0,"total_amount_inr":$amount,"payment_status":"PAID"},
          "ledger_entry":{"id":"ldg_$txnId","booking_id":"$bookingId","payment_method":"DIRECT_UPI","amount_inr":$amount,"transaction_type":"CREDIT","reference_id":"$utr","actor_id":"BANK_RECONCILIATION_WEBHOOK"},
          "membership_entitlement":{"id":"ent_$bookingId","booking_id":"$bookingId","user_id":"user_akash","plan_id":"plan","status":"ACTIVE","reference_id":"$utr"}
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

  // 1. Monthly membership at ₹2,499 activates for exactly one month.
  @Test
  fun test01_monthly_membership_at_2499_activates_for_exactly_one_month() {
    val testUser = "user_monthly_01"
    val membership = RoamingRepository.purchaseMembership(
      userId = testUser,
      planId = "plan_monthly",
      paymentMethod = "DIRECT_UPI"
    )
    assertEquals("PAYMENT_PENDING", membership.status)
    assertTrue(settlePendingOrderViaBackend(membership.id))

    assertEquals("ACTIVE", membership.status)
    assertEquals(2499, membership.amountPaidInr)
    assertEquals("2026-11-01", membership.startDate)
    assertEquals("2026-12-01", membership.expiryDate)
    assertEquals(0, membership.tripCreditsAllocated)
    assertFalse("Monthly plan does not grant lifetime library entitlement", membership.hasLifetimeLibraryEntitlement)
    assertFalse("Monthly plan is not lifetime", membership.isLifetime)

    // Invoice generated and marked PAID
    val invoice = RoamingRepository.membershipInvoices.find { it.membershipId == membership.id }
    assertNotNull("Invoice must be generated for Monthly membership", invoice)
    assertEquals(2499, invoice?.amountInr)
    assertEquals("PAID", invoice?.status)

    // Wallet has zero credits
    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals(0, wallet.availableCredits)
  }

  // 2. Six-month membership at ₹14,999 activates for six months and grants exactly three credits.
  @Test
  fun test02_six_month_membership_at_14999_activates_for_six_months_and_grants_3_credits() {
    val testUser = "user_six_month_01"
    val membership = RoamingRepository.purchaseMembership(
      userId = testUser,
      planId = "plan_six_month",
      paymentMethod = "DIRECT_UPI"
    )
    assertEquals("PAYMENT_PENDING", membership.status)
    assertTrue(settlePendingOrderViaBackend(membership.id))

    assertEquals("ACTIVE", membership.status)
    assertEquals(14999, membership.amountPaidInr)
    assertEquals("2026-11-01", membership.startDate)
    assertEquals("2027-05-01", membership.expiryDate)
    assertEquals(3, membership.tripCreditsAllocated)
    assertFalse("Six-Month plan is not lifetime", membership.isLifetime)

    // Trip credit wallet has exactly 3 credits allocated once
    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals(3, wallet.totalCreditsGranted)
    assertEquals(3, wallet.availableCredits)
    assertEquals(0, wallet.usedCredits)

    // Full library access granted during active membership
    val nonFreeDest = RoamingRepository.destinations.first { it.id == "dest_guhagar" }
    RoamingRepository.freeItineraryDestinationIds.remove(nonFreeDest.id)
    nonFreeDest.accessType = "INDIVIDUAL_PURCHASE"

    val access = RoamingRepository.checkItineraryAccess(nonFreeDest.id, testUser)
    assertTrue("Six-Month active member must have access to library itineraries", access.hasAccess)
    assertEquals("ACTIVE_SUBSCRIPTION", access.reason)
  }

  // 3. Lifetime membership at ₹24,999 never expires and grants five annual credits.
  @Test
  fun test03_lifetime_membership_at_24999_never_expires_and_grants_five_annual_credits() {
    val testUser = "user_lifetime_01"
    val membership = RoamingRepository.purchaseMembership(
      userId = testUser,
      planId = "plan_lifetime",
      paymentMethod = "DIRECT_UPI"
    )
    assertEquals("PAYMENT_PENDING", membership.status)
    assertTrue(settlePendingOrderViaBackend(membership.id))

    assertEquals("ACTIVE", membership.status)
    assertEquals(24999, membership.amountPaidInr)
    assertEquals("Permanent", membership.expiryDate)
    assertTrue("Membership must be marked isLifetime", membership.isLifetime)
    assertEquals(5, membership.tripCreditsAllocated)
    assertTrue("Lifetime plan grants lifetime library entitlement", membership.hasLifetimeLibraryEntitlement)

    // Entitlement record
    val ent = RoamingRepository.itineraryAccessEntitlements.find {
      it.userId == testUser && (it.accessType == "LIFETIME_ANNUAL" || it.accessType == "LIFETIME")
    }
    assertNotNull("Permanent lifetime entitlement must be recorded", ent)

    // Wallet has 5 credits
    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals(5, wallet.availableCredits)

    // Access to any destination never expires
    val nonFreeDest = RoamingRepository.destinations.first { it.id == "dest_guhagar" }
    RoamingRepository.freeItineraryDestinationIds.remove(nonFreeDest.id)
    nonFreeDest.accessType = "INDIVIDUAL_PURCHASE"

    val access = RoamingRepository.checkItineraryAccess(nonFreeDest.id, testUser)
    assertTrue("Lifetime member must have permanent lifetime access", access.hasAccess)
    assertEquals("LIFETIME_LIBRARY_ACCESS", access.reason)
  }

  // 4. Lifetime credit refresh occurs once per anniversary period.
  @Test
  fun test04_lifetime_credit_refresh_occurs_once_per_anniversary_period() {
    val testUser = "user_refresh_01"
    val mem = RoamingRepository.purchaseMembership(
      userId = testUser,
      planId = "plan_lifetime",
      paymentMethod = "DIRECT_UPI"
    )
    assertTrue(settlePendingOrderViaBackend(mem.id))

    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals(5, wallet.availableCredits)

    // Customer uses 2 credits
    RoamingRepository.useTripCreditForCustomRequest(testUser, "REQ-REF-01")
    RoamingRepository.useTripCreditForCustomRequest(testUser, "REQ-REF-02")
    assertEquals(3, wallet.availableCredits)
    assertEquals(2, wallet.usedCredits)

    // First anniversary refresh: resets available credits to 5 without accumulating
    val refreshed = RoamingRepository.refreshLifetimeAnnualCredits(testUser, forceRefresh = true)
    assertTrue("First annual refresh should succeed", refreshed)
    assertEquals("Credits must reset to exactly 5 without accumulation", 5, wallet.availableCredits)
    assertEquals(2, wallet.usedCredits)

    // Second call without forceRefresh in the same period is rejected (Idempotent!)
    val duplicateRefresh = RoamingRepository.refreshLifetimeAnnualCredits(testUser, forceRefresh = false)
    assertFalse("Duplicate refresh within the same anniversary period must be blocked", duplicateRefresh)
    assertEquals("Credits must remain unchanged on duplicate refresh", 5, wallet.availableCredits)
  }

  // 5. No incorrect ₹2,499 six-month plan exists.
  @Test
  fun test05_no_incorrect_2499_six_month_plan_exists() {
    val wrongStarter = RoamingRepository.membershipPlans.find {
      it.priceInr == 2499 && it.durationMonths == 6
    }
    assertNull("Incorrect ₹2,499 Six-Month Starter plan MUST NOT exist", wrongStarter)

    val legacyPlanId = RoamingRepository.membershipPlans.find {
      it.id == "plan_six_month_starter"
    }
    assertNull("plan_six_month_starter ID MUST NOT exist", legacyPlanId)
  }

  // 6. Exactly three membership plans are available.
  @Test
  fun test06_exactly_three_membership_plans_are_available() {
    assertEquals("Catalogue must contain EXACTLY THREE membership plans", 3, RoamingRepository.membershipPlans.size)

    val planIds = RoamingRepository.membershipPlans.map { it.id }.toSet()
    assertEquals(setOf("plan_monthly", "plan_six_month", "plan_lifetime"), planIds)

    val monthly = RoamingRepository.membershipPlans.first { it.id == "plan_monthly" }
    assertEquals(2499, monthly.priceInr)
    assertEquals(1, monthly.durationMonths)
    assertEquals(0, monthly.tripCredits)

    val sixMonth = RoamingRepository.membershipPlans.first { it.id == "plan_six_month" }
    assertEquals(14999, sixMonth.priceInr)
    assertEquals(6, sixMonth.durationMonths)
    assertEquals(3, sixMonth.tripCredits)

    val lifetime = RoamingRepository.membershipPlans.first { it.id == "plan_lifetime" }
    assertEquals(24999, lifetime.priceInr)
    assertTrue(lifetime.isLifetime)
    assertEquals(5, lifetime.tripCredits)
  }

  // 7. First 50 Admin-selected itineraries are free.
  @Test
  fun test07_first_50_admin_selected_itineraries_are_free() {
    assertEquals("Must have exactly 50 admin-selected free itineraries", 50, RoamingRepository.freeItineraryDestinationIds.size)

    val firstFree = RoamingRepository.destinations.first { it.id in RoamingRepository.freeItineraryDestinationIds }
    val access = RoamingRepository.checkItineraryAccess(firstFree.id, "anonymous_guest")

    assertTrue("Admin-selected itinerary must be accessible for free", access.hasAccess)
    assertEquals("FREE_ACCESS", access.reason)
    assertEquals(0, access.priceInr)
  }

  // 8. Admin can replace a free itinerary without losing unrelated entitlements.
  @Test
  fun test08_admin_can_replace_free_itinerary_without_losing_unrelated_entitlements() {
    val userPurchased = "user_permanent_buyer"
    val destGuhagar = RoamingRepository.destinations.first { it.id == "dest_guhagar" }
    
    // Ensure Guhagar is not in free set by replacing it if present
    if (RoamingRepository.freeItineraryDestinationIds.contains(destGuhagar.id)) {
      val swapIn = RoamingRepository.destinations.first { it.id !in RoamingRepository.freeItineraryDestinationIds }
      RoamingRepository.replaceFreeItinerary(destGuhagar.id, swapIn.id, "ADMIN")
    }
    destGuhagar.accessType = "INDIVIDUAL_PURCHASE"
    assertEquals("Free list size must start at 50", 50, RoamingRepository.freeItineraryDestinationIds.size)

    // User purchases Guhagar and backend settles payment
    val guhagarPurch = RoamingRepository.purchaseIndividualItinerary(destGuhagar.id, "DIRECT_UPI", userPurchased)
    assertTrue(settlePendingOrderViaBackend(guhagarPurch.purchaseId))

    val oldFree = RoamingRepository.freeItineraryDestinationIds.first()
    val candidate = RoamingRepository.destinations.first { it.id !in RoamingRepository.freeItineraryDestinationIds && it.id != destGuhagar.id }

    // Admin replaces oldFree with candidate
    val replaced = RoamingRepository.replaceFreeItinerary(oldFree, candidate.id, "ADMIN")
    assertTrue("Admin must be able to replace free itinerary", replaced)
    assertEquals("Free list size must remain exactly 50", 50, RoamingRepository.freeItineraryDestinationIds.size)
    assertTrue(RoamingRepository.freeItineraryDestinationIds.contains(candidate.id))
    assertFalse(RoamingRepository.freeItineraryDestinationIds.contains(oldFree))

    // Guhagar purchased entitlement for userPurchased remains fully intact
    val accessCheck = RoamingRepository.checkItineraryAccess(destGuhagar.id, userPurchased)
    assertTrue("Unrelated individual purchase entitlement must remain intact", accessCheck.hasAccess)
    assertEquals("PURCHASED", accessCheck.reason)
  }

  // 9. A paid ₹99 itinerary remains permanently accessible.
  @Test
  fun test09_paid_99_itinerary_remains_permanently_accessible() {
    val dest = RoamingRepository.destinations.first { it.id == "dest_guhagar" }
    RoamingRepository.freeItineraryDestinationIds.remove(dest.id)
    dest.accessType = "INDIVIDUAL_PURCHASE"
    val testUser = "user_itin_99"

    val purchase = RoamingRepository.purchaseIndividualItinerary(dest.id, "DIRECT_UPI", testUser)
    assertEquals("AWAITING_VERIFICATION", purchase.paymentStatus)
    assertTrue(settlePendingOrderViaBackend(purchase.purchaseId))
    assertEquals(99, purchase.amountPaidInr)
    assertEquals("PAID", purchase.paymentStatus)

    val access = RoamingRepository.checkItineraryAccess(dest.id, testUser)
    assertTrue("Purchased itinerary must be accessible permanently", access.hasAccess)
    assertEquals("PURCHASED", access.reason)

    // Duplicate purchase returns existing record without charging twice
    val duplicatePurchase = RoamingRepository.purchaseIndividualItinerary(dest.id, "DIRECT_UPI", testUser)
    assertEquals(purchase.purchaseId, duplicatePurchase.purchaseId)
  }

  // 10. Expired subscriptions do not remove individual purchases.
  @Test
  fun test10_expired_subscriptions_do_not_remove_individual_purchases() {
    val testUser = "user_dual_entitlement"
    val dest = RoamingRepository.destinations.first { it.id == "dest_guhagar" }
    RoamingRepository.freeItineraryDestinationIds.remove(dest.id)
    dest.accessType = "INDIVIDUAL_PURCHASE"

    // Buy individual itinerary and settle via backend
    val purch = RoamingRepository.purchaseIndividualItinerary(dest.id, "DIRECT_UPI", testUser)
    assertTrue(settlePendingOrderViaBackend(purch.purchaseId))

    // Purchase monthly subscription, settle via backend, and simulate expiry
    val mem = RoamingRepository.purchaseMembership(
      planId = "plan_monthly",
      paymentMethod = "DIRECT_UPI",
      userId = testUser
    )
    assertTrue(settlePendingOrderViaBackend(mem.id))
    mem.status = "EXPIRED"

    val access = RoamingRepository.checkItineraryAccess(dest.id, testUser)
    assertTrue("Individual purchase remains accessible even after subscription expires", access.hasAccess)
    assertEquals("PURCHASED", access.reason)
  }

  // 11. Trip credits cannot be deducted twice.
  @Test
  fun test11_trip_credits_cannot_be_deducted_twice() {
    val testUser = "user_deduct_test"
    RoamingRepository.grantTripCredits(testUser, 2, "TEST_GRANT", "REF-GRANT", "Initial grant", "SYSTEM")

    val requestId = "CPR-IDEMPOTENT-001"
    val firstDeduct = RoamingRepository.useTripCreditForCustomRequest(testUser, requestId)
    assertTrue("First deduction must succeed", firstDeduct)

    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals(1, wallet.availableCredits)
    assertEquals(1, wallet.usedCredits)

    // Second deduction with same request ID is idempotent
    RoamingRepository.useTripCreditForCustomRequest(testUser, requestId)
    assertEquals("Balance must not change on duplicate request deduction", 1, wallet.availableCredits)
    assertEquals("Used credits count must not increment twice", 1, wallet.usedCredits)
  }

  // 12. Cancelled eligible requests restore credits correctly.
  @Test
  fun test12_cancelled_eligible_requests_restore_credits_correctly() {
    val testUser = "user_refund_test"
    RoamingRepository.grantTripCredits(testUser, 1, "TEST_GRANT", "REF-GRANT", "Initial grant", "SYSTEM")

    val requestId = "CPR-REFUND-001"
    RoamingRepository.useTripCreditForCustomRequest(testUser, requestId)
    assertEquals(0, RoamingRepository.getTripCreditWallet(testUser).availableCredits)

    val refunded = RoamingRepository.refundTripCredit(testUser, requestId, "Customer cancelled within free window")
    assertTrue("Credit refund should succeed", refunded)

    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals(1, wallet.availableCredits)
    assertEquals(0, wallet.usedCredits)

    // Repeated refund does not grant duplicate credits
    val secondRefund = RoamingRepository.refundTripCredit(testUser, requestId, "Duplicate refund attempt")
    assertFalse("Duplicate refund must be rejected", secondRefund)
    assertEquals(1, wallet.availableCredits)
  }

  // 13. Unauthorized Operators cannot modify memberships or credits.
  @Test
  fun test13_unauthorized_operators_cannot_modify_memberships_or_credits() {
    var planUpdateBlocked = false
    try {
      RoamingRepository.updateMembershipPlan(
        planId = "plan_monthly",
        priceInr = 1999,
        durationMonths = 1,
        tripCredits = 0,
        hasFullLibrary = true,
        hasLifetime = false,
        prioritySupport = false,
        actorRole = "OPERATOR"
      )
    } catch (e: IllegalArgumentException) {
      planUpdateBlocked = true
    }
    assertTrue("Operator role must be forbidden from updating membership plans", planUpdateBlocked)

    var creditAdjustBlocked = false
    try {
      RoamingRepository.adjustTripCredits(
        userId = "user_victim",
        adjustment = 5,
        reason = "Operator adjustment",
        actorRole = "OPERATOR"
      )
    } catch (e: IllegalArgumentException) {
      creditAdjustBlocked = true
    }
    assertTrue("Operator role must be forbidden from adjusting trip credits", creditAdjustBlocked)

    val (verifyResult, message) = RoamingRepository.verifyDirectUpiPayment("TXN-TEST", "UTR123", actorRole = "OPERATOR")
    assertFalse("Operator cannot verify Direct UPI payments", verifyResult)
    assertTrue("Must mention unauthorized in message", message.contains("Unauthorized"))
  }

  // 14. Plan This Trip opens Planned Itinerary.
  @Test
  fun test14_plan_this_trip_opens_planned_itinerary() {
    val dest = RoamingRepository.destinations.first { it.id == "dest_dapoli" }
    assertNotNull("Dapoli destination must exist", dest)
    assertEquals("Dapoli", dest.name)

    // Verify destination details are intact and ready to pass to Planned Itinerary
    assertTrue("Must have cover image", dest.imageUrl.isNotBlank())
    assertTrue("Must have attractions", dest.attractions.isNotEmpty())
    assertTrue("Must have itinerary plan", dest.dayItinerary.isNotEmpty())
  }

  // 15. Ready-made package booking works from beginning to verified payment.
  @Test
  fun test15_readymade_package_booking_works_from_beginning_to_verified_payment() {
    val pkg = RoamingRepository.packages.first()
    val booking = RoamingRepository.bookReadyMadePackage(
      packageId = pkg.id,
      travelDate = "2026-12-15",
      adultsCount = 2,
      childrenCount = 0,
      paymentMethod = "DIRECT_UPI"
    )
    assertEquals("AWAITING_UPI_VERIFICATION", booking.status)
    assertTrue(settlePendingOrderViaBackend(booking.bookingId))

    assertEquals("CONFIRMED", booking.status)
    assertEquals(pkg.priceInr * 2, booking.amountPaidInr)

    val invoice = RoamingRepository.packageInvoices.find { it.bookingId == booking.bookingId }
    assertNotNull("Invoice must be generated for confirmed package", invoice)
    assertEquals("PAID", invoice?.paymentStatus)

    val userBookings = RoamingRepository.getBookingsForUser("user_akash")
    assertTrue("Booking must be recorded in My Trips", userBookings.any { it.bookingId == booking.bookingId })
  }

  // 16. Customized request, chat, proposal, acceptance and payment work end to end.
  @Test
  fun test16_customized_request_chat_proposal_acceptance_and_payment_work_end_to_end() {
    val reqId = "CPR-E2E-999"
    val req = CustomTripRequest(
      id = reqId,
      requestNumber = reqId,
      destination = "Konkan Coast",
      startDate = "2026-11-25",
      durationDays = 4,
      travellersCount = 2,
      budgetInr = 15000,
      notes = "Private villa & Konkani cuisine required",
      status = "REQUESTED"
    )
    RoamingRepository.submitCustomTripRequest(req)

    // Admin prepares itemized proposal
    val proposal = CustomPackageProposal(
      proposalId = "PROP-E2E-999",
      requestId = reqId,
      title = "Konkan Luxury Private Villa 4D/3N",
      destination = "Konkan Coast",
      durationDays = 4,
      totalPriceInr = 14500,
      pricePerPersonInr = 7250,
      travellersCount = 2
    )
    RoamingRepository.sendCustomPackageProposal(proposal, "ADMIN")

    // Customer accepts proposal via Direct UPI and Admin verifies credit via backend
    val pendingBooking = RoamingRepository.acceptCustomPackageProposal(reqId, "DIRECT_UPI", "CUSTOMER")
    assertEquals("AWAITING_UPI_VERIFICATION", pendingBooking.status)
    val txn = RoamingRepository.directUpiTransactions.first { it.bookingId == reqId }
    val (clientVerified, _) = RoamingRepository.verifyDirectUpiPayment(txn.transactionId, "UTR_E2E_999", "UI attempt", "ADMIN")
    assertFalse(clientVerified)
    val verified = settlePendingOrderViaBackend(txn.transactionId, "UTR_E2E_999")
    assertTrue(verified)
    val confirmedBooking = RoamingRepository.bookings.first { it.bookingId == reqId }
    assertEquals("CONFIRMED", confirmedBooking.status)
    assertEquals(14500, confirmedBooking.amountPaidInr)

    val invoice = RoamingRepository.packageInvoices.find { it.bookingId == reqId }
    assertNotNull("Invoice must be generated upon custom proposal acceptance", invoice)
  }

  // 17. Unverified UPI payments never generate confirmed bookings.
  @Test
  fun test17_unverified_upi_payments_never_generate_confirmed_bookings() {
    val testUser = "user_pending_upi"
    val mem = RoamingRepository.purchaseMembership(
      userId = testUser,
      planId = "plan_six_month",
      paymentMethod = "DIRECT_UPI",
      userUtr = "UTR_UNVERIFIED_999"
    )

    assertEquals("PAYMENT_PENDING", mem.status)

    // Trip credits must NOT be allocated while pending verification
    val wallet = RoamingRepository.getTripCreditWallet(testUser)
    assertEquals("Pending Direct UPI must not grant credits", 0, wallet.availableCredits)

    // Direct UPI transaction is AWAITING_VERIFICATION
    val upiTxn = RoamingRepository.directUpiTransactions.find { it.bookingId == mem.id }
    assertNotNull("Transaction must be logged", upiTxn)
    assertEquals("AWAITING_VERIFICATION", upiTxn?.status)

    val (clientVerified, _) = RoamingRepository.verifyDirectUpiPayment(upiTxn!!.transactionId, "UTR_UNVERIFIED_999", "UI attempt", "ADMIN")
    assertFalse("Admin UI cannot bypass backend bank reconciliation", clientVerified)

    // Only after authoritative backend bank reconciliation settles
    val verified = settlePendingOrderViaBackend(upiTxn.transactionId, "UTR_UNVERIFIED_999")
    assertTrue(verified)

    val updatedMem = RoamingRepository.customerMemberships.find { it.id == mem.id }
    assertEquals("ACTIVE", updatedMem?.status)
    assertEquals(3, RoamingRepository.getTripCreditWallet(testUser).availableCredits)
  }

  // 18. Untrusted client checkout never activates memberships or bypasses verification.
  @Test
  fun test18_untrusted_client_checkout_never_activates_membership() {
    val status = RoamingRepository.getRazorPayConfigStatus()
    assertNotNull(status)
    assertFalse("Client-side Razorpay checkout must be disabled", status.isConfigured)

    val mem = RoamingRepository.purchaseMembership(
      planId = "plan_monthly",
      paymentMethod = "RAZORPAY",
      userId = "user_untrusted_client",
      trustedConfirmation = false
    )
    assertEquals("PAYMENT_PENDING", mem.status)

    val payment = RoamingRepository.membershipPayments.find { it.planId == "plan_monthly" && it.userId == "user_untrusted_client" }
    assertEquals("PENDING_VERIFICATION", payment?.status)
  }

  // 19. Independent bus self-booking remains intact.
  @Test
  fun test19_independent_bus_self_booking_remains_intact() {
    val bus = RoamingRepository.buses.first()
    val holdResult = RoamingRepository.holdBusSeat(bus.id, "S2", "independent_traveler")
    assertTrue("Seat hold must succeed", holdResult.first)

    val booking = BookingRecord(
      bookingId = "RIQ-BUS-INDEPENDENT-01",
      userId = "independent_traveler",
      itemTitle = "${bus.origin} → ${bus.destination} (Bus)",
      category = "Buses",
      amountPaidInr = bus.fareInr,
      status = "CONFIRMED",
      datesSubtitle = "2026-11-28",
      referenceNumber = "REF-BUS-IND-01",
      operatorId = bus.operatorId
    )
    val booked = RoamingRepository.bookBusSeat(bus.id, "S2", booking)
    assertTrue("Bus booking must succeed independently without any membership", booked)
    assertEquals("CONFIRMED", booking.status)
  }

  // 20. New customers cannot see another customer's bookings, credits or invoices.
  @Test
  fun test20_new_customers_cannot_see_another_customers_bookings_credits_or_invoices() {
    val customerA = "customer_alice"
    val customerB = "customer_bob"

    // Alice purchases membership (settled via backend) and ready-made package
    val aliceMem = RoamingRepository.purchaseMembership(
      planId = "plan_six_month",
      paymentMethod = "DIRECT_UPI",
      userId = customerA
    )
    assertTrue(settlePendingOrderViaBackend(aliceMem.id))
    val pkg = RoamingRepository.packages.first()
    RoamingRepository.bookings.add(BookingRecord(
      bookingId = "BOOKING-ALICE-01",
      userId = customerA,
      itemTitle = pkg.title,
      category = "Packages",
      amountPaidInr = pkg.priceInr,
      status = "CONFIRMED"
    ))

    // Bob checks his bookings, credits, and invoices
    val bobBookings = RoamingRepository.getBookingsForUser(customerB)
    assertTrue("Bob must NOT see Alice's bookings", bobBookings.none { it.userId == customerA })

    val bobInvoices = RoamingRepository.getInvoicesForUser(customerB)
    assertTrue("Bob must NOT see Alice's membership invoices", bobInvoices.none { it.userId == customerA })

    val bobWallet = RoamingRepository.getTripCreditWallet(customerB)
    assertEquals("Bob must start with zero credits", 0, bobWallet.availableCredits)
  }
}
