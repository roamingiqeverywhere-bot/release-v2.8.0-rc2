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
class RoamingFunctionalAcceptanceTest {

  companion object {
    const val TEST_OP_ID = "op_demo_partner"
    const val TEST_PROP_ID = "stay_demo_hotel_goa"
    const val UNRELATED_OP_ID = "op_unrelated_vendor"
    const val TEST_BOOKING_ID = "BKG_ACCEPTANCE_001"
  }

  // ==========================================
  // PHASE 1 — OPERATOR ACCOUNT
  // ==========================================

  @Test
  fun `phase1_01 - operator submits business details and receives PENDING_APPROVAL`() {
    val newOperator = OperatorProfile(
      operatorId = TEST_OP_ID,
      businessName = "RoamingIQ Demo Hospitality Services",
      category = "Hotel",
      contactName = "Suresh Patil",
      contactEmail = "partner@demo-roamingiq.in",
      mobileNumber = "+91 98220 33445",
      address = "Plot 42, Beach Promenade",
      city = "Goa",
      state = "Goa",
      pinCode = "403516",
      gstin = "30AABCR1234F1Z9",
      documents = listOf("business_license.pdf", "gst_certificate.pdf", "pan_card.pdf"),
      status = "PENDING_APPROVAL",
      adminReviewNote = "Awaiting compliance review"
    )

    val registered = RoamingRepository.registerOperator(newOperator)
    assertNotNull("Operator must be registered in repository", registered)
    assertEquals("PENDING_APPROVAL", registered.status)
    assertEquals("Awaiting compliance review", registered.adminReviewNote)

    val queried = RoamingRepository.operators.find { it.operatorId == TEST_OP_ID }
    assertNotNull(queried)
    assertEquals("PENDING_APPROVAL", queried?.status)
  }

  @Test
  fun `phase1_02 - admin approves operator and enables permitted actions`() {
    val approvalSuccess = RoamingRepository.approveOperator(TEST_OP_ID, "Compliant and approved", "admin_lead")
    assertTrue("Admin approval must succeed", approvalSuccess)

    val approvedOp = RoamingRepository.operators.find { it.operatorId == TEST_OP_ID }
    assertNotNull(approvedOp)
    assertEquals("APPROVED", approvedOp?.status)
    assertEquals("Compliant and approved", approvedOp?.adminReviewNote)
  }

  @Test
  fun `phase1_03 - rejected or suspended operator cannot publish listings`() {
    // 1. Rejected operator
    val rejectedOp = OperatorProfile(
      operatorId = "op_rejected_test",
      businessName = "Fraudulent Stays",
      category = "Hotel",
      status = "PENDING_APPROVAL"
    )
    RoamingRepository.registerOperator(rejectedOp)
    RoamingRepository.rejectOperator("op_rejected_test", "Invalid PAN details", "admin_lead")
    assertEquals("REJECTED", rejectedOp.status)

    val dummyStay1 = StayItem(
      id = "stay_rejected_op",
      operatorId = "op_rejected_test",
      name = "Blocked Inn",
      category = "Hotel",
      location = "Goa",
      pricePerNightInr = 2000,
      rating = 4.0f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi")
    )
    val createRejectedAttempt = RoamingRepository.createProperty(dummyStay1, "OPERATOR", "op_rejected_test")
    assertFalse("Rejected operator must be prohibited from creating properties", createRejectedAttempt)

    // 2. Suspended operator
    val suspendedOp = OperatorProfile(
      operatorId = "op_suspended_test",
      businessName = "Suspended Hostels",
      category = "Hostel",
      status = "APPROVED"
    )
    RoamingRepository.registerOperator(suspendedOp)
    RoamingRepository.suspendOperator("op_suspended_test", "Guest complaint escalation", "admin_lead")
    assertEquals("SUSPENDED", suspendedOp.status)

    val dummyStay2 = StayItem(
      id = "stay_suspended_op",
      operatorId = "op_suspended_test",
      name = "Suspended Hostel",
      category = "Hostel",
      location = "Goa",
      pricePerNightInr = 800,
      rating = 3.9f,
      imageUrl = "https://example.com/img.jpg",
      amenities = listOf("WiFi")
    )
    val createSuspendedAttempt = RoamingRepository.createProperty(dummyStay2, "OPERATOR", "op_suspended_test")
    assertFalse("Suspended operator must be prohibited from creating properties", createSuspendedAttempt)
  }

  // ==========================================
  // PHASE 2 — PROPERTY CREATION
  // ==========================================

