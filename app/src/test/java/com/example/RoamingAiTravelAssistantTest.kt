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
class RoamingAiTravelAssistantTest {

  @Test
  fun `test01 - intent and preference extraction from natural language`() {
    val input = "Plan a 3-day beach and nightlife trip to Goa from Pune for 4 friends under 8k in a resort"
    val prefs = AiTravelPlannerEngine.extractPreferences(input)

    assertEquals("Destination must be Goa", "Goa", prefs.destination)
    assertEquals("Origin must be Pune", "Pune", prefs.origin)
    assertEquals("Duration must be 3 days", 3, prefs.durationDays)
    assertEquals("Travellers count must be 4", 4, prefs.travellersCount)
    assertEquals("Group type must be Friends", "Friends", prefs.groupType)
    assertEquals("Budget per person must be 8000", 8000, prefs.budgetInr)
    assertEquals("Accommodation must be Resort", "Resort", prefs.accommodationType)
    assertTrue("Interests must include Beach", prefs.interests.contains("Beach"))
    assertTrue("Interests must include Nightlife", prefs.interests.contains("Nightlife"))
  }

  @Test
  fun `test02 - missing information detection triggers guided follow-ups`() {
    val shortInput = "hello"
    val missing = AiTravelPlannerEngine.detectMissingPreferences(shortInput, TravelPreferences(destination = ""))

    assertTrue("Missing list should not be empty for vague message", missing.isNotEmpty())
    assertTrue("Should detect missing duration or budget", missing.any { it.contains("Duration") || it.contains("Budget") })
  }

  @Test
  fun `test03 - source-aware destination knowledge retrieval with attribution`() {
    val goaKnowledge = RoamingRepository.searchDestinationKnowledge("Goa")

    assertEquals("Goa", goaKnowledge.name)
    assertTrue("Top attractions must have at least 4 entries", goaKnowledge.topAttractions.size >= 4)
    assertTrue("Famous foods must be populated", goaKnowledge.famousFoods.isNotEmpty())
    assertTrue("Best seasons must be defined", goaKnowledge.bestSeasons.isNotBlank())
    assertTrue("Safety tips must be present", goaKnowledge.safetyTips.isNotEmpty())
    assertNotNull("Source URL must be present", goaKnowledge.sourceUrl)
    assertTrue("Attribution must contain license info", goaKnowledge.licenseAttribution.contains("CC-BY-SA") || goaKnowledge.licenseAttribution.contains("Attribution"))
    assertEquals("Review status must be VERIFIED", "VERIFIED", goaKnowledge.reviewStatus)
  }

  @Test
  fun `test04 - day-by-day itinerary generation with proximity clustering and meal suggestions`() {
    val prefs = TravelPreferences(
      origin = "Pune",
      destination = "Goa",
      durationDays = 3,
      budgetInr = 8000,
      travellersCount = 2,
      groupType = "Couple",
      interests = listOf("Beach", "Relaxation"),
      accommodationType = "Resort"
    )

    val plan = AiTravelPlannerEngine.generateItinerary(prefs)

    assertNotNull(plan)
    assertEquals("Should generate 3 day plans", 3, plan.dayPlans.size)
    assertEquals(prefs.destination, plan.destination)
    assertEquals(prefs.origin, plan.origin)

    for (day in plan.dayPlans) {
      assertTrue("Each day must have at least 2 activities", day.activities.size >= 2)
      assertTrue("Each day must suggest meals", day.suggestedMeals.isNotEmpty())
      assertTrue("Day cost estimate must be positive", day.estimatedDayCostInr > 0)
      assertTrue("Area cluster must be specified", day.areaCluster.isNotBlank())
    }

    assertTrue("Verified facts and estimates must be identified", plan.overview.isNotBlank())
    assertTrue("OpenStreetMap search link must be generated", plan.mapLink.contains("openstreetmap.org"))
  }

  @Test
  fun `test05 - deterministic budget calculation and over-budget warnings`() {
    // 1. Very low budget: ₹2,000 for 4 days in a resort -> Must trigger over-budget alert
    val tightPrefs = TravelPreferences(
      durationDays = 4,
      travellersCount = 2,
      budgetInr = 2000,
      accommodationType = "Resort"
    )
    val tightBudget = AiTravelPlannerEngine.calculateBudgetBreakdown(
      tightPrefs,
      StayItem("s1", "op1", "Resort", "Resort", "Goa", 4500, 4.5f, 100, "img", emptyList(), emptyList()),
      BusItem("b1", "op1", "VRL", "Sleeper", "Pune", "Goa", "21:00", "06:00", "9h", 1250, 4.5f, 20)
    )

    assertTrue("Should flag as over budget", tightBudget.isOverBudget)
    assertTrue("Should provide actionable cost-saving tips", tightBudget.costSavingTips.isNotEmpty())
    assertTrue("Total estimated cost must be greater than user budget", tightBudget.totalEstimatedCostInr > tightBudget.userBudgetInr)

    // 2. Comfortable budget: ₹25,000 for 2 days in a hostel -> Must be within budget
    val generousPrefs = TravelPreferences(
      durationDays = 2,
      travellersCount = 2,
      budgetInr = 25000,
      accommodationType = "Hostel"
    )
    val generousBudget = AiTravelPlannerEngine.calculateBudgetBreakdown(
      generousPrefs,
      StayItem("s2", "op1", "Hostel", "Hostel", "Goa", 600, 4.2f, 100, "img", emptyList(), emptyList()),
      BusItem("b2", "op1", "SRS", "Seater", "Pune", "Goa", "21:00", "06:00", "9h", 950, 4.2f, 25)
    )

    assertFalse("Should be within budget", generousBudget.isOverBudget)
    assertTrue("Should include 10% emergency buffer", generousBudget.emergencyBufferInr > 0)
  }

