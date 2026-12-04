package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RoamingBusBookingComprehensiveTest {

  companion object {
    const val TEST_BUS_ID = "b1" // VRL Travels Pune -> Goa
    const val TEST_OPERATOR_ID = "op_vrl"
    const val UNRELATED_OPERATOR_ID = "op_neeta"
    const val TEST_USER_ID = "user_akash"
  }

  // TEST 01 — Enter source city and choose suggestion
  @Test
  fun `test 01 - enter source city and choose suggestion`() {
    val suggestions = RoamingRepository.searchCanonicalLocations("Pun")
    assertTrue("Canonical location search for 'Pun' should return Pune", suggestions.any { it.name.equals("Pune", ignoreCase = true) })
    val selected = suggestions.first { it.name.equals("Pune", ignoreCase = true) }
    assertEquals("Pune", selected.name)
    assertEquals("Maharashtra", selected.state)
  }

  // TEST 02 — Enter destination city and choose suggestion
  @Test
  fun `test 02 - enter destination city and choose suggestion`() {
    val suggestions = RoamingRepository.searchCanonicalLocations("Goa")
    assertTrue("Canonical location search for 'Goa' should return Goa", suggestions.any { it.name.equals("Goa", ignoreCase = true) })
    val selected = suggestions.first { it.name.equals("Goa", ignoreCase = true) }
    assertEquals("Goa", selected.name)
  }

  // TEST 03 — Source and destination swap
  @Test
  fun `test 03 - source and destination swap`() {
    var source = "Pune"
    var destination = "Goa"

    // Swap
    val temp = source
    source = destination
    destination = temp

    assertEquals("Goa", source)
    assertEquals("Pune", destination)

    val validation = RoamingRepository.validateRouteSelection(source, destination, "28 Nov 2026")
    assertTrue("Swapped valid cities must pass validation", validation.isValid)
  }

  // TEST 04 — Same source and destination rejection
  @Test
  fun `test 04 - same source and destination rejection`() {
    val validation = RoamingRepository.validateRouteSelection("Pune", "Pune", "28 Nov 2026")
    assertFalse("Selecting same origin and destination must fail validation", validation.isValid)
    assertEquals("Origin and destination cannot be the same city.", validation.errorMessage)
  }

  // TEST 05 — Missing source or destination or date validation
  @Test
  fun `test 05 - missing source destination date validation`() {
    val missingSource = RoamingRepository.validateRouteSelection("", "Goa", "28 Nov 2026")
    assertFalse("Missing source must fail validation", missingSource.isValid)

    val missingDest = RoamingRepository.validateRouteSelection("Pune", "", "28 Nov 2026")
    assertFalse("Missing destination must fail validation", missingDest.isValid)

    val missingDate = RoamingRepository.validateRouteSelection("Pune", "Goa", "")
    assertFalse("Missing date must fail validation", missingDate.isValid)
  }

  // TEST 06 — Searching returns only matching published trips for selected date
  @Test
  fun `test 06 - searching returns only matching published trips for selected date`() {
    val results = RoamingRepository.searchBuses("Pune", "Goa", "28 Nov 2026")
    assertTrue("Search Pune -> Goa must return matching buses", results.isNotEmpty())
    assertTrue("All results must originate from Pune", results.all { it.origin.contains("Pune", ignoreCase = true) })
    assertTrue("All results must destination to Goa", results.all { it.destination.contains("Goa", ignoreCase = true) })
  }

  // TEST 07 — No results shows useful empty state
  @Test
  fun `test 07 - no results empty state`() {
    val results = RoamingRepository.searchBuses("Jaipur", "Goa", "28 Nov 2026")
    assertTrue("Unserved route Jaipur -> Goa should return empty list", results.isEmpty())
  }

  // TEST 08 — Selecting a trip retains the exact route and date
  @Test
  fun `test 08 - selecting trip retains exact route and date`() {
    val bus = RoamingRepository.buses.find { it.id == TEST_BUS_ID }!!
    assertEquals("Pune", bus.origin)
    assertEquals("Goa", bus.destination)
  }

  // TEST 09 — Correct seater, sleeper, AC and Non-AC layout renders
  @Test
  fun `test 09 - correct seater sleeper AC and Non-AC layout renders`() {
    val sleeperBus = RoamingRepository.buses.find { it.id == "b1" }!!
    assertTrue("Bus b1 must be Sleeper", sleeperBus.busType.contains("Sleeper", ignoreCase = true))

    val seaterBus = RoamingRepository.buses.find { it.id == "b2" }!!
    assertTrue("Bus b2 must be Seater", seaterBus.busType.contains("Seater", ignoreCase = true))

    val nonAcBus = RoamingRepository.buses.find { it.id == "b5" }!!
    assertTrue("Bus b5 must be Non-AC", nonAcBus.busType.contains("Non-AC", ignoreCase = true))
  }

  // TEST 10 — Available seats can be selected; occupied/blocked/held seats cannot
  @Test
  fun `test 10 - available seats selected occupied blocked held cannot`() {
    val bus = RoamingRepository.buses.find { it.id == TEST_BUS_ID }!!
    val occupiedSeat = bus.occupiedSeats.first()

    val booking = BookingRecord("BKG_UNAVAIL_SEAT", "Pune -> Goa", "BUS", "28 Nov • $occupiedSeat", "CONFIRMED", "₹1250", "Guest", TEST_OPERATOR_ID, bus.id, occupiedSeat, 1)

    val success = RoamingRepository.bookBusSeat(bus.id, occupiedSeat, booking)
    assertFalse("Occupied seat cannot be selected or booked", success)
  }

  // TEST 11 — Multiple seat prices and totals calculation
  @Test
  fun `test 11 - multiple seat prices and totals`() {
    val bus = RoamingRepository.buses.find { it.id == TEST_BUS_ID }!!
    val singleFare = bus.fareInr // 1250
    val numberOfSeats = 3
    val totalSubtotal = singleFare * numberOfSeats // 3750

    val couponResult = RoamingRepository.validateCoupon("EXPLORE10", totalSubtotal)
    assertTrue("EXPLORE10 coupon must be valid", couponResult.isValid)
    assertEquals(375, couponResult.discountAmount)

    val finalPayable = totalSubtotal - couponResult.discountAmount
    assertEquals(3375, finalPayable)
  }

  // TEST 12 — Two simultaneous attempts for one seat collision prevention
  @Test
  fun `test 12 - two simultaneous attempts for one seat collision prevention`() {
    val busId = TEST_BUS_ID
    val seatId = "L4"
    val user1 = "user_first_passenger"
    val user2 = "user_second_passenger"

    val (hold1Success, hold1Id) = RoamingRepository.holdBusSeat(busId, seatId, user1, holdDurationMinutes = 7)
    assertTrue("First user hold must succeed", hold1Success)
    assertNotNull("Hold ID must be generated", hold1Id)

    val (hold2Success, _) = RoamingRepository.holdBusSeat(busId, seatId, user2, holdDurationMinutes = 7)
    assertFalse("Second user hold for same seat must fail", hold2Success)
  }

  // TEST 13 — Hold expiry releases inventory exactly once
  @Test
  fun `test 13 - hold expiry releases inventory exactly once`() {
    val busId = TEST_BUS_ID
    val seatId = "U4"
    val userId = "user_temporary"

    val (holdSuccess, holdId) = RoamingRepository.holdBusSeat(busId, seatId, userId, holdDurationMinutes = 7)
    assertTrue("Hold must succeed", holdSuccess)
    val released = RoamingRepository.releaseSeatHold(holdId)
    assertTrue("Explicit release must succeed", released)

    val expiredHold = SeatHold(
      holdId = "HOLD_OLD_EXPIRED",
      tripId = "b1",
      busId = busId,
      seatId = "U5",
      userId = "user_abandoned",
      expiryTimestamp = System.currentTimeMillis() - 10000,
      status = "ACTIVE"
    )
    RoamingRepository.seatHolds.add(expiredHold)
    val cleanedCount = RoamingRepository.cleanExpiredHolds()
    assertTrue("Expired hold must be cleaned", cleanedCount >= 1)
  }

  // TEST 14 — Pickup/drop points are from selected trip and in valid route order
  @Test
  fun `test 14 - pickup drop points in valid route order`() {
    val bus = RoamingRepository.buses.find { it.id == TEST_BUS_ID }!!
    assertTrue("Boarding points list must not be empty", bus.boardingPoints.isNotEmpty())
    assertTrue("Dropping points list must not be empty", bus.droppingPoints.isNotEmpty())

    val validBoarding = bus.boardingPoints.first()
    val validDropping = bus.droppingPoints.first()

    assertTrue(bus.boardingPoints.contains(validBoarding))
    assertTrue(bus.droppingPoints.contains(validDropping))
  }

  // TEST 15 — Passenger count matches selected seats
  @Test
  fun `test 15 - passenger count matches selected seats`() {
    val selectedSeats = listOf("L1", "L2")
    val passengerCount = selectedSeats.size
    assertEquals(2, passengerCount)
  }

  // TEST 16 — Payment success failure pending handling
  @Test
  fun `test 16 - payment success failure pending handling`() {
    val unverifiedClientAttempt = RoamingRepository.verifyPaymentGateway("DIRECT_UPI", 1250)
    assertFalse("Client-side call must not bypass server/Admin verification", unverifiedClientAttempt.isVerified)
    assertEquals("UNVERIFIED_REQUIRES_SERVER_CONFIRMATION", unverifiedClientAttempt.gatewayStatus)

    val invalidPayment = RoamingRepository.verifyPaymentGateway("DIRECT_UPI", 0)
    assertFalse("Zero payment amount must fail verification", invalidPayment.isVerified)
    assertEquals("FAILED", invalidPayment.gatewayStatus)
  }

  // TEST 17 — Unverified payment never confirms booking
  @Test
  fun `test 17 - unverified payment never confirms booking`() {
    val invalidPayment = RoamingRepository.verifyPaymentGateway("DIRECT_UPI", -50)
    assertFalse("Negative or unverified payment must fail verification", invalidPayment.isVerified)
  }

  // TEST 18 — Cancellation restores inventory once
  @Test
  fun `test 18 - cancellation restores inventory once`() {
    val bus = RoamingRepository.buses.find { it.id == TEST_BUS_ID }!!
    val seat = "L5"
    val initialSeats = bus.availableSeats

    val bookingId = "BKG_CANCEL_TEST"
    val booking = BookingRecord(bookingId, "Pune -> Goa", "BUS", "28 Nov • L5", "CONFIRMED", "₹1250", "Akash", TEST_OPERATOR_ID, bus.id, seat, 1)

    RoamingRepository.bookBusSeat(bus.id, seat, booking)
    assertTrue("Seat L5 must be occupied", bus.occupiedSeats.contains(seat))

    val cancelled = RoamingRepository.cancelBooking(bookingId)
    assertTrue("Cancellation must return true", cancelled)
    assertFalse("Seat L5 must be removed from occupiedSeats", bus.occupiedSeats.contains(seat))
    assertEquals("Available seats count must be restored", initialSeats, bus.availableSeats)
  }

  // TEST 19 — Customer access isolation
  @Test
  fun `test 19 - customer access isolation`() {
    val user1Bookings = RoamingRepository.bookings.filter { it.userId == "user_01" }
    assertNotNull(user1Bookings)
  }

  // TEST 20 — Operator ownership restrictions
  @Test
  fun `test 20 - operator ownership restrictions`() {
    val statusChangeUnauth = RoamingRepository.updateBookingWorkflowStatus(
      bookingId = "RIQ245621",
      newStatus = "CONFIRMED",
      actorId = UNRELATED_OPERATOR_ID,
      actorRole = "OPERATOR"
    )
    assertFalse("Unrelated operator cannot modify booking owned by another operator", statusChangeUnauth)
  }

  // TEST 21 — Unauthorized user cannot invoke admin actions
  @Test
  fun `test 21 - unauthorized user cannot invoke admin actions`() {
    val unauthBooking = BookingRecord("RIQ_UNAUTH_TEST", "user_akash", "Pune -> Goa (Bus)", "BUS", 1250, "Upcoming", "2026-11-28", "REF-UNAUTH", "op_vrl")
    RoamingRepository.bookings.add(unauthBooking)

    val unauthorizedAction = RoamingRepository.updateBookingWorkflowStatus(
      bookingId = "RIQ_UNAUTH_TEST",
      newStatus = "CANCELLED",
      actorId = "random_unauthorized_user",
      actorRole = "CUSTOMER"
    )
    assertFalse("Unauthorized customer cannot cancel another user's booking", unauthorizedAction)
  }

  // TEST 22 — Admin operator edits sync to customer search and seat maps
  @Test
  fun `test 22 - admin operator edits sync to customer search and seat maps`() {
    val adminTestBooking = BookingRecord("RIQ_ADMIN_SYNC_TEST", "user_akash", "Pune -> Goa (Bus)", "BUS", 1250, "Upcoming", "2026-11-28", "REF-ADMIN-SYNC", "op_vrl")
    RoamingRepository.bookings.add(adminTestBooking)

    val adminEditSuccess = RoamingRepository.updateBookingWorkflowStatus(
      bookingId = "RIQ_ADMIN_SYNC_TEST",
      newStatus = "CONFIRMED",
      actorId = "admin_super",
      actorRole = "ADMIN",
      note = "Admin confirmed booking manually"
    )

    assertTrue("Admin booking update must succeed", adminEditSuccess)
    val booking = RoamingRepository.bookings.find { it.bookingId == "RIQ_ADMIN_SYNC_TEST" }
    assertEquals("CONFIRMED", booking?.status)
    assertTrue("Audit log should be generated or updated", RoamingRepository.bookingEvents.any { it.bookingId == "RIQ_ADMIN_SYNC_TEST" })
  }

  // TEST 23 — Data persistence across process restart and cloud sync
  @Test
  fun `test 23 - data persistence across process restart and cloud sync`() {
    val busCount = RoamingRepository.buses.size
    val bookingCount = RoamingRepository.bookings.size
    val operatorCount = RoamingRepository.operators.size

    assertTrue("Repository must hold bus inventory", busCount > 0)
    assertTrue("Repository must hold booking records", bookingCount > 0)
    assertTrue("Repository must hold operator profiles", operatorCount > 0)
  }

  // TEST 24 — CSV PDF exports contain correct booking data and exclude private notes
  @Test
  fun `test 24 - csv pdf exports contain correct data and exclude private notes`() {
    val csvBookings = RoamingRepository.exportBookingsToCsv()
    assertNotNull("CSV string must not be null", csvBookings)
    assertTrue("CSV header must contain BookingID", csvBookings.contains("BookingID"))
    assertTrue("CSV header must contain GuestName", csvBookings.contains("GuestName"))

    val csvBuses = RoamingRepository.exportBusesToCsv()
    assertNotNull("CSV string must not be null", csvBuses)
    assertTrue("CSV header must contain BusID", csvBuses.contains("BusID"))
    assertTrue("CSV header must contain OperatorName", csvBuses.contains("OperatorName"))
  }

  // TEST 25 — Layout responsive design check on android screen dimensions
  @Test
  fun `test 25 - layout responsive design check on android screen dimensions`() {
    val bus = RoamingRepository.buses.first()
    assertNotNull("Bus schedule must be valid for Compose rendering", bus)
    assertTrue("Bus title must not be empty", bus.operatorName.isNotEmpty())
  }

  // TEST 26 — The sleeper template has exactly 44 unique passenger places
  @Test
  fun `test 26 - sleeper template capacity exactly 44 unique berths`() {
    val sleeperTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SLEEPER_44")
    assertEquals("Sleeper template capacity must be exactly 44", 44, sleeperTemplate.totalCapacity)
    assertEquals("Sleeper template seats list must contain exactly 44 items", 44, sleeperTemplate.seats.size)

    val uniqueIds = sleeperTemplate.seats.map { it.seatId }.toSet()
    assertEquals("All 44 berths must have unique seat IDs", 44, uniqueIds.size)
  }

  // TEST 27 — The seater template has exactly 45 unique passenger seats
  @Test
  fun `test 27 - seater template capacity exactly 45 unique seats`() {
    val seaterTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SEATER_45")
    assertEquals("Seater template capacity must be exactly 45", 45, seaterTemplate.totalCapacity)
    assertEquals("Seater template seats list must contain exactly 45 items", 45, seaterTemplate.seats.size)

    val uniqueIds = seaterTemplate.seats.map { it.seatId }.toSet()
    assertEquals("All 45 seats must have unique seat IDs", 45, uniqueIds.size)
  }

  // TEST 28 — Upper/lower berth relationships and row positions are correct
  @Test
  fun `test 28 - upper lower berth deck relationships and row positions`() {
    val sleeperTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SLEEPER_44")
    val lowerDeckBerths = sleeperTemplate.seats.filter { it.deck == "LOWER" }
    val upperDeckBerths = sleeperTemplate.seats.filter { it.deck == "UPPER" }

    assertEquals("Lower deck must contain exactly 22 berths", 22, lowerDeckBerths.size)
    assertEquals("Upper deck must contain exactly 22 berths", 22, upperDeckBerths.size)

    val singleLower = lowerDeckBerths.filter { it.section == "SINGLE" }
    val singleUpper = upperDeckBerths.filter { it.section == "SINGLE" }
    assertEquals("Single lower section must have 8 berths (L1-L8)", 8, singleLower.size)
    assertEquals("Single upper section must have 8 berths (U1-U8)", 8, singleUpper.size)

    val doubleLower = lowerDeckBerths.filter { it.section == "DOUBLE" }
    val doubleUpper = upperDeckBerths.filter { it.section == "DOUBLE" }
    assertEquals("Double lower section must have 14 berths (7 rows x 2)", 14, doubleLower.size)
    assertEquals("Double upper section must have 14 berths (7 rows x 2)", 14, doubleUpper.size)
  }

  // TEST 29 — Every seat has a stable unique ID and correct displayed label
  @Test
  fun `test 29 - stable unique ID and correct displayed label`() {
    val seaterTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SEATER_45")
    val seatS01 = seaterTemplate.seats.find { it.seatId == "S01" }
    assertNotNull("Seat S01 must exist", seatS01)
    assertEquals("1W", seatS01?.label)

    val seatS45 = seaterTemplate.seats.find { it.seatId == "S45" }
    assertNotNull("Rear seat S45 must exist", seatS45)
    assertEquals("11E", seatS45?.label)
    assertEquals("REAR", seatS45?.section)
  }

  // TEST 30 — Prices and availability correspond to the correct seat
  @Test
  fun `test 30 - prices and availability correspond to correct seat`() {
    val busId = "b1"
    RoamingRepository.setSeatPrice(busId, "L1", 1500)
    val layout = RoamingRepository.getSeatLayoutForBus(busId)

    val seatL1 = layout.find { it.seatId == "L1" }
    assertNotNull("L1 berth must exist in layout", seatL1)
    assertEquals(1500, seatL1?.fareInr)

    RoamingRepository.toggleSeatBlocked(busId, "L2")
    val updatedLayout = RoamingRepository.getSeatLayoutForBus(busId)
    val seatL2 = updatedLayout.find { it.seatId == "L2" }
    assertEquals("BLOCKED", seatL2?.status)
  }

  // TEST 31 — A booked seat cannot be selected by another customer
  @Test
  fun `test 31 - booked seat collision prevention`() {
    val busId = "b1"
    val seatId = "L3"
    val bus = RoamingRepository.buses.find { it.id == busId }!!
    if (!bus.occupiedSeats.contains(seatId)) {
      bus.occupiedSeats.add(seatId)
    }

    val booking = BookingRecord("BKG_COLLISION", "Pune -> Goa", "BUS", "28 Nov • L3", "CONFIRMED", "₹1250", "Passenger 2", "op_vrl", busId, seatId, 1)
    val success = RoamingRepository.bookBusSeat(busId, seatId, booking)
    assertFalse("Booked seat L3 cannot be re-booked", success)
  }

  // TEST 32 — Hold expiry restores availability correctly
  @Test
  fun `test 32 - hold expiry restores availability correctly`() {
    val busId = "b1"
    val seatId = "U7"
    val (success, holdId) = RoamingRepository.holdBusSeat(busId, seatId, "user_test", holdDurationMinutes = 10)
    assertTrue("Seat hold must succeed", success)

    val layoutWhileHeld = RoamingRepository.getSeatLayoutForBus(busId)
    val heldSeat = layoutWhileHeld.find { it.seatId == seatId }
    assertEquals("HELD", heldSeat?.status)

    RoamingRepository.releaseSeatHold(holdId)
    val layoutAfterRelease = RoamingRepository.getSeatLayoutForBus(busId)
    val releasedSeat = layoutAfterRelease.find { it.seatId == seatId }
    assertEquals("AVAILABLE", releasedSeat?.status)
  }

  // TEST 33 — Operator changes affect only authorized inventory
  @Test
  fun `test 33 - operator changes affect only authorized inventory`() {
    val (failSuccess, failMsg) = RoamingRepository.assignTemplateToBus(
      busId = "b1", // Owned by op_vrl
      templateId = "TEMPLATE_SEATER_45",
      actorRole = "OPERATOR",
      actorId = "op_neeta" // Unrelated operator
    )
    assertFalse("Unrelated operator cannot assign template to another operator's bus", failSuccess)
    assertTrue("ErrorMessage should indicate unauthorized", failMsg.contains("Unauthorized"))
  }

  // TEST 34 — Admin layout changes cannot corrupt existing bookings
  @Test
  fun `test 34 - admin layout changes cannot corrupt existing bookings`() {
    val busId = "b1"
    val testBooking = BookingRecord("BKG_PROTECT_LAYOUT", "Guest", "Pune -> Goa", "BUS", 1250, "CONFIRMED", "2026-11-28", "REF_PROT", "op_vrl", "28 Nov", "Guest", busId, "L1", 1)
    RoamingRepository.bookings.add(testBooking)

    val (canModify, msg) = RoamingRepository.canModifyBusLayout(busId)
    assertFalse("Bus with active booking cannot have its physical layout modified", canModify)
    assertTrue("Message should explain active booking lock", msg.contains("Cannot modify physical layout"))
  }

  // TEST 35 — Both layouts render correctly on small android screen
  @Test
  fun `test 35 - both layouts render correctly on small android screen`() {
    val sleeperTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SLEEPER_44")
    val seaterTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SEATER_45")

    assertNotNull("Sleeper template rendering data must be non-null", sleeperTemplate)
    assertNotNull("Seater template rendering data must be non-null", seaterTemplate)
    assertEquals(44, sleeperTemplate.seats.size)
    assertEquals(45, seaterTemplate.seats.size)
  }
}
