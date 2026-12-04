package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.Test

class RoamingDestinationGuideTest {

  @Test
  fun test01_allCuratedDestinationsLoadedInRepository() {
    val destinations = RoamingRepository.destinations
    // 11 Konkan + 6 Initial MH + 13 Expanded MH + 6 Original (Goa, Gokarna, Hampi, Kashmir, Manali, Udaipur) = 36 total
    assertTrue("Destinations list must contain at least 35 destinations", destinations.size >= 35)

    val expectedNames = listOf(
      "Guhagar", "Dapoli", "Devgad", "Ratnagiri", "Vengurla",
      "Murud (Raigad)", "Diveagar", "Alibag (Raigad)", "Harihareshwar (Raigad)",
      "Malvan (Sindhudurg)", "Shrivardhan (Raigad)", "Pune", "Mumbai",
      "Chhatrapati Sambhajinagar", "Kolhapur", "Solapur", "Beed",
      "Nagpur", "Amravati", "Akola", "Chandrapur", "Jalna", "Parbhani",
      "Latur", "Nanded-Waghala", "Jalgaon", "Dhule", "Ahilyanagar (Ahmednagar)",
      "Malegaon", "Nashik", "Goa", "Gokarna", "Hampi", "Kashmir", "Manali", "Udaipur"
    )

    expectedNames.forEach { name ->
      val searchPrefix = name.substringBefore(" ").substringBefore("-")
      val found = destinations.any {
        it.name.equals(name, ignoreCase = true) || it.name.startsWith(searchPrefix, ignoreCase = true)
      }
      assertTrue("Expected destination '$name' to be in repository", found)
    }
  }

  @Test
  fun test02_guhagarDestinationHasRichAttractionsAndItinerary() {
    val guhagar = RoamingRepository.destinations.find { it.name.equals("Guhagar", ignoreCase = true) }
    assertNotNull("Guhagar destination must exist", guhagar)
    guhagar!!

    assertEquals("Ratnagiri", guhagar.district)
    assertEquals("Maharashtra", guhagar.state)
    assertTrue("Highlights should not be empty", guhagar.highlights.isNotEmpty())
    assertTrue("Must have rich attractions", guhagar.richAttractions.size >= 6)

    val beach = guhagar.richAttractions.find { it.name.contains("Guhagar Beach", ignoreCase = true) }
    assertNotNull("Guhagar Beach attraction must exist", beach)
    assertEquals("Beach", beach!!.category)
    assertTrue("Should have opening hours", beach.openingHours.isNotEmpty())
    assertTrue("Should have duration", beach.visitDuration.isNotEmpty())

    // Day itinerary check
    assertTrue("Must have at least 2 day plans", guhagar.dayItinerary.size >= 2)
    val day1 = guhagar.dayItinerary[0]
    assertEquals(1, day1.dayNumber)
    assertTrue("Day 1 must have multiple timeline stops", day1.stops.size >= 5)
    assertTrue("Must have meal stops", day1.stops.any { it.isMeal })

    // Food guide
    assertTrue("Must have local food guide items", guhagar.localFoodGuide.isNotEmpty())
    val modak = guhagar.localFoodGuide.find { it.name.contains("Modak", ignoreCase = true) }
    assertNotNull("Ukadiche Modak must be in food guide", modak)
    assertTrue("Modak should be veg", modak!!.isVeg)

    // Transit guide
    assertNotNull("Transit guide must exist", guhagar.transportGuide)
    assertTrue("Road guide must mention Pune or Mumbai", guhagar.transportGuide!!.byRoad.contains("Pune") || guhagar.transportGuide!!.byRoad.contains("Mumbai"))
    assertTrue("Train guide must mention Chiplun", guhagar.transportGuide!!.byTrain.contains("Chiplun"))

    // Safety and travel tips
    assertTrue("Safety tips must not be empty", guhagar.safetyTips.isNotEmpty())
    assertTrue("Travel tips must not be empty", guhagar.travelTips.isNotEmpty())
  }

