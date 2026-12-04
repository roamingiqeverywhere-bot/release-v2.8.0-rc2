package com.example.data

/**
 * Curated destination guides for Batch 9 of Maharashtra destinations (78 to 90):
 * Dharashiv (Osmanabad), Hingoli, Washim, Buldhana, Yavatmal, Wardha, Bhandara, Gondia,
 * Gadchiroli, Chandrapur, Bhusawal, Nandurbar, and Toranmal.
 */
object CuratedMaharashtraBatch9 {

  val dharashiv = Destination(
    id = "dest_dharashiv_heritage",
    name = "Dharashiv (Osmanabad)",
    state = "Maharashtra",
    district = "Dharashiv",
    tagline = "Ancient Rock-Cut Caves & Maratha Heritage",
    description = "Renowned for the rock-cut Dharashiv Caves dating back to the 6th-7th century AD, Naldurg Fort with its unique water pavilion (Dahihanda), and sacred temples.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Dharashiv Caves", "Naldurg Fort", "Tulja Bhavani Temple (Tuljapur)", "Paranda Fort", "Yogeshwari Temple", "Ghatshil Temple", "Marathwada University Centre", "District Museum"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.8f,
    highlights = listOf("Ancient Rock-Cut Architecture", "Historic Hill Forts", "Spiritual Landmarks"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_dharashiv_caves",
        name = "Dharashiv Caves",
        category = "Heritage",
        description = "A group of 7 rock-cut Buddhist and Jain caves excavated into the Balaghat hills, showcasing ancient monolithic pillars and sculpture work.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Balaghat Hills, Dharashiv",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Dharashiv Caves Osmanabad"
      ),
      DestinationAttraction(
        id = "attr_naldurg_fort",
        name = "Naldurg Fort",
        category = "Fort",
        description = "One of the largest land forts in Maharashtra featuring double fortifications, the magnificent Boti Bohl waterfall inside, and the hanging water pavilion.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Naldurg (45 km from Dharashiv)",
        visitDuration = "3 hours",
        entryFee = "₹20",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Monsoon & Winter",
        mapQuery = "Naldurg Fort Dharashiv"
      ),
      DestinationAttraction(
        id = "attr_tuljapur",
        name = "Tulja Bhavani Temple",
        category = "Temple",
        description = "A revered Shakta Pitha temple dedicated to Goddess Bhavani, patron deity of Chhatrapati Shivaji Maharaj.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Tuljapur (20 km from Dharashiv)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Early Morning",
        mapQuery = "Tulja Bhavani Temple Tuljapur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Dharashiv Caves & Tuljapur",
        theme = "Rock-Cut Heritage & Devotion",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Arrive", "Local poha and tea.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Explore Dharashiv Caves", "Tour ancient rock-cut cave shrines.", "Heritage", "2 hours"),
          DestinationItineraryStop("12:30 PM", "Lunch", "Traditional Marathwada Thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Tulja Bhavani Temple Visit", "Seek blessings at the sacred hill temple.", "Temple", "2.5 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Tulip Dharashiv", "Comfort", "Main Road", "₹1,800 - ₹3,000 / night", listOf("AC", "Restaurant", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Jowar Bhakri & Pithla", "Nutritious sorghum flatbread served with spiced gram flour curry.", true, true, "Local eateries", "₹100 - ₹180")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Well connected via Solapur-Aurangabad Highway NH 52.",
      byBus = "MSRTC buses available from Pune, Solapur, and Chhatrapati Sambhajinagar.",
      byTrain = "Dharashiv Railway Station (DHSV) connects to major regional routes.",
      byAir = "Solapur Airport (approx. 80 km) or Pune Airport (approx. 270 km)."
    )
  )

  val hingoli = Destination(
    id = "dest_hingoli_temples",
    name = "Hingoli",
    state = "Maharashtra",
    district = "Hingoli",
    tagline = "Aundha Nagnath Jyotirlinga & Marathwada Heritage",
    description = "Home to the revered Aundha Nagnath Temple, considered the 8th Jyotirlinga of Lord Shiva, featuring stunning Hemadpanthi stone architecture.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Aundha Nagnath Temple", "Sant Namdev Maharaj Sansthan", "Mallinath Digambar Jain Temple", "Khatkeshwar Temple", "Yeldari Dam", "Siddheshwar Dam"),
    sampleBudgetPerDay = 1500,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3000,
    rating = 4.8f,
    highlights = listOf("Jyotirlinga Temple", "Hemadpanthi Architecture", "Scenic Dams"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_aundha_nagnath",
        name = "Aundha Nagnath Temple",
        category = "Temple",
        description = "An ancient 13th-century Shiva temple built in Hemadpanthi style with intricate exterior carvings and subterranean sanctum.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Aundha, Hingoli District",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Morning",
        mapQuery = "Aundha Nagnath Temple Hingoli"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Aundha Nagnath Pilgrimage",
        theme = "Spiritual Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrival & Breakfast", "Local breakfast.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Aundha Nagnath Temple", "Darshan and architectural tour.", "Temple", "2.5 hours")
        ),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(DestinationStayRecommendation("Hingoli Pilgrim Lodge", "Budget", "Near Temple", "₹1,000 - ₹2,000 / night", listOf("Clean Rooms")))
  )