  @Test
  fun `phase2_01 - approved operator creates RoamingIQ Demo Hotel with rooms, policies, and 3 images`() {
    val coverImage = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800"
    val photo2 = "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?w=800"
    val photo3 = "https://images.unsplash.com/photo-1590490360182-c33d57733427?w=800"

    val room1 = RoomOption(
      id = "room_demo_deluxe",
      name = "Standard Deluxe Room",
      guests = "2 Adults",
      bedType = "1 King Bed",
      pricePerNightInr = 2500,
      features = listOf("Air Conditioning", "Pool View", "High-speed Wi-Fi", "Free Breakfast"),
      availableCount = 4,
      propertyId = TEST_PROP_ID,
      adultCapacity = 2,
      childCapacity = 1,
      numBeds = 1,
      baseGuestsIncluded = 2,
      roomTypeCategory = "ROOM",
      photos = listOf(coverImage, photo2)
    )

    val room2 = RoomOption(
      id = "room_demo_suite",
      name = "Executive Sea-Facing Suite",
      guests = "3 Adults",
      bedType = "1 King Bed + 1 Convertible Sofa",
      pricePerNightInr = 3750,
      features = listOf("Panoramic Sea Balcony", "Jacuzzi Tub", "Mini Bar", "VIP Lounge Access"),
      availableCount = 2,
      propertyId = TEST_PROP_ID,
      adultCapacity = 3,
      childCapacity = 2,
      numBeds = 2,
      baseGuestsIncluded = 2,
      roomTypeCategory = "ROOM",
      photos = listOf(coverImage, photo3)
    )

    val demoProperty = StayItem(
      id = TEST_PROP_ID,
      operatorId = TEST_OP_ID,
      name = "RoamingIQ Demo Hotel",
      category = "Hotel",
      location = "Goa, India",
      pricePerNightInr = 2500,
      rating = 4.8f,
      reviewsCount = 48,
      imageUrl = coverImage,
      images = listOf(coverImage, photo2, photo3),
      amenities = listOf("Swimming Pool", "Beachfront Trail", "High-Speed Wi-Fi", "In-House Dining", "Airport Shuttle"),
      rooms = mutableListOf(room1, room2),
      policies = "Check-in 2:00 PM, Check-out 11:00 AM. Free cancellation up to 48 hours prior to arrival.",
      sourceStatus = "OPERATOR_MANAGED",
      fullAddress = "Calangute Beach Road, North Goa, 403516",
      city = "Goa",
      state = "Goa",
      pinCode = "403516",
      country = "India",
      checkInTime = "2:00 PM",
      checkOutTime = "11:00 AM",
      contactPhone = "+91 98220 33445",
      contactEmail = "partner@demo-roamingiq.in",
      starCategory = 4,
      assignedOperatorId = TEST_OP_ID,
      createdBy = "operator",
      publicationStatus = "PENDING_APPROVAL",
      isApproved = false
    )

    val created = RoamingRepository.createProperty(demoProperty, "OPERATOR", TEST_OP_ID)
    assertTrue("Approved operator should successfully create property", created)
    assertEquals("PENDING_APPROVAL", demoProperty.publicationStatus)
    assertFalse("Property must remain unapproved until published by admin", demoProperty.isApproved)

    // Verification of persistence after navigating away and querying
    val persistedStay = RoamingRepository.stays.find { it.id == TEST_PROP_ID }
    assertNotNull("Property must persist in repository data store", persistedStay)
    assertEquals("RoamingIQ Demo Hotel", persistedStay?.name)
    assertEquals("Goa, India", persistedStay?.location)
    assertEquals("Calangute Beach Road, North Goa, 403516", persistedStay?.fullAddress)
    assertEquals("2:00 PM", persistedStay?.checkInTime)
    assertEquals("11:00 AM", persistedStay?.checkOutTime)
    assertEquals(3, persistedStay?.images?.size)
    assertEquals(coverImage, persistedStay?.imageUrl)
    assertEquals(2, persistedStay?.rooms?.size)
    assertEquals(4, persistedStay?.rooms?.find { it.id == "room_demo_deluxe" }?.availableCount)
    assertEquals(2, persistedStay?.rooms?.find { it.id == "room_demo_suite" }?.availableCount)
  }

  // ==========================================
  // PHASE 3 — ADMIN CONTROL
  // ==========================================