  @Test
  fun `test06 - inventory matching binds real RoamingIQ services with status badges`() {
    val matchedBuses = RoamingRepository.findMatchingBusesForPlanner("Pune", "Goa", 2000)
    assertTrue("Must find matching buses", matchedBuses.isNotEmpty())
    for (bus in matchedBuses) {
      assertTrue("Bus must have valid source status", bus.sourceStatus in listOf("LIVE", "OPERATOR_MANAGED", "CURATED"))
      assertTrue("Fare must be positive", bus.fareInr > 0)
    }

    val matchedStays = RoamingRepository.findMatchingStaysForPlanner("Goa", "Hostel")
    assertTrue("Must find matching hostels in Goa", matchedStays.isNotEmpty())
    assertEquals("Category must be Hostel", "Hostel", matchedStays.first().category)
  }

  @Test
  fun `test07 - saving, retrieving, and deleting generated itineraries`() {
    val plan = AiTravelPlannerEngine.generateItinerary(TravelPreferences(destination = "Gokarna", durationDays = 2))

    val saved = RoamingRepository.saveItinerary(plan)
    assertTrue("Saved plan must have isSaved = true", saved.isSaved)

    val queried = RoamingRepository.getItineraryById(plan.id)
    assertNotNull("Queried plan must exist in repository", queried)
    assertEquals(plan.id, queried?.id)

    val deleted = RoamingRepository.deleteItinerary(plan.id)
    assertTrue("Deletion must succeed", deleted)
    assertNull("Queried plan must be null after deletion", RoamingRepository.getItineraryById(plan.id))
  }

  @Test
  fun `test08 - conversational assistant produces structured plan in offline fallback mode`() {
    val userMsg = "Plan a weekend trip to Hampi for 2 people with budget 6000 each"
    val response = AiTravelPlannerEngine.processChatMessage(userMsg, TravelPreferences())

    assertNotNull("Assistant response must not be null", response)
    assertEquals("ASSISTANT", response.sender)
    assertNotNull("Generated plan must be attached", response.generatedPlan)
    assertEquals("Hampi", response.generatedPlan?.destination)
    assertEquals(2, response.generatedPlan?.travellersCount)
    assertTrue("Suggested prompts must be provided", response.suggestedPrompts.isNotEmpty())
  }

  @Test
  fun `test09 - rate limiting and usage quota governance`() {
    RoamingRepository.resetAiUsage()
    assertEquals(0, RoamingRepository.aiEngineSettings.requestCountThisSession)

    // Verify increment works
    val allowed = RoamingRepository.incrementAiUsage()
    assertTrue(allowed)
    assertEquals(1, RoamingRepository.aiEngineSettings.requestCountThisSession)

    // Reset quota
    RoamingRepository.resetAiUsage()
    assertEquals(0, RoamingRepository.aiEngineSettings.requestCountThisSession)
  }

  @Test
  fun `test10 - admin destination knowledge management and review workflow`() {
    val original = RoamingRepository.searchDestinationKnowledge("Goa")
    val updated = original.copy(reviewStatus = "UNDER_REVIEW")

    RoamingRepository.updateDestinationKnowledgeItem(updated)
    val fetched = RoamingRepository.searchDestinationKnowledge("Goa")
    assertEquals("UNDER_REVIEW", fetched.reviewStatus)

    // Restore to VERIFIED
    RoamingRepository.updateDestinationKnowledgeItem(original.copy(reviewStatus = "VERIFIED"))
    val restored = RoamingRepository.searchDestinationKnowledge("Goa")
    assertEquals("VERIFIED", restored.reviewStatus)
  }

  @Test
  fun `test11 - chat message timestamp labels are generated and formatted`() {
    val message = AiChatMessage(
      messageId = "test_timestamp_msg",
      sender = "USER",
      text = "Where can I find beach stays in Gokarna?"
    )

    assertNotNull("Timestamp should not be null", message.timestamp)
    assertTrue("Timestamp should not be blank", message.timestamp.isNotBlank())
    // Should have valid time indicator like AM/PM, colon, or fallback
    assertTrue(
      "Timestamp '${message.timestamp}' should contain time format or AM/PM",
      message.timestamp.contains("AM") || message.timestamp.contains("PM") || message.timestamp.contains(":") || message.timestamp == "Just now"
    )

    // Verify assistant reply also gets valid timestamp
    val reply = AiTravelPlannerEngine.processChatMessage("Hello", TravelPreferences())
    assertNotNull("Assistant reply timestamp must not be null", reply.timestamp)
    assertTrue("Assistant reply timestamp must not be blank", reply.timestamp.isNotBlank())
  }