  val washim = Destination(
    id = "dest_washim_spiritual",
    name = "Washim",
    state = "Maharashtra",
    district = "Washim",
    tagline = "Vatsagulma Heritage & Padma Teerth",
    description = "An ancient holy town mentioned in ancient texts as Vatsagulma, featuring Padma Teerth, Balaji Temple, and serene lakes.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Padma Teerth Tank", "Balaji Mandir Washim", "Antariksh Parshvanath Jain Temple", "Narsimha Temple", "Deori Dam"),
    sampleBudgetPerDay = 1500,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3000,
    rating = 4.7f,
    highlights = listOf("Vatsagulma History", "Sacred Teerth", "Jain Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_padma_teerth",
        name = "Padma Teerth Tank",
        category = "Temple",
        description = "A historic sacred water tank in central Washim surrounded by temple shrines and pilgrim walkways.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Washim Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning",
        mapQuery = "Padma Teerth Washim"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Washim Exploration", theme = "Temples", stops = listOf(DestinationItineraryStop("09:00 AM", "Padma Teerth", "Visit tank & temples.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Washim Executive", "Comfort", "City Center", "₹1,500 - ₹2,500 / night", listOf("AC", "Restaurant")))
  )

  val buldhana = Destination(
    id = "dest_buldhana_lonar",
    name = "Buldhana (Lonar Crater)",
    state = "Maharashtra",
    district = "Buldhana",
    tagline = "Meteoric Lonar Crater & Ajanta Gateway",
    description = "Famed globally for the Lonar Meteorite Crater—a unique saline lake inside a basalt impact crater, surrounded by ancient temples and rich biodiversity.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=800",
    attractions = listOf("Lonar Crater Lake", "Daitya Sudan Temple", "Kamalja Devi Temple", "Gomukh Temple", "Buldhana Garden", "Sindkhed Raja (Jijabai Birthplace)"),
    sampleBudgetPerDay = 1800,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Meteorite Impact Crater", "Unique Saline Ecosystem", "Ancient Temples", "Jijabai Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_lonar_crater",
        name = "Lonar Crater Lake",
        category = "Nature",
        description = "A 50,000-year-old meteor impact crater holding a mesmerizing saline and alkaline lake teeming with unique microorganisms and birdlife.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Lonar, Buldhana District",
        visitDuration = "4 hours",
        entryFee = "Free (Eco-park entry nominal)",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Lonar Crater Lake Buldhana"
      ),
      DestinationAttraction(
        id = "attr_daitya_sudan",
        name = "Daitya Sudan Temple",
        category = "Temple",
        description = "A magnificent 12th-century Vishnu temple showcasing Chalukyan architecture and intricate erotic and mythological stone carvings.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Lonar Town",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Daylight",
        mapQuery = "Daitya Sudan Temple Lonar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Lonar Crater & Temples",
        theme = "Geological Wonder",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Lonar", "Local breakfast.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Lonar Crater Ring Trek", "Descend into the crater rim and explore shoreline flora and temples.", "Nature", "3.5 hours", "Wear sturdy trekking shoes.")
        ),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(DestinationStayRecommendation("MTDC Lonar Resort", "Government Resort", "Near Crater Rim", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "Crater Views")))
  )

  val yavatmal = Destination(
    id = "dest_yavatmal_wildlife",
    name = "Yavatmal",
    state = "Maharashtra",
    district = "Yavatmal",
    tagline = "Cotton City & Tipeshwar Wildlife Sanctuary",
    description = "A vibrant Vidarbha town renowned for cotton production, handlooms, and proximity to Tipeshwar Wildlife Sanctuary famed for leopards and sloth bears.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Tipeshwar Wildlife Sanctuary", "Chintamani Ganpati Temple", "Painganga Wildlife Sanctuary", "Datta Temple", "Kalamb Caves"),
    sampleBudgetPerDay = 1800,
    category = "Wildlife",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.8f,
    highlights = listOf("Wildlife Safaris", "Cotton Hub", "Sacred Shrines"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_tipeshwar",
        name = "Tipeshwar Wildlife Sanctuary",
        category = "Wildlife",
        description = "A dense forest sanctuary hosting tigers, leopards, hyenas, jackals, and over 200 bird species.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Patarkarkhed, Yavatmal",
        visitDuration = "4 hours",
        entryFee = "₹300 - ₹1000",
        openingHours = "06:00 AM - 10:00 PM & 03:00 PM - 06:00 PM",
        bestTime = "Early Morning Safari",
        mapQuery = "Tipeshwar Wildlife Sanctuary Yavatmal"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Tipeshwar Jungle Safari", theme = "Wildlife", stops = listOf(DestinationItineraryStop("06:30 AM", "Morning Jungle Safari", "Spot wildlife in Tipeshwar.", "Wildlife", "4 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Yavatmal Executive", "Comfort", "City Center", "₹1,800 - ₹3,200 / night", listOf("AC", "Restaurant")))
  )

  val wardha = Destination(
    id = "dest_wardha_sevagram",
    name = "Wardha",
    state = "Maharashtra",
    district = "Wardha",
    tagline = "Sevagram Ashram & Gandhian Heritage",
    description = "The historic center of Mahatma Gandhi's freedom movement, featuring Sevagram Ashram, Gitai Mandir, and Vishwa Shanti Stupa.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=800",
    attractions = listOf("Sevagram Ashram", "Vishwa Shanti Stupa (Peace Pagoda)", "Gitai Mandir", "Paunar Ashram (Vinoba Bhave)", "Bapu Kuti", "Magan Sangrahalaya"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.9f,
    highlights = listOf("Gandhian History", "Peace Pagoda", "Spiritual Ashrams"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_sevagram",
        name = "Sevagram Ashram",
        category = "Heritage",
        description = "Mahatma Gandhi's residential ashram preserving his simple hut (Bapu Kuti), community prayer grounds, and khadi workshops.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Sevagram, Wardha",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Sevagram Ashram Wardha"
      ),
      DestinationAttraction(
        id = "attr_shanti_stupa_wardha",
        name = "Vishwa Shanti Stupa",
        category = "Temple",
        description = "A large white Japanese Buddhist peace pagoda perched on a hilltop with statues depicting Buddha's life stages.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Geeta Hill, Wardha",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "05:30 AM - 08:30 PM",
        bestTime = "Sunset",
        mapQuery = "Vishwa Shanti Stupa Wardha"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Sevagram & Peace Pagoda",
        theme = "Gandhi Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast", "Local tea and poha.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Sevagram Ashram & Bapu Kuti", "Tour Mahatma Gandhi's historic quarters.", "Heritage", "3 hours")
        ),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(DestinationStayRecommendation("Sevagram Yatri Niwas", "Ashram Stay", "Sevagram", "₹800 - ₹1,500 / night", listOf("Peaceful", "Simple Dining")))
  )

  val bhandara = Destination(
    id = "dest_bhandara_lakes",
    name = "Bhandara",
    state = "Maharashtra",
    district = "Bhandara",
    tagline = "District of Lakes & Brass City",
    description = "Known as the lake district of Maharashtra with over thousands of water bodies, ancient temples, and rich brass craft traditions.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Chandrapur Lakes", "Ambagad Fort", "Koka Wildlife Sanctuary", "Bhandara Brass Market", "Surya Temple"),
    sampleBudgetPerDay = 1500,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 3000,
    rating = 4.7f,
    highlights = listOf("Lake Scenery", "Wildlife Sanctuary", "Brass Handicrafts"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_koka_sanctuary",
        name = "Koka Wildlife Sanctuary",
        category = "Wildlife",
        description = "Lush forested sanctuary home to leopards, sloth bears, spotted deer, and diverse birdlife.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Bhandara",
        visitDuration = "3 hours",
        entryFee = "₹100",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Koka Wildlife Sanctuary Bhandara"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Bhandara Lakes & Koka", theme = "Nature", stops = listOf(DestinationItineraryStop("09:00 AM", "Koka Sanctuary & Lakes", "Nature tour.", "Nature", "3 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Hotel Riverside Bhandara", "Comfort", "City Center", "₹1,500 - ₹2,500 / night", listOf("AC", "Restaurant")))
  )

  val gondia = Destination(
    id = "dest_gondia_forests",
    name = "Gondia",
    state = "Maharashtra",
    district = "Gondia",
    tagline = "Rice Bowl & Navegaon National Park",
    description = "Famed as Maharashtra's paddy bowl, offering deep forests, Navegaon National Park, Nagzira Wildlife Sanctuary, and scenic lakes.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Navegaon National Park", "Nagzira Wildlife Sanctuary", "Itiadoh Dam", "Pratapgarh Fort", "Kachargadh Caves"),
    sampleBudgetPerDay = 1700,
    category = "Wildlife",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.8f,
    highlights = listOf("National Park Safaris", "Scenic Lakes", "Prehistoric Caves"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_nagzira",
        name = "Nagzira Wildlife Sanctuary",
        category = "Wildlife",
        description = "A picturesque wildlife sanctuary nestled in the Satpura range, harboring tigers, leopards, gaur, and sambar deer.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Gondia-Bhandara border",
        visitDuration = "4 hours",
        entryFee = "₹250",
        openingHours = "06:00 AM - 05:00 PM",
        bestTime = "Morning Safari",
        mapQuery = "Nagzira Wildlife Sanctuary Gondia"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Nagzira Safari & Navegaon", theme = "Wildlife", stops = listOf(DestinationItineraryStop("07:00 AM", "Nagzira Jungle Safari", "Wildlife tour.", "Wildlife", "4 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("MTDC Navegaon Resort", "Nature Resort", "Navegaon Lake", "₹2,000 - ₹3,500 / night", listOf("Lake View", "Restaurant")))
  )

  val gadchiroli = Destination(
    id = "dest_gadchiroli_tribal",
    name = "Gadchiroli",
    state = "Maharashtra",
    district = "Gadchiroli",
    tagline = "Untamed Forests, Tribal Heritage & Waterfalls",
    description = "A remote and pristine eastern district dominated by dense teak forests, winding rivers like the Wainganga, tribal art, and spectacular waterfalls.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=800",
    attractions = listOf("Markanda Temple", "Chaprala Wildlife Sanctuary", "Lloyd's Waterfall", "Perur Dam", "Bhamragad Tribal Reserves"),
    sampleBudgetPerDay = 1500,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 3000,
    rating = 4.7f,
    highlights = listOf("Ancient Markanda Temples", "Wildlife Sanctuaries", "Tribal Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_markanda",
        name = "Markanda Temple Complex",
        category = "Temple",
        description = "A magnificent cluster of ancient stone temples resembling Khajuraho architecture situated on the Wainganga riverbank.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Markanda, Chamorshi",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Markanda Temple Gadchiroli"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Markanda Temples & Chaprala", theme = "Heritage", stops = listOf(DestinationItineraryStop("09:00 AM", "Markanda Temple Visit", "Explore ancient architecture.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Gadchiroli Executive", "Comfort", "City Center", "₹1,500 - ₹2,500 / night", listOf("AC", "Restaurant")))
  )

  val chandrapur_exp = Destination(
    id = "dest_chandrapur_exp",
    name = "Chandrapur (Tadoba)",
    state = "Maharashtra",
    district = "Chandrapur",
    tagline = "Tiger Capital of Maharashtra & Ancient Forts",
    description = "Home to the world-famous Tadoba-Andhari Tiger Reserve offering unmatched tiger sightings, alongside the historic walled city fort of Chandrapur.",
    bestTimeToVisit = "October to June",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Tadoba-Andhari Tiger Reserve", "Chandrapur Fort & Gates", "Bhadreshwar Temple", "Mahakali Temple", "Anandwan (Baba Amte Ashram)"),
    sampleBudgetPerDay = 2800,
    category = "Wildlife",
    duration = "3D/2N",
    estimatedPrice = 8400,
    rating = 4.9f,
    highlights = listOf("Tiger Safaris", "Historic Fort Walls", "Spiritual Shrines"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_tadoba",
        name = "Tadoba-Andhari Tiger Reserve",
        category = "Wildlife",
        description = "Maharashtra's premier tiger reserve boasting high tiger density, leopards, wild dogs, marsh crocodiles, and pristine lakes.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Chandrapur Forest Division",
        visitDuration = "4 hours",
        entryFee = "Safari permit required",
        openingHours = "06:00 AM - 10:00 AM & 03:00 PM - 06:00 PM",
        bestTime = "Early Morning / Afternoon Safari",
        mapQuery = "Tadoba Andhari Tiger Reserve"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Tadoba Jungle Safari",
        theme = "Wildlife",
        stops = listOf(DestinationItineraryStop("06:00 AM", "Open Jeep Tiger Safari", "Explore core forest zones.", "Wildlife", "4 hours", "Book months in advance."))
      )
    ),
    stayRecommendations = listOf(DestinationStayRecommendation("Tadoba Jungle Lodge", "Luxury Resort", "Moharli Gate", "₹4,500 - ₹8,500 / night", listOf("AC", "Pool", "Safari Desk")))
  )

  val bhusawal = Destination(
    id = "dest_bhusrwal",
    name = "Bhusawal",
    state = "Maharashtra",
    district = "Jalgaon",
    tagline = "Railway Junction & Banana Capital",
    description = "One of India's busiest railway junctions, renowned worldwide for premium Basrai bananas, thermal power plants, and Khandesh culture.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Tapi River Ghats", "Bhusawal Banana Plantations", "Railway Heritage Museum", "Tapti Temple"),
    sampleBudgetPerDay = 1500,
    category = "Culture",
    duration = "1D/1N",
    estimatedPrice = 1500,
    rating = 4.6f,
    highlights = listOf("Banana Orchards", "Railway Hub", "Tapi River"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_bhusawal_banana",
        name = "Banana Plantations",
        category = "Nature",
        description = "Vast lush green orchards producing world-class export-quality bananas across the Tapti basin.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Bhusawal Rural",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Bhusawal Banana Orchards"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Bhusawal Tour", theme = "Culture", stops = listOf(DestinationItineraryStop("10:00 AM", "Banana Farms & Market", "Explore plantations.", "Agriculture", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Hotel Manas Bhusawal", "Comfort", "Station Road", "₹1,500 - ₹2,500 / night", listOf("AC", "Restaurant")))
  )

  val nandurbar = Destination(
    id = "dest_nandurbar",
    name = "Nandurbar",
    state = "Maharashtra",
    district = "Nandurbar",
    tagline = "Satpura Ranges & Toranmal Hill Station",
    description = "Northernmost tribal district of Maharashtra nestled in the Satpura mountains, home to Toranmal hill station, dense forests, and vibrant Bhil heritage.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Toranmal Hill Station", "Yashwant Lake", "Gorakhnath Temple", "Sita Khai Waterfall", "Prakasha Holy Village"),
    sampleBudgetPerDay = 1700,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.8f,
    highlights = listOf("Satpura Mountains", "Toranmal Plateau", "Tribal Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_prakasha",
        name = "Prakasha Temple Village",
        category = "Temple",
        description = "Ancient holy site at the confluence of Tapi and Gomai rivers, often called the Kashi of Satpura.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Prakasha, Shahada",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Prakasha Temple Nandurbar"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Prakasha & Toranmal", theme = "Heritage", stops = listOf(DestinationItineraryStop("09:00 AM", "Prakasha River Confluence", "Visit temples.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Nandurbar Regency", "Comfort", "City Center", "₹1,500 - ₹2,800 / night", listOf("AC", "Restaurant")))
  )

  val toranmal = Destination(
    id = "dest_toranmal",
    name = "Toranmal",
    state = "Maharashtra",
    district = "Nandurbar",
    tagline = "Misty Satpura Hill Retreat & Yashwant Lake",
    description = "A serene, lesser-known hill station atop the Satpura range featuring Yashwant Lake, viewpoints, waterfalls, and cool mountain air.",
    bestTimeToVisit = "September to February",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Yashwant Lake", "Lotus Lake", "Machhindranath Cave", "Sunset Point", "Khadki Point", "Gorakhnath Temple"),
    sampleBudgetPerDay = 1800,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Mountain Lakes", "Scenic Viewpoints", "Cool Climate"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_yashwant_lake",
        name = "Yashwant Lake Toranmal",
        category = "Nature",
        description = "A picturesque natural lake nestled amid forested hills offering boating and tranquil walking paths.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Toranmal Plateau",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning & Evening",
        mapQuery = "Yashwant Lake Toranmal"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Toranmal Lake & Viewpoints", theme = "Hills", stops = listOf(DestinationItineraryStop("09:00 AM", "Yashwant Lake Walk", "Enjoy mountain air and lake views.", "Nature", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("MTDC Toranmal Resort", "Hill Resort", "Lake View", "₹2,200 - ₹3,800 / night", listOf("Scenic", "Restaurant")))
  )

  val allBatch9Destinations: List<Destination> = listOf(
    dharashiv, hingoli, washim, buldhana, yavatmal, wardha, bhandara, gondia, gadchiroli, chandrapur_exp, bhusawal, nandurbar, toranmal
  )
}