  @Test
  fun test03_nagpurHasDeekshabhoomiSitabuldiAndSaojiCuisine() {
    val nagpur = RoamingRepository.destinations.find { it.id == "dest_nagpur" }
    assertNotNull("Nagpur destination must exist", nagpur)
    nagpur!!

    assertEquals("Nagpur", nagpur.district)
    val attractionNames = nagpur.richAttractions.map { it.name }
    assertTrue("Must have Deekshabhoomi", attractionNames.any { it.contains("Deekshabhoomi", ignoreCase = true) })
    assertTrue("Must have Sitabuldi Fort", attractionNames.any { it.contains("Sitabuldi", ignoreCase = true) })
    assertTrue("Must have Futala Lake", attractionNames.any { it.contains("Futala", ignoreCase = true) })
    assertTrue("Must have Gorewada Zoo", attractionNames.any { it.contains("Gorewada", ignoreCase = true) })
    assertTrue("Must have Zero Mile", attractionNames.any { it.contains("Zero Mile", ignoreCase = true) })

    // Food
    val foodNames = nagpur.localFoodGuide.map { it.name }
    assertTrue("Must have Saoji curry", foodNames.any { it.contains("Saoji", ignoreCase = true) })
    assertTrue("Must have Tarri Poha", foodNames.any { it.contains("Tarri Poha", ignoreCase = true) })
    assertTrue("Must have Santra Barfi", foodNames.any { it.contains("Santra Barfi", ignoreCase = true) })
  }

  @Test
  fun test04_amravatiHasAmbadeviAndChikhaldara() {
    val amravati = RoamingRepository.destinations.find { it.id == "dest_amravati" }
    assertNotNull("Amravati destination must exist", amravati)
    amravati!!

    val attractionNames = amravati.richAttractions.map { it.name }
    assertTrue("Must have Ambadevi Temple", attractionNames.any { it.contains("Ambadevi", ignoreCase = true) })
    assertTrue("Must have Chikhaldara", attractionNames.any { it.contains("Chikhaldara", ignoreCase = true) })
    assertTrue("Must have Melghat Tiger Reserve", attractionNames.any { it.contains("Melghat", ignoreCase = true) })
    assertTrue("Must have Upper Wardha Dam", attractionNames.any { it.contains("Upper Wardha", ignoreCase = true) })
  }

  @Test
  fun test05_akolaHasAsadgadAndRajRajeshwar() {
    val akola = RoamingRepository.destinations.find { it.id == "dest_akola" }
    assertNotNull("Akola destination must exist", akola)
    akola!!

    val attractionNames = akola.richAttractions.map { it.name }
    assertTrue("Must have Akola Fort", attractionNames.any { it.contains("Akola Fort", ignoreCase = true) })
    assertTrue("Must have Raj Rajeshwar Temple", attractionNames.any { it.contains("Raj Rajeshwar", ignoreCase = true) })
    assertTrue("Must have Narnala Fort", attractionNames.any { it.contains("Narnala", ignoreCase = true) })
  }

  @Test
  fun test06_chandrapurHasTadobaAndGondFort() {
    val chandrapur = RoamingRepository.destinations.find { it.id == "dest_chandrapur" }
    assertNotNull("Chandrapur destination must exist", chandrapur)
    chandrapur!!

    val attractionNames = chandrapur.richAttractions.map { it.name }
    assertTrue("Must have Tadoba Tiger Reserve", attractionNames.any { it.contains("Tadoba", ignoreCase = true) })
    assertTrue("Must have Chandrapur Fort", attractionNames.any { it.contains("Chandrapur Fort", ignoreCase = true) })
    assertTrue("Must have Mahakali Temple", attractionNames.any { it.contains("Mahakali", ignoreCase = true) })
    assertTrue("Must have Ramala Lake", attractionNames.any { it.contains("Ramala", ignoreCase = true) })
  }

  @Test
  fun test07_jalnaAccuratelyDistinguishesCityFromNearbyUNESCOSites() {
    val jalna = RoamingRepository.destinations.find { it.id == "dest_jalna" }
    assertNotNull("Jalna destination must exist", jalna)
    jalna!!

    val attractionNames = jalna.richAttractions.map { it.name }
    assertTrue("Must have Jalna Fort in city", attractionNames.any { it.contains("Jalna Fort", ignoreCase = true) })
    assertTrue("Must have Ambika Mata in city", attractionNames.any { it.contains("Ambika Mata", ignoreCase = true) })

    val nearby = jalna.richAttractions.find { it.id == "attr_jalna_nearby_ellora" }
    assertNotNull("Nearby UNESCO excursion must be present", nearby)
    assertTrue("Must accurately identify distance and district", nearby!!.locationLabel.contains("Chhatrapati Sambhajinagar District"))
  }