  @Test
  fun `phase3_01 - admin inspects, edits, publishes, suspends, and restores property`() {
    val stay = RoamingRepository.stays.find { it.id == TEST_PROP_ID }
    assertNotNull("Test property must exist", stay)

    // 1. Admin edits property details (updates policies and price)
    val editedStay = stay!!.copy(
      pricePerNightInr = 2400,
      policies = "Check-in 1:00 PM, Check-out 11:00 AM. Free cancellation up to 24 hours."
    )
    val updateSuccess = RoamingRepository.updateProperty(TEST_PROP_ID, editedStay, "ADMIN", null)
    assertTrue("Admin must be able to edit property details", updateSuccess)
    val persistedEdit = RoamingRepository.stays.find { it.id == TEST_PROP_ID }
    assertEquals(2400, persistedEdit?.pricePerNightInr)
    assertEquals("Check-in 1:00 PM, Check-out 11:00 AM. Free cancellation up to 24 hours.", persistedEdit?.policies)

    // 2. Before publishing, property is NOT visible in public search
    val searchBeforePublish = RoamingRepository.searchPublishedAccommodations("Goa")
    assertFalse("Unapproved listing must not appear in public search",
      searchBeforePublish.any { it.id == TEST_PROP_ID }
    )

    // 3. Admin publishes the property
    val publishSuccess = RoamingRepository.publishListing(TEST_PROP_ID)
    assertTrue("Publishing listing must succeed", publishSuccess)
    val publishedStay = RoamingRepository.stays.find { it.id == TEST_PROP_ID }
    assertTrue(publishedStay!!.isApproved)
    assertEquals("PUBLISHED", publishedStay.publicationStatus)

    // 4. Now searchable in public search
    val searchAfterPublish = RoamingRepository.searchPublishedAccommodations("Goa")
    assertTrue("Published listing must be returned in public search",
      searchAfterPublish.any { it.id == TEST_PROP_ID }
    )

    // 5. Admin suspends property
    val suspendSuccess = RoamingRepository.suspendListing(TEST_PROP_ID, "Under periodic audit")
    assertTrue("Admin suspension must succeed", suspendSuccess)
    val suspendedStay = RoamingRepository.stays.find { it.id == TEST_PROP_ID }
    assertEquals("SUSPENDED", suspendedStay?.publicationStatus)

    // 6. Public search no longer returns suspended property
    val searchAfterSuspension = RoamingRepository.searchPublishedAccommodations("Goa")
    assertFalse("Suspended property must not be returned in public search",
      searchAfterSuspension.any { it.id == TEST_PROP_ID }
    )

    // 7. Unrelated operator cannot modify this property
    val unauthRoom = RoomOption(id = "rm_hack", name = "Attacker Room", guests = "1", bedType = "Bed", pricePerNightInr = 100)
    val unauthAttempt = RoamingRepository.addRoomType(TEST_PROP_ID, unauthRoom, "OPERATOR", UNRELATED_OP_ID)
    assertFalse("Unrelated operator must be prohibited from modifying property", unauthAttempt)

    // 8. Restore property back to PUBLISHED state
    RoamingRepository.publishListing(TEST_PROP_ID)
    val restoredStay = RoamingRepository.stays.find { it.id == TEST_PROP_ID }
    assertEquals("PUBLISHED", restoredStay?.publicationStatus)
  }

  // ==========================================
  // PHASE 4 — CUSTOMER SEARCH
  // ==========================================

  @Test
  fun `phase4_01 - customer accommodation search, room selection, and separate bus search`() {
    // 1. Search in Goa
    val goaStays = RoamingRepository.searchPublishedAccommodations("Goa", "Hotel")
    assertTrue("Search must return published hotels in Goa", goaStays.isNotEmpty())
    val demoHotel = goaStays.find { it.id == TEST_PROP_ID }
    assertNotNull("RoamingIQ Demo Hotel must appear in published results", demoHotel)

    // 2. Photographs
    assertEquals(3, demoHotel?.images?.size)
    assertTrue(demoHotel?.images?.contains("https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800") == true)

    // 3. Room type selection and rate change
    val r1 = demoHotel?.rooms?.find { it.id == "room_demo_deluxe" }
    val r2 = demoHotel?.rooms?.find { it.id == "room_demo_suite" }
    assertNotNull(r1)
    assertNotNull(r2)
    assertNotEquals("Room 1 and Room 2 must have distinct pricing", r1?.pricePerNightInr, r2?.pricePerNightInr)
    assertEquals(2500, r1?.pricePerNightInr)
    assertEquals(3750, r2?.pricePerNightInr)

    // 4. Date selection & night calculation
    // Check-in: 28 Nov, Check-out: 01 Dec -> 3 Nights
    val nights = 3
    val r1Total = (r1!!.pricePerNightInr * nights)
    val r2Total = (r2!!.pricePerNightInr * nights)
    assertEquals(7500, r1Total)
    assertEquals(11250, r2Total)

    // 12% GST calculation
    val gstRate = 0.12
    val r1Gst = (r1Total * gstRate).toInt()
    val r1GrandTotal = r1Total + r1Gst
    assertEquals(900, r1Gst)
    assertEquals(8400, r1GrandTotal)

    // 5. Verify Bus Search remains separate (requires Origin and Destination)
    val busResults = RoamingRepository.searchBuses("Pune", "Goa", "2026-11-28")
    assertTrue("Pune-to-Goa bus search should return active routes", busResults.isNotEmpty())
    for (bus in busResults) {
      assertEquals("Pune", bus.origin)
      assertEquals("Goa", bus.destination)
    }

    val invalidRoute = RoamingRepository.searchBuses("Kolkata", "Shimla", "2026-11-28")
    assertTrue("Non-existent bus route must return empty results", invalidRoute.isEmpty())
  }

