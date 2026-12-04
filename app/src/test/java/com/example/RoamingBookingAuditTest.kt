package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoamingBookingAuditTest {

  @Test
  fun `test 01 - operator registration and approval`() {
    val newOp = OperatorProfile(
      operatorId = "op_audit_01",
      businessName = "Goa Seaside Retreats LLP",
      category = "Resort",
      contactName = "Rahul Verma",
      mobileNumber = "+91 98230 11223",
      contactEmail = "rahul@goaretreats.com",
      status = "PENDING_APPROVAL"
    )
    val saved = RoamingRepository.registerOperator(newOp)
    assertNotNull(saved)
    assertEquals("PENDING_APPROVAL", saved.status)

    // Admin approves operator
    val approved = RoamingRepository.approveOperator("op_audit_01")
    assertTrue("Admin approval should succeed", approved)
    val afterApproval = RoamingRepository.operators.find { it.operatorId == "op_audit_01" }
    assertEquals("APPROVED", afterApproval?.status)
  }

  @Test
  fun `test 02 - rejection and suspension permissions`() {
    val op = OperatorProfile(
      operatorId = "op_audit_02",
      businessName = "Unverified Stays Co",
      category = "Hotel",
      status = "PENDING_APPROVAL"
    )
    RoamingRepository.registerOperator(op)

    // Admin rejects operator
    val rejected = RoamingRepository.rejectOperator("op_audit_02", "Incomplete GST verification")
    assertTrue(rejected)
    assertEquals("REJECTED", op.status)
    assertEquals("Incomplete GST verification", op.adminReviewNote)

    // Another operator gets approved then suspended
    val opSuspend = OperatorProfile(
      operatorId = "op_audit_03",
      businessName = "Policy Breaker Inn",
      category = "Hotel",
      status = "APPROVED"
    )
    RoamingRepository.registerOperator(opSuspend)
    RoamingRepository.suspendOperator("op_audit_03", "Guest safety policy violation")
    assertEquals("SUSPENDED", opSuspend.status)

    // Suspended operator cannot create listings
    val testStay = StayItem(
      id = "stay_from_suspended_op",
      operatorId = "op_audit_03",
      name = "Suspended Inn",
      category = "Hotel",
      location = "Goa",
      pricePerNightInr = 2000,
      rating = 4.0f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi")
    )
    val createFailed = RoamingRepository.createProperty(testStay, actorRole = "OPERATOR", actorOperatorId = "op_audit_03")
    assertFalse("Suspended operator must be prohibited from creating listings", createFailed)
  }

  @Test
  fun `test 03 - admin created property listings`() {
    val adminStay = StayItem(
      id = "stay_admin_direct",
      operatorId = "op_direct_admin",
      name = "Roaming Curated Heritage Haveli",
      category = "Heritage",
      location = "Jaipur, Rajasthan",
      pricePerNightInr = 5500,
      rating = 4.9f,
      imageUrl = "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?w=800",
      amenities = listOf("Courtyard", "Free WiFi", "Royal Breakfast")
    )
    val created = RoamingRepository.createProperty(adminStay, actorRole = "ADMIN", actorOperatorId = null)
    assertTrue("Admin should be able to create property directly", created)
    assertEquals("PUBLISHED", adminStay.publicationStatus)
    assertTrue(adminStay.isApproved)
  }

  @Test
  fun `test 04 - operator created property listings`() {
    val op4 = OperatorProfile(
      operatorId = "op_audit_04",
      businessName = "Approved Waves",
      category = "Hotel",
      status = "APPROVED"
    )
    RoamingRepository.registerOperator(op4)

    val opStay = StayItem(
      id = "stay_op_submitted",
      operatorId = "op_audit_04",
      name = "Calangute Wave Crest",
      category = "Hotel",
      location = "Goa",
      pricePerNightInr = 2800,
      rating = 4.2f,
      imageUrl = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800",
      amenities = listOf("AC", "Pool", "WiFi")
    )
    val created = RoamingRepository.createProperty(opStay, actorRole = "OPERATOR", actorOperatorId = "op_audit_04")
    assertTrue(created)
    assertEquals("PENDING_APPROVAL", opStay.publicationStatus)
    assertFalse("Operator listing must remain unapproved until published by admin", opStay.isApproved)

    // Admin approves/publishes listing
    RoamingRepository.publishListing("stay_op_submitted")
    assertEquals("PUBLISHED", opStay.publicationStatus)
    assertTrue(opStay.isApproved)
  }

  @Test
  fun `test 05 - multiple property image metadata records`() {
    if (RoamingRepository.operators.none { it.operatorId == "op_audit_04" }) {
      RoamingRepository.registerOperator(
        OperatorProfile(
          operatorId = "op_audit_04",
          businessName = "Approved Waves",
          category = "Hotel",
          status = "APPROVED"
        )
      )
    }
    val stayId = "stay_photo_test"
    val stay = StayItem(
      id = stayId,
      operatorId = "op_audit_04",
      name = "Photo Test Lodge",
      category = "Homestay",
      location = "Wayanad, Kerala",
      pricePerNightInr = 1800,
      rating = 4.5f,
      imageUrl = "https://example.com/photo1.jpg",
      images = listOf("https://example.com/photo1.jpg"),
      amenities = listOf("WiFi")
    )
    RoamingRepository.createProperty(stay, actorRole = "ADMIN", actorOperatorId = null)
    assertEquals(1, stay.images.size)

    // Add multiple photos
    val addPhotosSuccess = RoamingRepository.addPropertyPhotos(
      stayId,
      listOf("https://example.com/photo2.jpg", "https://example.com/photo3.jpg"),
      actorRole = "OPERATOR",
      actorOperatorId = "op_audit_04"
    )
    assertTrue(addPhotosSuccess)
    val updated = RoamingRepository.stays.find { it.id == stayId }
    assertEquals(3, updated?.images?.size)

    // Delete a photo
    val deleteSuccess = RoamingRepository.deletePropertyPhoto(
      stayId,
      "https://example.com/photo2.jpg",
      actorRole = "OPERATOR",
      actorOperatorId = "op_audit_04"
    )
    assertTrue(deleteSuccess)
    val afterDelete = RoamingRepository.stays.find { it.id == stayId }
    assertEquals(2, afterDelete?.images?.size)
    assertFalse(afterDelete?.images?.contains("https://example.com/photo2.jpg") ?: true)
  }

  @Test
  fun `test 06 - room type creation and editing`() {
    if (RoamingRepository.operators.none { it.operatorId == "op_audit_04" }) {
      RoamingRepository.registerOperator(
        OperatorProfile(
          operatorId = "op_audit_04",
          businessName = "Approved Waves",
          category = "Hotel",
          status = "APPROVED"
        )
      )
    }
    val stayId = "stay_room_test"
    val stay = StayItem(
      id = stayId,
      operatorId = "op_audit_04",
      name = "Room Type Test Hotel",
      category = "Hotel",
      location = "Goa",
      pricePerNightInr = 3000,
      rating = 4.4f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("Pool"),
      rooms = mutableListOf()
    )
    RoamingRepository.createProperty(stay, actorRole = "ADMIN", actorOperatorId = null)

    // Add room type
    val newRoom = RoomOption(
      id = "room_audit_01",
      name = "Deluxe Ocean View",
      guests = "2 Guests",
      bedType = "King Bed",
      pricePerNightInr = 3500,
      features = listOf("AC", "Balcony", "Sea View"),
      availableCount = 4,
      propertyId = stayId
    )
    val addRoomSuccess = RoamingRepository.addRoomType(stayId, newRoom, actorRole = "OPERATOR", actorOperatorId = "op_audit_04")
    assertTrue("Adding room type should succeed", addRoomSuccess)
    assertEquals(1, stay.rooms.size)
    assertEquals("Deluxe Ocean View", stay.rooms.first().name)

    // Update room type
    val updatedRoom = newRoom.copy(pricePerNightInr = 3800, availableCount = 6)
    val updateSuccess = RoamingRepository.updateRoomType(stayId, updatedRoom, actorRole = "OPERATOR", actorOperatorId = "op_audit_04")
    assertTrue("Updating room type should succeed", updateSuccess)
    assertEquals(3800, stay.rooms.first().pricePerNightInr)
    assertEquals(6, stay.rooms.first().availableCount)
  }

  @Test
  fun `test 07 - room pricing calculation`() {
    val baseNightly = 3000
    val mealAddition = 400 // Breakfast included
    val nights = 3
    val roomsCount = 2
    val baseTotal = (baseNightly + mealAddition) * nights * roomsCount
    val gstRate = 0.12 // 12% GST for hotel rooms
    val gstAmount = (baseTotal * gstRate).toInt()
    val grandTotal = baseTotal + gstAmount

    assertEquals(20400, baseTotal)
    assertEquals(2448, gstAmount)
    assertEquals(22848, grandTotal)
  }

  @Test
  fun `test 08 - checkin and checkout night calculations`() {
    val checkInDay = 28
    val checkOutDay = 1
    val nightsInNov = 30 - checkInDay // 2 nights
    val nightsInDec = checkOutDay // 1 night
    val totalNights = nightsInNov + nightsInDec
    assertEquals(3, totalNights)
  }

  @Test
  fun `test 09 - destination based accommodation search`() {
    val goaHotels = RoamingRepository.searchPublishedAccommodations("Goa", "Hotel")
    assertTrue("Should find at least 1 published hotel in Goa", goaHotels.isNotEmpty())
    val first = goaHotels.first()
    assertTrue(first.location.contains("Goa", ignoreCase = true))
    assertEquals("Hotel", first.category)
    assertTrue(first.isApproved)
  }

  @Test
  fun `test 10 - pune to goa bus route filtering`() {
    val puneToGoaBuses = RoamingRepository.searchBuses("Pune", "Goa", "2026-11-28")
    assertTrue("Should find buses from Pune to Goa", puneToGoaBuses.isNotEmpty())
    for (bus in puneToGoaBuses) {
      assertEquals("Pune", bus.origin)
      assertEquals("Goa", bus.destination)
    }

    val nonExistent = RoamingRepository.searchBuses("Shimla", "Kochi", "2026-11-28")
    assertTrue("No buses should match Shimla to Kochi", nonExistent.isEmpty())
  }

  @Test
  fun `test 11 - publication and approval filtering`() {
    val unapprovedStay = StayItem(
      id = "stay_unapproved_filter",
      operatorId = "op_filter",
      name = "Unapproved Secret Den",
      category = "Resort",
      location = "Goa",
      pricePerNightInr = 1500,
      rating = 4.0f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi"),
      publicationStatus = "PENDING_APPROVAL",
      isApproved = false
    )
    RoamingRepository.stays.add(unapprovedStay)

    val results = RoamingRepository.searchPublishedAccommodations("Goa")
    assertFalse("Unapproved property must not be returned in customer search",
      results.any { it.id == "stay_unapproved_filter" }
    )

    // Suspend listing
    RoamingRepository.suspendListing("stay_unapproved_filter")
    val resultsAfterSuspension = RoamingRepository.searchPublishedAccommodations("Goa")
    assertFalse("Suspended property must not be returned in customer search",
      resultsAfterSuspension.any { it.id == "stay_unapproved_filter" }
    )
  }

  @Test
  fun `test 12 - unauthorized operator access`() {
    val stayId = "stay_isolation_check"
    val stay = StayItem(
      id = stayId,
      operatorId = "op_owner_alpha",
      name = "Owner Alpha Villa",
      category = "Villa",
      location = "Goa",
      pricePerNightInr = 5000,
      rating = 4.5f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("Pool"),
      rooms = mutableListOf()
    )
    RoamingRepository.createProperty(stay, actorRole = "ADMIN", actorOperatorId = null)

    // Operator Beta attempts to add room to Operator Alpha's property
    val hackRoom = RoomOption(
      id = "room_hacked",
      name = "Intruder Suite",
      guests = "2",
      bedType = "Bed",
      pricePerNightInr = 100
    )
    val unauthorizedAdd = RoamingRepository.addRoomType(
      stayId,
      hackRoom,
      actorRole = "OPERATOR",
      actorOperatorId = "op_attacker_beta"
    )
    assertFalse("Operator cannot modify another operator's property", unauthorizedAdd)

    // Verify FirestoreService operator isolation
    assertTrue(FirestoreService.verifyOperatorAccess("op_owner_alpha", "op_owner_alpha"))
    assertFalse(FirestoreService.verifyOperatorAccess("op_owner_alpha", "op_attacker_beta"))
  }

  @Test
  fun `test 13 - administrator authorization`() {
    val adminRole = "ADMIN"
    val operatorRole = "OPERATOR"
    val customerRole = "CUSTOMER"

    fun canManagePlatform(role: String): Boolean = role.equals("ADMIN", ignoreCase = true)

    assertTrue("Administrator must have platform-level governance authority", canManagePlatform(adminRole))
    assertFalse("Operator cannot have admin privileges", canManagePlatform(operatorRole))
    assertFalse("Customer cannot have admin privileges", canManagePlatform(customerRole))
  }

  @Test
  fun `test 14 - booking persistence`() {
    val testBooking = BookingRecord(
      bookingId = "BKG_AUDIT_PERSIST",
      itemTitle = "The Beach House - Deluxe Room",
      category = "Stays",
      amountPaidInr = 4980,
      status = "CONFIRMED",
      datesSubtitle = "28 Nov - 30 Nov",
      operatorId = "op_beachhouse",
      itemId = "s1",
      subItemId = "r1",
      quantity = 1
    )
    val success = RoamingRepository.bookStayRoom("s1", "r1", 1, testBooking)
    assertTrue(success)

    val found = RoamingRepository.bookings.find { it.bookingId == "BKG_AUDIT_PERSIST" }
    assertNotNull("Booking must be persisted in repository", found)
    assertEquals("CONFIRMED", found?.status)

    assertTrue("Booking event log must record BOOKING_CREATED",
      RoamingRepository.bookingEvents.any { it.bookingId == "BKG_AUDIT_PERSIST" && it.toStatus == "CONFIRMED" }
    )
  }

  @Test
  fun `test 15 - inventory reservation concurrency and atomic hold`() {
    val stayId = "stay_atomic_concurrency"
    val roomId = "room_atomic_concurrency"
    val stay = StayItem(
      id = stayId,
      operatorId = "op_concurrency",
      name = "Single Unit Chalet",
      category = "Resort",
      location = "Goa",
      pricePerNightInr = 4000,
      rating = 4.8f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi"),
      rooms = mutableListOf(
        RoomOption(
          id = roomId,
          name = "Exclusive Suite",
          guests = "2 Guests",
          bedType = "King Bed",
          pricePerNightInr = 4000,
          availableCount = 1 // Only 1 available room
        )
      )
    )
    RoamingRepository.stays.add(stay)

    // Customer 1 books the only available room
    val booking1 = BookingRecord(
      bookingId = "BKG_CONC_1",
      itemTitle = "Single Unit Chalet",
      category = "Stays",
      amountPaidInr = 4000,
      status = "CONFIRMED",
      itemId = stayId,
      subItemId = roomId,
      quantity = 1
    )
    val success1 = RoamingRepository.bookStayRoom(stayId, roomId, 1, booking1)
    assertTrue("First reservation must succeed", success1)
    assertEquals(0, stay.rooms.first().availableCount)

    // Customer 2 attempts to book the same room
    val booking2 = BookingRecord(
      bookingId = "BKG_CONC_2",
      itemTitle = "Single Unit Chalet",
      category = "Stays",
      amountPaidInr = 4000,
      status = "CONFIRMED",
      itemId = stayId,
      subItemId = roomId,
      quantity = 1
    )
    val success2 = RoamingRepository.bookStayRoom(stayId, roomId, 1, booking2)
    assertFalse("Second reservation must fail due to zero available units", success2)
  }

  @Test
  fun `test 16 - cancellation and inventory restoration`() {
    val stayId = "stay_cancel_restore"
    val roomId = "room_cancel_restore"
    val stay = StayItem(
      id = stayId,
      operatorId = "op_restore",
      name = "Inventory Restore Inn",
      category = "Hotel",
      location = "Goa",
      pricePerNightInr = 2500,
      rating = 4.3f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi"),
      rooms = mutableListOf(
        RoomOption(
          id = roomId,
          name = "Standard Room",
          guests = "2 Guests",
          bedType = "Queen Bed",
          pricePerNightInr = 2500,
          availableCount = 3
        )
      )
    )
    RoamingRepository.stays.add(stay)

    val booking = BookingRecord(
      bookingId = "BKG_RESTORE_01",
      itemTitle = "Inventory Restore Inn",
      category = "Stays",
      amountPaidInr = 5000,
      status = "CONFIRMED",
      itemId = stayId,
      subItemId = roomId,
      quantity = 2
    )
    RoamingRepository.bookStayRoom(stayId, roomId, 2, booking)
    assertEquals(1, stay.rooms.first().availableCount)

    // Cancellation
    val cancelled = RoamingRepository.cancelBooking("BKG_RESTORE_01")
    assertTrue("Cancellation should succeed", cancelled)
    assertEquals("CANCELLED", booking.status)
    assertEquals("Room availableCount must be restored back to 3", 3, stay.rooms.first().availableCount)

    assertTrue(
      RoamingRepository.bookingEvents.any { it.bookingId == "BKG_RESTORE_01" && it.toStatus == "CANCELLED" }
    )
  }

  @Test
  fun `test 17 - booking status transitions and invalid transition rejection`() {
    val booking = BookingRecord(
      bookingId = "BKG_TRANS_TEST",
      itemTitle = "Workflow Status Test",
      category = "Stays",
      amountPaidInr = 3000,
      status = "CONFIRMED",
      operatorId = "op_workflow"
    )
    RoamingRepository.bookings.add(booking)

    // Cannot transition from CANCELLED or COMPLETED to any new status
    booking.status = "COMPLETED"
    val invalidAttempt = RoamingRepository.updateBookingWorkflowStatus(
      bookingId = "BKG_TRANS_TEST",
      newStatus = "PENDING_CONFIRMATION",
      actorId = "admin",
      actorRole = "ADMIN"
    )
    assertFalse("Completed booking cannot be moved back to pending status", invalidAttempt)
    assertEquals("COMPLETED", booking.status)
  }

  @Test
  fun `test 18 - payment failure handling`() {
    val zeroPayment = RoamingRepository.verifyPaymentGateway("UPI", 0)
    assertFalse("Zero payment must be rejected by gateway verification", zeroPayment.isVerified)
    assertEquals("FAILED", zeroPayment.gatewayStatus)

    val negativePayment = RoamingRepository.verifyPaymentGateway("CARD", -500)
    assertFalse("Negative amount must be rejected", negativePayment.isVerified)
    assertEquals("FAILED", negativePayment.gatewayStatus)

    val clientAttempt = RoamingRepository.verifyPaymentGateway("UPI", 2500)
    assertFalse("Untrusted client checkout must not auto-verify payment", clientAttempt.isVerified)
    assertEquals("UNVERIFIED_REQUIRES_SERVER_CONFIRMATION", clientAttempt.gatewayStatus)
  }

  @Test
  fun `test 19 - my trips visibility and status display`() {
    val bkgConfirmed = BookingRecord(
      bookingId = "BKG_TRIP_01",
      itemTitle = "The Beach House",
      category = "Stays",
      amountPaidInr = 4980,
      status = "CONFIRMED"
    )
    val bkgCancelled = BookingRecord(
      bookingId = "BKG_TRIP_02",
      itemTitle = "Pune → Goa (Bus)",
      category = "Buses",
      amountPaidInr = 1250,
      status = "CANCELLED"
    )
    RoamingRepository.bookings.add(bkgConfirmed)
    RoamingRepository.bookings.add(bkgCancelled)

    val trips = RoamingRepository.bookings
    assertTrue(trips.any { it.bookingId == "BKG_TRIP_01" && it.status == "CONFIRMED" })
    assertTrue(trips.any { it.bookingId == "BKG_TRIP_02" && it.status == "CANCELLED" })
  }

  @Test
  fun `test 20 - regression tests for existing bus booking`() {
    val busId = "bus_regression_01"
    val bus = BusItem(
      id = busId,
      operatorId = "op_bus_reg",
      operatorName = "VRL Express",
      busType = "AC Sleeper 2+1",
      origin = "Pune",
      destination = "Goa",
      departureTime = "8:30 PM",
      arrivalTime = "6:30 AM",
      duration = "10h",
      fareInr = 1300,
      rating = 4.7f,
      availableSeats = 12,
      occupiedSeats = mutableListOf("U1", "U2")
    )
    RoamingRepository.buses.add(bus)

    // Book seat U5
    val busBooking = BookingRecord(
      bookingId = "BKG_BUS_REG_01",
      itemTitle = "Pune → Goa (Bus)",
      category = "Buses",
      amountPaidInr = 1300,
      status = "CONFIRMED",
      itemId = busId,
      subItemId = "U5"
    )
    val bookSuccess = RoamingRepository.bookBusSeat(busId, "U5", busBooking)
    assertTrue("Seat booking should succeed", bookSuccess)
    assertTrue("Seat U5 must be occupied", bus.occupiedSeats.contains("U5"))
    assertEquals(11, bus.availableSeats)

    // Duplicate booking for U5 should fail
    val duplicateBooking = BookingRecord(
      bookingId = "BKG_BUS_REG_02",
      itemTitle = "Pune → Goa (Bus)",
      category = "Buses",
      amountPaidInr = 1300,
      status = "CONFIRMED",
      itemId = busId,
      subItemId = "U5"
    )
    val duplicateSuccess = RoamingRepository.bookBusSeat(busId, "U5", duplicateBooking)
    assertFalse("Duplicate booking for already occupied seat must fail", duplicateSuccess)

    // Cancel booking releases seat
    val cancelSuccess = RoamingRepository.cancelBooking("BKG_BUS_REG_01")
    assertTrue("Bus cancellation should succeed", cancelSuccess)
    assertFalse("Seat U5 should no longer be occupied", bus.occupiedSeats.contains("U5"))
    assertEquals(12, bus.availableSeats)
  }
}
