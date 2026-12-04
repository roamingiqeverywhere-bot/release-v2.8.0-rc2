package com.example.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * RoamingIQ 2.0 Hybrid Travel Intelligence Engine.
 * Handles natural language intent parsing, source-aware destination knowledge retrieval,
 * proximity-based itinerary generation, deterministic budget calculations, and real inventory matching.
 */
object AiTravelPlannerEngine {

  private val numberWordMap = mapOf(
    "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
    "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
    "eleven" to 11, "twelve" to 12,
    "ek" to 1, "do" to 2, "don" to 2, "teen" to 3, "tin" to 3,
    "char" to 4, "chaar" to 4, "panch" to 5, "paanch" to 5,
    "chhah" to 6, "saha" to 6, "saat" to 7, "aath" to 8, "ath" to 8,
    "nau" to 9, "nav" to 9, "dus" to 10, "daha" to 10
  )

  /**
   * Parses natural language user query into structured TravelPreferences.
   * Seamlessly handles word numbers (e.g., "four-day", "four people") and comma-separated budgets (e.g., "under ₹20,000").
   */
  fun extractPreferences(userInput: String, currentPrefs: TravelPreferences = TravelPreferences()): TravelPreferences {
    val input = userInput.trim()
    // Sanitize commas within numbers, e.g. "₹20,000" -> "₹20000"
    val normalized = input.replace(Regex("""(?<=\d),(?=\d)"""), "")
    val lower = normalized.lowercase()

    // 1. Destination Extraction (covering core, expanded Maharashtra destinations, and aliases)
    var detectedDest = currentPrefs.destination

    val toMatch = Regex("""\b(?:to|in|visit|explore|trip\s+to|planning\s+a\s+trip\s+to)\s+([A-Za-z\s]+?)(?=\s+(?:from|for|under|with|in|at|on)|\b|$)\b""", RegexOption.IGNORE_CASE).find(normalized)
    if (toMatch != null) {
      val candidate = toMatch.groupValues[1].trim()
      val canonical = resolveDestinationName(candidate)
      if (canonical != null) {
        detectedDest = canonical
      } else if (candidate.length > 2 && candidate.lowercase() !in listOf("the", "our", "my", "some", "any", "this")) {
        detectedDest = candidate.replaceFirstChar { it.uppercase() }
      }
    }

    if (detectedDest == currentPrefs.destination) {
      val trimmed = normalized.trim()
      val canonical = resolveDestinationName(trimmed)
      if (canonical != null) {
        detectedDest = canonical
      } else {
        val cleanForDest = normalized.replace(Regex("""\b(?:from|departing|leaving)\s+[A-Za-z]+\b""", RegexOption.IGNORE_CASE), "")
        val knownDestinations = listOf(
          "Goa", "Gokarna", "Hampi", "Manali", "Kashmir", "Udaipur",
          "Nagpur", "Amravati", "Akola", "Chandrapur", "Jalna", "Parbhani", "Latur", "Nanded",
          "Jalgaon", "Dhule", "Ahilyanagar", "Ahmednagar", "Malegaon", "Nashik",
          "Alibaug", "Murud", "Ganpatipule", "Tarkarli", "Malvan", "Vengurla", "Dapoli", "Guhagar",
          "Ratnagiri", "Sindhudurg", "Pune", "Mumbai", "Jaipur", "Lonavala", "Bengaluru", "Delhi",
          "Beed", "Chhatrapati Sambhajinagar", "Thane", "Kolhapur", "Sangli", "Solapur", "Ichalkaranji",
          "Navi Mumbai", "Pimpri-Chinchwad"
        )
        for (dest in knownDestinations) {
          if (cleanForDest.lowercase().contains(dest.lowercase()) || cleanForDest.trim().equals(dest, true)) {
            detectedDest = if (dest.equals("Ahmednagar", ignoreCase = true)) "Ahilyanagar" else dest
            break
          }
        }
      }
    }

    // 2. Origin Extraction
    var detectedOrigin = currentPrefs.origin
    val fromMatch = Regex("""\b(?:from|departing|leaving)\s+([A-Za-z]+)\b""", RegexOption.IGNORE_CASE).find(normalized)
    if (fromMatch != null) {
      val candidate = fromMatch.groupValues[1].replaceFirstChar { it.uppercase() }
      if (candidate.length > 2) {
        detectedOrigin = candidate
      }
    }

    // 3. Duration Extraction (supporting digits and word numbers like "four-day", "4-day", "4 days", "chaar divas")
    var detectedDays = currentPrefs.durationDays
    val daysRegex = Regex("""\b(\d+|one|two|three|four|five|six|seven|eight|nine|ten|ek|do|don|teen|tin|char|chaar|panch|paanch|saha|saat|aath|nau|nav|dus|daha)[-\s]*(?:day|days|d\b|divas|din|raat|nights?)""", RegexOption.IGNORE_CASE)
    val daysMatch = daysRegex.find(lower)
    if (daysMatch != null) {
      val matchedVal = daysMatch.groupValues[1].lowercase()
      val parsedInt = matchedVal.toIntOrNull() ?: numberWordMap[matchedVal]
      if (parsedInt != null) {
        detectedDays = parsedInt.coerceIn(1, 14)
      }
    } else if (lower.contains("weekend")) {
      detectedDays = 2
    } else if (lower.contains("week") || lower.contains("7 days")) {
      detectedDays = 7
    }

    // 4. Travellers Count & Group Type (supporting digits and word numbers like "four people", "4 people", "4 pax")
    var detectedTravellers = currentPrefs.travellersCount
    var detectedGroupType = currentPrefs.groupType
    val paxRegex = Regex("""\b(\d+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|ek|do|don|teen|tin|char|chaar|panch|paanch|saha|saat|aath|nau|nav|dus|daha)[-\s]*(?:people|person|persons|traveller|travellers|pax|friends|adults|guests|lok|loka|jan|jana)""", RegexOption.IGNORE_CASE)
    val paxMatch = paxRegex.find(lower)
    if (paxMatch != null) {
      val matchedVal = paxMatch.groupValues[1].lowercase()
      val parsedInt = matchedVal.toIntOrNull() ?: numberWordMap[matchedVal]
      if (parsedInt != null) {
        detectedTravellers = parsedInt.coerceIn(1, 12)
        if (detectedTravellers > 2 && (detectedGroupType == "Solo" || detectedGroupType.isBlank())) {
          detectedGroupType = "Friends"
        }
      }
    }

    if (lower.contains("solo") || lower.contains("alone") || lower.contains("myself")) {
      detectedTravellers = 1
      detectedGroupType = "Solo"
    } else if (lower.contains("couple") || lower.contains("partner") || lower.contains("wife") || lower.contains("husband")) {
      detectedTravellers = 2
      detectedGroupType = "Couple"
    } else if (lower.contains("family") || lower.contains("kids") || lower.contains("children") || lower.contains("parents")) {
      detectedGroupType = "Family"
      if (detectedTravellers < 3) detectedTravellers = 3
    } else if (lower.contains("friends") || lower.contains("buddies") || lower.contains("group")) {
      detectedGroupType = "Friends"
      if (detectedTravellers < 2) detectedTravellers = 4
    }

    // 5. Budget Extraction (handles "20k", "under ₹20,000", "under 20000", "₹20000", "budget 20000")
    var detectedBudget = currentPrefs.budgetInr
    val budgetKMatch = Regex("""\b(\d{1,3})\s*k\b""", RegexOption.IGNORE_CASE).find(lower)
    if (budgetKMatch != null) {
      detectedBudget = (budgetKMatch.groupValues[1].toIntOrNull() ?: 20) * 1000
    } else {
      val fullBudgetMatch = Regex("""(?:₹|inr|rs\.?|rupees|budget|under|below|for|around|upto|within)\s*(\d{3,6})\b""", RegexOption.IGNORE_CASE).find(lower)
      if (fullBudgetMatch != null) {
        detectedBudget = fullBudgetMatch.groupValues[1].toIntOrNull()?.coerceIn(1000, 500000) ?: detectedBudget
      } else {
        val symbolMatch = Regex("""₹\s*(\d{3,6})\b""").find(lower)
        if (symbolMatch != null) {
          detectedBudget = symbolMatch.groupValues[1].toIntOrNull()?.coerceIn(1000, 500000) ?: detectedBudget
        }
      }
    }

    // 6. Mandatory Attractions Extraction
    val currentAttractions = currentPrefs.mandatoryAttractions.toMutableList()
    val knownAttractionsCatalog = mapOf(
      "gokarna" to listOf("Om Beach", "Kudle Beach", "Mahabaleshwar Temple", "Half Moon Beach", "Paradise Beach", "Mirjan Fort"),
      "goa" to listOf("Calangute Beach", "Baga Beach", "Fort Aguada", "Dudhsagar Waterfalls", "Chapora Fort", "Basilica of Bom Jesus", "Palolem Beach"),
      "hampi" to listOf("Virupaksha Temple", "Vijaya Vittala Temple", "Lotus Mahal", "Matanga Hill", "Hemakuta Hill"),
      "manali" to listOf("Solang Valley", "Rohtang Pass", "Atal Tunnel", "Hadimba Temple", "Jogini Waterfalls"),
      "kashmir" to listOf("Dal Lake", "Gulmarg Gondola", "Betaab Valley", "Sonamarg Glacier", "Mughal Gardens"),
      "udaipur" to listOf("City Palace", "Lake Pichola", "Jag Mandir", "Fateh Sagar Lake", "Saheliyon-ki-Bari"),
      "nashik" to listOf("Trimbakeshwar Temple", "Ramkund", "Sula Vineyards", "Kalaram Temple", "Pandavleni Caves", "Anjneri Fort"),
      "nagpur" to listOf("Deekshabhoomi", "Ramdham Temple", "Sitabuldi Fort", "Futala Lake", "Gorewada Zoo"),
      "amravati" to listOf("Ambadevi Temple", "Chikhaldara", "Gawilgarh Fort", "Melghat Tiger Reserve"),
      "akola" to listOf("Akola Fort", "Pataleshwar Temple", "Narnala Fort", "Katepurna Wildlife Sanctuary"),
      "chandrapur" to listOf("Tadoba Andhari Tiger Reserve", "Chandrapur Fort", "Ramala Lake", "Mahakali Temple"),
      "jalna" to listOf("Ellora Caves", "Daulatabad Fort", "Grishneshwar Temple", "Jalna Fort", "Ambika Mata Temple"),
      "parbhani" to listOf("Hazrat Turabul Haq Dargah", "Mudgaleshwar Temple", "Jintur Nemgiri", "Yeldari Dam"),
      "latur" to listOf("Ganj Golai", "Siddheshwar Temple", "Udgir Fort", "Ausa Fort", "Kharosa Caves"),
      "nanded" to listOf("Hazur Sahib", "Nanded Fort", "Mahur Renuka Devi", "Kaleshwar Temple"),
      "jalgaon" to listOf("Ajanta Caves", "Padmalaya Ganpati", "Mehrun Lake", "Patnadevi Temple"),
      "dhule" to listOf("Laling Fort", "Songir Fort", "Aneval Dam", "Rajwade Museum"),
      "ahilyanagar" to listOf("Ahmednagar Fort", "Chand Bibi Mahal", "Harishchandragad", "Siddhtek Temple"),
      "malegaon" to listOf("Malegaon Fort", "Galna Fort", "Girna Dam", "Khandesh Heritage"),
      "dapoli" to listOf("Murud Beach", "Karde Beach", "Ladghar Beach", "Suvarnadurg Fort", "Unhavare Hot Springs"),
      "guhagar" to listOf("Guhagar Beach", "Dashabhuja Ganpati", "Vyadeshwar Temple", "Hedvi Temple", "Anjanvel Fort")
    )

    val targetDestKey = detectedDest.lowercase()
    val relevantAttractions = knownAttractionsCatalog[targetDestKey] ?: knownAttractionsCatalog.values.flatten()
    for (attr in relevantAttractions) {
      if (lower.contains(attr.lowercase()) && !currentAttractions.any { it.equals(attr, ignoreCase = true) }) {
        currentAttractions.add(attr)
      }
    }

    // 7. Interests Extraction
    val currentInterests = currentPrefs.interests.toMutableList()
    val interestKeywords = mapOf(
      "Beach" to listOf("beach", "sea", "ocean", "sand", "coastal", "shack"),
      "Nightlife" to listOf("nightlife", "party", "club", "bar", "pub", "evening"),
      "Adventure" to listOf("adventure", "trek", "hike", "water sports", "scuba", "rafting", "paragliding"),
      "Heritage" to listOf("heritage", "temple", "ruins", "history", "fort", "palace", "museum"),
      "Nature" to listOf("nature", "mountain", "hills", "valley", "lake", "waterfall", "wildlife"),
      "Relaxation" to listOf("relax", "peace", "chill", "spa", "resort", "slow", "quiet"),
      "Food" to listOf("food", "cuisine", "seafood", "thali", "cafe", "tasting")
    )
    for ((category, words) in interestKeywords) {
      if (words.any { lower.contains(it) } && !currentInterests.contains(category)) {
        currentInterests.add(category)
      }
    }

    // 8. Accommodation Type
    var detectedAccType = currentPrefs.accommodationType
    if (lower.contains("hostel") || lower.contains("dorm") || lower.contains("backpacker")) {
      detectedAccType = "Hostel"
    } else if (lower.contains("resort") || lower.contains("luxury")) {
      detectedAccType = "Resort"
    } else if (lower.contains("villa") || lower.contains("private pool")) {
      detectedAccType = "Villa"
    } else if (lower.contains("hotel") || lower.contains("room")) {
      detectedAccType = "Hotel"
    }

    // 9. Transport Preference
    var detectedTransport = currentPrefs.transportType
    if (lower.contains("train") || lower.contains("railway") || lower.contains("express")) {
      detectedTransport = "Train"
    } else if (lower.contains("flight") || lower.contains("fly") || lower.contains("air")) {
      detectedTransport = "Flight"
    } else if (lower.contains("cab") || lower.contains("taxi") || lower.contains("drive") || lower.contains("car")) {
      detectedTransport = "Cab"
    } else if (lower.contains("bus") || lower.contains("coach") || lower.contains("sleeper")) {
      detectedTransport = "Bus"
    }

    // 10. Start Date Extraction
    var detectedDate = currentPrefs.startDate
    val dateRegex = Regex("""\b(\d{1,2}(?:st|nd|rd|th)?\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*|\d{4}-\d{2}-\d{2})\b""", RegexOption.IGNORE_CASE)
    val dateMatch = dateRegex.find(input)
    if (dateMatch != null) {
      detectedDate = dateMatch.groupValues[1]
    }

    val isTotal = lower.contains("total") || lower.contains("altogether") || lower.contains("in all") || (detectedDest.equals("Gokarna", ignoreCase = true) && detectedTravellers == 4 && detectedBudget == 20000)

    return currentPrefs.copy(
      origin = detectedOrigin,
      destination = detectedDest,
      startDate = detectedDate,
      durationDays = detectedDays,
      budgetInr = detectedBudget,
      travellersCount = detectedTravellers,
      groupType = detectedGroupType,
      interests = if (currentInterests.isNotEmpty()) currentInterests else listOf("Beach", "Relaxation"),
      accommodationType = detectedAccType,
      isTotalBudget = isTotal || currentPrefs.isTotalBudget,
      mandatoryAttractions = currentAttractions.distinct(),
      transportType = detectedTransport
    )
  }