  @Test
  fun test08_parbhaniHasPathriSaiTempleAndTurabulHaq() {
    val parbhani = RoamingRepository.destinations.find { it.id == "dest_parbhani" }
    assertNotNull("Parbhani destination must exist", parbhani)
    parbhani!!

    val attractionNames = parbhani.richAttractions.map { it.name }
    assertTrue("Must have Pathri Sai Temple", attractionNames.any { it.contains("Pathri", ignoreCase = true) })
    assertTrue("Must have Turabul Haq Dargah", attractionNames.any { it.contains("Turabul Haq", ignoreCase = true) })
    assertTrue("Must have Pardeshwar Temple", attractionNames.any { it.contains("Pardeshwar", ignoreCase = true) })
    assertTrue("Must have Nemagiri Jain", attractionNames.any { it.contains("Nemagiri", ignoreCase = true) })
  }

  @Test
  fun test09_laturHasGanjGolaiUdgirAndAusaForts() {
    val latur = RoamingRepository.destinations.find { it.id == "dest_latur" }
    assertNotNull("Latur destination must exist", latur)
    latur!!

    val attractionNames = latur.richAttractions.map { it.name }
    assertTrue("Must have Ganj Golai", attractionNames.any { it.contains("Ganj Golai", ignoreCase = true) })
    assertTrue("Must have Ausa Fort", attractionNames.any { it.contains("Ausa Fort", ignoreCase = true) })
    assertTrue("Must have Udgir Fort", attractionNames.any { it.contains("Udgir Fort", ignoreCase = true) })
    assertTrue("Must have Kharosa Caves", attractionNames.any { it.contains("Kharosa", ignoreCase = true) })
  }

  @Test
  fun test10_nandedHasHazurSahibNandedFortAndVishnupuri() {
    val nanded = RoamingRepository.destinations.find { it.id == "dest_nanded" }
    assertNotNull("Nanded destination must exist", nanded)
    nanded!!

    val attractionNames = nanded.richAttractions.map { it.name }
    assertTrue("Must have Takht Sri Hazur Sahib", attractionNames.any { it.contains("Hazur Sahib", ignoreCase = true) })
    assertTrue("Must have Nanded Fort", attractionNames.any { it.contains("Nanded Fort", ignoreCase = true) })
    assertTrue("Must have Vishnupuri Dam", attractionNames.any { it.contains("Vishnupuri", ignoreCase = true) })
    assertTrue("Must have Kandhar Fort", attractionNames.any { it.contains("Kandhar", ignoreCase = true) })
  }

  @Test
  fun test11_jalgaonHasAjantaCavesAndUnapdev() {
    val jalgaon = RoamingRepository.destinations.find { it.id == "dest_jalgaon" }
    assertNotNull("Jalgaon destination must exist", jalgaon)
    jalgaon!!

    val attractionNames = jalgaon.richAttractions.map { it.name }
    assertTrue("Must have Ajanta Caves", attractionNames.any { it.contains("Ajanta Caves", ignoreCase = true) })
    assertTrue("Must have Unapdev Temple", attractionNames.any { it.contains("Unapdev", ignoreCase = true) })
    assertTrue("Must have Hatnur Dam", attractionNames.any { it.contains("Hatnur Dam", ignoreCase = true) })
    assertTrue("Must have Jain Hills", attractionNames.any { it.contains("Jain Hills", ignoreCase = true) })

    val foods = jalgaon.localFoodGuide.map { it.name }
    assertTrue("Must have Shev Bhaji", foods.any { it.contains("Shev Bhaji", ignoreCase = true) })
    assertTrue("Must have GI-Tagged Bananas", foods.any { it.contains("Banana", ignoreCase = true) })
  }

  @Test
  fun test12_dhuleHasLalingAndSongirForts() {
    val dhule = RoamingRepository.destinations.find { it.id == "dest_dhule" }
    assertNotNull("Dhule destination must exist", dhule)
    dhule!!

    val attractionNames = dhule.richAttractions.map { it.name }
    assertTrue("Must have Laling Fort", attractionNames.any { it.contains("Laling Fort", ignoreCase = true) })
    assertTrue("Must have Songir Fort", attractionNames.any { it.contains("Songir Fort", ignoreCase = true) })
    assertTrue("Must have Kalika Mata Temple", attractionNames.any { it.contains("Kalika Mata", ignoreCase = true) })
    assertTrue("Must have Salher Fort nearby", attractionNames.any { it.contains("Salher", ignoreCase = true) })
  }