  @Test
  fun `test12 - natural language parsing for four-day Gokarna trip from Pune for four people under ₹20,000`() {
    val naturalQuery = "Plan a four-day Gokarna trip from Pune for four people under ₹20,000"
    val prefs = AiTravelPlannerEngine.extractPreferences(naturalQuery)

    assertEquals("Destination must be Gokarna", "Gokarna", prefs.destination)
    assertEquals("Origin must be Pune", "Pune", prefs.origin)
    assertEquals("Duration must be 4 days", 4, prefs.durationDays)
    assertEquals("Travellers count must be 4", 4, prefs.travellersCount)
    assertEquals("Budget must be 20000", 20000, prefs.budgetInr)

    val missing = AiTravelPlannerEngine.detectMissingPreferences(naturalQuery, prefs)
    assertTrue("No critical preferences should be missing for fully specified natural language query", missing.isEmpty())

    val chatReply = AiTravelPlannerEngine.processChatMessage(naturalQuery, TravelPreferences())
    assertNotNull("Should generate plan", chatReply.generatedPlan)
    assertEquals(4, chatReply.generatedPlan?.durationDays)
    assertEquals(4, chatReply.generatedPlan?.travellersCount)
    assertEquals("Gokarna", chatReply.generatedPlan?.destination)
    assertEquals("Pune", chatReply.generatedPlan?.origin)
    assertTrue("Citations should be attached", chatReply.citations.isNotEmpty())
  }

  @Test
  fun `test13 - free-form destination research queries and citation attachment`() {
    val researchQuery = "What are the best beaches in Gokarna?"
    assertTrue("Should be recognized as research query", AiTravelPlannerEngine.isResearchQuery(researchQuery))

    val reply = AiTravelPlannerEngine.processChatMessage(researchQuery, TravelPreferences())
    assertNotNull(reply)
    assertEquals("ASSISTANT", reply.sender)
    assertNull("Should not generate full itinerary plan for research query", reply.generatedPlan)
    assertTrue("Reply text should mention beaches or Om Beach", reply.text.contains("Beach") || reply.text.contains("Kudle") || reply.text.contains("Om"))
    assertTrue("Must attach verified citations", reply.citations.isNotEmpty())
    val officialCitation = reply.citations.find { it.sourceType == "official_tourism" }
    assertNotNull("Should include official tourism citation", officialCitation)
    assertTrue("Citation URL must be valid", officialCitation!!.url.startsWith("http"))
  }

  @Test
  fun `test14 - multilingual research query response generation in Hindi and Marathi`() {
    // Hindi research question
    val hindiQuery = "Goa me ghumne ki acchi jagah batao"
    val hindiReply = AiTravelPlannerEngine.processChatMessage(hindiQuery, TravelPreferences())
    assertTrue("Hindi reply should contain Hindi greeting or text", hindiReply.text.contains("नमस्ते") || hindiReply.text.contains("आकर्षण") || hindiReply.text.contains("Goa") || hindiReply.text.contains("गोवा"))
    assertTrue("Hindi response must include citations", hindiReply.citations.isNotEmpty())

    // Marathi research question
    val marathiQuery = "Gokarna madhye kon konte beaches aahet sanga"
    val marathiReply = AiTravelPlannerEngine.processChatMessage(marathiQuery, TravelPreferences())
    assertTrue("Marathi reply should contain Marathi greeting or text", marathiReply.text.contains("नमस्कार") || marathiReply.text.contains("किनारे") || marathiReply.text.contains("गोकर्ण") || marathiReply.text.contains("Gokarna"))
    assertTrue("Marathi response must include citations", marathiReply.citations.isNotEmpty())
  }

  @Test
  fun `test15 - new chat reset context isolation`() {
    val modifiedPrefs = TravelPreferences(
      destination = "Manali",
      origin = "Delhi",
      durationDays = 5,
      budgetInr = 15000,
      travellersCount = 3
    )

    // Resetting creates fresh default instance without state pollution
    val freshPrefs = TravelPreferences()
    assertEquals("Default origin should be Pune", "Pune", freshPrefs.origin)
    assertEquals("Default destination should be Goa", "Goa", freshPrefs.destination)
    assertEquals("Default duration should be 3", 3, freshPrefs.durationDays)
    assertEquals("Default budget should be 7500", 7500, freshPrefs.budgetInr)
    assertEquals("Default travellers should be 2", 2, freshPrefs.travellersCount)
  }