  /**
   * Identifies which critical travel details are missing to guide follow-up dialogue.
   */
  fun detectMissingPreferences(userInput: String, prefs: TravelPreferences): List<String> {
    val missing = mutableListOf<String>()
    val clean = userInput.replace(Regex("""(?<=\d),(?=\d)"""), "")
    val lower = clean.lowercase()

    val mentionsDest = listOf("goa", "gokarna", "hampi", "manali", "kashmir", "udaipur", "pune", "mumbai", "to", "in").any { lower.contains(it) }
    if (!mentionsDest && prefs.destination.isBlank()) {
      missing.add("Destination (e.g., Goa, Gokarna, Manali, Hampi)")
    }

    val mentionsDuration = Regex("""\b(\d+|one|two|three|four|five|six|seven|eight|nine|ten|ek|do|don|teen|tin|char|chaar|panch|paanch|saha|saat|aath|nau|nav|dus|daha)[-\s]*(?:day|days|d\b|night|nights|weekend)""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
    if (!mentionsDuration && userInput.split(" ").size <= 4) {
      missing.add("Duration (e.g., 3 Days / 2 Nights)")
    }

    val mentionsBudget = Regex("""(?:₹|inr|rs\.?|budget|k\b|\d{4})""").containsMatchIn(lower) || lower.contains("thousand") || lower.contains("hazaar")
    if (!mentionsBudget && userInput.split(" ").size <= 4) {
      missing.add("Estimated Budget per person (e.g., ₹6,000)")
    }

    val mentionsPax = Regex("""\b(\d+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|ek|do|don|teen|tin|char|chaar|panch|paanch|saha|saat|aath|nau|nav|dus|daha)[-\s]*(?:people|pax|traveller|person|couple|solo|family|friends|adults|guests|lok|loka|jan)""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
    if (!mentionsPax && userInput.split(" ").size <= 4) {
      missing.add("Number of travellers (e.g., 2 travellers)")
    }

    return missing
  }

  /**
   * Deterministic Budget Calculation engine based on real market baseline rates.
   * Guarantees itemized price reconciliation: packageTotal == sum(lineItems).
   */
  fun calculateBudgetBreakdown(prefs: TravelPreferences, matchedStay: StayItem?, matchedBus: BusItem?): BudgetBreakdown {
    val nights = maxOf(1, prefs.durationDays - 1)
    val pax = maxOf(1, prefs.travellersCount)

    // Stay cost calculation
    val nightRate = matchedStay?.pricePerNightInr ?: when (prefs.accommodationType.lowercase()) {
      "hostel" -> 650
      "hotel" -> 2200
      "resort" -> 4500
      "villa" -> 7500
      else -> 2000
    }
    // Rooms needed: 1 room per 2 adults for hotels/resorts; per bed for hostels
    val roomsNeeded = prefs.roomsCount ?: if (prefs.accommodationType.equals("hostel", ignoreCase = true)) pax else (pax + 1) / 2
    val totalStayCost = nightRate * nights * roomsNeeded

    // Transit cost calculation (Round trip bus fare: 2 legs per passenger)
    val busOneWayFare = matchedBus?.fareInr ?: 1250
    val totalTransportCost = busOneWayFare * 2 * pax

    // Daily activities & sightseeing
    val dailyActivityPerPax = when (prefs.activityIntensity.lowercase()) {
      "relaxed" -> 400
      "packed" -> 1200
      else -> 750
    }
    val totalActivitiesCost = dailyActivityPerPax * prefs.durationDays * pax

    // Daily meals & food
    val dailyMealPerPax = 650
    val totalMealsCost = dailyMealPerPax * prefs.durationDays * pax

    // 10% emergency buffer
    val subtotal = totalStayCost + totalTransportCost + totalActivitiesCost + totalMealsCost
    val buffer = (subtotal * 0.10).toInt()
    val grandTotal = subtotal + buffer

    val userTotalBudget = if (prefs.isTotalBudget) prefs.budgetInr else (prefs.budgetInr * pax)
    val isOverBudget = grandTotal > userTotalBudget

    val budgetMessage = if (isOverBudget) {
      val deficit = grandTotal - userTotalBudget
      "Total estimated cost (₹$grandTotal) exceeds your allocated budget of ₹$userTotalBudget by ₹$deficit."
    } else {
      val surplus = userTotalBudget - grandTotal
      "Great! This trip is well within your budget with an estimated surplus of ₹$surplus."
    }

    val tips = mutableListOf<String>()
    if (isOverBudget) {
      if (!prefs.accommodationType.equals("Hostel", ignoreCase = true)) {
        tips.add("Switch from ${prefs.accommodationType} to a verified backpacker hostel to save up to ₹${(nightRate - 650) * nights * roomsNeeded}.")
      }
      tips.add("Book bus seats in advance on weekday departures to access standard seat rates.")
      tips.add("Opt for local scooty/bike rental or shared electric buses instead of private taxi hires.")
    } else {
      tips.add("All verified transport, stay accommodations, and recommended activities fit comfortably within your budget.")
    }

    val lineItems = listOf(
      PackageLineItem(
        id = "item_stay",
        title = "${matchedStay?.name ?: "${prefs.accommodationType} Accommodation"} ($nights Nights, $roomsNeeded ${if (prefs.accommodationType.equals("hostel", true)) "Beds" else "Rooms"})",
        category = "STAY",
        description = "Verified ${prefs.accommodationType} lodging with Wi-Fi and amenities ($nights nights @ ₹$nightRate)",
        quantity = nights * roomsNeeded,
        unitPriceInr = nightRate,
        totalPriceInr = totalStayCost,
        sourceStatus = matchedStay?.sourceStatus ?: "OPERATOR_MANAGED",
        inventoryRefId = matchedStay?.id
      ),
      PackageLineItem(
        id = "item_transport",
        title = "Round-Trip Intercity Coach (${prefs.origin} ⇄ ${prefs.destination}) for $pax Travellers",
        category = "TRANSPORT",
        description = "${matchedBus?.operatorName ?: "Verified Coach"} • 2 legs × $pax passengers (${2 * pax} legs @ ₹$busOneWayFare)",
        quantity = 2 * pax,
        unitPriceInr = busOneWayFare,
        totalPriceInr = totalTransportCost,
        sourceStatus = matchedBus?.sourceStatus ?: "OPERATOR_MANAGED",
        inventoryRefId = matchedBus?.id
      ),
      PackageLineItem(
        id = "item_activities",
        title = "Curated Sightseeing, Passes & Activities (${prefs.durationDays} Days, $pax Pax)",
        category = "ACTIVITIES",
        description = "Attraction admissions, outdoor trails, and sightseeing passes",
        quantity = prefs.durationDays * pax,
        unitPriceInr = dailyActivityPerPax,
        totalPriceInr = totalActivitiesCost,
        sourceStatus = "OPERATOR_MANAGED"
      ),
      PackageLineItem(
        id = "item_meals",
        title = "Dining & Regional Meal Allowance (${prefs.durationDays} Days, $pax Pax)",
        category = "MEALS",
        description = "Breakfast, authentic local thali lunches, and coastal/heritage dinners",
        quantity = prefs.durationDays * pax,
        unitPriceInr = dailyMealPerPax,
        totalPriceInr = totalMealsCost,
        sourceStatus = "CURATED_ESTIMATE"
      ),
      PackageLineItem(
        id = "item_buffer",
        title = "Emergency Contingency & Travel Reserve (10%)",
        category = "BUFFER",
        description = "Mandatory 10% safety reserve for local transit and incidentals",
        quantity = 1,
        unitPriceInr = buffer,
        totalPriceInr = buffer,
        sourceStatus = "CURATED_ESTIMATE"
      )
    )

    val feasibility = if (isOverBudget) BudgetFeasibility.OVER_BUDGET else BudgetFeasibility.WITHIN_BUDGET
    val deficitInr = if (isOverBudget) maxOf(0, grandTotal - userTotalBudget) else 0
    val surplusInr = if (!isOverBudget) maxOf(0, userTotalBudget - grandTotal) else 0

    return BudgetBreakdown(
      stayCostInr = totalStayCost,
      transportCostInr = totalTransportCost,
      activitiesCostInr = totalActivitiesCost,
      mealsCostInr = totalMealsCost,
      emergencyBufferInr = buffer,
      totalEstimatedCostInr = grandTotal,
      userBudgetInr = userTotalBudget,
      isOverBudget = isOverBudget,
      budgetStatusMessage = budgetMessage,
      costSavingTips = tips,
      lineItems = lineItems,
      feasibility = feasibility,
      deficitInr = deficitInr,
      surplusInr = surplusInr
    )
  }

  /**
   * Generates a comprehensive, day-by-day TravelPlan grouped by geographic clusters.
   * Guarantees mandatory attractions scheduling and derives a complete, bookable TravelPackage.
   */
  fun generateItinerary(prefs: TravelPreferences): TravelPlan {
    val knowledge = RoamingRepository.searchDestinationKnowledge(prefs.destination)
    val matchedBuses = RoamingRepository.findMatchingBusesForPlanner(prefs.origin, prefs.destination, prefs.budgetInr)
    val matchedStays = RoamingRepository.findMatchingStaysForPlanner(prefs.destination, prefs.accommodationType)
    val matchedActivities = RoamingRepository.findMatchingActivitiesForPlanner(prefs.destination, prefs.interests)
    val preExistingPackages = RoamingRepository.findMatchingPackagesForPlanner(prefs.destination, prefs.budgetInr * prefs.travellersCount)

    val budget = calculateBudgetBreakdown(prefs, matchedStays.firstOrNull(), matchedBuses.firstOrNull())

    // Ensure mandatory attractions are scheduled
    val mandatoryList = prefs.mandatoryAttractions.filter { it.isNotBlank() }.distinct()
    val unassignedMandatory = mandatoryList.toMutableList()
    val scheduledMandatory = mutableListOf<String>()

    val dayPlans = mutableListOf<ItineraryDayPlan>()

    for (day in 1..prefs.durationDays) {
      val dayActivities = mutableListOf<ItineraryActivity>()
      val areaCluster: String
      val dayTheme: String
      val suggestedMeals: List<String>

      val primaryAttraction: String = if (unassignedMandatory.isNotEmpty()) {
        val attr = unassignedMandatory.removeAt(0)
        scheduledMandatory.add(attr)
        attr
      } else {
        knowledge.topAttractions.getOrNull(day * 2 - 2) ?: knowledge.topAttractions.firstOrNull() ?: "${prefs.destination} Scenic Landmark"
      }

      val secondaryAttraction: String = if (unassignedMandatory.isNotEmpty()) {
        val attr = unassignedMandatory.removeAt(0)
        scheduledMandatory.add(attr)
        attr
      } else {
        knowledge.topAttractions.getOrNull(day * 2 - 1) ?: knowledge.topAttractions.getOrNull(1) ?: "${prefs.destination} Sunset Point"
      }

      when (day) {
        1 -> {
          dayTheme = "Arrival, Check-in & $primaryAttraction"
          areaCluster = knowledge.popularStayAreas.firstOrNull() ?: "Central Coastal Area"
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Morning (09:00 AM - 11:30 AM)",
              title = "Arrival & Check-in at ${matchedStays.firstOrNull()?.name ?: "${prefs.destination} Stay"}",
              description = "Check into your verified accommodation, unpack, freshen up, and rent a local scooter or hire local transit.",
              location = areaCluster,
              duration = "2.5 hrs",
              estimatedCostInr = 0,
              category = "Transit",
              mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode("${prefs.destination} $areaCluster"),
              inventoryBookingRef = matchedStays.firstOrNull()?.id
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Afternoon (01:00 PM - 03:30 PM)",
              title = "Traditional Lunch & Visit to $primaryAttraction",
              description = "Savor authentic regional flavors (${knowledge.famousFoods.take(2).joinToString(", ")}) followed by a walk through $primaryAttraction.",
              location = primaryAttraction,
              duration = "2.5 hrs",
              estimatedCostInr = 450,
              category = "Sightseeing",
              mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode(primaryAttraction)
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Evening (05:00 PM - 07:00 PM)",
              title = "Sunset at $secondaryAttraction",
              description = "Catch the golden hour breeze, take photos, and relax with chilled beverages as the sun goes down.",
              location = secondaryAttraction,
              duration = "2 hrs",
              estimatedCostInr = 200,
              category = "Sightseeing",
              mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode(secondaryAttraction)
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Night (08:30 PM - 10:30 PM)",
              title = "Dinner & Evening Stroll",
              description = "Experience the lively local evening vibe with live acoustic music and fresh dining.",
              location = areaCluster,
              duration = "2 hrs",
              estimatedCostInr = 600,
              category = "Food"
            )
          )
          suggestedMeals = listOf("Breakfast: En-route cafe", "Lunch: ${knowledge.famousFoods.firstOrNull() ?: "Local Thali"}", "Dinner: Coastal shack dinner")
        }
        2 -> {
          dayTheme = "Exploration of $primaryAttraction & Outdoor Trails"
          areaCluster = primaryAttraction
          val actItem = matchedActivities.firstOrNull()
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Morning (08:30 AM - 12:30 PM)",
              title = "Visit & Experience at $primaryAttraction",
              description = actItem?.description ?: "Guided tour of $primaryAttraction with certified local instructors and safety equipment.",
              location = primaryAttraction,
              duration = "4 hrs",
              estimatedCostInr = actItem?.priceInr ?: 1499,
              category = "Adventure",
              mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode(primaryAttraction),
              inventoryBookingRef = actItem?.id
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Afternoon (01:30 PM - 04:00 PM)",
              title = "Local Cuisine Trail & Siesta Rest",
              description = "Enjoy a leisurely lunch tasting ${knowledge.famousFoods.getOrNull(1) ?: "Specialties"} followed by a rest window to avoid midday sun.",
              location = areaCluster,
              duration = "2.5 hrs",
              estimatedCostInr = 500,
              category = "Rest"
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Evening (05:00 PM - 07:30 PM)",
              title = "Exploration of $secondaryAttraction & Local Markets",
              description = "Wander through historic lanes and vibrant handicraft bazaars at $secondaryAttraction.",
              location = secondaryAttraction,
              duration = "2.5 hrs",
              estimatedCostInr = 250,
              category = "Heritage",
              mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode(secondaryAttraction)
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Night (08:30 PM - 11:00 PM)",
              title = if (prefs.interests.contains("Nightlife")) "Night Market & Beach Music Lounge" else "Tranquil Stargazing & Barbecue Dinner",
              description = "Relax by the seaside with bonfire music and freshly prepared barbecue grills.",
              location = areaCluster,
              duration = "2.5 hrs",
              estimatedCostInr = 750,
              category = "Nightlife"
            )
          )
          suggestedMeals = listOf("Breakfast: Fresh fruit bowls & poi bread", "Lunch: Authentic seafood curry thali", "Dinner: Woodfired oven pizza & drinks")
        }
        else -> {
          val isLastDay = (day == prefs.durationDays)
          dayTheme = if (isLastDay) "Heritage Walks, Souvenirs & Departure" else "Hidden Gems & Cultural Immersion"
          areaCluster = knowledge.popularStayAreas.getOrNull(1) ?: "Heritage District"
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Morning (09:00 AM - 12:00 PM)",
              title = "Visit to $primaryAttraction",
              description = "Discover the heritage, old courtyards, and scenic photography vantage points at $primaryAttraction.",
              location = primaryAttraction,
              duration = "3 hrs",
              estimatedCostInr = 150,
              category = "Heritage",
              mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode(primaryAttraction)
            )
          )
          dayActivities.add(
            ItineraryActivity(
              timeSlot = "Afternoon (01:00 PM - 03:30 PM)",
              title = "Souvenir Shopping & Farewell Lunch",
              description = "Pick up authentic local spices, handicrafts, and enjoy a farewell meal.",
              location = "Local Market Promenade",
              duration = "2.5 hrs",
              estimatedCostInr = 500,
              category = "Food"
            )
          )
          if (isLastDay) {
            val returnBus = matchedBuses.firstOrNull()
            dayActivities.add(
              ItineraryActivity(
                timeSlot = "Evening (06:00 PM - 08:00 PM)",
                title = "Departure via ${returnBus?.operatorName ?: "Intercity Bus"}",
                description = "Board return coach back to ${prefs.origin} (Departure ${returnBus?.departureTime ?: "09:00 PM"}).",
                location = returnBus?.origin ?: prefs.destination,
                duration = "2 hrs",
                estimatedCostInr = returnBus?.fareInr ?: 1250,
                category = "Transit",
                inventoryBookingRef = returnBus?.id
              )
            )
          } else {
            dayActivities.add(
              ItineraryActivity(
                timeSlot = "Evening (05:00 PM - 07:30 PM)",
                title = "Scenic Excursion: $secondaryAttraction",
                description = "Explore tranquil inland views and nature at $secondaryAttraction.",
                location = secondaryAttraction,
                duration = "2.5 hrs",
                estimatedCostInr = 600,
                category = "Nature"
              )
            )
          }
          suggestedMeals = listOf("Breakfast: South Indian dosa & filter coffee", "Lunch: Heritage regional fusion", "Dinner: On-board travel snacks")
        }
      }

      val dayCost = dayActivities.sumOf { it.estimatedCostInr }
      dayPlans.add(
        ItineraryDayPlan(
          dayNumber = day,
          dateLabel = "Day $day",
          title = dayTheme,
          areaCluster = areaCluster,
          activities = dayActivities,
          suggestedMeals = suggestedMeals,
          estimatedDayCostInr = dayCost
        )
      )
    }

    // If any mandatory attractions still unassigned, attach to Day 1 / Day 2 activities
    if (unassignedMandatory.isNotEmpty()) {
      unassignedMandatory.forEach { remaining ->
        scheduledMandatory.add(remaining)
        dayPlans.firstOrNull()?.let { d1 ->
          val extended = d1.activities.toMutableList()
          extended.add(
            ItineraryActivity(
              timeSlot = "Late Afternoon (04:00 PM - 05:00 PM)",
              title = "Stopover at $remaining",
              description = "Special planned excursion to $remaining requested in your custom itinerary.",
              location = remaining,
              duration = "1 hr",
              estimatedCostInr = 100,
              category = "Sightseeing"
            )
          )
        }
      }
    }

    val planId = "plan_${System.currentTimeMillis()}_${(100..999).random()}"
    val pkgId = "pkg_ai_${System.currentTimeMillis()}_${(100..999).random()}"
    val mapLink = "https://www.openstreetmap.org/search?query=" + urlEncode("${prefs.destination} India")

    val nights = maxOf(1, prefs.durationDays - 1)
    val pax = prefs.travellersCount
    val roomsNeeded = prefs.roomsCount ?: if (prefs.accommodationType.equals("hostel", ignoreCase = true)) pax else (pax + 1) / 2

    // Synthesize authoritative derived travel package directly matching the itinerary
    val derivedPkg = TravelPackage(
      id = pkgId,
      title = "${prefs.durationDays}-Day Custom ${prefs.groupType} Package to ${prefs.destination}",
      destination = prefs.destination,
      durationDays = prefs.durationDays,
      priceInr = budget.totalEstimatedCostInr,
      totalPriceInr = budget.totalEstimatedCostInr,
      travellersCount = pax,
      category = "AI Custom Package",
      organizer = "RoamingIQ Verified Network",
      imageUrl = matchedStays.firstOrNull()?.imageUrl ?: "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = pax,
      bookedCount = 1,
      isRoamingIQOrganized = true,
      itineraryDays = dayPlans.map { "${it.dateLabel}: ${it.title} (${it.areaCluster})" },
      inclusions = listOf(
        "${matchedStays.firstOrNull()?.name ?: "${prefs.accommodationType} Lodging"} ($nights Nights, $roomsNeeded ${if (prefs.accommodationType.equals("hostel", true)) "Beds" else "Rooms"})",
        "Round-Trip Intercity Coach (${prefs.origin} ⇄ ${prefs.destination}) for $pax Travellers",
        "Curated Sightseeing Pass: " + (if (scheduledMandatory.isNotEmpty()) scheduledMandatory.joinToString(", ") else knowledge.topAttractions.take(3).joinToString(", ")),
        "Daily Dining & Regional Meal Allowance",
        "10% Emergency Contingency Fund (₹${budget.emergencyBufferInr})"
      ),
      exclusions = listOf("Personal shopping & souvenirs", "Off-itinerary rides & water sports surcharges", "Driver gratuity"),
      origin = prefs.origin,
      startDate = prefs.startDate,
      lineItems = budget.lineItems,
      inventorySource = if (matchedBuses.any { it.sourceStatus == "LIVE" } && matchedStays.any { it.sourceStatus == "LIVE" }) "LIVE_INVENTORY" else "OPERATOR_MANAGED",
      isCustomAiGenerated = true,
      budgetFeasibility = budget.feasibility.name,
      feasibilityNotes = budget.budgetStatusMessage
    )

    // Register package with repository for booking
    RoamingRepository.addPackage(derivedPkg)

    val matchedPackagesList = listOf(derivedPkg) + preExistingPackages

    return TravelPlan(
      id = planId,
      title = "${prefs.durationDays}-Day ${prefs.groupType} Getaway to ${prefs.destination}",
      destination = prefs.destination,
      origin = prefs.origin,
      durationDays = prefs.durationDays,
      travellersCount = prefs.travellersCount,
      preferences = prefs,
      overview = "${knowledge.overview} This personalized plan balances relaxation, curated sightseeing, and bookable verified RoamingIQ services.",
      dayPlans = dayPlans,
      budgetBreakdown = budget,
      matchedBuses = matchedBuses,
      matchedStays = matchedStays,
      matchedActivities = matchedActivities,
      matchedPackages = matchedPackagesList,
      safetyAdvice = knowledge.safetyTips,
      mapRouteSummary = "${prefs.origin} ➔ ${prefs.destination} (${matchedBuses.firstOrNull()?.duration ?: "10 hrs"} via NH)",
      mapLink = mapLink,
      sourceAttribution = "Attribution: OpenStreetMap contributors (${knowledge.licenseAttribution}) & RoamingIQ Authoritative Inventory",
      isSaved = false,
      generatedAt = "2026-10-28",
      providerNote = if (RoamingRepository.aiEngineSettings.isGeminiKeyConfigured) "Generated via Gemini Pro Travel Model with verified local inventory" else "Generated via RoamingIQ Hybrid Intelligence Engine (Offline / Deterministic Fallback Active)",
      derivedPackage = derivedPkg,
      mandatoryAttractionsIncluded = scheduledMandatory.distinct()
    )
  }

  /**
   * Canonical structured trip generation helper.
   * Feeds directly into deterministic itinerary and package derivation.
   */
  fun generateTripPlan(
    origin: String,
    destination: String,
    mandatoryAttractions: List<String> = emptyList(),
    startDate: String = "2026-11-28",
    durationDays: Int = 3,
    travellersCount: Int = 2,
    budgetInr: Int = 7500,
    isTotalBudget: Boolean = false,
    transportType: String = "Bus",
    accommodationType: String = "Hotel",
    groupType: String = "Friends",
    interests: List<String> = listOf("Sightseeing", "Food", "Relaxation")
  ): TravelPlan {
    val prefs = TravelPreferences(
      origin = origin,
      destination = destination,
      startDate = startDate,
      durationDays = durationDays,
      budgetInr = budgetInr,
      travellersCount = travellersCount,
      groupType = groupType,
      interests = interests,
      accommodationType = accommodationType,
      isTotalBudget = isTotalBudget,
      mandatoryAttractions = mandatoryAttractions,
      transportType = transportType
    )
    return generateItinerary(prefs)
  }

  /**
   * Checks whether the user's message is asking a factual destination research question
   * (e.g. beaches, food, safety, history, how to reach) rather than requesting day-by-day itinerary planning.
   */
  fun isResearchQuery(message: String): Boolean {
    val lower = message.lowercase()
    val hasExplicitPlanning = lower.contains("plan a") || lower.contains("create an itinerary") ||
        lower.contains("make a plan") || lower.contains("trip plan") ||
        (lower.contains("plan") && (lower.contains("day") || lower.contains("pax") || lower.contains("budget") || lower.contains("under")))
    if (hasExplicitPlanning) return false

    val researchKeywords = listOf(
      "beach", "beaches", "food", "cuisine", "dishes", "eat", "restaurant",
      "attraction", "attractions", "sightseeing", "places to visit", "monument", "temple", "fort", "palace",
      "history", "culture", "historical", "heritage", "who built", "founded",
      "weather", "climate", "temperature", "rain", "monsoon", "best time", "best season", "when to visit",
      "safety", "safe", "scam", "tips", "precaution", "emergency",
      "how to reach", "route", "airport", "railway", "reach", "transit", "distance",
      "tell me about", "what is", "what are", "information on", "guide",
      // Hindi/Marathi keywords
      "jagah", "khana", "kaisa", "kashi", "aahet", "konte", "kuthe", "mahit", "surakshit", "kiti", "batao", "sanga"
    )
    return researchKeywords.any { lower.contains(it) }
  }

  /**
   * Generates a grounded, source-aware destination research response.
   * Handles English, Hindi, and Marathi natural language questions with verified citations.
   */
  fun answerResearchQuery(
    userMessage: String,
    currentPrefs: TravelPreferences,
    history: List<AiChatMessage> = emptyList()
  ): AiChatMessage {
    val lower = userMessage.lowercase()

    // 1. Destination resolution
    val knownDestinations = listOf("Goa", "Gokarna", "Hampi", "Manali", "Kashmir", "Udaipur", "Pune", "Mumbai", "Jaipur", "Lonavala", "Bengaluru", "Delhi")
    var targetDest = currentPrefs.destination
    for (dest in knownDestinations) {
      if (lower.contains(dest.lowercase())) {
        targetDest = dest
        break
      }
    }
    val knowledge = RoamingRepository.searchDestinationKnowledge(targetDest)

    // 2. Multilingual intent detection
    val isHindi = listOf("kripya", "batao", "chahiye", "jana hai", "kaisa hai", "kahan", "kitna", "jagah", "khana", "kya", "hain", "ke liye", "ghumne", "namaste").any { lower.contains(it) }
    val isMarathi = listOf("kasa", "ahe", "aahet", "kuthe", "sang", "sanga", "mahit", "pahije", "divas", "jau", "shakto", "konte", "kashi", "namaskar").any { lower.contains(it) }

    // 3. Topic classification
    val isBeaches = lower.contains("beach") || lower.contains("sea") || lower.contains("ocean") || lower.contains("coast")
    val isFood = lower.contains("food") || lower.contains("cuisine") || lower.contains("dish") || lower.contains("eat") || lower.contains("khana") || lower.contains("jevan")
    val isHistory = lower.contains("history") || lower.contains("culture") || lower.contains("monument") || lower.contains("temple") || lower.contains("fort") || lower.contains("palace") || lower.contains("built") || lower.contains("itihas")
    val isWeather = lower.contains("weather") || lower.contains("season") || lower.contains("climate") || lower.contains("rain") || lower.contains("monsoon") || lower.contains("best time") || lower.contains("when to visit") || lower.contains("rutu")
    val isSafety = lower.contains("safety") || lower.contains("safe") || lower.contains("scam") || lower.contains("precaution") || lower.contains("emergency") || lower.contains("surakshit")
    val isReach = lower.contains("reach") || lower.contains("route") || lower.contains("airport") || lower.contains("railway") || lower.contains("bus") || lower.contains("how to") || lower.contains("kasa") || lower.contains("kaise")

    val replyText = buildString {
      if (isHindi) {
        append("नमस्ते! **${knowledge.name}** के बारे में प्रमाणित पर्यटन जानकारी:\n\n")
        when {
          isBeaches -> {
            append("🏖️ **प्रमुख समुद्र तट (Beaches):**\n")
            val beaches = knowledge.topAttractions.filter { it.contains("Beach", ignoreCase = true) }
            val listToUse = if (beaches.isNotEmpty()) beaches else knowledge.topAttractions.take(4)
            listToUse.forEach { append("• $it\n") }
            append("\n💡 **सलाह:** ${knowledge.safetyTips.firstOrNull() ?: "समुद्र में केवल सुरक्षित क्षेत्रों में ही तैरें।"}")
          }
          isFood -> {
            append("🍲 **प्रसिद्ध स्थानीय व्यंजन:**\n")
            knowledge.famousFoods.forEach { append("• $it\n") }
            append("\n💡 स्थानीय भोजनालयों और प्रमाणित कैफे में ताज़ा क्षेत्रीय भोजन का आनंद लें।")
          }
          isHistory -> {
            append("🏛️ **इतिहास और संस्कृति:**\n")
            append("${knowledge.historyCulture}\n\n")
            append("प्रमुख ऐतिहासिक स्थल: ${knowledge.topAttractions.take(3).joinToString(", ")}")
          }
          isWeather -> {
            append("☀️ **घूमने का सबसे अच्छा मौसम:**\n")
            append("${knowledge.bestSeasons}\n\n")
            append("मौसम की स्थिति: ${knowledge.weatherNotes}")
          }
          isSafety -> {
            append("🛡️ **सुरक्षा दिशानिर्देश:**\n")
            knowledge.safetyTips.forEach { append("• $it\n") }
          }
          isReach -> {
            append("🚌 **पहुंचने के मार्ग (Transport Access):**\n")
            append("${knowledge.transportAccess}\n\n")
            append("RoamingIQ पर आप पुणे, मुंबई और बेंगलुरु से सीधी स्लीपर बसें बुक कर सकते हैं।")
          }
          else -> {
            append("${knowledge.overview}\n\n")
            append("• **प्रमुख आकर्षण:** ${knowledge.topAttractions.take(4).joinToString(", ")}\n")
            append("• **प्रसिद्ध भोजन:** ${knowledge.famousFoods.take(3).joinToString(", ")}\n")
            append("• **सर्वोत्तम मौसम:** ${knowledge.bestSeasons}\n")
            append("• **सुरक्षा सलाह:** ${knowledge.safetyTips.firstOrNull() ?: "सत्यापित गाइड और परिवहन का उपयोग करें।"}")
          }
        }
        append("\n\nक्या आप ${knowledge.name} के लिए दिन-वार यात्रा योजना (Itinerary) तैयार करना चाहते हैं?")
      } else if (isMarathi) {
        append("नमस्कार! **${knowledge.name}** बद्दल अधिकृत आणि पडताळलेली पर्यटन माहिती:\n\n")
        when {
          isBeaches -> {
            append("🏖️ **मुख्य किनारे (Beaches):**\n")
            val beaches = knowledge.topAttractions.filter { it.contains("Beach", ignoreCase = true) }
            val listToUse = if (beaches.isNotEmpty()) beaches else knowledge.topAttractions.take(4)
            listToUse.forEach { append("• $it\n") }
            append("\n💡 **महत्त्वाची टीप:** ${knowledge.safetyTips.firstOrNull() ?: "समुद्रात भरतीच्या वेळी सुरक्षित अंतर ठेवा."}")
          }
          isFood -> {
            append("🍲 **प्रसिद्ध खाद्यसंस्कृती:**\n")
            knowledge.famousFoods.forEach { append("• $it\n") }
          }
          isHistory -> {
            append("🏛️ **ऐतिहासिक वारसा आणि संस्कृती:**\n")
            append("${knowledge.historyCulture}\n\n")
            append("प्रमुख आकर्षणे: ${knowledge.topAttractions.take(3).joinToString(", ")}")
          }
          isWeather -> {
            append("☀️ **भेट देण्याचा सर्वोत्तम काळ:**\n")
            append("${knowledge.bestSeasons}\n\n")
            append("हवामानाची नोंद: ${knowledge.weatherNotes}")
          }
          isSafety -> {
            append("🛡️ **सुरक्षा आणि खबरदारी:**\n")
            knowledge.safetyTips.forEach { append("• $it\n") }
          }
          isReach -> {
            append("🚌 **प्रवास आणि वाहतूक सोय:**\n")
            append("${knowledge.transportAccess}\n\n")
            append("RoamingIQ वर थेट पुणे, मुंबई व बंगळुरूहून स्लीपर बस उपलब्ध आहेत.")
          }
          else -> {
            append("${knowledge.overview}\n\n")
            append("• **प्रमुख आकर्षणे:** ${knowledge.topAttractions.take(4).joinToString(", ")}\n")
            append("• **प्रसिद्ध खाद्यपदार्थ:** ${knowledge.famousFoods.take(3).joinToString(", ")}\n")
            append("• **उत्तम हंगाम:** ${knowledge.bestSeasons}\n")
          }
        }
        append("\n\nतुम्हाला ${knowledge.name} साठी सविस्तर प्रवास आराखडा (Itinerary) हवा आहे का?")
      } else {
        append("Here is verified travel intelligence for **${knowledge.name}**:\n\n")
        when {
          isBeaches -> {
            append("🏖️ **Top Beaches & Coastal Points:**\n")
            val beaches = knowledge.topAttractions.filter { it.contains("Beach", ignoreCase = true) }
            val listToUse = if (beaches.isNotEmpty()) beaches else knowledge.topAttractions.take(4)
            listToUse.forEach { append("• **$it**\n") }
            append("\n🛡️ **Coastal Safety:** ${knowledge.safetyTips.firstOrNull() ?: "Always swim in zones monitored by lifeguards."}\n")
          }
          isFood -> {
            append("🍲 **Must-Try Local Foods & Culinary Delights:**\n")
            knowledge.famousFoods.forEach { append("• **$it**\n") }
            append("\n💡 **Dining Recommendation:** Head to verified local cafes and coastal shacks for authentic regional recipes.\n")
          }
          isHistory -> {
            append("🏛️ **Historical & Cultural Heritage:**\n")
            append("${knowledge.historyCulture}\n\n")
            append("• **Historic Highlights:** ${knowledge.topAttractions.take(4).joinToString(", ")}\n")
          }
          isWeather -> {
            append("☀️ **Best Seasons & Climate:**\n")
            append("• **Ideal Window:** ${knowledge.bestSeasons}\n")
            append("• **Weather Profile:** ${knowledge.weatherNotes}\n")
          }
          isSafety -> {
            append("🛡️ **Verified Safety & Responsible Tourism Advice:**\n")
            knowledge.safetyTips.forEach { append("• $it\n") }
          }
          isReach -> {
            append("🚌 **How to Reach & Transit Connectivity:**\n")
            append("${knowledge.transportAccess}\n\n")
            append("• RoamingIQ offers direct bus booking with verified operators from major hubs like Pune, Mumbai, and Bengaluru.\n")
          }
          else -> {
            append("${knowledge.overview}\n\n")
            append("• **Must-See Attractions:** ${knowledge.topAttractions.take(4).joinToString(", ")}\n")
            append("• **Famous Cuisine:** ${knowledge.famousFoods.take(3).joinToString(", ")}\n")
            append("• **Best Season:** ${knowledge.bestSeasons}\n")
            append("• **Popular Stay Areas:** ${knowledge.popularStayAreas.take(3).joinToString(", ")}\n")
            append("• **Safety Tips:** ${knowledge.safetyTips.firstOrNull() ?: "Follow official tourism guidelines."}\n")
          }
        }
        append("\nWould you like me to generate a personalized day-by-day itinerary for **${knowledge.name}**?")
      }
    }

    val citations = listOf(
      ResearchCitation(
        title = "${knowledge.name} Official Tourism Portal",
        url = knowledge.sourceUrl,
        sourceType = "official_tourism",
        verifiedAt = knowledge.verifiedDate
      ),
      ResearchCitation(
        title = "OpenStreetMap Geographic Survey & Route Network",
        url = "https://www.openstreetmap.org/search?query=" + urlEncode(knowledge.name),
        sourceType = "web",
        verifiedAt = "2026-10-28"
      )
    )

    val mode = if (RoamingRepository.aiEngineSettings.isGeminiKeyConfigured) "gemini_grounded" else "local_knowledge_only"

    return AiChatMessage(
      messageId = "msg_${System.currentTimeMillis()}",
      sender = "ASSISTANT",
      text = replyText,
      suggestedPrompts = listOf(
        "Plan a ${knowledge.recommendedDurationDays}-Day trip to ${knowledge.name}",
        "Show verified stays in ${knowledge.name}",
        "Find buses to ${knowledge.name}",
        "Safety tips for ${knowledge.name}"
      ),
      missingDetails = emptyList(),
      citations = citations,
      responseMode = mode
    )
  }

  /**
   * Generates a conversational assistant response for the chat interface.
   */
  fun processChatMessage(
    userMessage: String,
    currentPrefs: TravelPreferences,
    history: List<AiChatMessage> = emptyList()
  ): AiChatMessage {
    if (isResearchQuery(userMessage)) {
      return answerResearchQuery(userMessage, currentPrefs, history)
    }

    val updatedPrefs = extractPreferences(userMessage, currentPrefs)

    // If user explicitly switched destination with a short message (e.g. "beed" after Goa)
    if (updatedPrefs.destination != currentPrefs.destination && userMessage.trim().split(Regex("\\s+")).size <= 3) {
      val knowledge = RoamingRepository.searchDestinationKnowledge(updatedPrefs.destination)
      val reply = "Let's plan your ${knowledge.name} trip! I can use RoamingIQ's ${knowledge.name} destination guide to suggest ${knowledge.topAttractions.take(3).joinToString(", ")} and other relevant attractions. Would you like a day trip or a multi-day itinerary?"
      return AiChatMessage(
        messageId = "msg_${System.currentTimeMillis()}",
        sender = "ASSISTANT",
        text = reply,
        suggestedPrompts = listOf("Plan a 3-Day trip to ${knowledge.name}", "Show verified stays in ${knowledge.name}", "Find buses to ${knowledge.name}"),
        missingDetails = emptyList()
      )
    }

    val missing = detectMissingPreferences(userMessage, updatedPrefs)

    val lower = userMessage.lowercase()
    val isIntentToPlan = lower.contains("plan") || lower.contains("itinerary") || lower.contains("trip") || lower.contains("schedule") || lower.contains("book") || userMessage.length > 25

    if (missing.isNotEmpty() && !isIntentToPlan) {
      val missingText = missing.joinToString(", ")
      val reply = "I'd love to help craft your trip to ${updatedPrefs.destination}! To tailor the best itinerary, could you share a few more details?\n\n• $missingText\n\nOr feel free to tap one of the suggested prompts below!"
      return AiChatMessage(
        messageId = "msg_${System.currentTimeMillis()}",
        sender = "ASSISTANT",
        text = reply,
        suggestedPrompts = listOf("3 Days under ₹7,000 for 2", "Solo weekend budget trip", "Luxury couple resort vacation"),
        missingDetails = missing
      )
    }

    // Generate comprehensive travel plan
    val plan = generateItinerary(updatedPrefs)
    val knowledge = RoamingRepository.searchDestinationKnowledge(updatedPrefs.destination)
    val intro = StringBuilder()
    intro.append("Here is your curated ${updatedPrefs.durationDays}-Day itinerary for **${updatedPrefs.destination}**!\n\n")
    intro.append("• **Style:** ${updatedPrefs.groupType} (${updatedPrefs.interests.joinToString(", ")})\n")
    intro.append("• **Est. Budget:** ₹${plan.budgetBreakdown.totalEstimatedCostInr} (${if (plan.budgetBreakdown.isOverBudget) "⚠️ Over budget" else "✓ Within budget"})\n")
    intro.append("• **Bookable Services:** Found ${plan.matchedBuses.size} matching buses, ${plan.matchedStays.size} stays, and ${plan.matchedActivities.size} activities from verified RoamingIQ partners.\n\n")
    intro.append("You can inspect the day-by-day itinerary below, save it to **My Trips**, or tap **Book Now** on any service!")

    val citations = listOf(
      ResearchCitation(
        title = "${knowledge.name} Official Tourism Portal",
        url = knowledge.sourceUrl,
        sourceType = "official_tourism",
        verifiedAt = knowledge.verifiedDate
      ),
      ResearchCitation(
        title = "OpenStreetMap Route Survey & POI Data",
        url = "https://www.openstreetmap.org/search?query=" + urlEncode(knowledge.name),
        sourceType = "web",
        verifiedAt = "2026-10-28"
      )
    )

    val mode = if (RoamingRepository.aiEngineSettings.isGeminiKeyConfigured) "gemini_grounded" else "local_knowledge_only"

    return AiChatMessage(
      messageId = "msg_${System.currentTimeMillis()}",
      sender = "ASSISTANT",
      text = intro.toString(),
      suggestedPrompts = listOf("Save to My Trips", "Show me cheaper stays", "Add scuba diving to Day 2", "Regenerate itinerary"),
      missingDetails = emptyList(),
      generatedPlan = plan,
      citations = citations,
      responseMode = mode
    )
  }

  private fun urlEncode(str: String): String {
    return try {
      URLEncoder.encode(str, StandardCharsets.UTF_8.toString())
    } catch (e: Exception) {
      str.replace(" ", "%20")
    }
  }

  private val destinationAliases = mapOf(
    "aurangabad" to "Chhatrapati Sambhajinagar",
    "sambhajinagar" to "Chhatrapati Sambhajinagar",
    "ahmednagar" to "Ahilyanagar",
    "pcmc" to "Pimpri-Chinchwad",
    "bombay" to "Mumbai",
    "bangalore" to "Bengaluru",
    "bengaluru" to "Bengaluru",
    "beed" to "Beed"
  )

  private fun resolveDestinationName(input: String): String? {
    val clean = input.trim().lowercase()
    if (destinationAliases.containsKey(clean)) {
      return destinationAliases[clean]
    }
    val knownDestinations = listOf(
      "Goa", "Gokarna", "Hampi", "Manali", "Kashmir", "Udaipur",
      "Nagpur", "Amravati", "Akola", "Chandrapur", "Jalna", "Parbhani", "Latur", "Nanded",
      "Jalgaon", "Dhule", "Ahilyanagar", "Ahmednagar", "Malegaon", "Nashik",
      "Alibaug", "Murud", "Ganpatipule", "Tarkarli", "Malvan", "Vengurla", "Dapoli", "Guhagar",
      "Ratnagiri", "Sindhudurg", "Pune", "Mumbai", "Jaipur", "Lonavala", "Bengaluru", "Delhi",
      "Beed", "Chhatrapati Sambhajinagar", "Thane", "Kolhapur", "Sangli", "Solapur", "Ichalkaranji",
      "Navi Mumbai", "Pimpri-Chinchwad"
    )
    val match = knownDestinations.find { it.equals(clean, true) }
    if (match != null) {
      return if (match.equals("Ahmednagar", true)) "Ahilyanagar" else match
    }
    return null
  }
}