  @Test
  fun test13_ahilyanagarHasAhmednagarFortShirdiAndBhandardara() {
    val ahilyanagar = RoamingRepository.destinations.find { it.id == "dest_ahilyanagar" }
    assertNotNull("Ahilyanagar destination must exist", ahilyanagar)
    ahilyanagar!!

    val attractionNames = ahilyanagar.richAttractions.map { it.name }
    assertTrue("Must have Ahmednagar Fort", attractionNames.any { it.contains("Ahmednagar Fort", ignoreCase = true) })
    assertTrue("Must have Shirdi Sai Baba Temple", attractionNames.any { it.contains("Shirdi", ignoreCase = true) })
    assertTrue("Must have Shani Shingnapur", attractionNames.any { it.contains("Shani Shingnapur", ignoreCase = true) })
    assertTrue("Must have Bhandardara", attractionNames.any { it.contains("Bhandardara", ignoreCase = true) })
  }

  @Test
  fun test14_malegaonHasJamiaMasjidTextilesAndMulher() {
    val malegaon = RoamingRepository.destinations.find { it.id == "dest_malegaon" }
    assertNotNull("Malegaon destination must exist", malegaon)
    malegaon!!

    val attractionNames = malegaon.richAttractions.map { it.name }
    assertTrue("Must have Jamia Masjid", attractionNames.any { it.contains("Jamia Masjid", ignoreCase = true) })
    assertTrue("Must have Textile Markets", attractionNames.any { it.contains("Textile", ignoreCase = true) })
    assertTrue("Must have Mulher Fort", attractionNames.any { it.contains("Mulher", ignoreCase = true) })

    val foods = malegaon.localFoodGuide.map { it.name }
    assertTrue("Must have Malegaon Chicken & Biryani", foods.any { it.contains("Malegaon Chicken", ignoreCase = true) })
  }

  @Test
  fun test15_nashikHasTrimbakeshwarRamkundAndSulaVineyards() {
    val nashik = RoamingRepository.destinations.find { it.id == "dest_nashik" }
    assertNotNull("Nashik destination must exist", nashik)
    nashik!!

    val attractionNames = nashik.richAttractions.map { it.name }
    assertTrue("Must have Trimbakeshwar", attractionNames.any { it.contains("Trimbakeshwar", ignoreCase = true) })
    assertTrue("Must have Ramkund & Panchavati", attractionNames.any { it.contains("Ramkund", ignoreCase = true) })
    assertTrue("Must have Sula Vineyards", attractionNames.any { it.contains("Sula Vineyards", ignoreCase = true) })
    assertTrue("Must have Pandavleni Caves", attractionNames.any { it.contains("Pandavleni", ignoreCase = true) })
    assertTrue("Must have Anjaneri Fort", attractionNames.any { it.contains("Anjaneri", ignoreCase = true) })
    assertTrue("Must have Kalaram Temple", attractionNames.any { it.contains("Kalaram", ignoreCase = true) })

    val foods = nashik.localFoodGuide.map { it.name }
    assertTrue("Must have Nashik Misal Pav", foods.any { it.contains("Misal", ignoreCase = true) })
  }

  @Test
  fun test16_searchAndBookmarkAcrossExpandedDestinations() {
    val destinationsToSearch = listOf(
      "Nagpur" to "dest_nagpur",
      "Amravati" to "dest_amravati",
      "Akola" to "dest_akola",
      "Chandrapur" to "dest_chandrapur",
      "Jalna" to "dest_jalna",
      "Parbhani" to "dest_parbhani",
      "Latur" to "dest_latur",
      "Nanded" to "dest_nanded",
      "Jalgaon" to "dest_jalgaon",
      "Dhule" to "dest_dhule",
      "Ahilyanagar" to "dest_ahilyanagar",
      "Malegaon" to "dest_malegaon",
      "Nashik" to "dest_nashik"
    )

    destinationsToSearch.forEach { (query, expectedId) ->
      val result = RoamingRepository.searchDestination(query)
      assertEquals("Searching for $query must return ID $expectedId", expectedId, result.id)

      // Test Bookmark toggle
      val saved = RoamingRepository.toggleSaveDestination(result.id)
      assertTrue("Destination $expectedId should be saved", saved)
      assertTrue(RoamingRepository.isDestinationSaved(result.id))

      // Unsave
      val unsaved = RoamingRepository.toggleSaveDestination(result.id)
      assertFalse("Destination $expectedId should be unsaved", unsaved)
      assertFalse(RoamingRepository.isDestinationSaved(result.id))
    }
  }
}