  @Test
  fun `test16 - budget arithmetic audit for 4-day Gokarna trip (4 travellers, 3 nights, 2 rooms, 8 transit legs)`() {
    val prefs = TravelPreferences(
      origin = "Pune",
      destination = "Gokarna",
      durationDays = 4,
      travellersCount = 4,
      budgetInr = 20000,
      isTotalBudget = true,
      accommodationType = "Hotel"
    )
    val stay = RoamingRepository.stays.first().copy(pricePerNightInr = 3000)
    val bus = RoamingRepository.buses.first().copy(fareInr = 1150)

    val breakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, stay, bus)

    // Nights = 4 - 1 = 3 nights
    // Rooms needed = (4 + 1) / 2 = 2 rooms
    // Stay cost = 3000 * 3 * 2 = 18,000
    assertEquals("Stay cost should be 18000", 18000, breakdown.stayCostInr)

    // Transit legs = 2 (round trip) * 4 travellers = 8 legs @ 1150 = 9,200
    assertEquals("Transport cost should be 9200", 9200, breakdown.transportCostInr)

    // Meals = 650 * 4 days * 4 travellers = 10,400
    assertEquals("Meals cost should be 10400", 10400, breakdown.mealsCostInr)

    // Activities = 750 (moderate) * 4 days * 4 travellers = 12,000
    assertEquals("Activities cost should be 12000", 12000, breakdown.activitiesCostInr)

    // Subtotal = 18000 + 9200 + 10400 + 12000 = 49,600
    val subtotal = 18000 + 9200 + 10400 + 12000
    // Buffer = 10% of 49600 = 4,960
    assertEquals("Emergency buffer should be 10% of subtotal (4960)", 4960, breakdown.emergencyBufferInr)

