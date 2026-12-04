package com.example.data

/**
 * Curated destination guides inspired by regional travel references.
 * Features in-depth attractions, hour-by-hour itineraries, Konkani/regional cuisine,
 * stay recommendations, transit directions, and travel safety guidelines.
 */
object CuratedDestinations {

  val guhagar = Destination(
    id = "dest_guhagar",
    name = "Guhagar",
    state = "Maharashtra",
    district = "Ratnagiri",
    tagline = "Serene Beaches, Spiritual Vibes & Authentic Konkan",
    description = "A pristine coastal town along the Arabian Sea renowned for its expansive white-sand beach, ancient seafront temples, historic sea forts, and serene coconut-betel nut plantations. Guhagar offers the perfect blend of coastal relaxation, cultural heritage, and authentic Konkani hospitality.",
    bestTimeToVisit = "October to March (Pleasant weather; lush greenery in late monsoon)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Guhagar Beach", "Dashabhuja Ganpati Temple", "Vyadeshwar Temple", "Hedvi & Hedvi Temple", "Anjanvel / Gopalgad Fort", "Vijaygad Fort", "Durga Devi Temple", "Anjanvel Lighthouse"),
    sampleBudgetPerDay = 1800,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Beaches & Coastline", "Temples & Spirituality", "Nature & Plantations", "Heritage & Forts", "Local Konkani Cuisine", "Unique Experiences"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_guhagar_beach",
        name = "Guhagar Beach",
        category = "Beach",
        description = "A clean, peaceful white-sand beach with crystal clear waters, less crowded surroundings, and breathtaking sunrises and sunsets along the Arabian Sea.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Guhagar Town Shoreline",
        visitDuration = "2-3 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours (Best at 06:00 AM & 05:30 PM)",
        bestTime = "Early Morning & Golden Hour",
        mapQuery = "Guhagar Beach, Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_dashabhuja",
        name = "Dashabhuja Ganpati Temple",
        category = "Temple",
        description = "A famous and highly revered temple dedicated to Lord Ganesha, renowned for its rare white-marble Dashabhuja (ten-armed) idol and peaceful spiritual energy.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Hedvi / Guhagar Highway",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning Pooja (08:00 AM - 10:00 AM)",
        mapQuery = "Dashabhuja Ganpati Temple Hedvi Guhagar"
      ),
      DestinationAttraction(
        id = "attr_vyadeshwar",
        name = "Vyadeshwar / Velneshwar Temple",
        category = "Temple",
        description = "An ancient seafront Shiva temple complex showcasing traditional Konkani stone architecture, calm surroundings, and serene ocean views.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Guhagar Town & Velneshwar Bay",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Morning / Twilight Aarti",
        mapQuery = "Vyadeshwar Temple Guhagar"
      ),
      DestinationAttraction(
        id = "attr_hedvi",
        name = "Hedvi & Hedvi Beach (Baman Ghal)",
        category = "Nature",
        description = "Famous for its intricately carved wooden architecture, secluded cove beach, and the natural gorge phenomenon Baman Ghal where seawater shoots up through laterite rock during high tide.",
        imageUrl = "https://images.unsplash.com/photo-1473116763249-2faaef81ccda?w=600",
        locationLabel = "Hedvi Village (25 km from Guhagar)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight hours (07:00 AM - 06:30 PM)",
        bestTime = "High tide for natural gorge spray",
        mapQuery = "Hedvi Beach Baman Ghal Guhagar"
      ),
      DestinationAttraction(
        id = "attr_anjanvel",
        name = "Anjanvel / Gopalgad Fort",
        category = "Fort",
        description = "A historic sea fort positioned at the mouth of the Vashishti River offering panoramic views of the coastal cliffs, estuary, and endless Arabian Sea.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Anjanvel (12 km north of Guhagar)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Late afternoon for coastal photography",
        mapQuery = "Gopalgad Fort Anjanvel Guhagar"
      ),
      DestinationAttraction(
        id = "attr_vijaygad",
        name = "Vijaygad Fort",
        category = "Fort",
        description = "A strategic coastal fort perched on high bluffs offering sweeping vantage views across the coastal waterways, perfect for short treks and historical exploration.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Palshet / Guhagar coast",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning or late afternoon",
        mapQuery = "Vijaygad Fort Guhagar"
      ),
      DestinationAttraction(
        id = "attr_durgadevi",
        name = "Durga Devi Temple (Budhal)",
        category = "Temple",
        description = "A hilltop cliff temple overlooking the Guhagar coastline and Sahyadri bluffs, surrounded by sacred groves and peaceful sea breezes.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Budhal Village",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:30 PM",
        bestTime = "Sunset",
        mapQuery = "Durga Devi Temple Budhal Guhagar"
      ),
      DestinationAttraction(
        id = "attr_anjanvel_lighthouse",
        name = "Anjanvel Lighthouse",
        category = "Viewpoint",
        description = "A picturesque cliffside beacon overlooking the open sea and shipping lanes. A premier photography vantage point during sunset.",
        imageUrl = "https://images.unsplash.com/photo-1509316975850-ff9c5deb0cd9?w=600",
        locationLabel = "Anjanvel Headland",
        visitDuration = "1 hour",
        entryFee = "₹20",
        openingHours = "04:00 PM - 05:30 PM (Lighthouse tower viewing)",
        bestTime = "Evening 04:30 PM",
        mapQuery = "Anjanvel Lighthouse Guhagar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beaches, Temples & Local Exploration",
        theme = "Spiritual & Coastal Serenity",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Guhagar & Freshen Up", "Check in at your beachfront homestay or resort, enjoy hot tea with Ukadiche Modak or Poha.", "Check-in", "1 hour", "Book beachfront stay near Guhagar bazaar for easy transit."),
          DestinationItineraryStop("09:00 AM", "Visit Dashabhuja Ganpati Temple", "Pay respects at the revered 10-armed Ganpati idol amidst sacred gardens.", "Temple", "1 hour", "Modest attire recommended. Parking available."),
          DestinationItineraryStop("11:00 AM", "Explore Guhagar Beach", "Stroll along the vast white shoreline, dip your feet in the gentle surf, and unwind under coconut palms.", "Beach", "1.5 hours", "Avoid midday direct sun; carry sunglasses and hat."),
          DestinationItineraryStop("01:00 PM", "Lunch - Local Konkani Cuisine", "Authentic Surmai / Pomfret fish thali or vegetarian Konkani thali served with piping hot Solkadhi and rice.", "Food", "1.5 hours", "Try Annapurna or Hotel Suruchi near the bus stand.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Visit Vyadeshwar / Velneshwar Temple", "Experience the tranquil courtyards and deep sea breezes at this ancient Shiva temple.", "Temple", "1.5 hours", "Velneshwar has a scenic crescent beach nearby."),
          DestinationItineraryStop("05:00 PM", "Sunset at Guhagar Beach", "Watch the sun melt into the Arabian Sea while sipping fresh coconut water from beach stalls.", "Sunset", "1.5 hours", "Great spot for family photos and silhouette portraits."),
          DestinationItineraryStop("07:00 PM", "Local Market Stroll & Dinner", "Explore local shops for Hapus mango barfi, jackfruit chips, kokum syrup, followed by dinner.", "Market", "1.5 hours", "Cash/UPI accepted throughout town.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Focus on Beach & Water Relaxation", "Option B: Temple Trail (Hedvi + Velneshwar + Vyadeshwar)", "Option C: Cycling through palm groves"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Forts, Viewpoints & Nature",
        theme = "Historical Bluffs & Estuary Vistas",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart", "Savor soft Ghavane with coconut chutney and sweet coconut milk, then drive north towards Anjanvel.", "Breakfast", "45 mins", "Fuel up vehicles in Guhagar town.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Anjanvel / Gopalgad Fort", "Trek through the sea-facing ramparts overlooking the meeting of the river and the sea.", "Fort", "1.5 hours", "Wear sturdy walking shoes for rocky rampart paths."),
          DestinationItineraryStop("11:00 AM", "Anjanvel Lighthouse Viewpoint", "Climb the headland for endless 180-degree ocean views and dolphin spotting opportunities.", "Viewpoint", "1 hour", "Entry ticket ₹20."),
          DestinationItineraryStop("01:00 PM", "Lunch at Local Coastal Eatery", "Freshly fried prawns, crab masala, and Steamed Rice Thali.", "Food", "1 hour", "Ask for seasonal fish catch of the day.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Visit Vijaygad Fort", "Explore ancient ramparts and take in the panoramic coastal scenery.", "Fort", "1.5 hours", "Carry a reusable water bottle."),
          DestinationItineraryStop("04:30 PM", "Visit Durga Devi Temple (Budhal)", "Serene cliff-top temple offering breathtaking views of the Sahyadri coastline.", "Temple", "1 hour", "Ideal peaceful stop before departure."),
          DestinationItineraryStop("06:00 PM", "Return to Guhagar / Onward Journey", "Depart towards Chiplun / Mumbai / Pune with memorable Konkan souvenirs.", "Transit", "1 hour", "Connect via Chiplun railway station or NH66.")
        ),
        alternativeOptions = listOf("Option A: Dolphin boat safari at Guhagar shore", "Option B: Visit Palshet fishing village & harbor", "Option C: Hedvi Baman Ghal natural sea gorge"),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Guhagar Beachfront Resort & Villa", "Resort", "Guhagar Beach Road", "₹3,200 - ₹5,500 / night", listOf("AC", "Sea View", "WiFi", "Restaurant", "Private Beach Access")),
      DestinationStayRecommendation("Konkan Heritage Homestay", "Homestay", "Vyadeshwar Marg", "₹1,400 - ₹2,400 / night", listOf("Authentic Meals", "Coconut Garden", "WiFi", "Verandah")),
      DestinationStayRecommendation("Hedvi Ocean View Cottages", "Comfort", "Hedvi Seashore", "₹2,000 - ₹3,600 / night", listOf("Balcony", "Sea Breeze", "Hot Water", "Local Seafood")),
      DestinationStayRecommendation("Green Palm Agro Farmstay", "Eco-Stay", "Asgoli Village", "₹1,200 - ₹2,000 / night", listOf("Nature Trails", "Farm Fresh Food", "Quiet", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Surmai / Pomfret Fish Curry", "Aromatic coastal curry prepared with freshly grated coconut, Malvani spices, and tart kokum, served with steamed Kolam rice.", false, true, "Hotel Suruchi & Annapurna Khanawal", "₹260 - ₹420"),
      DestinationFoodItem("Solkadhi (Kokum Digestive Drink)", "Traditional soothing pink drink made from pure kokum juice, fresh coconut milk, garlic, green chilies, and cilantro.", true, true, "Served with every authentic thali", "₹40 - ₹60"),
      DestinationFoodItem("Ukadiche Modak (Steamed Sweet)", "Hand-crafted steamed rice flour dumplings filled with grated coconut, jaggery, cardamom, and drizzled with pure ghee.", true, true, "Local sweet shops & homestays", "₹80 - ₹120 (plate of 2)"),
      DestinationFoodItem("Ghavane with Coconut Chutney", "Delicate, lace-like steamed rice crepes served hot with freshly ground spicy coconut chutney or sweet coconut milk.", true, true, "Breakfast stalls across Guhagar", "₹60 - ₹90"),
      DestinationFoodItem("Fresh Prawns Koliwada / Fry", "Crispy spiced prawns shallow-fried with semolina (rava) and local red chilies.", false, false, "Beachside stalls & shacks", "₹240 - ₹350"),
      DestinationFoodItem("Alphonso Mango Sweets (Aam Papad / Aamras)", "Made from world-famous local Ratnagiri Hapus mangoes during spring and summer months.", true, true, "Guhagar Bazaar producers", "₹150 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 225 km from Pune (5-6 hrs) via Tamhini Ghat - Pali - Mangaon - Chiplun - Guhagar. Approx. 280 km from Mumbai (6-7 hrs) via Pen - Mangaon - Chiplun - Guhagar.",
      byBus = "Regular MSRTC and private luxury sleeper buses operate from Pune (Swargate), Mumbai (Dadar/Borivali), and Thane directly to Guhagar Bus Stand.",
      byTrain = "Nearest railway station is Chiplun (approx. 35-40 km), on the Konkan Railway network with frequent trains from Mumbai, Pune, and Goa.",
      byAir = "Nearest domestic airport is Ratnagiri (approx. 55 km) or Chhatrapati Shivaji Maharaj International Airport (CSMIA), Mumbai (approx. 280 km).",
      byFerry = "Dabhol-Dhopave car ferry operates every 30 minutes across the Vashishti River, connecting Guhagar directly to Dapoli in just 15 minutes."
    ),
    safetyTips = listOf(
      "Always follow local beach guidelines and warning flags posted by lifeguards.",
      "Avoid swimming during high tide or in rough sea conditions (red flag days).",
      "Use only authorized and supervised operators for any coastal boat rides or water activities.",
      "Keep beaches and heritage forts pristine; carry your trash back and do not litter.",
      "Respect local culture, temple dress codes, and village tranquility."
    ),
    travelTips = listOf(
      "Best season is October to March for pleasant sunny days and cool ocean breezes.",
      "Monsoon (June to September) brings lush emerald greenery and flowing streams, but the open sea is turbulent.",
      "Carry light cotton clothing, sunscreen, sunglasses, hat, and a reusable water bottle.",
      "Check boat safari and ferry operating hours in advance during high tide or monsoon months."
    )
  )

  val dapoli = Destination(
    id = "dest_dapoli",
    name = "Dapoli",
    state = "Maharashtra",
    district = "Ratnagiri",
    tagline = "Camp of the British Raj, Dolphins & Pristine Coastal Forts",
    description = "Nicknamed 'Mini Mahabaleshwar' of the Konkan for its cool year-round breeze and hill-station charm by the sea. Dapoli boasts six coastal talukas, red laterite beaches (Ladghar), turtle conservation sanctuaries (Anjarle), dramatic sea forts (Suvarnadurg), and steaming hot water springs.",
    bestTimeToVisit = "October to March (Pleasant weather & dolphin spotting season)",
    imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800",
    attractions = listOf("Murud Beach", "Karde Beach", "Ladghar Beach", "Harnai Port & Fish Auction", "Suvarnadurg Fort", "Anjarle & Kadyavarcha Ganpati", "Panhale Kaji Caves", "Unhavare Hot Springs"),
    sampleBudgetPerDay = 2000,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.8f,
    highlights = listOf("Beaches & Coastline", "Historic Sea Forts", "Nature & Trekking", "Temples & Spirituality", "Local Konkan Cuisine", "Unique Experiences"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_murud_dapoli",
        name = "Murud Beach (Dapoli)",
        category = "Beach",
        description = "A clean, scenic wide-stretch beach with soft sand, water sports, and daily dolphin sighting boat rides in calm morning waters.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Murud Village, Dapoli",
        visitDuration = "2-3 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "06:30 AM (Dolphin boat tours)",
        mapQuery = "Murud Beach Dapoli"
      ),
      DestinationAttraction(
        id = "attr_karde_beach",
        name = "Karde Beach",
        category = "Beach",
        description = "A long, unhurried beach with picturesque blackish sand, gentle waves, and idyllic beachfront homestays where the sea greets your doorstep.",
        imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=600",
        locationLabel = "Karde Coastline, Dapoli",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset and early morning",
        mapQuery = "Karde Beach Dapoli"
      ),
      DestinationAttraction(
        id = "attr_ladghar_beach",
        name = "Ladghar Beach (Tamas Teertha)",
        category = "Beach",
        description = "Famous for its unique red laterite shoreline, crimson-tinted sunsets, water parasailing, and ancient Datta Mandir perched on the cliff.",
        imageUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=600",
        locationLabel = "Ladghar Village",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset (Red glow on water)",
        mapQuery = "Ladghar Beach Dapoli"
      ),
      DestinationAttraction(
        id = "attr_harnai_port",
        name = "Harnai Port & Evening Fish Auction",
        category = "Unique Experience",
        description = "A bustling historic fishing port where hundreds of colorful wooden boats dock at 04:00 PM for a lively, authentic evening seafood auction right on the sand.",
        imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=600",
        locationLabel = "Harnai Bandar",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "03:30 PM - 06:30 PM for fish auction",
        bestTime = "04:00 PM Sharp",
        mapQuery = "Harnai Port Dapoli"
      ),
      DestinationAttraction(
        id = "attr_suvarnadurg",
        name = "Suvarnadurg Island Fort",
        category = "Fort",
        description = "A magnificent Maratha island fortress built on an ocean rock 1 km offshore, surrounded by waves and entered only by traditional local fishing boats.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Off Harnai Coast",
        visitDuration = "2 hours",
        entryFee = "Boat ride ₹150 - ₹200",
        openingHours = "08:00 AM - 04:30 PM (Subject to tide)",
        bestTime = "Morning during low tide",
        mapQuery = "Suvarnadurg Fort Harnai"
      ),
      DestinationAttraction(
        id = "attr_anjarle_turtle",
        name = "Anjarle Beach & Turtle Sanctuary",
        category = "Nature",
        description = "A peaceful crescent beach famous for its seasonal Olive Ridley turtle nesting and conservation hatcheries, fringed by dense betel-nut groves.",
        imageUrl = "https://images.unsplash.com/photo-1437622368342-7a3d73a34c8f?w=600",
        locationLabel = "Anjarle, 20 km north of Dapoli",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open daylight hours",
        bestTime = "February - April for turtle hatchling release",
        mapQuery = "Anjarle Beach Dapoli"
      ),
      DestinationAttraction(
        id = "attr_kadyavarcha_ganpati",
        name = "Kadyavarcha Ganpati (Anjarle)",
        category = "Temple",
        description = "A cliffside temple dedicated to Lord Ganesha offering panoramic views of the Jog River estuary, the Arabian Sea, and coconut plantations.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Anjarle Hill",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Kadyavarcha Ganpati Anjarle"
      ),
      DestinationAttraction(
        id = "attr_panhale_kaji",
        name = "Panhale Kaji Rock-Cut Caves",
        category = "Heritage",
        description = "A cluster of 29 ancient rock-cut Buddhist and Nath sect caves dating back to the 3rd century AD, nestled in a lush riverside valley.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Panhale Kaji, Kotluk River",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 05:30 PM",
        bestTime = "Morning hours",
        mapQuery = "Panhale Kaji Caves Dapoli"
      ),
      DestinationAttraction(
        id = "attr_unhavare",
        name = "Unhavare Natural Hot Springs",
        category = "Nature",
        description = "Geothermal sulphur springs in a picturesque natural valley, renowned for therapeutic mineral waters that rejuvenate travelers.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Unhavare Village (35 km from Dapoli)",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "07:00 AM - 07:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Unhavare Hot Springs Dapoli"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beaches, Forts & Local Exploration",
        theme = "Coastal Gems & Island Forts",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Dapoli & Freshen Up", "Check in at your hotel/homestay in Murud or Karde.", "Check-in", "1 hour", "Book early on weekends."),
          DestinationItineraryStop("09:00 AM", "Visit Murud Beach & Dolphin Ride", "Board a morning catamaran or boat for dolphin sightings in the quiet bay.", "Beach", "1.5 hours", "Best dolphin visibility before 10 AM."),
          DestinationItineraryStop("11:00 AM", "Explore Karde Beach", "Walk barefoot on the wide dark sand beaches and relax at seaside shacks.", "Beach", "1.5 hours", "Great spots for sipping fresh tender coconut water."),
          DestinationItineraryStop("01:00 PM", "Lunch - Local Konkani Cuisine", "Delicious Pomfret Thali or Konkani Veg Thali with fresh Solkadhi.", "Food", "1.5 hours", "Try Hotel Sagar Sawali or Surali Garden.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Visit Harnai Fish Market & Harbour", "Witness the vibrant arrival of traditional fishing trawlers and auction excitement.", "Culture", "1.5 hours", "Fascinating cultural photo opportunities."),
          DestinationItineraryStop("04:30 PM", "Boat Ride to Suvarnadurg Fort", "Take a short boat ride out to the offshore sea fortress and explore its ramparts.", "Fort", "1.5 hours", "Boats depend on sea calm; confirm at Harnai bandar."),
          DestinationItineraryStop("07:00 PM", "Sunset at Ladghar Beach", "Marvel at the crimson laterite sands and stunning twilight sky.", "Sunset", "1 hour", "Relaxed beach atmosphere with quiet cafes."),
          DestinationItineraryStop("08:00 PM", "Local Dinner & Relax", "Enjoy Ukadiche Modak, Prawns masala, or Dal Vangyachi Amti.", "Dinner", "1.5 hours", "Unwind to the sound of breaking waves.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Water sports at Murud beach (parasailing & jet ski)", "Option B: Coastal road drive towards Anjarle bridge"),
        estimatedBudgetInr = 1900
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Nature, Temples & Nearby Places",
        theme = "Caves, Springs & Sacred Cliffs",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart", "Hot Poha, Ghavane, and Chai before heading out.", "Breakfast", "45 mins", "Pack water bottles and snacks.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Anjarle Beach & Turtle Conservation", "Walk along the untouched sands and learn about Olive Ridley turtle nesting.", "Nature", "1.5 hours", "Respect turtle nesting enclosures."),
          DestinationItineraryStop("11:00 AM", "Visit Kadyavarcha Ganpati Temple", "Perched atop a scenic hill offering views of the Jog River winding into the sea.", "Temple", "1 hour", "Wooden bridge leads up to the temple."),
          DestinationItineraryStop("01:00 PM", "Lunch at Local Eatery", "Homely Konkani meals cooked on wood-fire stoves.", "Food", "1 hour", "Authentic village hospitality.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Panhale Kaji Rock-Cut Caves", "Explore ancient monastic chambers carved directly into volcanic rock.", "Heritage", "1.5 hours", "Lush green valley route."),
          DestinationItineraryStop("04:00 PM", "Unhavare Hot Springs", "Dip feet in natural warm sulphur waters believed to have healing properties.", "Nature", "1 hour", "Separate bathing enclosures available."),
          DestinationItineraryStop("05:30 PM", "Kelshi Beach & Palgad Viewpoint", "Quiet coastal village with coconut groves and heritage Peshwa-era homes.", "Viewpoint", "1 hour", "Stunning panoramic valley view."),
          DestinationItineraryStop("07:00 PM", "Return to Dapoli / Onward Journey", "Head back via Khed railway station or NH66 to Pune/Mumbai.", "Transit", "1 hour", "Buy local cashews and Alphonso pulp.")
        ),
        alternativeOptions = listOf("Option A: Trek to Kanakdurg Fort", "Option B: Visit Agricultural University botanical gardens"),
        estimatedBudgetInr = 1700
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Sagar Sawali Beach Resort", "Resort", "Karde Beachfront", "₹3,000 - ₹5,000 / night", listOf("Direct Beach Access", "AC", "Konkani Restaurant", "Sea View Balcony")),
      DestinationStayRecommendation("Whistling Palms Homestay", "Homestay", "Murud Beach Road", "₹1,500 - ₹2,500 / night", listOf("Home Cooked Seafood", "Garden", "WiFi", "Family Rooms")),
      DestinationStayRecommendation("Fern Courtyard Dapoli", "Comfort", "Dapoli Camp", "₹2,800 - ₹4,200 / night", listOf("Swimming Pool", "Lush Lawn", "Multi-cuisine", "Parking")),
      DestinationStayRecommendation("Anjarle Sea Cliff Cottages", "Eco-Stay", "Anjarle Cliff", "₹1,800 - ₹3,000 / night", listOf("Estuary View", "Peaceful", "Fresh Fish Thali", "Terrace"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Dapoli Surmai & Prawns Thali", "Crispy spiced fried fish, coconut fish curry, solkadhi, salad, and steamed rice.", false, true, "Sagar Sawali & local khanawals", "₹280 - ₹450"),
      DestinationFoodItem("Solkadhi", "Digestive kokum & thick coconut milk cooler flavored with crushed garlic and green chili.", true, true, "Served with all local meals", "₹40 - ₹60"),
      DestinationFoodItem("Ukadiche Modak", "Steamed modak stuffed with grated coconut and jaggery, topped with pure ghee.", true, true, "Dapoli Bazaar sweets & homestays", "₹80 - ₹130"),
      DestinationFoodItem("Konkani Pithla Bhakri", "Comfort food of thick spiced gram-flour curry served with hot jowar/rice bhakri and thecha.", true, false, "Local highway dhabas", "₹120 - ₹180"),
      DestinationFoodItem("Coconut Cashew Curry (Olya Kaju Chi Usal)", "Tender fresh cashews simmered in a mildly spiced coconut gravy, a Konkan delicacy.", true, true, "Speciality Konkan restaurants", "₹180 - ₹260")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 185 km from Pune (4-5 hrs) via Bhor Ghat or Tamhini Ghat - Mandangad - Dapoli. Approx. 225 km from Mumbai (5-6 hrs) via NH66 - Mangaon - Mandangad - Dapoli.",
      byBus = "Frequent MSRTC Ordinary, Semi-Luxury (Hirkani), and private AC sleeper buses connect Mumbai (Borivali/Parel) and Pune (Swargate) directly to Dapoli Central Bus Station.",
      byTrain = "Nearest railway station is Khed (approx. 28 km) on Konkan Railway. Auto-rickshaws and state transport buses run every 15 minutes between Khed and Dapoli.",
      byAir = "Nearest airport is Ratnagiri Airport (approx. 100 km) or CSMIA Mumbai (approx. 225 km) / Pune Airport (approx. 190 km).",
      byFerry = "Dabhol-Dhopave ferry connects Dapoli to Guhagar in 15 mins. Bagmandla-Bankot ferry connects Dapoli/Anjarle north to Harihareshwar."
    ),
    safetyTips = listOf(
      "Swim only in designated areas; avoid entering deep water during high tide or rough seas.",
      "Wear certified life jackets during dolphin tours and Suvarnadurg boat rides.",
      "Do not disturb Olive Ridley turtle nesting sites on Anjarle and Velas beaches.",
      "Keep all beaches and hill viewpoints clean and plastic-free."
    ),
    travelTips = listOf(
      "Best time is October to March for pleasant temperatures and calm waters.",
      "Pre-book dolphin spotting boat trips at Murud Beach between 06:30 AM and 08:30 AM.",
      "Harnai fish auction happens everyday between 04:00 PM and 06:00 PM — an unmissable spectacle."
    )
  )

  val devgad = Destination(
    id = "dest_devgad",
    name = "Devgad",
    state = "Maharashtra",
    district = "Sindhudurg",
    tagline = "Land of King Alphonso, Mighty Sea Forts & Sacred Coastlines",
    description = "Famed globally for the sweetest, GI-tagged Alphonso (Hapus) mangoes, Devgad is a coastal paradise of golden sands, the historic Vijaydurg sea fortress, ancient sea temples like Kunkeshwar (the Kashi of South Konkan), and spinning windmills perched high above the azure Arabian Sea.",
    bestTimeToVisit = "October to March (Pleasant weather; March-May for fresh Alphonso mango orchards)",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Devgad Beach", "Vijaydurg Fort", "Kunkeshwar Beach & Temple", "Vijaydurg Beach", "Devghali Beach", "Mithmumbari Beach", "Devgad Windmills", "Alphonso Mango Orchards"),
    sampleBudgetPerDay = 2100,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 4200,
    rating = 4.9f,
    highlights = listOf("Beaches & Coastline", "Historic Sea Forts", "Temples & Spirituality", "Nature & Windmills", "Konkani Cuisine", "Mango Orchards"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_devgad_beach",
        name = "Devgad Beach",
        category = "Beach",
        description = "A clean, peaceful beach with soft golden sand, safe swimming waters, and stunning views of the Devgad fishing harbor and headland.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Devgad Town",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Early Morning & Sunset",
        mapQuery = "Devgad Beach Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_vijaydurg_fort",
        name = "Vijaydurg Fort (The Eastern Gibraltar)",
        category = "Fort",
        description = "One of the oldest and largest sea forts in Maharashtra, constructed with triple-layered fortifications, secret underwater walls, 29 bastions, and a rich Maratha naval legacy.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Vijaydurg Creek (30 km north of Devgad)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning or late afternoon",
        mapQuery = "Vijaydurg Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_kunkeshwar",
        name = "Kunkeshwar Temple & Beach",
        category = "Temple",
        description = "An ancient 12th-century Shiva temple situated right along the shoreline, revered as the 'Kashi of South Konkan', with a crescent beach of soft white sand.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Kunkeshwar (15 km from Devgad)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Morning Pooja & Sunset Aarti",
        mapQuery = "Kunkeshwar Temple Devgad"
      ),
      DestinationAttraction(
        id = "attr_devghali_beach",
        name = "Devghali Beach",
        category = "Beach",
        description = "A small, secluded cove beach surrounded by dramatic red laterite cliffs, natural rock pools, and crystal-clear turquoise waters.",
        imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=600",
        locationLabel = "Near Devgad Port",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Sunset",
        mapQuery = "Devghali Beach Devgad"
      ),
      DestinationAttraction(
        id = "attr_mithmumbari",
        name = "Mithmumbari Beach",
        category = "Beach",
        description = "A long, quiet stretch of virgin beach bordered by coconut plantations, ideal for peaceful strolls and offbeat coastal solitude.",
        imageUrl = "https://images.unsplash.com/photo-1473116763249-2faaef81ccda?w=600",
        locationLabel = "Adjacent to Kunkeshwar",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning walks",
        mapQuery = "Mithmumbari Beach Devgad"
      ),
      DestinationAttraction(
        id = "attr_devgad_windmills",
        name = "Devgad Windmills (Plateau Viewpoint)",
        category = "Viewpoint",
        description = "A scenic cliff-top plateau where gigantic white wind turbines overlook the blue Arabian Sea and lush mango orchards below.",
        imageUrl = "https://images.unsplash.com/photo-1466611653911-95081537e5b7?w=600",
        locationLabel = "Devgad Plateau",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Late afternoon for cool breezes and sunset",
        mapQuery = "Devgad Windmills Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_devgad_orchards",
        name = "Alphonso Mango Orchards",
        category = "Unique Experience",
        description = "Devgad is world-famous for its aromatic Alphonso mangoes. Tour traditional family-owned orchards, learn harvesting techniques, and taste pure Hapus straight from the trees.",
        imageUrl = "https://images.unsplash.com/photo-1553279768-865429fa0078?w=600",
        locationLabel = "Devgad countryside",
        visitDuration = "1.5 hours",
        entryFee = "Free / Nominal tour fee",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "March to June (Harvest season)",
        mapQuery = "Devgad Mango Orchards"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beaches, Fort & Local Exploration",
        theme = "Mighty Fortifications & Coastal Coves",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Devgad & Freshen Up", "Check in at your beachfront homestay or MTDC resort.", "Check-in", "1 hour", "Enjoy morning Kokum sharbat or Chai."),
          DestinationItineraryStop("09:00 AM", "Visit Vijaydurg Fort", "Explore the historic sea fort with its hidden passages, ocean bastions, and maritime canons.", "Fort", "2.5 hours", "Take a registered local guide for Maratha naval history."),
          DestinationItineraryStop("12:00 PM", "Lunch - Local Konkani Cuisine", "Fresh Bangda / Surmai fry, Malvani kombdi vade, or veg thali.", "Food", "1.5 hours", "Try local khanawals near Vijaydurg jetty.", isMeal = true),
          DestinationItineraryStop("01:30 PM", "Explore Vijaydurg Beach", "Walk along the calm bay near the fort and watch traditional fishing dinghies.", "Beach", "1.5 hours", "Pleasant sea breeze."),
          DestinationItineraryStop("04:00 PM", "Devghali Beach (Sunset)", "Descend the rocky laterite steps to this breathtaking hidden cove.", "Sunset", "2 hours", "Magnificent sunset photography spot."),
          DestinationItineraryStop("07:00 PM", "Local Market & Dinner", "Browse Devgad market for authentic Hapus products, cashew nuts, and Malvani spices.", "Market", "1.5 hours", "Dinner with local fish curry and Solkadhi.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Devgad Lighthouse visit", "Option B: Fishing boat ride in the creek"),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Temples, Beaches & Scenic Views",
        theme = "Sacred Shores & Windmills",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart", "Savor Ghavane with coconut chutney and sweet tea.", "Breakfast", "45 mins", "Drive towards Kunkeshwar.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Kunkeshwar Temple & Beach", "Offer prayers at the seaside Shiva temple and walk the silver sands.", "Temple", "2 hours", "Serene temple atmosphere and ocean sound."),
          DestinationItineraryStop("11:30 AM", "Mithmumbari Beach (Relax & Explore)", "Stroll through quiet groves and enjoy secluded coastal tranquility.", "Beach", "1.5 hours", "Unspoiled and peaceful."),
          DestinationItineraryStop("01:00 PM", "Lunch at Local Restaurant", "Home-style Konkani thali with solkadhi and rice.", "Food", "1 hour", "Freshly prepared village meals.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Devgad Windmills (Viewpoint)", "Feel the powerful sea winds on the high plateau overlooking the Arabian Sea.", "Viewpoint", "1.5 hours", "Spectacular panoramic viewpoint."),
          DestinationItineraryStop("05:00 PM", "Explore Mango Orchards (Seasonal)", "Walk through verdant mango plantations and purchase genuine Devgad Hapus directly from growers.", "Orchards", "1.5 hours", "Fresh mango gift boxes available in season."),
          DestinationItineraryStop("07:00 PM", "Return from Devgad / Onward Journey", "Depart via Kankavli or Kudal station.", "Transit", "1 hour", "Connect to Konkan Railway.")
        ),
        alternativeOptions = listOf("Option A: Visit Rameshwar Temple in Achara", "Option B: Kayaking in Devgad creek"),
        estimatedBudgetInr = 1700
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Resort Devgad", "Resort", "Devgad Beach Cliff", "₹2,500 - ₹4,200 / night", listOf("Sea View", "Restaurant", "Gardens", "AC")),
      DestinationStayRecommendation("Kunkeshwar Beach Homestay", "Homestay", "Kunkeshwar Shore", "₹1,400 - ₹2,200 / night", listOf("Temple Proximity", "Authentic Food", "WiFi", "Verandah")),
      DestinationStayRecommendation("Vijaydurg Fort View Heritage Stay", "Comfort", "Vijaydurg Jetty", "₹2,000 - ₹3,500 / night", listOf("Fort View", "Seafood Dining", "AC", "Travel Assistance")),
      DestinationStayRecommendation("Windmill Heights Farm Villa", "Villa", "Devgad Plateau", "₹3,500 - ₹6,000 / night", listOf("Private Pool", "Mango Garden", "WiFi", "Barbecue"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Devgad Alphonso Mango Thali / Aamras", "Pure, thick, aromatic Alphonso mango pulp served with hot pooris during summer season.", true, true, "Every restaurant during March-June", "₹200 - ₹350"),
      DestinationFoodItem("Malvani Kombdi Vade", "Spicy chicken curry prepared in roasted coconut-coriander gravy, served with fluffy multigrain puris (vade).", false, true, "Local Khanawals across Devgad", "₹240 - ₹360"),
      DestinationFoodItem("Crab Masala (Khekda Fry)", "Succulent fresh crabs cooked in deep-roasted Malvani spices and coconut gravy.", false, true, "Coastal seafood joints", "₹350 - ₹550"),
      DestinationFoodItem("Solkadhi (Kokum Drink)", "Fresh coconut milk and kokum cooler infused with garlic and green chilies.", true, true, "Served with every lunch thali", "₹35 - ₹50"),
      DestinationFoodItem("Kaju Usal", "Fresh tender cashew seeds simmered in a mildly spiced gravy, a Konkani royalty dish.", true, true, "Village dining spots", "₹180 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 520 km from Pune (9-10 hrs) via NH66 and Kolhapur - Gaganbawda Ghat - Talere - Devgad. Approx. 460 km from Mumbai via NH66 - Chiplun - Kankavli - Nandgaon - Devgad.",
      byBus = "MSRTC Super-fast and Shivshahi buses run from Mumbai (Parel, Borivali), Pune (Swargate), and Kolhapur directly to Devgad Bus Depot.",
      byTrain = "Nearest railway stations are Kankavli (approx. 45 km) and Kudal (approx. 50 km) on the Konkan Railway network.",
      byAir = "Nearest airport is Sindhudurg Airport (Chipi) at approx. 45 km, or Goa Dabolim/Mopa Airports (approx. 120-130 km).",
      byFerry = "Vijaydurg-Jaitapur river boat service operates across the creek for pedestrian and two-wheeler crossings."
    ),
    safetyTips = listOf(
      "Observe warning signs on sea forts and avoid slippery ocean ramparts during high waves.",
      "Swim only in designated and calm beach areas like Devgad and Kunkeshwar bays.",
      "Use only authorized and licensed boat operators for creek or sea crossings.",
      "Respect local village serenity and leave beaches clean without plastic waste."
    ),
    travelTips = listOf(
      "Best time is October to March for touring forts and beaches.",
      "Visit between March and May if your primary interest is experiencing the world-famous Alphonso mango harvest.",
      "Carry sun hats, breathable cotton wear, comfortable footwear for fort walking, and cash for rural markets."
    )
  )

  val ratnagiri = Destination(
    id = "dest_ratnagiri",
    name = "Ratnagiri",
    state = "Maharashtra",
    district = "Ratnagiri",
    tagline = "Coastline of Forts, Waterfalls, Heritage & King Hapus",
    description = "A historic coastal district boasting 167 km of scenic coastline, ancient sea forts (Ratnadurg, Jaigad, Purnagad), the holy temple town of Ganpatipule, Burmese royal legacy at Thiba Palace, lush monsoon waterfalls, and Marathi literary heritage at Malgund.",
    bestTimeToVisit = "October to March (Monsoon brings spectacular waterfalls like Nivali and Panval)",
    imageUrl = "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800",
    attractions = listOf("Ganpatipule Beach & Temple", "Ratnadurg Fort", "Jaigad Fort & Lighthouse", "Thiba Palace", "Mandavi Beach", "Bhatye Beach", "Kalbadevi Beach", "Pawas", "Malgund", "Nivali Waterfall"),
    sampleBudgetPerDay = 2400,
    category = "Beach",
    duration = "3D/2N",
    estimatedPrice = 7200,
    rating = 4.8f,
    highlights = listOf("Beaches & Coastline (167 KM)", "Historic Forts", "Waterfalls & Nature", "Temples & Spirituality", "Konkan Cuisine", "Culture & Unique Experiences"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_ganpatipule",
        name = "Ganpatipule Beach & Swayambhu Temple",
        category = "Temple",
        description = "Famous for the 400-year-old self-manifested Swayambhu Ganpati idol situated right at the base of the hill, facing the sparkling Arabian Sea and a pristine white-sand beach.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Ganpatipule (25 km from Ratnagiri)",
        visitDuration = "2-3 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Early Morning & Sunset Aarti",
        mapQuery = "Ganpatipule Temple Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_ratnadurg",
        name = "Ratnadurg Fort (Bhagwati Fort)",
        category = "Fort",
        description = "A historic horseshoe-shaped sea fort surrounded on three sides by the Arabian Sea, featuring the sacred Bhagwati Temple and panoramic cliff views.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Ratnagiri City Headland",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Late afternoon",
        mapQuery = "Ratnadurg Fort Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_jaigad",
        name = "Jaigad Fort & British Lighthouse",
        category = "Fort",
        description = "A commanding 16th-century fortress situated at the mouth of the Shastri River, flanked by an iconic British-era lighthouse with sweeping sea views.",
        imageUrl = "https://images.unsplash.com/photo-1509316975850-ff9c5deb0cd9?w=600",
        locationLabel = "Jaigad (35 km north of Ratnagiri)",
        visitDuration = "2 hours",
        entryFee = "Free (Lighthouse ₹20)",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "04:00 PM - 05:30 PM",
        mapQuery = "Jaigad Fort Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_thiba_palace",
        name = "Thiba Palace",
        category = "Heritage",
        description = "A grand teakwood palace built in 1910 by the British government for the exiled King Thibaw of Burma, now housing a heritage museum and garden.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Thiba Point, Ratnagiri",
        visitDuration = "1 hour",
        entryFee = "₹15",
        openingHours = "10:00 AM - 05:30 PM (Closed Mondays)",
        bestTime = "Mid-day or afternoon",
        mapQuery = "Thiba Palace Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_mandavi_beach",
        name = "Mandavi Beach (Black Sand)",
        category = "Beach",
        description = "Known as the Gateway of Ratnagiri, this bustling beach has dark sand, gentle waters, water sports, and views of the Rajiwada harbor.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Ratnagiri Town",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Evening (Sunset & food stalls)",
        mapQuery = "Mandavi Beach Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_bhatye_beach",
        name = "Bhatye Beach",
        category = "Beach",
        description = "A vast 1.5 km long flat shoreline with soft sand, Casuarina plantations, and tranquil walking trails away from city crowds.",
        imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=600",
        locationLabel = "Bhatye (Across Bhatye Bridge)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning walk & Sunset",
        mapQuery = "Bhatye Beach Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_nivali_waterfall",
        name = "Nivali Waterfall",
        category = "Nature",
        description = "A spectacular roadside waterfall along the Mumbai-Goa Highway that gushes with immense force during the monsoon amidst lush green cliffs.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Nivali Ghat, NH66",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "July to October (Monsoon season)",
        mapQuery = "Nivali Waterfall Ratnagiri"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beaches, Temples & Heritage",
        theme = "Royal Legacy & Ganpatipule",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Ratnagiri & Freshen Up", "Check in at your hotel, enjoy hot tea with Batata Vada or Poha.", "Check-in", "1 hour", "Central Ratnagiri offers easy transit."),
          DestinationItineraryStop("09:00 AM", "Visit Thiba Palace", "Explore the Burmese royal architecture, art gallery, and lush heritage grounds.", "Heritage", "1.5 hours", "Learn about King Thibaw's historic exile."),
          DestinationItineraryStop("11:00 AM", "Explore Ratnadurg Fort", "Walk along the sea ramparts and visit the revered Bhagwati Temple.", "Fort", "1.5 hours", "Carry a hat for sunny open courtyards."),
          DestinationItineraryStop("01:00 PM", "Lunch - Enjoy Local Konkani Cuisine", "Relish Surmai Fry, Crab Curry, Solkadhi, and Kolam rice.", "Food", "1.5 hours", "Hotel Amantran or Mithila Khanawal.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Drive to Ganpatipule (Temple & Beach)", "Scenic coastal drive along Aare-Ware coastal road with cliff-edge ocean views.", "Scenic Drive", "1 hour", "Aare-Ware is among India's most scenic coastal roads."),
          DestinationItineraryStop("04:30 PM", "Darshan at Swayambhu Ganpati", "Pay respects at the beachfront Ganpati temple and do the Pradakshina hill path.", "Temple", "1.5 hours", "Barefoot walk on the clean temple sand."),
          DestinationItineraryStop("06:00 PM", "Sunset at Ganpatipule Beach", "Watch the golden sun dip into the horizon, dip feet in safe surf.", "Sunset", "1.5 hours", "Camel rides and water sports available."),
          DestinationItineraryStop("08:00 PM", "Return to Ratnagiri & Local Dinner", "Feast on Konkani thali and fresh sweets.", "Dinner", "1.5 hours", "Try authentic Ukadiche Modak.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Stay overnight at Ganpatipule MTDC", "Option B: Visit Prachin Konkan museum at Ganpatipule"),
        estimatedBudgetInr = 2200
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Forts, Beaches, Waterfalls & Culture",
        theme = "Jaigad, Poetry & Natural Falls",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart", "Fuel up with Ghavane and filter coffee before heading north.", "Breakfast", "45 mins", "Take the coastal road to Jaigad.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Jaigad Fort & Lighthouse", "Explore sea bastions and climb the lighthouse tower.", "Fort", "2 hours", "Stunning view of the estuary and open sea."),
          DestinationItineraryStop("11:00 AM", "Explore Mandavi Beach", "See the black sand beach and historic gateway monument.", "Beach", "1 hour", "Great local snacks nearby."),
          DestinationItineraryStop("01:00 PM", "Lunch at Local Seafood Restaurant", "Fresh catch of the day with Solkadhi.", "Food", "1.5 hours", "Delicious coastal flavors.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Visit Pawas & Malgund (Keshavsut Memorial)", "Pay tribute at the memorial of Marathi poet Keshavsut and Swami Swaroopanand ashram.", "Culture", "1.5 hours", "Quiet, contemplative spiritual ambiance."),
          DestinationItineraryStop("04:30 PM", "Nivali Waterfall (Seasonal)", "Marvel at the roaring monsoon cascades surrounded by lush greenery.", "Nature", "1 hour", "Carry rain gear during monsoon."),
          DestinationItineraryStop("06:00 PM", "Panval Waterfall / Purnagad Fort", "Scenic viewpoint over the southern coastline.", "Viewpoint", "1 hour", "Peaceful twilight."),
          DestinationItineraryStop("08:00 PM", "Return to Ratnagiri / Onward Journey", "Board trains from Ratnagiri Railway Station or luxury bus to Mumbai/Pune.", "Transit", "1 hour", "Buy famous Ratnagiri mango products.")
        ),
        alternativeOptions = listOf("Option A: Bhatye beach water sports", "Option B: Marine Biological Research Aquarium"),
        estimatedBudgetInr = 2000
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Beach Resort Ganpatipule", "Resort", "Ganpatipule Beach", "₹3,200 - ₹5,800 / night", listOf("Direct Beach Access", "AC", "Konkani Dining", "Cottages")),
      DestinationStayRecommendation("Kohinoor Samudra Beach Resort", "Premium Resort", "Bhatye Beach Cliff", "₹4,500 - ₹8,000 / night", listOf("Infinity Pool", "Ocean View", "Gym", "Spa", "Bar")),
      DestinationStayRecommendation("Hotel Amantran Ratnagiri", "Comfort Hotel", "Ratnagiri Central", "₹1,800 - ₹3,000 / night", listOf("AC", "Renowned Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Malgund Green Village Homestay", "Homestay", "Malgund Village", "₹1,200 - ₹2,000 / night", listOf("Local Home Food", "Quiet Garden", "Near Beach", "Warm Hosts"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Ratnagiri Pomfret & Surmai Thali", "Crisp rava-fried fish fillets served with spicy coconut curry, solkadhi, and rice.", false, true, "Hotel Amantran & Drive-Inn", "₹320 - ₹500"),
      DestinationFoodItem("Solkadhi", "Authentic Konkan digestive beverage made from fresh coconut milk and dried kokum petals.", true, true, "Served at all restaurants", "₹40 - ₹60"),
      DestinationFoodItem("Ukadiche Modak", "Steamed modak dumplings filled with grated coconut and jaggery, steeped in pure ghee.", true, true, "Ganpatipule & Ratnagiri sweet shops", "₹90 - ₹140"),
      DestinationFoodItem("Kaju Usal (Tender Cashew Curry)", "Tender fresh cashews simmered in a mildly spiced roasted coconut sauce.", true, true, "Traditional khanawals", "₹200 - ₹280"),
      DestinationFoodItem("Alphonso Hapus Mango Pulp & Barfi", "World-renowned sweet Hapus mango delicacies packaged fresh.", true, true, "Ratnagiri Mango Market", "₹150 - ₹300")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 280 km from Pune (5-6 hrs) via Tamhini Ghat - Chiplun - Sangameshwar - Ratnagiri. Approx. 330 km from Mumbai (6-7 hrs) via NH66.",
      byBus = "Regular MSRTC Shivshahi, AC Sleeper, and private luxury buses link Mumbai (Dadar, Borivali, Vashi), Pune (Swargate), and Kolhapur with Ratnagiri Central Bus Stand.",
      byTrain = "Ratnagiri Railway Station is a major hub on the Konkan Railway network with daily Superfast and Vande Bharat trains connecting Mumbai, Goa, and Kerala.",
      byAir = "Ratnagiri domestic airport or CSMIA Mumbai (approx. 280 km) / Goa Mopa Airport (approx. 180 km).",
      byFerry = "Jaigad-Tavsal vehicle ferry connects northern Ratnagiri directly to Guhagar across the Shastri River in 15 minutes."
    ),
    safetyTips = listOf(
      "Heed warning flags at Ganpatipule beach; strong undercurrents exist near temple rocks during high tide.",
      "Swim only in designated lifeguard-patrolled zones.",
      "Exercise extreme caution near slippery mossy rocks at Nivali and Panval waterfalls during the monsoon.",
      "Keep historic forts and clean shorelines free from plastic bottles and litter."
    ),
    travelTips = listOf(
      "Best season is October to March for touring beaches, forts, and heritage sites.",
      "Monsoon (June to September) transforms Ratnagiri into an emerald wonderland with gushing waterfalls, but avoid rough sea swimming.",
      "Drive along the Aare-Ware coastal road for some of India's most breathtaking scenic cliffside ocean views."
    )
  )

  val vengurla = Destination(
    id = "dest_vengurla",
    name = "Vengurla",
    state = "Maharashtra",
    district = "Sindhudurg",
    tagline = "Pristine Beaches, Dutch Heritage, Cashews & Ancient Lighthouses",
    description = "The southernmost coastal gem of Maharashtra bordering Goa. Known for secluded white-sand beaches (Khavane, Vayangani, Sagareshwar), a 17th-century Dutch colonial trading factory, dramatic rocky headlands with lighthouses, sweet cashew plantations, and exquisite coastal seafood.",
    bestTimeToVisit = "October to March (Calm turquoise waters & clear sunny skies)",
    imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800",
    attractions = listOf("Vengurla Beach & Pier", "Vengurla Lighthouse", "17th Century Dutch Factory", "Shri Vengurleshwar Temple", "Sargeshwar Shiva Temple", "Vengurla Jetty & Boat Rides", "Khavane & Vayangani Beaches", "Cashew & Mango Plantations"),
    sampleBudgetPerDay = 1900,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.9f,
    highlights = listOf("Pristine Beaches", "Lighthouses", "Historical Dutch Sites", "Temples & Spirituality", "Water Sports & Activities", "Konkani Cuisine"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_vengurla_beach",
        name = "Vengurla Beach & Pier",
        category = "Beach",
        description = "A long, clean, and peaceful beach with soft golden sand, clear calm waters, and picturesque views of traditional fishing boats and rocky headlands.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Vengurla Shoreline",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Early morning & sunset",
        mapQuery = "Vengurla Beach Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_vengurla_lighthouse",
        name = "Vengurla Lighthouse",
        category = "Viewpoint",
        description = "A historic beacon situated on a scenic headland offering 360-degree vistas of the Arabian Sea, Vengurla Rocks (Burnt Islands), and surrounding lush greenery.",
        imageUrl = "https://images.unsplash.com/photo-1509316975850-ff9c5deb0cd9?w=600",
        locationLabel = "Vengurla Headland",
        visitDuration = "1 hour",
        entryFee = "₹20",
        openingHours = "04:00 PM - 05:30 PM",
        bestTime = "Sunset",
        mapQuery = "Vengurla Lighthouse"
      ),
      DestinationAttraction(
        id = "attr_dutch_factory",
        name = "Dutch Factory (17th Century)",
        category = "Heritage",
        description = "Historic trading outpost established by the Dutch East India Company in the 1630s, showcasing stone fortifications and heritage maritime significance.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Vengurla Town Center",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight hours",
        bestTime = "Morning",
        mapQuery = "Dutch Factory Vengurla"
      ),
      DestinationAttraction(
        id = "attr_vengurleshwar",
        name = "Shri Vengurleshwar Temple",
        category = "Temple",
        description = "An ancient and revered temple dedicated to Lord Shiva, the town's guardian deity, famous for its intricate wooden pillars and tranquil pond.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Vengurla Town",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning Pooja",
        mapQuery = "Shri Vengurleshwar Temple Vengurla"
      ),
      DestinationAttraction(
        id = "attr_vengurla_jetty",
        name = "Vengurla Jetty & Boat Rides",
        category = "Unique Experience",
        description = "A bustling fishing jetty where local boats anchor. Great for boat rides, observing coastal life, and watching the evening seafood catch arrive.",
        imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=600",
        locationLabel = "Vengurla Harbour",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "04:30 PM",
        mapQuery = "Vengurla Jetty"
      ),
      DestinationAttraction(
        id = "attr_khavane_beach",
        name = "Nearby Beaches (Khavane & Vayangani)",
        category = "Beach",
        description = "Unspoiled secret beaches separated by tiny freshwater creeks, lined with swaying coconut trees, powdery silver sands, and turquoise water.",
        imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=600",
        locationLabel = "Khavane / Vayangani (10 km north)",
        visitDuration = "2-3 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "All Day",
        mapQuery = "Khavane Beach Vengurla"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beaches, History & Temples",
        theme = "Dutch Outpost & Coastline",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Vengurla & Freshen Up", "Check in at your beachfront homestay or resort, sip sweet coconut water.", "Check-in", "1 hour", "Relaxed pace of life."),
          DestinationItineraryStop("09:00 AM", "Visit Vengurla Lighthouse", "Climb the headland for breathtaking panoramic views of Vengurla rocks and sea.", "Viewpoint", "1.5 hours", "Spectacular morning breeze."),
          DestinationItineraryStop("11:00 AM", "Explore Dutch Factory", "Wander through the 17th-century colonial ruins and ancient trade storehouses.", "Heritage", "1 hour", "Fascinating history."),
          DestinationItineraryStop("01:00 PM", "Lunch - Local Konkani Cuisine", "Authentic Malvani Fish Thali with Surmai, Tisrya (clams), and Solkadhi.", "Food", "1.5 hours", "Try Hotel Gajalee or local khanawals.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Visit Shri Vengurleshwar Temple", "Discover ancient wooden craftsmanship and peaceful stone pavilions.", "Temple", "1 hour", "Quiet spiritual ambiance."),
          DestinationItineraryStop("05:00 PM", "Relax at Vengurla Beach", "Walk the soft sands, collect seashells, and watch the waves roll in.", "Beach", "2 hours", "Gentle slope, ideal for wading."),
          DestinationItineraryStop("07:00 PM", "Sunset & Local Market Dinner", "Sample local cashews, mango halwa, and coastal dinner dishes.", "Market", "1.5 hours", "Buy premium processed cashews.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Kayaking in the backwaters", "Option B: Visit Sagareshwar beach and temple"),
        estimatedBudgetInr = 1700
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Nearby Beaches & Nature",
        theme = "Secret Coves & Water Sports",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart", "Savor Ghavane or steaming Idlis with fresh coconut chutney.", "Breakfast", "45 mins", "Drive towards Khavane and Vayangani.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Sargeshwar Shiva Temple", "A scenic temple located near the sea surrounded by calm groves.", "Temple", "1 hour", "Very peaceful early morning."),
          DestinationItineraryStop("11:00 AM", "Beach Hopping - Khavane & Vayangani", "Unwind at two of Maharashtra's cleanest and most secluded beaches.", "Beach", "2 hours", "Pristine white sand and clear turquoise water."),
          DestinationItineraryStop("01:00 PM", "Lunch at Coastal Village Eatery", "Homestyle seafood thali cooked with fresh village spices.", "Food", "1 hour", "Authentic Konkani hospitality.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Explore Sagareshwar / Mochemad / Kondura", "Scenic coastal drive along the secluded southern coves.", "Explore", "2 hours", "Great photo opportunities."),
          DestinationItineraryStop("05:00 PM", "Water Activities or Boat Ride", "Snorkeling, paddleboarding, or scenic boat trip along the rocky cliffs.", "Activity", "1.5 hours", "Subject to calm seas."),
          DestinationItineraryStop("07:00 PM", "Return from Vengurla / Onward Journey", "Connect to Sawantwadi Road station or Goa Mopa Airport.", "Transit", "1 hour", "Take home sweet cashews and kokum syrup.")
        ),
        alternativeOptions = listOf("Option A: Visit Sawantwadi Wooden Toys palace", "Option B: Scuba diving near Burnt Islands"),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Sagareshwar Beach Resort", "Resort", "Sagareshwar Shore", "₹2,400 - ₹4,000 / night", listOf("Sea Breeze", "AC", "Local Dining", "Parking")),
      DestinationStayRecommendation("Vengurla Coastal Homestay", "Homestay", "Vengurla Town", "₹1,200 - ₹2,000 / night", listOf("Home Cooked Malvani Food", "WiFi", "Warm Hosts", "Garden")),
      DestinationStayRecommendation("Khavane Secluded Beach Villa", "Villa", "Khavane Beach", "₹3,500 - ₹6,500 / night", listOf("Private Beachfront", "Lush Lawn", "Barbecue", "Chef on Request"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Malvani Fish Thali", "Pomfret or Surmai fry, spiced fish curry, Solkadhi, and steamed rice.", false, true, "Local Khanawals & Gajalee", "₹260 - ₹420"),
      DestinationFoodItem("Tisrya Masala (Clams Sukka)", "Fresh ocean clams cooked in thick roasted coconut gravy and spicy Malvani masala.", false, true, "Coastal seafood stalls", "₹220 - ₹340"),
      DestinationFoodItem("Solkadhi", "Kokum and coconut milk digestive drink, served chilled.", true, true, "Included with all thalis", "₹35 - ₹50"),
      DestinationFoodItem("Cashew Apple Drink & Roasted Cashews", "Freshly roasted, salted or spiced premium cashews from local orchards.", true, true, "Vengurla Cashew Processors", "₹120 - ₹250 / pack")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 550 km from Pune (9-10 hrs) via NH66 and Kolhapur - Radhanagari - Phonda Ghat - Kankavli - Kudal - Vengurla.",
      byBus = "Regular MSRTC and private sleeper buses operate from Pune (Swargate) and Mumbai to Sawantwadi and Vengurla.",
      byTrain = "Nearest railway stations are Kudal (approx. 25 km) and Sawantwadi Road (approx. 20 km) on the Konkan Railway network.",
      byAir = "Nearest airport is Sindhudurg Chipi Airport (approx. 35 km) or Goa Manohar International Airport (Mopa) at approx. 45 km.",
      byFerry = "Local passenger ferries across the backwaters connect coastal hamlets."
    ),
    safetyTips = listOf(
      "Follow local beach warning signs and avoid swimming during high tides.",
      "Wear certified life jackets during all boat and water activities.",
      "Keep beaches, forts, and temple surrounds clean without plastic waste.",
      "Respect coastal fishermen's work areas around the jetty."
    ),
    travelTips = listOf(
      "Best time is October to March for calm seas, sunny days, and pleasant nights.",
      "Vengurla is just 45 minutes from North Goa, making it an ideal peaceful alternative to crowded tourist beaches."
    )
  )

  val murud = Destination(
    id = "dest_murud",
    name = "Murud (Raigad)",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Impregnable Janjira Sea Fort, Betel-Nut Groves & Golden Sands",
    description = "Home to the legendary Murud-Janjira sea fortress—an engineering marvel that remained unconquered despite attacks by the British, Portuguese, and Marathas. Murud features gentle beaches, Nawab Palace heritage, and coastal seafood.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Murud Janjira Sea Fort", "Murud Beach", "Padmadurg (Kasa Fort)", "Kashid Beach", "Khokari Tombs", "Nawab Palace", "Datta Mandir Viewpoint"),
    sampleBudgetPerDay = 2200,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 4400,
    rating = 4.8f,
    highlights = listOf("Impregnable Sea Forts", "Clean Beaches", "Royal Nawab Heritage", "Water Sports", "Konkani Seafood"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_murud_janjira",
        name = "Murud-Janjira Sea Fortress",
        category = "Fort",
        description = "A massive 15th-century island fortress with 22 bastions, ancient canons (including the colossal Kalal Bangadi), freshwater sweet water tanks inside the sea, and historic stone gates accessible by sailboat.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Rajapuri Jetty (5 km from Murud)",
        visitDuration = "2.5 hours",
        entryFee = "Boat ride ₹100 - ₹150",
        openingHours = "07:00 AM - 05:00 PM",
        bestTime = "Morning before tide rise",
        mapQuery = "Murud Janjira Fort"
      ),
      DestinationAttraction(
        id = "attr_murud_raigad_beach",
        name = "Murud Beach",
        category = "Beach",
        description = "A sweeping crescent beach with soft dark sands, swaying betel-nut trees, parasailing, and quiet evening sunsets.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Murud Town",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Late afternoon",
        mapQuery = "Murud Beach Raigad"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Sail to Janjira Fort & Beach Sunset",
        theme = "Unconquered Forts",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Murud & Check In", "Check in at beachfront hotel or homestay.", "Check-in", "1 hour"),
          DestinationItineraryStop("09:30 AM", "Sailboat to Murud-Janjira Fort", "Board traditional wooden sailboats from Rajapuri jetty to explore the island fort.", "Fort", "2.5 hours"),
          DestinationItineraryStop("01:00 PM", "Seafood Lunch", "Fresh Surmai and Prawns thali with Solkadhi.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Visit Datta Mandir Hilltop", "Panoramic views of Janjira Fort and the coastline from the high hill temple.", "Viewpoint", "1.5 hours"),
          DestinationItineraryStop("05:30 PM", "Murud Beach Sunset & Stroll", "Water sports, camel rides, and beach sunset.", "Beach", "1.5 hours")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Golden Swan Beach Resort", "Resort", "Murud Beachfront", "₹3,000 - ₹5,200 / night", listOf("AC", "Beachfront", "Restaurant", "Gardens"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Murud Fish Curry & Fried Prawns", "Locally caught pomfret and prawns prepared in red chili-coconut curry.", false, true, "Patil Khanawal & Sea Shell", "₹260 - ₹420")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 160 km from Mumbai via Alibag - Revdanda - Murud. Approx. 170 km from Pune via Khopoli - Roha - Murud.",
      byBus = "Regular state buses from Mumbai (Mumbai Central) and Pune (Swargate) directly to Murud.",
      byTrain = "Nearest railway station is Roha (approx. 40 km).",
      byAir = "CSMIA Mumbai (approx. 165 km) or Pune Airport (approx. 175 km)."
    ),
    safetyTips = listOf("Wear lifejackets while boarding sailboats to Janjira Fort. Watch tide schedules.")
  )

  val diveagar = Destination(
    id = "dest_diveagar",
    name = "Diveagar",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Golden Ganesh Heritage, Palm Groves & Clean Sands",
    description = "A serene coastal village in the Raigad district famed for its tranquil 5 km long beach, lush betel nut (supari) and coconut orchards, the sacred Suvarna Ganesh Temple, and delicious home-cooked Konkani thalis.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=800",
    attractions = listOf("Diveagar Beach", "Suvarna Ganesh Temple", "Rupnarayan Temple", "Kondvil Beach", "Aaravi Beach", "Bagmandla Ferry Crossing"),
    sampleBudgetPerDay = 1800,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.8f,
    highlights = listOf("Clean White Beaches", "Spiritual Heritage", "Betel Nut Groves", "Authentic Homestays", "Peaceful Atmosphere"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_diveagar_beach",
        name = "Diveagar Beach",
        category = "Beach",
        description = "An expansive 5 km clean shoreline with gentle gradient, ideal for morning walks, horse cart rides, parasailing, and watching migrating seagulls.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Diveagar Coast",
        visitDuration = "2-3 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning & Sunset",
        mapQuery = "Diveagar Beach Raigad"
      ),
      DestinationAttraction(
        id = "attr_suvarna_ganesh",
        name = "Suvarna Ganesh Temple",
        category = "Temple",
        description = "Revered temple housing the sacred idol of Lord Ganesha in a traditional Konkani courtyard setting.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Diveagar Village Center",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning Pooja",
        mapQuery = "Suvarna Ganesh Temple Diveagar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beach Relaxation & Sacred Temples",
        theme = "Village Serenity",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Diveagar & Check In", "Check in at an authentic Konkani wadi homestay.", "Check-in", "1 hour"),
          DestinationItineraryStop("09:30 AM", "Darshan at Suvarna Ganesh Temple", "Offer prayers at the famous Ganesha temple.", "Temple", "1 hour"),
          DestinationItineraryStop("11:00 AM", "Stroll through Betel Nut Plantations", "Walk under the shade of thousands of tall supari and coconut palms.", "Nature", "1 hour"),
          DestinationItineraryStop("01:00 PM", "Authentic Home Cooked Lunch", "Hot Konkani fish curry or vegetarian Pithla Bhakri and Solkadhi.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("04:30 PM", "Sunset at Diveagar Beach", "Relax on the sand, enjoy water sports, or ride horse-drawn carriages.", "Sunset", "2.5 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Maitraya Beach Resort", "Resort", "Diveagar Beach Road", "₹2,200 - ₹3,800 / night", listOf("AC", "Lawn", "Restaurant", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Thali & Ukadiche Modak", "Prepared fresh in home kitchens with local coconut, kokum, and warm spices.", true, true, "Local Khanawals (Bapat, Patil)", "₹180 - ₹300")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 165 km from Pune via Tamhini Ghat - Mangaon - Mhasla - Diveagar. Approx. 185 km from Mumbai via NH66.",
      byBus = "MSRTC buses from Swargate (Pune) and Mumbai Central connect to Mangaon/Mhasla and Diveagar.",
      byTrain = "Nearest railway station is Mangaon (approx. 48 km).",
      byAir = "CSMIA Mumbai (approx. 190 km) or Pune Airport (approx. 175 km)."
    ),
    safetyTips = listOf("Keep the beaches clean and do not drive vehicles on the sand.")
  )

  val alibag = Destination(
    id = "dest_alibag",
    name = "Alibag (Raigad)",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Historic Forts, Water Sports & Weekend Coastal Getaway",
    description = "The premier beach destination near Mumbai and Pune. Alibag combines 17th-century Maratha sea fortresses like Kolaba Fort with bustling water sports hubs at Nagaon and Varsoli, serene retreat beaches at Kihim and Kashid, and mouthwatering coastal seafood.",
    bestTimeToVisit = "October to April (Ro-Pax ferry operates smoothly from Mumbai)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Kolaba Sea Fort", "Alibag Beach", "Varsoli Beach", "Nagaon Beach", "Kashid Beach", "Kihim Beach", "Kanakeshwar Temple", "Murud-Janjira"),
    sampleBudgetPerDay = 3000,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 6000,
    rating = 4.7f,
    highlights = listOf("Kolaba Sea Fort", "Water Sports Hubs", "Fast Ferry Access from Mumbai", "Chic Beach Villas", "Seafood Khanawals"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_kolaba_fort",
        name = "Kolaba Fort (Sea Fort)",
        category = "Fort",
        description = "A historic fortress built 1-2 km offshore by Chhatrapati Shivaji Maharaj. Walk or take a horse cart across the seabed during low tide.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Alibag Beach Shore",
        visitDuration = "2 hours",
        entryFee = "₹25",
        openingHours = "Tide dependent (usually 08:00 AM - 05:00 PM)",
        bestTime = "Low tide hours",
        mapQuery = "Kolaba Fort Alibag"
      ),
      DestinationAttraction(
        id = "attr_nagaon_beach",
        name = "Nagaon Beach",
        category = "Beach",
        description = "The premier water sports destination with jet skis, banana rides, parasailing, bumper rides, and lush betel nut wadis.",
        imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=600",
        locationLabel = "Nagaon (8 km south of Alibag)",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning & Late Afternoon",
        mapQuery = "Nagaon Beach Alibag"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Kolaba Fort, Beach & Water Sports",
        theme = "Coastal Action & Heritage",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Arrive via Mandwa Ferry / Road", "Check in at resort or boutique villa.", "Check-in", "1 hour"),
          DestinationItineraryStop("10:00 AM", "Trek / Horse Cart to Kolaba Fort", "Cross the shallow sea during low tide to explore Maratha naval architecture.", "Fort", "2 hours"),
          DestinationItineraryStop("01:00 PM", "Seafood Lunch at Sanman / Bohemyan Blue", "Iconic Surmai fry, Crab masala, and Solkadhi.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Water Sports at Nagaon Beach", "Parasailing, banana rides, and jet skiing.", "Activity", "2.5 hours"),
          DestinationItineraryStop("06:30 PM", "Sunset & Cafe Dining", "Relax at a chic open-air cafe.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 2800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Radisson Blu Resort & Spa Alibag", "Luxury Resort", "Gondhalpada, Alibag", "₹7,500 - ₹14,000 / night", listOf("Pool", "Spa", "Fine Dining", "AC", "WiFi")),
      DestinationStayRecommendation("Nagaon Beach Cottage", "Homestay", "Nagaon Shore", "₹1,800 - ₹3,200 / night", listOf("AC", "Home Food", "Garden", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Sanman Fish Thali", "Legendary Alibag-style Surmai, Pomfret, and Prawns thali with spicy rassa and solkadhi.", false, true, "Sanman Restaurant, Alibag", "₹340 - ₹550")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 95 km from Mumbai via Atal Setu (MTHL) / Panvel - Pen - Alibag. Approx. 140 km from Pune via Expressway - Khopoli - Pen - Alibag.",
      byBus = "Regular AC Shivneri and state buses operate from Dadar/Borivali and Pune Swargate to Alibag Bus Stand.",
      byTrain = "Nearest major railway station is Panvel (approx. 65 km) or Roha (approx. 40 km).",
      byAir = "Navi Mumbai International Airport / CSMIA Mumbai (approx. 90 km).",
      byFerry = "M2M Ro-Pax car ferry runs from Bhaucha Dhakka (Mumbai) to Mandwa Jetty in just 60 minutes. Speedboats run from Gateway of India to Mandwa in 45 minutes."
    ),
    safetyTips = listOf("Check high tide times before venturing to Kolaba Fort so you are not stranded on the reef.")
  )

  val harihareshwar = Destination(
    id = "dest_harihareshwar",
    name = "Harihareshwar (Raigad)",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Dakshin Kashi, Sea-Cliff Pradakshina & Sacred Coast",
    description = "Revered as 'Dakshin Kashi', Harihareshwar is surrounded by four holy hills (Harihareshwar, Harshinachal, Bramhadri, and Pushpadri) and the Savitri River meeting the Arabian Sea. Famous for the ancient Kalbhairav temple and its breathtaking rocky sea-cliff pradakshina path.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Kalbhairav Temple Complex", "Rocky Sea Pradakshina Path", "Harihareshwar Beach", "Bagmandla Shore", "Bankot Fort Ferry Crossing", "Shrivardhan Connection"),
    sampleBudgetPerDay = 1700,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.8f,
    highlights = listOf("Dakshin Kashi Temple", "Sea-Cliff Pradakshina Path", "Clean Rocky Beaches", "River Estuary", "Spiritual Serenity"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_kalbhairav",
        name = "Kalbhairav Temple Complex",
        category = "Temple",
        description = "An ancient temple dedicated to Lord Shiva and Kalbhairav, the protector deity of Konkan, featuring traditional wooden architecture.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Harihareshwar Town",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Morning Pooja & Sunset Aarti",
        mapQuery = "Kalbhairav Temple Harihareshwar"
      ),
      DestinationAttraction(
        id = "attr_pradakshina_path",
        name = "Sea-Cliff Pradakshina Route",
        category = "Unique Experience",
        description = "A dramatic, spiritually significant circumambulation path carved along volcanic coastal rocks and sea gorges around the hill.",
        imageUrl = "https://images.unsplash.com/photo-1473116763249-2faaef81ccda?w=600",
        locationLabel = "Behind Harihareshwar Temple",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Low tide daylight only",
        bestTime = "Low tide hours",
        mapQuery = "Harihareshwar Pradakshina Marg"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Spiritual Darshan & Coastal Gorge",
        theme = "Sacred Waves",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Harihareshwar & Freshen Up", "Check in at MTDC Resort or pilgrim guesthouse.", "Check-in", "1 hour"),
          DestinationItineraryStop("09:00 AM", "Kalbhairav Temple Darshan", "Pay respects to Lord Kalbhairav and Shiva.", "Temple", "1.5 hours"),
          DestinationItineraryStop("11:00 AM", "Walk the Cliff Pradakshina Path", "Trek the dramatic sea cliffs during low tide.", "Nature", "1.5 hours", "Do not attempt during high tide."),
          DestinationItineraryStop("01:00 PM", "Lunch - Brahmin/Konkani Bhojnalaya", "Wholesome Satvik or Konkani meals with solkadhi.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("04:30 PM", "Harihareshwar Beach Sunset", "Unwind along the peaceful shores surrounded by green hills.", "Beach", "2 hours")
        ),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Resort Harihareshwar", "Resort", "Harihareshwar Cliff", "₹2,400 - ₹3,800 / night", listOf("AC", "Sea View", "Dining", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Satvik Konkani Brahmin Thali", "Traditional vegetarian meal with Pithla, Bhakri, Shengdana Chutney, and Solkadhi.", true, true, "Khanawals near temple", "₹140 - ₹220")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 170 km from Pune via Tamhini Ghat - Mangaon - Mhasla - Harihareshwar. Approx. 200 km from Mumbai via NH66.",
      byBus = "MSRTC buses operate regularly from Pune and Mumbai to Harihareshwar.",
      byTrain = "Nearest railway station is Mangaon (approx. 60 km).",
      byAir = "Pune Airport (approx. 180 km) or CSMIA Mumbai (approx. 205 km)."
    ),
    safetyTips = listOf("Do not attempt the rocky sea-cliff pradakshina path during high tide or heavy monsoon waves.")
  )

  val malvan = Destination(
    id = "dest_malvan",
    name = "Malvan (Sindhudurg)",
    state = "Maharashtra",
    district = "Sindhudurg",
    tagline = "Chhatrapati Shivaji's Fortress, Scuba Diving & Spicy Malvani Feasts",
    description = "The vibrant scuba diving and culinary capital of South Konkan. Built around the formidable Sindhudurg Island Fort erected by Chhatrapati Shivaji Maharaj in 1664, Malvan features coral reefs at Tarkarli and Devbagh Sangam, tranquil backwaters, and legendary Malvani cuisine.",
    bestTimeToVisit = "October to May (Best for scuba diving & clear waters)",
    imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800",
    attractions = listOf("Sindhudurg Island Fort", "Tarkarli Beach (Scuba & Water Sports)", "Devbagh Sangam (River Meets Sea)", "Rock Garden Malvan", "Chivla Beach", "Dhamapur Lake", "Tsunami Island"),
    sampleBudgetPerDay = 2500,
    category = "Beach",
    duration = "3D/2N",
    estimatedPrice = 7500,
    rating = 4.9f,
    highlights = listOf("Sindhudurg Sea Fort", "Scuba Diving & Corals", "Devbagh Sangam Backwaters", "Legendary Malvani Food", "Water Sports"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_sindhudurg_fort",
        name = "Sindhudurg Island Fortress",
        category = "Fort",
        description = "One of India's finest sea forts built on Kurte Island by Chhatrapati Shivaji Maharaj, spanning 48 acres with 42 bastions and the only temple dedicated to Shivaji Maharaj.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Kurte Island (Boat from Malvan Jetty)",
        visitDuration = "3 hours",
        entryFee = "Boat ride ₹100 - ₹150",
        openingHours = "08:00 AM - 05:30 PM",
        bestTime = "Morning hours",
        mapQuery = "Sindhudurg Fort Malvan"
      ),
      DestinationAttraction(
        id = "attr_tarkarli_beach",
        name = "Tarkarli Beach (Scuba Diving Hub)",
        category = "Beach",
        description = "Renowned for crystal-clear waters where seabed visibility extends up to 20 feet, vibrant coral gardens, certified scuba diving, parasailing, and dolphin watching.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Tarkarli (6 km from Malvan)",
        visitDuration = "3-4 hours",
        entryFee = "Free (Scuba package ₹1,200 - ₹2,000)",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Morning for best water clarity",
        mapQuery = "Tarkarli Beach Malvan"
      ),
      DestinationAttraction(
        id = "attr_devbagh_sangam",
        name = "Devbagh Sangam & Tsunami Island",
        category = "Nature",
        description = "A stunning sandspit where the Karli River meets the Arabian Sea, featuring boat rides through mangrove backwaters to Tsunami Island for high-speed water sports.",
        imageUrl = "https://images.unsplash.com/photo-1519046904884-53103b34b206?w=600",
        locationLabel = "Devbagh Village",
        visitDuration = "3 hours",
        entryFee = "Boat trip ₹400 - ₹800",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Late morning to afternoon",
        mapQuery = "Devbagh Sangam Malvan"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Sindhudurg Fort & Cultural Malvan",
        theme = "Maratha Naval Legacy",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Malvan & Check In", "Check in at beachfront cottage in Tarkarli or Malvan.", "Check-in", "1 hour"),
          DestinationItineraryStop("09:00 AM", "Boat to Sindhudurg Fort", "Sail to the 48-acre sea fortress, see Shivaji Maharaj's footprint impression and sweet water wells.", "Fort", "3 hours"),
          DestinationItineraryStop("01:00 PM", "Authentic Malvani Lunch", "Famous Malvani Surmai Thali with Solkadhi and Kombdi Vade.", "Food", "1.5 hours", "At Hotel Chaitanya or Atithi Bamboo.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Rock Garden & Sunset", "Walk through beautifully landscaped gardens perched on rocky sea bluffs overlooking waves.", "Sunset", "2 hours"),
          DestinationItineraryStop("07:00 PM", "Local Seafood Market Stroll & Dinner", "Browse Malvan bazaar for cashew nuts, kokum syrup, and mango pulp.", "Market", "2 hours", isMeal = true)
        ),
        estimatedBudgetInr = 2400
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Scuba Diving & Devbagh Sangam",
        theme = "Underwater Corals & River Estuary",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Breakfast & Head to Tarkarli", "Light breakfast before water sports.", "Breakfast", "45 mins", isMeal = true),
          DestinationItineraryStop("08:30 AM", "Scuba Diving & Snorkeling", "Dive with PADI instructors into coral reefs with underwater photography and video.", "Adventure", "3 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch by the Backwaters", "Fresh crab curry and prawns fry with hot Kolam rice.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Devbagh Sangam & Tsunami Island Boat Safari", "Cruise where the Karli River meets the ocean, spot dolphins and try bumper tube rides.", "Boating", "3 hours"),
          DestinationItineraryStop("07:00 PM", "Beach Bonfire & Malvani Dinner", "Enjoy Ukadiche Modak and spicy fish fry by the sea.", "Dinner", "2 hours", isMeal = true)
        ),
        estimatedBudgetInr = 3200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Tarkarli Beach Resort", "Resort", "Tarkarli Shore", "₹3,500 - ₹6,500 / night", listOf("AC", "Houseboats", "Direct Beach Access", "Restaurant")),
      DestinationStayRecommendation("Devbagh Riverfront Wooden Cottages", "Eco-Resort", "Devbagh Backwaters", "₹2,800 - ₹4,800 / night", listOf("River View", "Boat Transfers", "Fresh Catch Meals", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Malvani Kombdi Vade", "Signature spicy Malvani chicken curry served with deep-fried multigrain puris and onions.", false, true, "Hotel Chaitanya & Atithi Bamboo", "₹260 - ₹380"),
      DestinationFoodItem("Mori Masala (Baby Shark) & Crab Sukka", "Fiery coastal specialty cooked with roasted coconut-onion paste and Malvani masala.", false, true, "Malvan seafood restaurants", "₹300 - ₹480"),
      DestinationFoodItem("Solkadhi", "Thick pink digestive drink made with fresh coconut milk, kokum, and green chilies.", true, true, "Accompanies every local meal", "₹35 - ₹50")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 490 km from Pune via Kolhapur - Radhanagari - Phonda - Kankavli - Kasal - Malvan. Approx. 520 km from Mumbai via NH66.",
      byBus = "Direct MSRTC and private luxury sleeper buses operate from Mumbai and Pune to Malvan.",
      byTrain = "Nearest railway station is Kudal (approx. 30 km) or Kankavli (approx. 45 km) on Konkan Railway.",
      byAir = "Sindhudurg Chipi Airport (approx. 20 km) has direct regional flights. Goa Mopa Airport is approx. 85 km."
    ),
    safetyTips = listOf(
      "Engage only certified diving instructors with valid safety equipment at Tarkarli.",
      "Wear life jackets on all boat trips to Sindhudurg Fort and Tsunami Island."
    )
  )

  val shrivardhan = Destination(
    id = "dest_shrivardhan",
    name = "Shrivardhan (Raigad)",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Birthplace of the Peshwas, Black Sand Beaches & Betel Groves",
    description = "A historic town steeped in Maratha heritage as the birthplace of the Peshwas (Balaji Vishwanath). Famed for its pristine, gentle black-sand beach promenade, ancient Somjai Temple, betel nut plantations, and closeness to Harihareshwar.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Shrivardhan Beach Promenade", "Peshwa Smarak (Memorial)", "Shri Somjai Temple", "Jeevaneshwar Temple", "Kondvil Beach", "Harihareshwar (20 km south)"),
    sampleBudgetPerDay = 1750,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3500,
    rating = 4.7f,
    highlights = listOf("Birthplace of the Peshwas", "Beach Promenade", "Betel Nut Groves", "Ancient Temples", "Gentle Waves"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_shrivardhan_beach",
        name = "Shrivardhan Beach & Promenade",
        category = "Beach",
        description = "A beautifully paved seafront promenade with seating, lighting, and safe shallow waters ideal for sunset strolls and swimming.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Shrivardhan Coast",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning & Evening",
        mapQuery = "Shrivardhan Beach Raigad"
      ),
      DestinationAttraction(
        id = "attr_peshwa_smarak",
        name = "Peshwa Memorial (Balaji Vishwanath Smarak)",
        category = "Heritage",
        description = "A historic memorial honoring Balaji Vishwanath, the first Peshwa of the Maratha Empire born in Shrivardhan.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Shrivardhan Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Peshwa Smarak Shrivardhan"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Peshwa History & Sunset Promenade",
        theme = "Heritage & Shores",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Shrivardhan & Check In", "Check in at a pleasant coastal guesthouse.", "Check-in", "1 hour"),
          DestinationItineraryStop("09:30 AM", "Visit Peshwa Smarak & Somjai Temple", "Discover the Maratha roots and ancient wooden shrines.", "Heritage", "2 hours"),
          DestinationItineraryStop("01:00 PM", "Konkani Seafood Lunch", "Fried fish thali with hot solkadhi.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("04:30 PM", "Sunset at Shrivardhan Beach Promenade", "Stroll along the paved promenade, enjoy coconut water and sea views.", "Sunset", "2.5 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Savli Beach Resort", "Comfort", "Shrivardhan Shore", "₹2,000 - ₹3,500 / night", listOf("AC", "Sea View", "Home Food", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Surmai Thali & Ghavane", "Fresh fish fry and soft rice crepes with spicy chutney.", false, true, "Local Khanawals", "₹200 - ₹320")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 160 km from Pune via Tamhini Ghat - Mangaon - Mhasla - Shrivardhan. Approx. 185 km from Mumbai via NH66.",
      byBus = "Direct state transport buses run from Mumbai Central, Borivali, and Pune Swargate.",
      byTrain = "Nearest railway station is Mangaon (approx. 45 km).",
      byAir = "CSMIA Mumbai or Pune Airport (both approx. 180 km)."
    ),
    safetyTips = listOf("Keep the promenade and beach clean. Do not discard plastic waste.")
  )

  val pune = Destination(
    id = "dest_pune",
    name = "Pune",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Cultural Capital of Maharashtra & Oxford of the East",
    description = "The vibrant intellectual and cultural capital of Maharashtra. Rich with Maratha history at Shaniwar Wada and Sinhagad Fort, sacred devotion at Dagdusheth Halwai Ganpati, scenic hill trails like Vetal Tekdi, and world-famous Puneri Misal and Bakarwadi.",
    bestTimeToVisit = "July to February (Pleasant monsoon and winter weather)",
    imageUrl = "https://images.unsplash.com/photo-1570168007204-dfb528c6958f?w=800",
    attractions = listOf("Shaniwar Wada", "Sinhagad Fort", "Aga Khan Palace", "Dagdusheth Halwai Ganpati", "Vetal Tekdi", "FC Road & JM Road", "Raja Dinkar Kelkar Museum"),
    sampleBudgetPerDay = 2500,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 5000,
    rating = 4.8f,
    highlights = listOf("Maratha Empire Capital", "Historic Hill Forts", "Spiritual Landmarks", "World-Famous Misal", "Thriving Student & Tech Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_shaniwar_wada",
        name = "Shaniwar Wada",
        category = "Fort",
        description = "The 18th-century seat of the Peshwa rulers of the Maratha Empire, featuring massive teakwood gates (Delhi Darwaza) and stone foundations.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Shaniwar Peth, Pune",
        visitDuration = "1.5 hours",
        entryFee = "₹25",
        openingHours = "09:30 AM - 05:30 PM",
        bestTime = "Morning hours",
        mapQuery = "Shaniwar Wada Pune"
      ),
      DestinationAttraction(
        id = "attr_sinhagad_fort",
        name = "Sinhagad Fort (Lion's Fort)",
        category = "Fort",
        description = "Historic hill fortress perched on a Sahyadri cliff 30 km from Pune, famous for the bravery of Tanaji Malusare, cloudy monsoon vistas, and hot Pithla Bhakri.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Sinhagad Ghat, Pune",
        visitDuration = "3 hours",
        entryFee = "₹50 (Vehicle entry)",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning / Monsoon",
        mapQuery = "Sinhagad Fort Pune"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Peshwa Heritage & Iconic Food",
        theme = "Culture & History",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast - Puneri Misal", "Spicy Katakirr or Bedekar Misal with pav and chai.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Visit Shaniwar Wada & Dagdusheth Temple", "Explore the historic Peshwa palace grounds and seek blessings at the renowned Ganpati temple.", "Heritage", "2.5 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch - Maharashtrian Thali", "Authentic thali at Sukanta or Shabree.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Aga Khan Palace & Gandhi Memorial", "Italian arches and spacious lawns where Mahatma Gandhi was interned in 1942.", "Heritage", "2 hours"),
          DestinationItineraryStop("06:30 PM", "FC Road Evening Stroll & Bakarwadi", "Shop on Fergusson College Road and buy famous Chitale Bandhu Bakarwadi.", "Shopping", "2 hours")
        ),
        estimatedBudgetInr = 2000
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Conrad Pune", "Luxury", "Mangaldas Road", "₹9,000 - ₹15,000 / night", listOf("Pool", "Spa", "Dining", "AC")),
      DestinationStayRecommendation("The Pride Hotel Pune", "Comfort", "Shivajinagar", "₹3,500 - ₹5,500 / night", listOf("AC", "Metro Proximity", "Restaurant"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Puneri Misal Pav", "Fiery sprouted lentil curry topped with farsan, onions, lemon, and served with buttered pav.", true, true, "Katakirr, Bedekar, Vaidya Upahar", "₹90 - ₹140"),
      DestinationFoodItem("Chitale Bandhu Bakarwadi", "Crispy spiced pinwheel rolls filled with sweet, tangy, and spicy masala.", true, true, "Chitale Bandhu Mithaiwale", "₹120 - ₹240")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "150 km from Mumbai via Mumbai-Pune Expressway (2.5-3 hrs). Connected by NH48 and NH65.",
      byBus = "Extensive MSRTC and private sleeper services from Swargate, Wakad, and Shivajinagar.",
      byTrain = "Pune Junction is a major railway terminal with high-speed Vande Bharat and express connections across India.",
      byAir = "Pune International Airport (PNQ) in Lohegaon connects to all major Indian cities and international hubs."
    ),
    safetyTips = listOf("Traffic can be dense during peak office hours (09:00 - 11:00 AM & 06:00 - 08:30 PM); utilize the Pune Metro for fast transit.")
  )

  val mumbai = Destination(
    id = "dest_mumbai",
    name = "Mumbai",
    state = "Maharashtra",
    district = "Mumbai",
    tagline = "City of Dreams, Victorian Heritage & Arabian Sea Coastline",
    description = "India's financial and entertainment powerhouse. Home to iconic landmarks like Gateway of India, Marine Drive (Queen's Necklace), UNESCO Victorian Gothic architecture at CSMT, Bollywood studios, bustling street markets, and diverse coastal street foods.",
    bestTimeToVisit = "November to February (Cool and pleasant)",
    imageUrl = "https://images.unsplash.com/photo-1570168007204-dfb528c6958f?w=800",
    attractions = listOf("Gateway of India", "Marine Drive", "Elephanta Caves", "CSMT Heritage Building", "Juhu Beach", "Bandra Fort & Bandstand", "Colaba Causeway"),
    sampleBudgetPerDay = 3500,
    category = "Heritage",
    duration = "3D/2N",
    estimatedPrice = 10500,
    rating = 4.9f,
    highlights = listOf("Gateway of India", "Marine Drive Queen's Necklace", "Elephanta UNESCO Caves", "Street Food Capitals", "Fast-Paced Urban Spirit"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_gateway_india",
        name = "Gateway of India & Colaba",
        category = "Heritage",
        description = "An imposing 26-meter basalt arch built in 1924 overlooking the Mumbai harbour, flanked by the historic Taj Mahal Palace hotel.",
        imageUrl = "https://images.unsplash.com/photo-1570168007204-dfb528c6958f?w=600",
        locationLabel = "Colaba, Mumbai",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Early Morning & Evening",
        mapQuery = "Gateway of India Mumbai"
      ),
      DestinationAttraction(
        id = "attr_marine_drive",
        name = "Marine Drive (Queen's Necklace)",
        category = "Viewpoint",
        description = "A 3.6 km long picturesque C-shaped boulevard along the coast of the Arabian Sea, illuminated by streetlights forming a sparkling necklace at night.",
        imageUrl = "https://images.unsplash.com/photo-1566552881560-0be86c53e14f?w=600",
        locationLabel = "South Mumbai",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset and late night breeze",
        mapQuery = "Marine Drive Mumbai"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "South Mumbai Heritage & Sunset Promenade",
        theme = "Colonial Grandeur",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast at Iconic Irani Cafe", "Bun Maska, Chai, and Keema Pav at Kyani & Co.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Gateway of India & Ferry to Elephanta", "Board boat to ancient 6th-century rock-cut Shiva sculptures on Elephanta Island.", "Heritage", "4 hours"),
          DestinationItineraryStop("02:00 PM", "Lunch - Seafood / Mumbai Street Food", "Famous butter garlic crab at Mahesh Lunch Home or street stalls.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("04:30 PM", "CSMT Heritage Tour & Fort District", "Admire Victorian Gothic gargoyles and stained glass at CSMT.", "Architecture", "1.5 hours"),
          DestinationItineraryStop("06:30 PM", "Sunset & Evening Breeze at Marine Drive", "Sit on the promenade wall and watch the Queen's Necklace light up.", "Sunset", "2 hours")
        ),
        estimatedBudgetInr = 3000
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("The Taj Mahal Palace", "Luxury Heritage", "Colaba Shore", "₹18,000 - ₹35,000 / night", listOf("Harbour View", "Iconic Luxury", "Pool", "Fine Dining")),
      DestinationStayRecommendation("Residency Hotel Fort", "Comfort", "Fort / CSMT", "₹4,000 - ₹6,500 / night", listOf("AC", "Central Location", "WiFi", "Breakfast"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Mumbai Vada Pav & Pav Bhaji", "The definitive heartbeat of Mumbai street food—spicy potato fritter in pav and rich butter-topped pav bhaji.", true, true, "Sardar Pav Bhaji, Anand Stall", "₹20 - ₹180"),
      DestinationFoodItem("Bombil Fry & Koli Seafood", "Crisp semolina-coated Bombay duck fish fry.", false, true, "Gajalee, Mahesh Lunch Home", "₹280 - ₹450")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Eastern Freeway, Western Express Highway, and Mumbai-Pune Expressway.",
      byBus = "BEST city buses and intercity coaches from all major cities across India.",
      byTrain = "Major terminals: CSMT, Mumbai Central, Dadar, Bandra Terminus, LTT.",
      byAir = "Chhatrapati Shivaji Maharaj International Airport (BOM) with world-class Terminal 2."
    ),
    safetyTips = listOf("Beware of pickpockets on crowded local trains and keep belongings secure during rush hour.")
  )

  val csambhajinagar = Destination(
    id = "dest_csambhajinagar",
    name = "Chhatrapati Sambhajinagar",
    state = "Maharashtra",
    district = "Chhatrapati Sambhajinagar",
    tagline = "Gates of History, Ellora & Ajanta UNESCO World Heritage",
    description = "The premier historical tourism hub of Maharashtra. Gateway to the world-renowned UNESCO World Heritage rock-cut caves of Ellora and Ajanta, the colossal Kailasa Temple, Bibi Ka Maqbara, Daulatabad Fort, and exquisite handwoven Himroo and Paithani textiles.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=800",
    attractions = listOf("Ellora Caves (Kailasa Temple)", "Ajanta Caves", "Bibi Ka Maqbara", "Daulatabad Fort", "Grishneshwar Jyotirlinga", "Panchakki", "Himroo Weaving Center"),
    sampleBudgetPerDay = 2400,
    category = "Heritage",
    duration = "3D/2N",
    estimatedPrice = 7200,
    rating = 4.9f,
    highlights = listOf("UNESCO World Heritage Ellora & Ajanta", "Monolithic Kailasa Temple", "Daulatabad Fort Fortress", "Bibi Ka Maqbara (Mini Taj)", "Paithani & Himroo Silks"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_ellora_caves",
        name = "Ellora Caves & Kailasa Temple (Cave 16)",
        category = "Heritage",
        description = "A UNESCO World Heritage marvel featuring 34 rock-cut temples, headlined by the colossal monolithic Kailasa temple carved top-down from a single basalt cliff.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Ellora (30 km from city center)",
        visitDuration = "4 hours",
        entryFee = "₹40 (Indian) / ₹600 (Foreign)",
        openingHours = "06:00 AM - 06:00 PM (Closed Tuesdays)",
        bestTime = "Early Morning",
        mapQuery = "Ellora Caves Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_bibi_ka_maqbara",
        name = "Bibi Ka Maqbara (Taj of the Deccan)",
        category = "Heritage",
        description = "A stunning marble mausoleum built in 1668 by Prince Azam Shah in memory of his mother Dilras Banu Begum, reflecting classic Mughal symmetrical gardens.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "City Center, CSN",
        visitDuration = "1.5 hours",
        entryFee = "₹25",
        openingHours = "06:00 AM - 10:00 PM",
        bestTime = "Sunset and illuminated night view",
        mapQuery = "Bibi Ka Maqbara Chhatrapati Sambhajinagar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Ellora Caves, Kailasa & Daulatabad Fort",
        theme = "Monolithic Wonders",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Depart for Ellora Caves", "Drive to Ellora (Cave 16 Kailasa Temple).", "Heritage", "3.5 hours"),
          DestinationItineraryStop("12:30 PM", "Visit Grishneshwar Jyotirlinga", "One of the 12 sacred Jyotirlinga temples of Lord Shiva.", "Temple", "1 hour"),
          DestinationItineraryStop("01:30 PM", "Lunch - Naan Qalia or Maharashtrian Thali", "Relish authentic Naan Qalia or local vegetarian thali.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Daulatabad Fort (Devagiri)", "Climb the impregnable medieval citadel, dark labyrinth (Andhari), and moat.", "Fort", "2.5 hours"),
          DestinationItineraryStop("06:00 PM", "Bibi Ka Maqbara at Sunset", "Admire the marble dome and reflection pools during twilight.", "Heritage", "1.5 hours")
        ),
        estimatedBudgetInr = 2200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Welcomhotel by ITC Hotels Rama International", "Luxury", "Chikalthana", "₹6,000 - ₹11,000 / night", listOf("AC", "Pool", "Fine Dining", "WiFi")),
      DestinationStayRecommendation("Hotel Green Olive", "Comfort", "CIDCO", "₹2,400 - ₹3,800 / night", listOf("AC", "Restaurant", "Travel Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Naan Qalia", "Heritage slow-cooked mutton stew infused with saffron and spices, served with pillowy oven-baked tandoor naan.", false, true, "City Muslim Old Town eateries", "₹180 - ₹280")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Samruddhi Mahamarg (Mumbai-Nagpur Expressway), Pune-Aurangabad Highway, and NH52.",
      byBus = "Central Bus Stand connects to Pune, Mumbai, Nashik, and Nagpur.",
      byTrain = "Chhatrapati Sambhajinagar Station (AWB) connects to Mumbai, Delhi, Hyderabad, and Pune.",
      byAir = "Chhatrapati Sambhajinagar Airport (IXU) operates daily flights to Mumbai, Delhi, and Bangalore."
    ),
    safetyTips = listOf("Wear comfortable walking shoes with good grip for climbing Ellora Caves and Daulatabad Fort.")
  )

  val kolhapur = Destination(
    id = "dest_kolhapur",
    name = "Kolhapur",
    state = "Maharashtra",
    district = "Kolhapur",
    tagline = "Shri Ambabai Temple, Royal Palaces & Tambda-Pandhra Rassa",
    description = "A historic royal city on the banks of the Panchganga River. Revered for the ancient Shri Mahalakshmi (Ambabai) Temple, the hilltop Panhala Fort, New Palace Chhatrapati Shahu Maharaj Museum, legendary Kolhapuri Chappals, and world-famous fiery Tambda & Pandhra Rassa mutton broth.",
    bestTimeToVisit = "September to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Mahalakshmi (Ambabai) Temple", "Panhala Fort", "New Palace (Shahu Maharaj Museum)", "Rankala Lake", "Bhavani Mandap", "Jyotiba Temple", "Kolhapuri Chappal Bazaar"),
    sampleBudgetPerDay = 2000,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.9f,
    highlights = listOf("Shri Mahalakshmi Ambabai Temple", "Panhala Hilltop Fort", "New Palace Royal Museum", "Tambda & Pandhra Rassa", "Handcrafted Kolhapuri Chappals"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_mahalakshmi_temple",
        name = "Shri Mahalakshmi (Ambabai) Temple",
        category = "Temple",
        description = "One of the 51 sacred Shakti Peethas dating back to the 7th-century Chalukyan era, known for the Kiranotsav where sun rays directly kiss the deity's idol.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Kolhapur City Center",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 10:00 PM",
        bestTime = "Early Morning Pooja",
        mapQuery = "Mahalakshmi Temple Kolhapur"
      ),
      DestinationAttraction(
        id = "attr_panhala_fort",
        name = "Panhala Fort",
        category = "Fort",
        description = "Historic hill fort associated with Chhatrapati Shivaji Maharaj, famous for the battle of Pavan Khind, Sajja Kothi, Ambarkhana granary, and cool breezes.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Panhala (20 km from Kolhapur)",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:30 PM",
        bestTime = "Morning / Late Afternoon",
        mapQuery = "Panhala Fort Kolhapur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Ambabai Darshan, Royal Museum & Rassa Feast",
        theme = "Royal Heritage & Gastronomy",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast - Kolhapuri Misal", "Spicy Kolhapuri Misal at Phadtare or Bawada Misal.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Darshan at Mahalakshmi Ambabai Temple", "Seek blessings at the holy Shakti Peetha.", "Temple", "2 hours"),
          DestinationItineraryStop("12:00 PM", "New Palace & Chhatrapati Shahu Museum", "Explore Indo-Saracenic royal palace with vintage weapons, artifacts, and stuffed wildlife.", "Heritage", "2 hours"),
          DestinationItineraryStop("02:00 PM", "Lunch - Iconic Tambda & Pandhra Rassa", "Savor mutton sukhha served with red spicy rassa and soothing white coconut-stock broth.", "Food", "1.5 hours", "At Hotel Opal, Dehati, or Padma.", isMeal = true),
          DestinationItineraryStop("04:30 PM", "Rankala Lake & Kolhapuri Chappal Shopping", "Stroll by Rankala lake and buy authentic handcrafted leather Kolhapuri chappals.", "Shopping", "2.5 hours")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Sayaji Hotel Kolhapur", "Luxury", "Old Pune-Bangalore Highway", "₹4,800 - ₹8,500 / night", listOf("AC", "Pool", "Roof-top Dining", "Spa")),
      DestinationStayRecommendation("Hotel Opal Kolhapur", "Heritage Comfort", "Pune-Bangalore Road", "₹2,200 - ₹3,600 / night", listOf("Renowned Dining", "AC", "WiFi", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Tambda & Pandhra Rassa Thali", "Spicy red mutton broth (Tambda) paired with soothing aromatic white coconut broth (Pandhra), mutton sukha, and bhakri.", false, true, "Hotel Opal, Dehati, Padma Guest House", "₹280 - ₹450"),
      DestinationFoodItem("Kolhapuri Misal", "Spiced sprouted matki topped with farsan, spicy sample gravy, chopped onions, and pav.", true, true, "Phadtare Misal, Bawada Misal", "₹80 - ₹120")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 235 km from Pune via NH48 (Pune-Bangalore Highway, 4-5 hrs). Approx. 380 km from Mumbai.",
      byBus = "Central Bus Stand (CBS) connects to Pune, Mumbai, Bangalore, Goa, and coastal Konkan.",
      byTrain = "Chhatrapati Shahu Maharaj Terminus (KOP) links with Mumbai, Pune, Delhi, and Tirupati.",
      byAir = "Kolhapur Airport (Ujlaiwadi) has daily flights to Mumbai, Bangalore, and Hyderabad."
    ),
    safetyTips = listOf("Kolhapuri cuisine can be fiery; ask for mild spice or enjoy Pandhra Rassa if sensitive to chillies.")
  )

  val solapur = Destination(
    id = "dest_solapur",
    name = "Solapur",
    state = "Maharashtra",
    district = "Solapur",
    tagline = "Siddheshwar Temple, Bhuikot Fort & Solapuri Chaddar Heritage",
    description = "Known for the sacred lake temple of Shri Siddheshwar, the water-moated Solapur Bhuikot Fort, the Great Indian Bustard Sanctuary at Nannaj, mouthwatering Shenga Chutney, and internationally acclaimed GI-tagged Solapuri Chaddars and terry towels.",
    bestTimeToVisit = "October to February",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Siddheshwar Temple & Lake", "Solapur Bhuikot Fort", "Great Indian Bustard Sanctuary", "Solapuri Chaddar Weaving Hubs", "Rupabhavani Temple", "Akkalkot Swami Samarth (38 km)"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.7f,
    highlights = listOf("Shri Siddheshwar Lake Temple", "Bhuikot Water-Moated Fort", "GI-Tagged Solapuri Chaddar", "Shenga Chutney & Jowar Bhakri", "Great Indian Bustard Sanctuary"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_siddheshwar_temple",
        name = "Siddheshwar Temple & Lake",
        category = "Temple",
        description = "An ancient temple dedicated to Lord Siddheshwar (an incarnation of Lord Shiva) surrounded by a peaceful lake in the heart of Solapur.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Siddheshwar Lake, Solapur",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning Pooja & Evening illuminated view",
        mapQuery = "Siddheshwar Temple Solapur"
      ),
      DestinationAttraction(
        id = "attr_solapur_fort",
        name = "Solapur Bhuikot Fort",
        category = "Fort",
        description = "A medieval ground fort constructed in the 14th century during the Bahmani dynasty, featuring double fortification walls and a surrounding defensive water moat.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Near Siddheshwar Lake",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning or late afternoon",
        mapQuery = "Solapur Fort Maharashtra"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Siddheshwar Temple & Bhuikot Fort",
        theme = "Temple & Fortress",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast - Solapuri Jowar Bhakri & Shenga Chutney", "Hot jowar roti with aromatic dry peanut chutney.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Darshan at Siddheshwar Temple", "Stroll through the temple pavilions on the lake.", "Temple", "1.5 hours"),
          DestinationItineraryStop("11:30 AM", "Explore Solapur Bhuikot Fort", "Walk along medieval bastions and gardens.", "Fort", "1.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Traditional Solapuri Thali", "Wholesome vegetarian or spicy mutton curry meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("04:00 PM", "Solapuri Chaddar & Handloom Shopping", "Visit authorized textile cooperatives for genuine jacquard chaddars and towels.", "Shopping", "2.5 hours")
        ),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Balaji Sarovar Premiere", "Luxury", "Hotgi Road", "₹4,200 - ₹7,000 / night", listOf("AC", "Pool", "Multi-cuisine", "WiFi")),
      DestinationStayRecommendation("Hotel City Park", "Comfort", "Railway Lines", "₹2,000 - ₹3,200 / night", listOf("AC", "Restaurant", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Solapuri Shenga Chutney & Jowar Bhakri", "Iconic coarsely ground roasted peanut and garlic chutney served with warm jowar rotis.", true, true, "Available across Solapur khanawals", "₹80 - ₹140")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 250 km from Pune via Pune-Solapur National Highway (NH65, 4 hrs).",
      byBus = "Central Bus Stand connects extensively to Pune, Mumbai, Hyderabad, and Bijapur.",
      byTrain = "Solapur Junction is a key railway division headquarters on Mumbai-Chennai line.",
      byAir = "Solapur Airport / Pune Airport (approx. 250 km) / Hyderabad Airport (approx. 300 km)."
    ),
    safetyTips = listOf("Afternoon sun can be intense; carry a hat, sunglasses, and stay hydrated.")
  )

  val beed = Destination(
    id = "dest_beed",
    name = "Beed",
    state = "Maharashtra",
    district = "Beed",
    tagline = "Ancient Kankaleshwar Temple, Waterfalls & Spiritual Heritage",
    description = "A historic cultural center in Marathwada known for the magnificent 12th-century Chalukyan Kankaleshwar Temple standing in the middle of a square lake, Parli Vaijnath (one of the 12 sacred Jyotirlingas), scenic monsoon waterfalls at Sautada and Kapildhar, and sweet Khawa Peda.",
    bestTimeToVisit = "August to February (Post-monsoon brings lush waterfalls and pleasant weather)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Kankaleshwar Temple (Water Temple)", "Parli Vaijnath Jyotirlinga", "Kapildhar Waterfall & Temple", "Sautada Waterfall", "Khandoba Temple", "Dharur Fort"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.7f,
    highlights = listOf("Water-Surrounded Kankaleshwar Temple", "Parli Vaijnath Jyotirlinga", "Sautada & Kapildhar Waterfalls", "Dharur Historic Fort", "Famous Beed Khawa Pedas"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_kankaleshwar",
        name = "Kankaleshwar Water Temple",
        category = "Temple",
        description = "A magnificent 12th-century Chalukya-style stone Shiva temple built on a high platform in the middle of a massive square water tank, surrounded by intricately carved statues.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Beed City Center",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning reflection on lake water",
        mapQuery = "Kankaleshwar Temple Beed"
      ),
      DestinationAttraction(
        id = "attr_parli_vaijnath",
        name = "Parli Vaijnath Jyotirlinga",
        category = "Temple",
        description = "One of the 12 sacred Jyotirlingas of Lord Shiva in India, located atop a small hill surrounded by stone ramparts and pilgrim courtyards.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Parli, Beed District",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning Pooja",
        mapQuery = "Parli Vaijnath Temple Beed"
      ),
      DestinationAttraction(
        id = "attr_sautada_waterfall",
        name = "Sautada Waterfall (Rameshwar)",
        category = "Nature",
        description = "A roaring monsoon waterfall tumbling into a deep gorge, home to an ancient Rameshwar Shiva temple nestled in lush vegetation.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Sautada, Patoda Taluka",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "August to November",
        mapQuery = "Sautada Waterfall Beed"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Kankaleshwar Temple & Heritage Forts",
        theme = "Ancient Chalukya Splendor",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Arrive in Beed", "Fresh hot poha, chai, and sampling famous Beed khawa peda.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Visit Kankaleshwar Temple", "Walk the stone causeway to the temple in the lake and admire sculptures.", "Temple", "2 hours"),
          DestinationItineraryStop("12:30 PM", "Lunch - Marathwada Thali", "Wholesome jowar bhakri with spicy brinjal curry and thecha.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Kapildhar Waterfall & Manmath Swami Shrine", "Scenic sacred waterfall and peaceful grove.", "Nature", "2 hours"),
          DestinationItineraryStop("05:30 PM", "Evening Stroll & Khawa Peda Shopping", "Pick up boxes of freshly prepared sweet Khawa peda.", "Shopping", "1.5 hours")
        ),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Sagar Executive Beed", "Comfort", "Jalna Road", "₹1,800 - ₹3,000 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel Anusaya Parli", "Pilgrim Hotel", "Near Parli Station", "₹1,200 - ₹2,200 / night", listOf("Temple Proximity", "Hot Water", "Pure Veg Dining"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Beed Khawa Peda", "Rich traditional milk fudge peda made from unadulterated reduced milk solids (khawa).", true, true, "Local sweet shops near Subhash Road", "₹140 - ₹260 / box")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 250 km from Pune via Ahmednagar - Jamkhed - Beed. Approx. 120 km from Chhatrapati Sambhajinagar.",
      byBus = "MSRTC buses connect Beed Central Bus Stand with Pune, Sambhajinagar, Jalna, and Latur.",
      byTrain = "Nearest railway stations are Parli Vaijnath (in district) and Jalna (approx. 90 km).",
      byAir = "Chhatrapati Sambhajinagar Airport (IXU, approx. 120 km) or Pune Airport (approx. 250 km)."
    ),
    safetyTips = listOf("Be cautious near slippery cliff edges at Sautada and Kapildhar waterfalls during monsoon.")
  )

  // Preserved original destinations for complete backward compatibility
  val goa = Destination(
    id = "dest_goa",
    name = "Goa",
    state = "Goa",
    tagline = "Sun, Sand & Vibrant Nightlife",
    description = "Famous for pristine beaches, Portuguese heritage architecture, water sports, and beach shacks.",
    bestTimeToVisit = "November to February",
    imageUrl = "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800",
    attractions = listOf("Calangute Beach", "Baga Beach", "Dudhsagar Waterfalls", "Fort Aguada"),
    sampleBudgetPerDay = 3000,
    category = "Beach",
    duration = "3D/2N",
    estimatedPrice = 6000
  )

  val gokarna = Destination(
    id = "dest_gokarna",
    name = "Gokarna",
    state = "Karnataka",
    tagline = "Peaceful Coastal Haven & Sacred Temples",
    description = "A serene temple town on the Arabian Sea famous for Om Beach, Kudle Beach, and cliff trekking.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Om Beach", "Kudle Beach", "Mahabaleshwar Temple", "Half Moon Beach"),
    sampleBudgetPerDay = 2200,
    category = "Beach",
    duration = "2D/2N",
    estimatedPrice = 4500
  )

  val hampi = Destination(
    id = "dest_hampi",
    name = "Hampi",
    state = "Karnataka",
    tagline = "UNESCO World Heritage Ruins & Boulders",
    description = "The magnificent capital of the historic Vijayanagara Empire surrounded by boulder-strewn hills and the Tungabhadra River.",
    bestTimeToVisit = "October to February",
    imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=800",
    attractions = listOf("Virupaksha Temple", "Vijaya Vittala Temple", "Lotus Mahal", "Matanga Hill"),
    sampleBudgetPerDay = 2500,
    category = "Heritage",
    duration = "3D/2N",
    estimatedPrice = 7200
  )

  val kashmir = Destination(
    id = "dest_kashmir",
    name = "Kashmir",
    state = "Jammu & Kashmir",
    tagline = "Paradise on Earth & Alpine Valleys",
    description = "Breathtaking snow peaks, shikara rides on Dal Lake, Gulmarg meadows, and Mughal gardens.",
    bestTimeToVisit = "March to October",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Dal Lake", "Gulmarg Gondola", "Pahalgam Valley", "Sonamarg"),
    sampleBudgetPerDay = 4500,
    category = "Nature",
    duration = "4D/5D",
    estimatedPrice = 14500
  )

  val manali = Destination(
    id = "dest_manali",
    name = "Manali",
    state = "Himachal Pradesh",
    tagline = "Snow-capped Peaks & Adventure Valley",
    description = "A Himalayan paradise for trekkers, skiers, and nature lovers nestled in the Beas Valley.",
    bestTimeToVisit = "October to June",
    imageUrl = "https://images.unsplash.com/photo-1626621341517-bbf3d9990a23?w=800",
    attractions = listOf("Solang Valley", "Rohtang Pass", "Old Manali", "Hadimba Temple"),
    sampleBudgetPerDay = 3000,
    category = "Hills",
    duration = "4D/3N",
    estimatedPrice = 8500
  )

  val udaipur = Destination(
    id = "dest_udaipur",
    name = "Udaipur",
    state = "Rajasthan",
    tagline = "City of Lakes & Royal Palaces",
    description = "A romantic heritage city set around tranquil lakes with majestic palaces and havelis.",
    bestTimeToVisit = "September to March",
    imageUrl = "https://images.unsplash.com/photo-1615836245347-f54d35508a8b?w=800",
    attractions = listOf("City Palace", "Lake Pichola", "Jag Mandir", "Fateh Sagar"),
    sampleBudgetPerDay = 3500,
    category = "Heritage",
    duration = "3D/2N",
    estimatedPrice = 9000
  )

  val allCuratedDestinations: List<Destination> = (listOf(
    guhagar,
    dapoli,
    devgad,
    ratnagiri,
    vengurla,
    murud,
    diveagar,
    alibag,
    harihareshwar,
    malvan,
    shrivardhan,
    pune,
    mumbai,
    csambhajinagar,
    kolhapur,
    solapur,
    beed
  ) + CuratedMaharashtraDestinations.newMaharashtraDestinations + CuratedMaharashtraBatch6.allBatch6Destinations + CuratedMaharashtraBatch7.allBatch7Destinations + CuratedMaharashtraBatch8.allBatch8Destinations + CuratedMaharashtraBatch9.allBatch9Destinations + CuratedMaharashtraBatch10.allBatch10Destinations + listOf(
    goa,
    gokarna,
    hampi,
    kashmir,
    manali,
    udaipur
  ))
}