  // ==========================================
  // PHASE 5 — BOOKING AND INVENTORY
  // ==========================================

  @Test
  fun `phase5_01 - booking persistence, role visibility, overbooking protection, and cancellation`() {
    val stay = RoamingRepository.stays.find { it.id == TEST_PROP_ID }!!
    val deluxeRoom = stay.rooms.find { it.id == "room_demo_deluxe" }!!
    val initialUnits = deluxeRoom.availableCount // 4 units

    // 1. Submit Booking Request
    val booking = BookingRecord(
      bookingId = TEST_BOOKING_ID,
      userId = "cust_akash_wanve",
      itemTitle = "RoamingIQ Demo Hotel (Standard Deluxe Room)",
      category = "Stays",
      amountPaidInr = 8400,
      status = "CONFIRMED",
      date = "28 Nov",
      operatorId = TEST_OP_ID,
      datesSubtitle = "28 Nov - 01 Dec (3 Nights)",
      guestName = "Akash Wanve",
      itemId = TEST_PROP_ID,
      subItemId = "room_demo_deluxe",
      quantity = 2,
      paymentMode = "Direct UPI"
    )

    // 2. Persisted via atomic reservation
    val booked = RoamingRepository.bookStayRoom(TEST_PROP_ID, "room_demo_deluxe", 2, booking)
    assertTrue("Booking must succeed and hold inventory", booked)
    assertEquals(initialUnits - 2, deluxeRoom.availableCount)

    // 3. Appears in customer's My Trips query
    val customerTrips = RoamingRepository.bookings.filter { it.userId == "cust_akash_wanve" }
    assertTrue(customerTrips.any { it.bookingId == TEST_BOOKING_ID && it.status == "CONFIRMED" })

    // 4. Operator visibility
    val operatorBookings = RoamingRepository.bookings.filter { it.operatorId == TEST_OP_ID }
    assertTrue("Operator must see booking for their property",
      operatorBookings.any { it.bookingId == TEST_BOOKING_ID }
    )

    // 5. Admin visibility
    val adminBookings = RoamingRepository.bookings
    assertTrue("Admin must see booking in platform ledger",
      adminBookings.any { it.bookingId == TEST_BOOKING_ID }
    )

    // 6. Test overbooking protection: Only 2 units remain, attempt to book 3 units
    val overbookingRecord = BookingRecord(
      bookingId = "BKG_OVERBOOK_FAIL",
      userId = "cust_other",
      itemTitle = "RoamingIQ Demo Hotel",
      category = "Stays",
      amountPaidInr = 12600,
      status = "CONFIRMED",
      itemId = TEST_PROP_ID,
      subItemId = "room_demo_deluxe",
      quantity = 3
    )
    val overbookingAttempt = RoamingRepository.bookStayRoom(TEST_PROP_ID, "room_demo_deluxe", 3, overbookingRecord)
    assertFalse("Overbooking attempt exceeding available inventory must fail", overbookingAttempt)
    assertEquals(initialUnits - 2, deluxeRoom.availableCount) // count remains unchanged

    // 7. Test invalid booking-state transitions
    booking.status = "COMPLETED"
    val invalidTransition = RoamingRepository.updateBookingWorkflowStatus(
      bookingId = TEST_BOOKING_ID,
      newStatus = "AWAITING_CONFIRMATION",
      actorId = "admin",
      actorRole = "ADMIN"
    )
    assertFalse("Terminal COMPLETED booking cannot be transitioned to AWAITING_CONFIRMATION", invalidTransition)
    assertEquals("COMPLETED", booking.status)

    // 8. Test cancellation and inventory restoration
    booking.status = "CONFIRMED"
    val cancelSuccess = RoamingRepository.cancelBooking(TEST_BOOKING_ID)
    assertTrue("Cancellation must succeed", cancelSuccess)
    assertEquals("CANCELLED", booking.status)
    assertEquals("Room availableCount must be restored after cancellation",
      initialUnits, deluxeRoom.availableCount
    )

    // 9. Payment verification rejection prevents false success
    val zeroPayment = RoamingRepository.verifyPaymentGateway("UPI", 0)
    assertFalse("Zero payment must be rejected", zeroPayment.isVerified)
    assertEquals("FAILED", zeroPayment.gatewayStatus)
  }
}