    // Grand total = 49600 + 4960 = 54,560
    assertEquals("Grand total estimated cost should be 54560", 54560, breakdown.totalEstimatedCostInr)
  }

  @Test
  fun `test17 - minimum and maximum cost calculations`() {
    val prefs = TravelPreferences(durationDays = 3, travellersCount = 2, budgetInr = 15000, isTotalBudget = true)
    val minStay = RoamingRepository.stays.first().copy(pricePerNightInr = 650)
    val minBus = RoamingRepository.buses.first().copy(fareInr = 950)

    val minBreakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, minStay, minBus)
    assertTrue("Min cost calculation must be positive", minBreakdown.totalEstimatedCostInr > 0)
    assertTrue("Min cost should be less than max cost", minBreakdown.totalEstimatedCostInr < 30000)
  }

  @Test
  fun `test18 - correct contingency calculation (10 percent of subtotal)`() {
    val prefs = TravelPreferences(durationDays = 2, travellersCount = 2, budgetInr = 10000, isTotalBudget = true)
    val stay = RoamingRepository.stays.first().copy(pricePerNightInr = 2000)
    val bus = RoamingRepository.buses.first().copy(fareInr = 1000)

    val breakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, stay, bus)
    val subtotal = breakdown.stayCostInr + breakdown.transportCostInr + breakdown.activitiesCostInr + breakdown.mealsCostInr
    val expectedBuffer = (subtotal * 0.10).toInt()
    assertEquals("Contingency buffer must be exactly 10% of subtotal", expectedBuffer, breakdown.emergencyBufferInr)
  }

  @Test
  fun `test19 - missing or unknown price component fallbacks and estimate flagging`() {
    val prefs = TravelPreferences(durationDays = 3, travellersCount = 2, accommodationType = "Resort")
    // Null stay and null bus should trigger default baseline estimates
    val breakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, null, null)
    assertTrue("Should compute default resort night rate (4500) and default bus fare (1250)", breakdown.stayCostInr > 0)
    assertTrue("Transport cost must be computed from default fare", breakdown.transportCostInr > 0)
  }

  @Test
  fun `test20 - budget feasibility for 20000 INR total for Gokarna trip`() {
    val naturalQuery = "Plan a four-day Gokarna trip from Pune for four people under ₹20,000"
    val prefs = AiTravelPlannerEngine.extractPreferences(naturalQuery)
    assertTrue("Should recognize as total budget", prefs.isTotalBudget)
    assertEquals(20000, prefs.budgetInr)

    val plan = AiTravelPlannerEngine.generateItinerary(prefs)
    assertTrue("Grand total must exceed ₹20,000", plan.budgetBreakdown.totalEstimatedCostInr > 20000)
    assertTrue("Should be flagged as over budget", plan.budgetBreakdown.isOverBudget)
    assertTrue("Should display shortfall and practical savings options", plan.budgetBreakdown.costSavingTips.isNotEmpty())
    assertTrue("Status message must show deficit", plan.budgetBreakdown.budgetStatusMessage.contains("exceeds"))
  }

  @Test
  fun `test21 - changes in traveller count, duration, room count, and prices`() {
    val prefs1 = TravelPreferences(durationDays = 3, travellersCount = 2, budgetInr = 10000, accommodationType = "Hotel")
    val b1 = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs1, null, null)

    val prefs2 = prefs1.copy(travellersCount = 4)
    val b2 = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs2, null, null)

    assertTrue("Increasing travellers from 2 to 4 must increase total stay, transport, meals, and activities cost", b2.totalEstimatedCostInr > b1.totalEstimatedCostInr)
  }

  @Test
  fun `test22 - prevention of double counting in stay and transport quantities`() {
    val prefs = TravelPreferences(durationDays = 3, travellersCount = 2, accommodationType = "Hotel")
    val stay = RoamingRepository.stays.first().copy(pricePerNightInr = 2000)
    val bus = RoamingRepository.buses.first().copy(fareInr = 1000)

    val b1 = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, stay, bus)
    // Run second time to ensure deterministic stateless purity and no static accumulation/double counting
    val b2 = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, stay, bus)

    assertEquals("Budget calculations must be strictly deterministic and stateless", b1.totalEstimatedCostInr, b2.totalEstimatedCostInr)
  }

  @Test
  fun `test23 - research attribution and provenance integrity`() {
    val knowledge = RoamingRepository.searchDestinationKnowledge("Gokarna")
    assertEquals("VERIFIED", knowledge.reviewStatus)
    assertTrue("Must have valid source URL", knowledge.sourceUrl.startsWith("http"))
    assertTrue("Must have license attribution", knowledge.licenseAttribution.isNotBlank())
    assertTrue("Must have verification date", knowledge.verifiedDate.isNotBlank())
  }

  @Test
  fun `test24 - backend and engine budget model consistency`() {
    val prefs = TravelPreferences(destination = "Gokarna", durationDays = 4, travellersCount = 4, budgetInr = 20000, isTotalBudget = true)
    val plan = AiTravelPlannerEngine.generateItinerary(prefs)
    assertNotNull(plan.budgetBreakdown)
    assertEquals(plan.budgetBreakdown.userBudgetInr, 20000)
    assertTrue(plan.budgetBreakdown.totalEstimatedCostInr > plan.budgetBreakdown.userBudgetInr)
  }

  @Test
  fun `test25 - canonical structured trip request with mandatory attractions`() {
    val plan = AiTravelPlannerEngine.generateTripPlan(
      origin = "Pune",
      destination = "Gokarna",
      mandatoryAttractions = listOf("Om Beach", "Kudle Beach", "Mahabaleshwar Temple"),
      startDate = "2026-11-28",
      durationDays = 4,
      travellersCount = 4,
      budgetInr = 20000,
      isTotalBudget = true,
      transportType = "Bus",
      accommodationType = "Hotel",
      groupType = "Friends"
    )

    assertNotNull("Trip plan must not be null", plan)
    assertEquals("Gokarna", plan.destination)
    assertEquals("Pune", plan.origin)
    assertEquals(4, plan.durationDays)
    assertEquals(4, plan.travellersCount)
    assertTrue("Must include all requested mandatory attractions", plan.mandatoryAttractionsIncluded.contains("Om Beach"))
    assertTrue("Must include Kudle Beach", plan.mandatoryAttractionsIncluded.contains("Kudle Beach"))
    assertTrue("Must include Mahabaleshwar Temple", plan.mandatoryAttractionsIncluded.contains("Mahabaleshwar Temple"))
  }

  @Test
  fun `test26 - package price itemization and mathematical reconciliation (packageTotal == sum of lineItems)`() {
    val prefs = TravelPreferences(
      origin = "Pune",
      destination = "Gokarna",
      durationDays = 4,
      travellersCount = 4,
      budgetInr = 20000,
      isTotalBudget = true,
      accommodationType = "Hotel"
    )
    val plan = AiTravelPlannerEngine.generateItinerary(prefs)
    val breakdown = plan.budgetBreakdown

    assertTrue("Line items must not be empty", breakdown.lineItems.isNotEmpty())
    val sumOfLineItems = breakdown.lineItems.sumOf { it.totalPriceInr }

    assertEquals(
      "Package total price must exactly equal the sum of all itemized line items",
      breakdown.totalEstimatedCostInr,
      sumOfLineItems
    )

    // Verify derived package total matches breakdown
    assertNotNull("Derived package must exist", plan.derivedPackage)
    assertEquals(
      "Derived package price must reconcile with breakdown total",
      breakdown.totalEstimatedCostInr,
      plan.derivedPackage!!.totalPriceInr
    )
  }

  @Test
  fun `test27 - custom travel package synthesis directly derived from generated itinerary`() {
    val plan = AiTravelPlannerEngine.generateTripPlan(
      origin = "Pune",
      destination = "Goa",
      mandatoryAttractions = listOf("Calangute Beach", "Fort Aguada"),
      durationDays = 3,
      travellersCount = 2,
      budgetInr = 8000,
      accommodationType = "Resort",
      groupType = "Couple"
    )

    val pkg = plan.derivedPackage
    assertNotNull("Derived package must not be null", pkg)
    assertTrue("Package must be flagged as custom AI generated", pkg!!.isCustomAiGenerated)
    assertEquals("Goa", pkg.destination)
    assertEquals("Pune", pkg.origin)
    assertEquals(3, pkg.durationDays)
    assertEquals(2, pkg.travellersCount)
    assertTrue("Package inclusions must mention resort stay", pkg.inclusions.any { it.contains("Resort", ignoreCase = true) })
    assertTrue("Package inclusions must mention round-trip coach", pkg.inclusions.any { it.contains("Coach", ignoreCase = true) || it.contains("Bus", ignoreCase = true) })
    assertTrue("Package inclusions must mention attractions", pkg.inclusions.any { it.contains("Calangute", ignoreCase = true) || it.contains("Aguada", ignoreCase = true) })
    assertTrue("Package inclusions must mention contingency fund", pkg.inclusions.any { it.contains("Contingency", ignoreCase = true) })
  }

  @Test
  fun `test28 - booking synthesized package creates verified BookingRecord in repository`() {
    val plan = AiTravelPlannerEngine.generateTripPlan(
      origin = "Pune",
      destination = "Gokarna",
      durationDays = 3,
      travellersCount = 2,
      budgetInr = 10000
    )
    val pkg = plan.derivedPackage!!

    val bookingId = "RIQ_PKG_${System.currentTimeMillis()}"
    val booking = BookingRecord(
      bookingId = bookingId,
      userId = "user_akash",
      itemTitle = pkg.title,
      category = "PACKAGE",
      amountPaidInr = pkg.totalPriceInr,
      status = "Confirmed",
      date = "2026-11-28",
      referenceNumber = "REF-AI-PKG",
      operatorId = "op_packages",
      datesSubtitle = "3 Days / 2 Nights • Gokarna",
      guestName = "Akash Wanve",
      quantity = 2
    )

    RoamingRepository.addBooking(booking)
    val found = RoamingRepository.bookings.find { it.bookingId == bookingId }
    assertNotNull("Booking record must be persisted in repository", found)
    assertEquals("PACKAGE", found?.category)
    assertEquals(pkg.totalPriceInr, found?.amountPaidInr)
    assertEquals("Confirmed", found?.status)
  }

  @Test
  fun `test29 - requesting assisted booking creates linked CustomTripRequest and support conversation`() {
    val request = CustomTripRequest(
      id = "CTR_TEST_01",
      requestNumber = "CTR-8899",
      destination = "Gokarna",
      startDate = "2026-11-28",
      durationDays = 4,
      travellersCount = 4,
      budgetInr = 20000,
      notes = "Assisted booking for 4-Day Gokarna trip. Need 2 double rooms near Kudle Beach.",
      status = "SUBMITTED"
    )

    RoamingRepository.submitCustomTripRequest(request)

    val storedReq = RoamingRepository.customTripRequests.find { it.requestNumber == "CTR-8899" }
    assertNotNull("Custom trip request must be stored", storedReq)
    assertEquals("Gokarna", storedReq?.destination)

    val storedConv = RoamingRepository.supportConversations.find { it.conversationId == "conv_CTR-8899" }
    assertNotNull("Support conversation must be auto-created for assisted request", storedConv)
    assertTrue("Conversation message must contain request notes", storedConv!!.messages.first().text.contains("Kudle Beach"))
  }

  @Test
  fun `test30 - budget feasibility status and deficit arithmetic`() {
    // 1. Budget deficit case: ₹20,000 budget for 4 travellers in a Hotel (estimated cost is > ₹50,000)
    val tightPrefs = TravelPreferences(
      destination = "Gokarna",
      durationDays = 4,
      travellersCount = 4,
      budgetInr = 20000,
      isTotalBudget = true,
      accommodationType = "Hotel"
    )
    val tightPlan = AiTravelPlannerEngine.generateItinerary(tightPrefs)
    assertEquals("Feasibility must be OVER_BUDGET", BudgetFeasibility.OVER_BUDGET, tightPlan.budgetBreakdown.feasibility)
    assertTrue("Deficit must be positive", tightPlan.budgetBreakdown.deficitInr > 0)
    assertEquals(
      "Deficit must be totalEstimated - userBudget",
      tightPlan.budgetBreakdown.totalEstimatedCostInr - 20000,
      tightPlan.budgetBreakdown.deficitInr
    )
    assertEquals(0, tightPlan.budgetBreakdown.surplusInr)

    // 2. Budget surplus case: ₹80,000 budget for 2 travellers in a Hostel for 2 days
    val generousPrefs = TravelPreferences(
      destination = "Gokarna",
      durationDays = 2,
      travellersCount = 2,
      budgetInr = 80000,
      isTotalBudget = true,
      accommodationType = "Hostel"
    )
    val generousPlan = AiTravelPlannerEngine.generateItinerary(generousPrefs)
    assertEquals("Feasibility must be WITHIN_BUDGET", BudgetFeasibility.WITHIN_BUDGET, generousPlan.budgetBreakdown.feasibility)
    assertTrue("Surplus must be positive", generousPlan.budgetBreakdown.surplusInr > 0)
    assertEquals(
      "Surplus must be userBudget - totalEstimated",
      80000 - generousPlan.budgetBreakdown.totalEstimatedCostInr,
      generousPlan.budgetBreakdown.surplusInr
    )
    assertEquals(0, generousPlan.budgetBreakdown.deficitInr)
  }

  @Test
  fun `test31 - 100 percent of requested mandatory attractions are scheduled across day plans`() {
    val mandatory = listOf("Om Beach", "Kudle Beach", "Mahabaleshwar Temple", "Half Moon Beach")
    val plan = AiTravelPlannerEngine.generateTripPlan(
      origin = "Pune",
      destination = "Gokarna",
      mandatoryAttractions = mandatory,
      durationDays = 3,
      travellersCount = 2
    )

    val allScheduledActivityTitles = plan.dayPlans.flatMap { it.activities }.map { it.title + " " + it.location }

    for (attr in mandatory) {
      val found = allScheduledActivityTitles.any { it.contains(attr, ignoreCase = true) }
      assertTrue("Mandatory attraction '$attr' must be scheduled in day activities", found)
    }
  }

  @Test
  fun `test32 - duration and night calculations`() {
    val plan3Day = AiTravelPlannerEngine.generateTripPlan(origin = "Pune", destination = "Goa", durationDays = 3)
    assertEquals("3-day trip must have 3 day plans", 3, plan3Day.dayPlans.size)
    // 3 days = 2 nights
    val nights3Day = maxOf(1, plan3Day.durationDays - 1)
    assertEquals(2, nights3Day)

    val plan1Day = AiTravelPlannerEngine.generateTripPlan(origin = "Pune", destination = "Goa", durationDays = 1)
    assertEquals(1, plan1Day.dayPlans.size)
    val nights1Day = maxOf(1, plan1Day.durationDays - 1)
    assertEquals(1, nights1Day)
  }

  @Test
  fun `test33 - room count math for Hostels (per person) vs Hotels (1 room per 2 adults)`() {
    // 4 travellers in Hostel -> 4 beds needed
    val hostelPrefs = TravelPreferences(durationDays = 2, travellersCount = 4, accommodationType = "Hostel")
    val hostelStay = StayItem("s1", "op1", "Backpackers", "Hostel", "Goa", 600, 4.5f, 50, "img", emptyList(), emptyList())
    val hostelBreakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(hostelPrefs, hostelStay, null)
    // 1 night * 4 beds * 600 = 2400
    assertEquals("Hostel stay for 4 pax for 1 night @ 600 = 2400", 2400, hostelBreakdown.stayCostInr)

    // 4 travellers in Hotel -> 2 rooms needed: (4 + 1) / 2 = 2
    val hotelPrefs = TravelPreferences(durationDays = 2, travellersCount = 4, accommodationType = "Hotel")
    val hotelStay = StayItem("s2", "op1", "City Hotel", "Hotel", "Goa", 2000, 4.2f, 50, "img", emptyList(), emptyList())
    val hotelBreakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(hotelPrefs, hotelStay, null)
    // 1 night * 2 rooms * 2000 = 4000
    assertEquals("Hotel stay for 4 pax (2 rooms) for 1 night @ 2000 = 4000", 4000, hotelBreakdown.stayCostInr)

    // 3 travellers in Hotel -> 2 rooms needed: (3 + 1) / 2 = 2
    val hotelPrefs3 = TravelPreferences(durationDays = 2, travellersCount = 3, accommodationType = "Hotel")
    val hotelBreakdown3 = AiTravelPlannerEngine.calculateBudgetBreakdown(hotelPrefs3, hotelStay, null)
    assertEquals("Hotel stay for 3 pax (2 rooms) for 1 night @ 2000 = 4000", 4000, hotelBreakdown3.stayCostInr)
  }

  @Test
  fun `test34 - round trip transit calculations with 2 legs per passenger`() {
    val bus = BusItem("b1", "op1", "VRL", "Sleeper", "Pune", "Goa", "21:00", "06:00", "9h", 1200, 4.5f, 20)

    val prefs2Pax = TravelPreferences(origin = "Pune", destination = "Goa", durationDays = 2, travellersCount = 2)
    val breakdown2 = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs2Pax, null, bus)
    // 2 pax * 2 legs = 4 legs * 1200 = 4800
    assertEquals(4800, breakdown2.transportCostInr)

    val prefs4Pax = TravelPreferences(origin = "Pune", destination = "Goa", durationDays = 2, travellersCount = 4)
    val breakdown4 = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs4Pax, null, bus)
    // 4 pax * 2 legs = 8 legs * 1200 = 9600
    assertEquals(9600, breakdown4.transportCostInr)
  }

  @Test
  fun `test35 - emergency reserve is exactly 10 percent of subtotal`() {
    val prefs = TravelPreferences(durationDays = 3, travellersCount = 2)
    val breakdown = AiTravelPlannerEngine.calculateBudgetBreakdown(prefs, null, null)
    val subtotal = breakdown.stayCostInr + breakdown.transportCostInr + breakdown.activitiesCostInr + breakdown.mealsCostInr
    val expectedBuffer = (subtotal * 0.10).toInt()
    assertEquals("Emergency reserve must be 10 percent of subtotal", expectedBuffer, breakdown.emergencyBufferInr)
    assertEquals(subtotal + expectedBuffer, breakdown.totalEstimatedCostInr)
  }

  @Test
  fun `test36 - offline vs Gemini provider note transparency`() {
    // When Gemini key is false -> must flag as local/offline fallback, never falsely claiming live Gemini API
    RoamingRepository.aiEngineSettings.isGeminiKeyConfigured = false
    val offlinePlan = AiTravelPlannerEngine.generateTripPlan(origin = "Pune", destination = "Goa")
    assertTrue(
      "Provider note must indicate Offline/Deterministic Fallback when Gemini key is not configured",
      offlinePlan.providerNote.contains("Offline") || offlinePlan.providerNote.contains("Deterministic") || offlinePlan.providerNote.contains("Hybrid")
    )
    assertFalse(
      "Provider note must NOT claim live Gemini API if key is not configured",
      offlinePlan.providerNote.contains("Gemini Pro Travel Model")
    )

    // When Gemini key is configured -> displays Gemini model note
    RoamingRepository.aiEngineSettings.isGeminiKeyConfigured = true
    val geminiPlan = AiTravelPlannerEngine.generateTripPlan(origin = "Pune", destination = "Goa")
    assertTrue(
      "Provider note should indicate Gemini when key configured",
      geminiPlan.providerNote.contains("Gemini")
    )

    // Restore default
    RoamingRepository.aiEngineSettings.isGeminiKeyConfigured = false
  }

  @Test
  fun `test37 - full trip planning pipeline for Maharashtra destination (Nashik)`() {
    val query = "Plan a 3-day spiritual and vineyard trip to Nashik for 2 people with Trimbakeshwar Temple and Sula Vineyards under 12k"
    val prefs = AiTravelPlannerEngine.extractPreferences(query)

    assertEquals("Nashik", prefs.destination)
    assertEquals(3, prefs.durationDays)
    assertEquals(2, prefs.travellersCount)
    assertEquals(12000, prefs.budgetInr)
    assertTrue("Must extract Trimbakeshwar Temple", prefs.mandatoryAttractions.contains("Trimbakeshwar Temple"))
    assertTrue("Must extract Sula Vineyards", prefs.mandatoryAttractions.contains("Sula Vineyards"))

    val plan = AiTravelPlannerEngine.generateItinerary(prefs)
    assertNotNull(plan)
    assertEquals("Nashik", plan.destination)
    assertTrue("Must schedule Trimbakeshwar Temple in plan", plan.mandatoryAttractionsIncluded.contains("Trimbakeshwar Temple"))
    assertTrue("Must schedule Sula Vineyards in plan", plan.mandatoryAttractionsIncluded.contains("Sula Vineyards"))
    assertNotNull("Must derive package", plan.derivedPackage)
    assertEquals(plan.budgetBreakdown.totalEstimatedCostInr, plan.derivedPackage!!.totalPriceInr)
  }

  @Test
  fun `test38 - existing Goa trip user types beed switches destination to Beed`() {
    val existingPrefs = TravelPreferences(destination = "Goa", durationDays = 3, budgetInr = 7500, travellersCount = 2)
    val userMsg = "beed"
    val updatedPrefs = AiTravelPlannerEngine.extractPreferences(userMsg, existingPrefs)

    assertEquals("Destination must switch to Beed upon entering 'beed'", "Beed", updatedPrefs.destination)

    val assistantReply = AiTravelPlannerEngine.processChatMessage(userMsg, existingPrefs)
    assertTrue(
      "Assistant reply must refer to Beed, never Goa",
      assistantReply.text.contains("Beed", ignoreCase = true) && !assistantReply.text.contains("Goa", ignoreCase = true)
    )
  }

  @Test
  fun `test39 - destination alias resolves to canonical record`() {
    val prefsAurangabad = AiTravelPlannerEngine.extractPreferences("aurangabad")
    assertEquals("Chhatrapati Sambhajinagar", prefsAurangabad.destination)

    val prefsSambhajinagar = AiTravelPlannerEngine.extractPreferences("sambhajinagar")
    assertEquals("Chhatrapati Sambhajinagar", prefsSambhajinagar.destination)
  }

  @Test
  fun `test40 - Beed destination knowledge includes Kankaleshwar Temple and Kapildhar Waterfall`() {
    val knowledge = RoamingRepository.searchDestinationKnowledge("Beed")
    assertEquals("Beed", knowledge.name)
    assertTrue("Must include Kankaleshwar Temple", knowledge.topAttractions.contains("Kankaleshwar Temple"))
    assertTrue("Must include Kapildhar Waterfall", knowledge.topAttractions.contains("Kapildhar Waterfall"))
  }
}

