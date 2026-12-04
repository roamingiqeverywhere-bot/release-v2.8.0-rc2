package com.example

import com.example.data.BookingRecord
import com.example.data.CustomTripRequest
import com.example.data.RoamingRepository
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MyTripsBookingFlowTest {

  @Before
  fun setUp() {
    RoamingRepository.logout()
  }

  @Test
  fun test1_busBookingAppearsInAllAndBuses() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "BUS-TEST-${System.currentTimeMillis()}"
    val busBooking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "Pune -> Goa Sleeper Bus",
      category = "BUS",
      amountPaidInr = 1200,
      status = "PENDING_OPERATOR_CONFIRMATION",
      date = "2026-11-28",
      referenceNumber = bookingRef,
      operatorId = "op_vrl",
      datesSubtitle = "28 Nov • Seat 14A",
      guestName = "Akash Wanve"
    )

    RoamingRepository.addBooking(busBooking)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    assertTrue("Bus booking must appear in My Trips", userBookings.any { it.bookingId == bookingRef })

    val busFiltered = userBookings.filter { it.category.equals("BUS", ignoreCase = true) }
    assertTrue("Bus booking must appear in Buses category filter", busFiltered.any { it.bookingId == bookingRef })
  }

  @Test
  fun test2_stayBookingAppearsInAllAndStays() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "HTL-TEST-${System.currentTimeMillis()}"
    val stayBooking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "The Beach House Resort (Deluxe Sea View)",
      category = "STAY",
      amountPaidInr = 4999,
      status = "CONFIRMED",
      date = "2026-11-28 to 2026-11-30",
      referenceNumber = bookingRef,
      operatorId = "op_beachhouse",
      datesSubtitle = "28-30 Nov • 2 Guests",
      guestName = "Akash Wanve"
    )

    RoamingRepository.addBooking(stayBooking)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    assertTrue("Stay booking must appear in My Trips All", userBookings.any { it.bookingId == bookingRef })

    val stayFiltered = userBookings.filter { it.category.equals("STAY", ignoreCase = true) }
    assertTrue("Stay booking must appear in Stays category filter", stayFiltered.any { it.bookingId == bookingRef })
  }

  @Test
  fun test3_packageBookingAppearsInAllAndPackages() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val packageBooking = RoamingRepository.bookReadyMadePackage(
      packageId = "pkg_goa_group",
      travelDate = "2026-12-05",
      adultsCount = 2,
      childrenCount = 0,
      paymentMethod = "DIRECT_UPI"
    )

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    assertTrue("Package booking must appear in My Trips All", userBookings.any { it.bookingId == packageBooking.bookingId })

    val packageFiltered = userBookings.filter { it.category.equals("PACKAGE", ignoreCase = true) }
    assertTrue("Package booking must appear in Packages category filter", packageFiltered.any { it.bookingId == packageBooking.bookingId })
  }

  @Test
  fun test4_customTripRequestAppearsInAll() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val reqNum = "CTR-${(1000..9999).random()}"
    val request = CustomTripRequest(
      id = "req_${System.currentTimeMillis()}",
      requestNumber = reqNum,
      destination = "Manali",
      startDate = "2026-12-10",
      durationDays = 5,
      travellersCount = 2,
      budgetInr = 25000,
      notes = "Honeymoon special with snowfall views"
    )

    RoamingRepository.submitCustomTripRequest(request)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    assertTrue("Custom trip request must appear in My Trips All", userBookings.any { it.bookingId == reqNum || it.referenceNumber == reqNum })
  }

  @Test
  fun test5_pendingOperatorConfirmationRemainsVisible() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "OP-PENDING-${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "Neeta Travels Sleeper",
      category = "BUS",
      amountPaidInr = 950,
      status = "PENDING_OPERATOR_CONFIRMATION",
      referenceNumber = bookingRef
    )
    RoamingRepository.addBooking(booking)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    val found = userBookings.find { it.bookingId == bookingRef }
    assertNotNull("Pending operator booking must be visible", found)
    assertEquals("PENDING_OPERATOR_CONFIRMATION", found?.status)
  }

  @Test
  fun test6_pendingAdminApprovalRemainsVisible() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "ADM-PENDING-${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "Custom Ladakh Expedition",
      category = "CUSTOM_TRIP",
      amountPaidInr = 45000,
      status = "PENDING_ADMIN_REVIEW",
      referenceNumber = bookingRef
    )
    RoamingRepository.addBooking(booking)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    val found = userBookings.find { it.bookingId == bookingRef }
    assertNotNull("Pending admin approval booking must be visible", found)
    assertEquals("PENDING_ADMIN_REVIEW", found?.status)
  }

  @Test
  fun test7_paymentVerificationPendingRemainsVisible() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "UPI-PENDING-${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "Konkan Heritage Stay",
      category = "STAY",
      amountPaidInr = 3200,
      status = "AWAITING_UPI_VERIFICATION",
      referenceNumber = bookingRef
    )
    RoamingRepository.addBooking(booking)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    val found = userBookings.find { it.bookingId == bookingRef }
    assertNotNull("Payment verification pending booking must be visible", found)
    assertEquals("AWAITING_UPI_VERIFICATION", found?.status)
  }

  @Test
  fun test8_adminConfirmsBookingUpdatesCardStatus() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "ADM-CONF-${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "Kerala Backwaters Villa",
      category = "STAY",
      amountPaidInr = 8500,
      status = "REQUESTED",
      referenceNumber = bookingRef
    )
    RoamingRepository.addBooking(booking)

    // Admin updates workflow status
    val updated = RoamingRepository.updateBookingWorkflowStatus(bookingRef, "CONFIRMED", "admin_01", "ADMIN", "Approved by admin")
    assertTrue("Admin workflow status update must succeed", updated)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    val found = userBookings.find { it.bookingId == bookingRef }
    assertNotNull(found)
    assertEquals("CONFIRMED", found?.status)
  }

  @Test
  fun test9_operatorUpdatesBookingStatusReflectsToCustomer() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val bookingRef = "OP-UPD-${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = userId,
      itemTitle = "Beachside Resort Villa",
      category = "STAY",
      amountPaidInr = 12000,
      status = "AWAITING_CONFIRMATION",
      operatorId = "op_beachhouse",
      referenceNumber = bookingRef
    )
    RoamingRepository.addBooking(booking)

    // Operator confirms
    val updated = RoamingRepository.updateBookingWorkflowStatus(bookingRef, "CONFIRMED", "op_beachhouse", "OPERATOR", "Rooms assigned")
    assertTrue("Operator workflow status update must succeed", updated)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    val found = userBookings.find { it.bookingId == bookingRef }
    assertNotNull(found)
    assertEquals("CONFIRMED", found?.status)
  }

  @Test
  fun test10_logoutAndLoginPreservesBookingHistory() {
    val testEmail = "testuser_${System.currentTimeMillis()}@example.com"
    val user1Id = "uid_persist_${System.currentTimeMillis()}"
    RoamingRepository.setAuthenticatedTestSession(user1Id, testEmail, "Test Customer")

    val bookingRef = "PERSIST-${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = user1Id,
      itemTitle = "Goa Adventure Package",
      category = "PACKAGE",
      amountPaidInr = 15000,
      status = "CONFIRMED",
      referenceNumber = bookingRef
    )
    RoamingRepository.addBooking(booking)

    // Step 2: Logout
    RoamingRepository.logout()
    assertNull("Session user must be null after logout", RoamingRepository.currentSessionUser)

    // Step 3: Login again
    RoamingRepository.setAuthenticatedTestSession(user1Id, testEmail, "Test Customer")
    val user1LoggedIn = RoamingRepository.currentSessionUser?.userId ?: ""
    assertEquals(user1Id, user1LoggedIn)

    val userBookings = RoamingRepository.getBookingsForUser(user1LoggedIn)
    assertTrue("Booking history must be preserved after login", userBookings.any { it.bookingId == bookingRef })
  }

  @Test
  fun test11_customerA_cannotSeeCustomerB_bookings() {
    val emailA = "customer_a_${System.currentTimeMillis()}@example.com"
    val userAId = "uid_customer_a_${System.currentTimeMillis()}"
    RoamingRepository.setAuthenticatedTestSession(userAId, emailA, "Customer A")

    val bookingRefA = "BOOK-A-${System.currentTimeMillis()}"
    RoamingRepository.addBooking(
      BookingRecord(
        bookingId = bookingRefA,
        userId = userAId,
        itemTitle = "Customer A Private Resort",
        category = "STAY",
        amountPaidInr = 5000,
        status = "CONFIRMED",
        referenceNumber = bookingRefA
      )
    )

    val emailB = "customer_b_${System.currentTimeMillis()}@example.com"
    val userBId = "uid_customer_b_${System.currentTimeMillis()}"
    RoamingRepository.setAuthenticatedTestSession(userBId, emailB, "Customer B")

    val bookingRefB = "BOOK-B-${System.currentTimeMillis()}"
    RoamingRepository.addBooking(
      BookingRecord(
        bookingId = bookingRefB,
        userId = userBId,
        itemTitle = "Customer B Luxury Cab",
        category = "BUS",
        amountPaidInr = 2500,
        status = "CONFIRMED",
        referenceNumber = bookingRefB
      )
    )

    // Query for Customer B
    val bookingsB = RoamingRepository.getBookingsForUser(userBId)
    assertTrue("Customer B sees B's booking", bookingsB.any { it.bookingId == bookingRefB })
    assertFalse("Customer B CANNOT see Customer A's booking", bookingsB.any { it.bookingId == bookingRefA })

    // Query for Customer A
    RoamingRepository.setAuthenticatedTestSession(userAId, emailA, "Customer A")
    val bookingsA = RoamingRepository.getBookingsForUser(userAId)
    assertTrue("Customer A sees A's booking", bookingsA.any { it.bookingId == bookingRefA })
    assertFalse("Customer A CANNOT see Customer B's booking", bookingsA.any { it.bookingId == bookingRefB })
  }

  @Test
  fun test12_deduplicationAndErrorHandlingState() {
    RoamingRepository.setAuthenticatedTestSession("user_akash", "akash@roamingiq.in", "Akash Wanve")
    val userId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"

    val dupRef = "DUP-TEST-1001"
    val b1 = BookingRecord(bookingId = dupRef, userId = userId, itemTitle = "Original Item", category = "BUS", amountPaidInr = 1000, status = "REQUESTED", referenceNumber = dupRef)
    val b2 = BookingRecord(bookingId = dupRef, userId = userId, itemTitle = "Updated Item", category = "BUS", amountPaidInr = 1200, status = "CONFIRMED", referenceNumber = dupRef)

    RoamingRepository.addBooking(b1)
    RoamingRepository.addBooking(b2)

    val userBookings = RoamingRepository.getBookingsForUser(userId)
    val dupMatches = userBookings.filter { it.bookingId == dupRef }
    assertEquals("Duplicate bookings must be deduplicated to 1 record", 1, dupMatches.size)
    assertEquals("Updated item content must be present", "Updated Item", dupMatches.first().itemTitle)
    assertEquals("Updated item status must be present", "CONFIRMED", dupMatches.first().status)
  }
}
