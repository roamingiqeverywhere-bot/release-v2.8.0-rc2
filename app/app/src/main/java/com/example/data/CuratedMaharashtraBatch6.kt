package com.example.data

/**
 * Curated destination guides for Batch 6 of Maharashtra destinations (51 to 60):
 * Wardha, Yavatmal, Washim, Buldhana, Hingoli, Dharashiv (Osmanabad),
 * Gadchiroli, Gondia, Bhandara, and Bhusawal.
 */
object CuratedMaharashtraBatch6 {

  val wardha = Destination(
    id = "dest_wardha",
    name = "Wardha",
    state = "Maharashtra",
    district = "Wardha",
    tagline = "Land of Gandhi's Sevagram, Peace Stupas & Historic Legacies",
    description = "A historic city in Vidarbha deeply intertwined with Mahatma Gandhi's freedom struggle through Sevagram Ashram. Renowned for the magnificent Vishwa Shanti Stupa, Gitai Mandir, Bajajwadi, and rich cotton heritage.",
    bestTimeToVisit = "October to March (Pleasant winter climate)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Sevagram Ashram", "Vishwa Shanti Stupa", "Gitai Mandir", "Bajajwadi", "Paramdham Ashram Paunar", "Keoladeo Bird Sanctuary", "Bor Tiger Reserve (Wardha border)", "Mahatma Gandhi Museum"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.8f,
    highlights = listOf("Gandhian Heritage", "Peace & Spirituality", "Vidarbha History", "Crafts & Cotton"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_wardha_sevagram",
        name = "Sevagram Ashram",
        category = "Heritage",
        description = "The humble mud-and-bamboo hermitage where Mahatma Gandhi lived from 1936 onwards, directing the Indian freedom movement.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Sevagram, Wardha",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Sevagram Ashram Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_stupa",
        name = "Vishwa Shanti Stupa",
        category = "Monument",
        description = "A majestic white peace pagoda atop a hilltop overlooking Wardha, featuring statues of Lord Buddha in four postures.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Pipri Hill, Wardha",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 08:00 PM",
        bestTime = "Sunset and prayer hours",
        mapQuery = "Vishwa Shanti Stupa Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_gitai",
        name = "Gitai Mandir",
        category = "Temple",
        description = "A unique open-air temple carved from black granite slabs inscribed with verses of Bhagavad Gita translated by Acharya Vinoba Bhave.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Wardha Town",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Gitai Mandir Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_bajajwadi",
        name = "Bajajwadi",
        category = "Heritage",
        description = "Historic residence of Jamnalal Bajaj that hosted national leaders including Gandhi, Nehru, and Patel during freedom summits.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Wardha Center",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 06:00 PM",
        bestTime = "Daylight",
        mapQuery = "Bajajwadi Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_paunar",
        name = "Paramdham Ashram Paunar",
        category = "Ashram",
        description = "Spiritual ashram founded by Acharya Vinoba Bhave on the banks of the Dham River, center of the Bhoodan movement.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Paunar (8 km from Wardha)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Paunar Ashram Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_bor",
        name = "Bor Tiger Reserve",
        category = "Wildlife",
        description = "India's smallest tiger reserve known for leopards, sloth bears, sambar, and rich birdlife.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Wardha-Nagpur Border",
        visitDuration = "3 hours",
        entryFee = "₹300 safari permit",
        openingHours = "06:00 AM - 05:00 PM",
        bestTime = "Early Morning Safari",
        mapQuery = "Bor Tiger Reserve Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_museum",
        name = "Magan Sangrahalaya",
        category = "Museum",
        description = "Museum of rural industries and khadi craft development established by Mahatma Gandhi.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Wardha",
        visitDuration = "1 hour",
        entryFee = "₹10",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Magan Sangrahalaya Wardha"
      ),
      DestinationAttraction(
        id = "attr_wardha_lakhi",
        name = "Lakhi Ganpati Temple",
        category = "Temple",
        description = "Revered local temple celebrating traditional festivities with grand processions.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Wardha Bazaar",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Evening Aarti",
        mapQuery = "Lakhi Ganpati Temple Wardha"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Gandhian Trail & Peace Stupa",
        theme = "Heritage & Philosophy",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Arrival", "Traditional Maharashtrian breakfast with Poha and tea.", "Breakfast", "1 hour", "Near Wardha Station.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Sevagram Ashram Tour", "Explore Bapu's hut, Ba Kasturba Kutir, and the paper-making center.", "Heritage", "2.5 hours", "Guided tours available."),
          DestinationItineraryStop("12:30 PM", "Lunch at Wardha", "Vidarbha thali with chapati, dal, and local seasonal sabzi.", "Food", "1.5 hours", "Local eateries.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Gitai Mandir & Bajajwadi", "View the open-air Gita verses carved in granite and historic leaders' quarters.", "Culture", "2 hours", "Peaceful surroundings."),
          DestinationItineraryStop("05:00 PM", "Vishwa Shanti Stupa Sunset", "Walk around the white peace pagoda and chant prayers at sunset.", "Monument", "1.5 hours", "Panoramic views of Wardha city."),
          DestinationItineraryStop("07:00 PM", "Dinner & Craft Shopping", "Buy authentic khadi garments and cotton souvenirs.", "Shopping", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Paunar Ashram visit", "Option B: Local textile market tour"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Nature & Wildlife Safari",
        theme = "Wildlife & Conservation",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Bor Tiger Reserve Safari", "Morning jeep safari into the forest canopy to spot wildlife.", "Wildlife", "3 hours", "Book safari in advance."),
          DestinationItineraryStop("11:30 AM", "Magan Sangrahalaya Museum", "Learn about rural crafts and sustainable village industries.", "Museum", "1.5 hours", "Educational exhibits."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional thali.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Wardha Junction for onward journey.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Relax in Ashram grounds"),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Sevagram Ashram Guest House", "Heritage", "Sevagram", "₹800 - ₹1,500 / night", listOf("Simple Living", "Peaceful", "Organic Food")),
      DestinationStayRecommendation("Hotel Yuvraj", "Comfort", "Station Road", "₹2,200 - ₹3,800 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel Sanket", "Standard", "Main Road", "₹1,500 - ₹2,500 / night", listOf("AC", "Clean Rooms", "Room Service"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Wardha Special Jalebi & Poha", "Crisp golden jalebis paired with hot spicy poha.", true, true, "Station Chowk", "₹50 - ₹100"),
      DestinationFoodItem("Vidarbha Varhadi Thali", "Zunka, bhakri, spicy peanut chutney, and solkadhi.", true, true, "Local Bhojnalayas", "₹150 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Well connected via Nagpur-Wardha Highway (NH 44).",
      railAccess = "Wardha Junction is a major railway hub on the Howrah-Nagpur-Mumbai line.",
      airAccess = "Dr. Babasaheb Ambedkar International Airport, Nagpur (75 km)."
    )
  )

  val yavatmal = Destination(
    id = "dest_yavatmal",
    name = "Yavatmal",
    state = "Maharashtra",
    district = "Yavatmal",
    tagline = "Cotton City, Wildlife Sanctuaries & Tribal Heritage",
    description = "A thriving cotton-producing district in the Vidarbha region, home to the lush Tipeshwar Wildlife Sanctuary, ancient temples, and vibrant cultural arts.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Tipeshwar Wildlife Sanctuary", "Kalamb Ganesh Temple", "Chintamani Ganpati Temple", "Painganga Wildlife Sanctuary", "Mahadurg Fort", "Datta Temple", "Sawali Forest", "Yavatmal Museum"),
    sampleBudgetPerDay = 1900,
    category = "Wildlife",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.7f,
    highlights = listOf("Wildlife Safaris", "Ancient Temples", "Cotton Industry", "Nature Trails"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_yavatmal_tipeshwar",
        name = "Tipeshwar Wildlife Sanctuary",
        category = "Wildlife",
        description = "A dense teak forest sanctuary renowned for tigers, leopards, hyenas, chinkara, and diverse bird species.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Patarkarkhed, Yavatmal",
        visitDuration = "4 hours",
        entryFee = "₹350 permit + safari charges",
        openingHours = "06:00 AM - 05:00 PM",
        bestTime = "Early Morning / Late Afternoon",
        mapQuery = "Tipeshwar Wildlife Sanctuary Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_kalamb",
        name = "Kalamb Ganesh Temple",
        category = "Temple",
        description = "An ancient self-manifested (Swayambhu) Ganesha temple situated inside a natural cave with water springs.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Kalamb, Yavatmal",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Morning",
        mapQuery = "Kalamb Ganesh Temple Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_chintamani",
        name = "Chintamani Ganpati Temple",
        category = "Temple",
        description = "A revered pilgrimage spot in Yavatmal city known for peaceful architecture and festivities.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Yavatmal Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Evening",
        mapQuery = "Chintamani Ganpati Temple Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_painganga",
        name = "Painganga Wildlife Sanctuary",
        category = "Wildlife",
        description = "Protected riverine forest along the Painganga river with rich fauna and scenic gorges.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Kelapur / Umarkhed",
        visitDuration = "3 hours",
        entryFee = "₹100",
        openingHours = "07:00 AM - 05:00 PM",
        bestTime = "Morning",
        mapQuery = "Painganga Wildlife Sanctuary Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_mahadurg",
        name = "Mahadurg Fort",
        category = "Fort",
        description = "Hilltop historical fort offering trekking and bird's-eye views of the surrounding plateau.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Yavatmal",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Mahadurg Fort Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_datta",
        name = "Datta Temple",
        category = "Temple",
        description = "Prominent spiritual center dedicated to Lord Dattatreya atop a scenic hill.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Yavatmal",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Sunset",
        mapQuery = "Datta Temple Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_sawali",
        name = "Sawali Forest Park",
        category = "Nature",
        description = "Green recreation park with botanical trails, children's play area, and watchtowers.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Sawali, Yavatmal",
        visitDuration = "1.5 hours",
        entryFee = "₹20",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Evening",
        mapQuery = "Sawali Forest Park Yavatmal"
      ),
      DestinationAttraction(
        id = "attr_yavatmal_museum",
        name = "District Museum Yavatmal",
        category = "Museum",
        description = "Exhibits on local tribal culture, coins, and cotton farming history.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Yavatmal",
        visitDuration = "1 hour",
        entryFee = "₹10",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "District Museum Yavatmal"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Temples & City Exploration",
        theme = "Culture & Devotion",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Yavatmal", "Local Poha and hot tea.", "Breakfast", "1 hour", "City center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Kalamb Cave Ganesha Temple", "Excursion to the unique cave temple of Lord Ganesha.", "Temple", "2 hours", "30 km from city."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Traditional Varhadi thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Chintamani Ganpati & Datta Temple", "Spiritual tour of city shrines.", "Temple", "2 hours", "Peaceful vibes."),
          DestinationItineraryStop("05:00 PM", "Sawali Forest Park", "Evening nature walk and bird watching.", "Nature", "1.5 hours", "Relaxing green space."),
          DestinationItineraryStop("07:00 PM", "Dinner & Cotton Market", "Explore local textiles and dine out.", "Market", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Mahadurg Fort trek"),
        estimatedBudgetInr = 1700
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Tipeshwar Wildlife Safari",
        theme = "Wildlife & Jungle",
        stops = listOf(
          DestinationItineraryStop("06:00 AM", "Tipeshwar Wildlife Safari", "Morning wildlife jeep safari into tiger habitats.", "Wildlife", "4 hours", "Advance booking needed."),
          DestinationItineraryStop("11:00 AM", "Return & Refresh", "Check out from hotel.", "Rest", "1 hour", "Pack bags."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local cuisine.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head towards Nagpur or Akola.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Painganga river bank visit"),
        estimatedBudgetInr = 2100
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Highland", "Comfort", "Arni Road", "₹2,500 - ₹4,000 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Keyling", "Standard", "Main Road", "₹1,500 - ₹2,600 / night", listOf("AC", "Clean Rooms", "24/7 Desk")),
      DestinationStayRecommendation("MTDC Resort Tipeshwar", "Eco Lodge", "Tipeshwar Sanctuary", "₹2,000 - ₹3,500 / night", listOf("Nature Stay", "Guided Safari", "Meals"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Vidarbha Puran Poli", "Sweet flatbread stuffed with jaggery and chana dal served with ghee.", true, true, "Local Sweets", "₹40 / pc"),
      DestinationFoodItem("Spicy Shev Bhaji", "Crunchy gathiya/shev cooked in fiery red gravy.", true, true, "Yavatmal Dhabas", "₹130 - ₹200")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected by NH 161 and state highways.",
      railAccess = "Yavatmal railway station / Murtizapur narrow gauge connection.",
      airAccess = "Nagpur Airport (150 km)."
    )
  )

  val washim = Destination(
    id = "dest_washim",
    name = "Washim",
    state = "Maharashtra",
    district = "Washim",
    tagline = "Ancient Holy City of Vatsagulma & Temples",
    description = "One of Maharashtra's oldest spiritual centers, historically known as Vatsagulma, featuring the sacred Padmatirtha tank, Balaji Temple, and rich heritage.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Padmatirtha Tank", "Shri Balaji Temple", "Narsimha Temple", "Pohra Devi", "Antariksh Parshvanath Jain Temple", "Deolali Mahadeo", "Ekadash Rudra Temple", "Washim Museum"),
    sampleBudgetPerDay = 1700,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.6f,
    highlights = listOf("Ancient Temples", "Pilgrimage Sites", "Historical Vatsagulma", "Cultural Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_washim_padmatirtha",
        name = "Padmatirtha Tank",
        category = "Temple",
        description = "A holy water tank associated with legendary healing properties and surrounded by ancient shrines.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Washim Center",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Padmatirtha Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_balaji",
        name = "Shri Balaji Temple",
        category = "Temple",
        description = "A magnificent temple dedicated to Lord Venkateshwara, built with exquisite stone architecture.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Washim",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning / Evening Aarti",
        mapQuery = "Balaji Temple Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_pohradevi",
        name = "Pohra Devi",
        category = "Heritage",
        description = "A prominent pilgrimage and cultural headquarters for the Banjara community, featuring magnificent temples and memorials.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Manora, Washim",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Pohra Devi Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_narsimha",
        name = "Narsimha Temple",
        category = "Temple",
        description = "Ancient temple dedicated to Lord Narsimha, showcasing intricate sculpture and carvings.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Washim",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Narsimha Temple Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_jain",
        name = "Antariksh Parshvanath Jain Temple",
        category = "Temple",
        description = "Famous Jain pilgrimage site known for its miraculous floating idol of Lord Parshvanath.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Shirpur, Washim",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning",
        mapQuery = "Antariksh Parshvanath Jain Temple Shirpur Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_rudra",
        name = "Ekadash Rudra Temple",
        category = "Temple",
        description = "A unique temple complex housing eleven forms of Lord Shiva in separate sanctums.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Washim",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Monday / Pradosh",
        mapQuery = "Ekadash Rudra Temple Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_deolali",
        name = "Deolali Mahadeo",
        category = "Temple",
        description = "Scenic riverside shrine popular among local devotees and nature lovers.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Deolali, Washim",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Daylight",
        mapQuery = "Deolali Mahadeo Washim"
      ),
      DestinationAttraction(
        id = "attr_washim_museum",
        name = "Washim District Museum",
        category = "Museum",
        description = "Displays historical artifacts, copper plates, and old coins from Vatsagulma era.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Washim",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "District Museum Washim"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Sacred Vatsagulma Heritage",
        theme = "Temples & Tanks",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Washim", "Poha and tea at local stall.", "Breakfast", "1 hour", "Near town center.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Padmatirtha Tank & Balaji Temple", "Take a holy walk around the sacred tank and worship at Balaji Mandir.", "Temple", "2 hours", "Traditional attire preferred."),
          DestinationItineraryStop("12:00 PM", "Ekadash Rudra & Narsimha Temples", "Explore historic shrines.", "Temple", "1.5 hours", "Quiet ambiance."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Shirpur Jain Temple Excursion", "Visit the miraculous Antariksh Parshvanath Jain temple.", "Temple", "2 hours", "20 km from Washim."),
          DestinationItineraryStop("06:30 PM", "Evening Aarti & Return", "Witness evening temple rituals.", "Temple", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: District Museum visit"),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Pohra Devi Cultural Trail",
        theme = "Culture & Community",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Visit Pohra Devi", "Explore Banjara community cultural center and grand temples.", "Culture", "2.5 hours", "Manora tehsil."),
          DestinationItineraryStop("11:30 AM", "Deolali Mahadeo Shrine", "Riverside prayers and serene nature views.", "Temple", "1.5 hours", "Peaceful spot."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Local thali.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Akola or Nanded.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Local market shopping"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Midcity", "Comfort", "Station Road", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Hotel Radhika", "Standard", "Main Road", "₹1,200 - ₹2,200 / night", listOf("Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Washim Thali", "Jowar bhakri, pithla, zunka, and garlic chutney.", true, true, "Local Mess", "₹120 - ₹180")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Nagpur-Tuljapur National Highway 161.",
      railAccess = "Washim railway station on Purna-Akola section.",
      airAccess = "Nanded Airport (120 km) or Nagpur Airport (200 km)."
    )
  )

  val buldhana = Destination(
    id = "dest_buldhana",
    name = "Buldhana",
    state = "Maharashtra",
    district = "Buldhana",
    tagline = "Land of Lonar Meteorite Crater, Jijamata Birthplace & Satpura Hills",
    description = "A picturesque district in Western Vidarbha known worldwide for the mysterious Lonar Meteorite Crater lake, historic Sindkhed Raja (birthplace of Jijabai), and hill stations like Shegaon and Malkapur.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Lonar Crater Lake", "Sindkhed Raja Palace", "Shegaon Anand Sagar", "Shri Gajanan Maharaj Temple", "Gajanan Maharaj Sansthan", "Koyaladevi Temple", "Laling Fort", "Buldhana Ghats"),
    sampleBudgetPerDay = 2000,
    category = "Heritage",
    duration = "3D/2N",
    estimatedPrice = 6000,
    rating = 4.9f,
    highlights = listOf("Meteorite Crater", "Maratha History", "Spiritual Heritage", "Hill Scenery"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_buldhana_lonar",
        name = "Lonar Crater Lake",
        category = "Nature",
        description = "A massive 50,000-year-old meteorite impact crater containing a unique hyper-saline and alkaline lake with endemic micro-organisms.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Lonar, Buldhana",
        visitDuration = "4 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning crater rim trek",
        mapQuery = "Lonar Crater Lake Buldhana"
      ),
      DestinationAttraction(
        id = "attr_buldhana_sindkhed",
        name = "Sindkhed Raja & Jijabai Palace",
        category = "Heritage",
        description = "The historic birthplace of Rajmata Jijabai (mother of Chhatrapati Shivaji Maharaj), featuring palaces, temples, and Lakhuji Jadhav monuments.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Sindkhed Raja, Buldhana",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Sindkhed Raja Palace Buldhana"
      ),
      DestinationAttraction(
        id = "attr_buldhana_shegaon",
        name = "Shri Gajanan Maharaj Temple Shegaon",
        category = "Temple",
        description = "A profoundly revered spiritual foundation dedicated to Saint Gajanan Maharaj, known for immaculate cleanliness, service, and devotion.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Shegaon, Buldhana",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning / Evening",
        mapQuery = "Gajanan Maharaj Temple Shegaon"
      ),
      DestinationAttraction(
        id = "attr_buldhana_anandsagar",
        name = "Anand Sagar Cultural Complex",
        category = "Recreation",
        description = "A sprawling 350-acre spiritual and recreational park featuring artificial lakes, musical fountains, temples, and train rides.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Shegaon, Buldhana",
        visitDuration = "3 hours",
        entryFee = "₹100",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Late Afternoon",
        mapQuery = "Anand Sagar Shegaon Buldhana"
      ),
      DestinationAttraction(
        id = "attr_buldhana_daityasudan",
        name = "Daityasudan Temple Lonar",
        category = "Temple",
        description = "An exquisite 12th-century Vishnu temple built in Hemadpanti style with magnificent erotic and mythological sculptural carvings.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Lonar Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Daityasudan Temple Lonar"
      ),
      DestinationAttraction(
        id = "attr_buldhana_kamalapur",
        name = "Kamalapur Reservoir & Viewpoint",
        category = "Nature",
        description = "Scenic water body surrounded by rolling green hills, popular for bird watching and sunsets.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Buldhana",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Sunset",
        mapQuery = "Kamalapur Buldhana"
      ),
      DestinationAttraction(
        id = "attr_buldhana_rajur",
        name = "Rajur Ganpati Temple",
        category = "Temple",
        description = "Historic Swayambhu Ganpati temple visited by thousands of pilgrims every year.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Rajur, Buldhana",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Rajur Ganpati Temple Buldhana"
      ),
      DestinationAttraction(
        id = "attr_buldhana_fort",
        name = "Buldhana Fort Ruins",
        category = "Fort",
        description = "Old hillfort ruins overlooking the Buldhana plateau with panoramic valley views.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Buldhana Hills",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Buldhana Fort"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Lonar Crater & Ancient Temples",
        theme = "Geology & Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Lonar", "Local Maharashtrian breakfast.", "Breakfast", "1 hour", "Lonar town.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Lonar Crater Rim Trek & Descent", "Explore the geological marvel, walk down the crater rim, and observe unique flora.", "Nature", "3 hours", "Wear sturdy trekking shoes; carry water."),
          DestinationItineraryStop("12:30 PM", "Daityasudan Temple Visit", "Marvel at the intricate 12th-century stone carvings.", "Temple", "1 hour", "Near crater town."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Explore Crater Shoreline Temples", "Shankar Temple, Kamalja Devi temple inside crater basin.", "Temple", "2 hours", "Fascinating ruins."),
          DestinationItineraryStop("06:30 PM", "Sunset over Buldhana Hills", "Enjoy cool evening breezes.", "Sunset", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Extended bird watching around crater lake"),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Sindkhed Raja Maratha Heritage",
        theme = "History & Forts",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Travel to Sindkhed Raja", "Drive to the birthplace of Rajmata Jijabai.", "Transit", "1 hour", "40 km from Buldhana."),
          DestinationItineraryStop("09:30 AM", "Jijabai Palace & Museum", "Explore the royal palace, Rang Mahal, and Lakhuji Jadhav monuments.", "Heritage", "2.5 hours", "Rich Maratha history."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Local cuisine.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Rang Mahal & Ranganath Swami Temple", "Historic monuments of Sindkhed Raja.", "Heritage", "2 hours", "Scenic photography."),
          DestinationItineraryStop("05:00 PM", "Return to Buldhana", "Evening relaxation.", "Rest", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Local handicraft shopping"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 3,
        title = "Shegaon Spiritual & Cultural Tour",
        theme = "Spirituality & Parks",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Travel to Shegaon", "Drive to Shegaon (60 km).", "Transit", "1.5 hours", "Well connected road."),
          DestinationItineraryStop("09:30 AM", "Shri Gajanan Maharaj Sansthan", "Darshan and peaceful campus exploration.", "Temple", "2.5 hours", "Renowned discipline and cleanliness."),
          DestinationItineraryStop("12:30 PM", "Mahaprasad at Sansthan", "Partake in the blessed community meal.", "Food", "1 hour", "World-class community kitchen.", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Anand Sagar Cultural Park", "Explore gardens, lakes, and replicas.", "Recreation", "3 hours", "Electric cart available."),
          DestinationItineraryStop("06:00 PM", "Departure", "Head to Bhusawal or Akola for onward journey.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Shegaon market shopping"),
        estimatedBudgetInr = 1700
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Lonar", "Comfort", "Crater Rim", "₹2,200 - ₹3,800 / night", listOf("AC", "Crater View", "Restaurant", "Parking")),
      DestinationStayRecommendation("Bhakta Niwas Shegaon", "Spiritual", "Sansthan Campus", "₹500 - ₹1,200 / night", listOf("Clean", "Quiet", "Spiritual Stay")),
      DestinationStayRecommendation("Hotel Royal Palace Buldhana", "Comfort", "Main Road", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Shegaon Kachori", "Crisp, spicy lentil-stuffed kachori famous across Maharashtra.", true, true, "Shegaon Station Stalls", "₹20 / pc"),
      DestinationFoodItem("Vidarbha Bharit & Bhakri", "Smoky roasted eggplant mash with jowar rotis.", true, true, "Local Mess", "₹130 - ₹200")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Nagpur-Mumbai Samruddhi Mahamarg and NH 753A.",
      railAccess = "Shegaon and Malkapur are major railway stations on Mumbai-Howrah line.",
      airAccess = "Aurangabad Airport (140 km) or Nagpur Airport (300 km)."
    )
  )

  val hingoli = Destination(
    id = "dest_hingoli",
    name = "Hingoli",
    state = "Maharashtra",
    district = "Hingoli",
    tagline = "Home of Aundha Nagnath Jyotirlinga & Marathwada Heritage",
    description = "A historic district in Marathwada housing the sacred Aundha Nagnath temple, one of the 12 revered Jyotirlingas of Lord Shiva, rich in heritage and rural charm.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Aundha Nagnath Jyotirlinga", "Sant Namdev Maharaj Sansthan", "Mallikarjun Temple", "Yeldari Dam", "Siddheshwar Dam", "Hingoli Fort", "Datta Mandir", "Marathwada Nature Park"),
    sampleBudgetPerDay = 1700,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.7f,
    highlights = listOf("Jyotirlinga Temple", "Hemadpanti Architecture", "Scenic Dams", "Spiritual Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_hingoli_aundha",
        name = "Aundha Nagnath Jyotirlinga Temple",
        category = "Temple",
        description = "The 8th of the 12 Jyotirlingas, featuring stunning 13th-century Hemadpanti stone architecture and underground sanctum.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Aundha, Hingoli",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "04:00 AM - 09:00 PM",
        bestTime = "Early Morning Abhishekam",
        mapQuery = "Aundha Nagnath Temple Hingoli"
      ),
      DestinationAttraction(
        id = "attr_hingoli_yeldari",
        name = "Yeldari Dam",
        category = "Nature",
        description = "A massive scenic dam built across the Purna River offering boating, water views, and serene sunset spots.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Sengaon / Yeldari, Hingoli",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Late Afternoon",
        mapQuery = "Yeldari Dam Hingoli"
      ),
      DestinationAttraction(
        id = "attr_hingoli_siddheshwar",
        name = "Siddheshwar Dam",
        category = "Nature",
        description = "Picturesque reservoir surrounded by hills and green agricultural plains.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Hingoli",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Sunset",
        mapQuery = "Siddheshwar Dam Hingoli"
      ),
      DestinationAttraction(
        id = "attr_hingoli_namdev",
        name = "Sant Namdev Sansthan",
        category = "Temple",
        description = "Holy birthplace and memorial of revered Varkari saint Sant Namdev.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Narsi, Hingoli",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Sant Namdev Sansthan Narsi Hingoli"
      ),
      DestinationAttraction(
        id = "attr_hingoli_mallikarjun",
        name = "Mallikarjun Temple",
        category = "Temple",
        description = "Ancient stone temple known for intricate carvings and peaceful environs.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Hingoli",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Mallikarjun Temple Hingoli"
      ),
      DestinationAttraction(
        id = "attr_hingoli_fort",
        name = "Hingoli Fort Ruins",
        category = "Fort",
        description = "Old fortification remnants depicting the strategic history of the Nizam and Maratha eras.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Hingoli Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Hingoli Fort"
      ),
      DestinationAttraction(
        id = "attr_hingoli_datta",
        name = "Datta Mandir Hingoli",
        category = "Temple",
        description = "Revered spiritual center in town for daily prayers and peace.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Hingoli",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Datta Mandir Hingoli"
      ),
      DestinationAttraction(
        id = "attr_hingoli_park",
        name = "Marathwada Herbal Park",
        category = "Nature",
        description = "Botanical garden preserving rare medicinal plants and trees of Marathwada.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Hingoli",
        visitDuration = "1 hour",
        entryFee = "₹10",
        openingHours = "09:00 AM - 06:00 PM",
        bestTime = "Daylight",
        mapQuery = "Herbal Park Hingoli"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Aundha Nagnath Jyotirlinga Darshan",
        theme = "Spirituality & Architecture",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Hingoli", "Poha and tea.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Aundha Nagnath Temple Visit", "Perform darshan of the 8th Jyotirlinga and admire the ancient stone carvings.", "Temple", "3 hours", "Traditional dress code recommended."),
          DestinationItineraryStop("12:30 PM", "Mahaprasad / Lunch", "Temple community meals or local thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Sant Namdev Sansthan Narsi", "Visit the holy birthplace of Sant Namdev.", "Culture", "2 hours", "20 km from Aundha."),
          DestinationItineraryStop("05:00 PM", "Siddheshwar Dam Sunset", "Evening stroll by the backwaters.", "Nature", "1.5 hours", "Relaxing atmosphere."),
          DestinationItineraryStop("07:00 PM", "Dinner", "Local cuisine.", "Food", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Mallikarjun Temple visit"),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Yeldari Dam & Nature Excursion",
        theme = "Dams & Scenery",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Yeldari Dam Visit", "Explore the grand reservoir and take boat rides.", "Nature", "2.5 hours", "Scenic views."),
          DestinationItineraryStop("11:30 AM", "Herbal Park Walk", "Explore medicinal plant gardens.", "Nature", "1 hour", "Educational trail."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local thali.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Nanded or Akola.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Hingoli Fort exploration"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Pilgrim Niwas Aundha", "Spiritual", "Aundha Nagnath", "₹1,000 - ₹2,000 / night", listOf("Clean", "Near Temple", "Quiet")),
      DestinationStayRecommendation("Hotel Executive Hingoli", "Comfort", "Station Road", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Hotel Kinara", "Standard", "Main Road", "₹1,200 - ₹2,200 / night", listOf("AC", "Clean Rooms"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Marathwada Puran Poli & Basundi", "Traditional sweet feast served during festivals.", true, true, "Hingoli Sweets", "₹60"),
      DestinationFoodItem("Jowar Bhakri with Zunka", "Wholesome rural Marathwada staple.", true, true, "Local Mess", "₹110 - ₹160")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Nanded-Akola Highway.",
      railAccess = "Hingoli Deccan railway station on Purna-Akola route.",
      airAccess = "Nanded Airport (75 km)."
    )
  )

  val dharashiv = Destination(
    id = "dest_dharashiv",
    name = "Dharashiv (Osmanabad)",
    state = "Maharashtra",
    district = "Dharashiv",
    tagline = "Ancient Dharashiv Rock-Cut Caves & Tulja Bhavani Shakti Peeth",
    description = "A historically profound district in Marathwada renowned for the rock-cut Dharashiv Caves dating back to the 6th century, and the revered Tulja Bhavani Temple in Tuljapur.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Tulja Bhavani Temple Tuljapur", "Dharashiv Caves", "Naldurg Fort", "Paranda Fort", "Khandoba Temple", "Yogeshwari Temple", "Ghatshir Bhavani Temple", "Solapur Gate"),
    sampleBudgetPerDay = 1900,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.8f,
    highlights = listOf("Shakti Peeth Pilgrimage", "Rock-cut Buddhist & Jain Caves", "Historic Forts", "Maratha Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_dharashiv_tuljapur",
        name = "Tulja Bhavani Temple Tuljapur",
        category = "Temple",
        description = "One of the 51 Shakti Peethas, the presiding deity of Chhatrapati Shivaji Maharaj, nestled on Yamunachal hill.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Tuljapur (20 km from Dharashiv)",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Early morning / Navratri festivals",
        mapQuery = "Tulja Bhavani Temple Tuljapur"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_caves",
        name = "Dharashiv Rock-Cut Caves",
        category = "Heritage",
        description = "A group of 7 rock-cut caves carved into the Balaghat hills, featuring Buddhist and Jain iconography dating from the 6th-7th century CE.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Balaghat Hills, Dharashiv",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Dharashiv Caves Osmanabad"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_naldurg",
        name = "Naldurg Fort",
        category = "Fort",
        description = "A massive medieval hill-and-water fort featuring the unique 'Tat Pani' waterfall bastion (Damni Mahal) built inside the fortification walls.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Naldurg (45 km from Dharashiv)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Post-monsoon for waterfall view",
        mapQuery = "Naldurg Fort Osmanabad"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_paranda",
        name = "Paranda Fort",
        category = "Fort",
        description = "A fine specimen of military architecture built during the Bahamani Sultanate era with formidable moats and double-layered bastions.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Paranda, Dharashiv",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Paranda Fort Dharashiv"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_khandoba",
        name = "Khandoba Temple",
        category = "Temple",
        description = "Revered hilltop temple dedicated to Lord Khandoba, popular among regional pilgrims.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Dharashiv",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Sunday / Champa Shashti",
        mapQuery = "Khandoba Temple Osmanabad"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_ghatshir",
        name = "Ghatshir Bhavani Temple",
        category = "Temple",
        description = "Historic vantage temple where Chhatrapati Shivaji Maharaj is said to have prayed and received divine sword 'Bhavani'.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Tuljapur",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Sunset",
        mapQuery = "Ghatshir Bhavani Temple Tuljapur"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_solapur_gate",
        name = "Solapur Gate & Old Town",
        category = "Heritage",
        description = "Historic gateway marking entrance into the ancient walled town of Dharashiv.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Dharashiv",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Daylight",
        mapQuery = "Solapur Gate Dharashiv"
      ),
      DestinationAttraction(
        id = "attr_dharashiv_museum",
        name = "District Museum Dharashiv",
        category = "Museum",
        description = "Exhibits local sculptures, weaponry, and archaeological finds from caves and forts.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Dharashiv",
        visitDuration = "1 hour",
        entryFee = "₹10",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "District Museum Osmanabad"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Tuljapur Shakti Peeth & Dharashiv Caves",
        theme = "Spirituality & Rock-cut Caves",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Dharashiv", "Poha and hot chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Tulja Bhavani Temple Tuljapur", "Perform divine darshan at the holy Shakti Peeth.", "Temple", "3 hours", "Traditional attire; expect queues."),
          DestinationItineraryStop("12:30 PM", "Lunch at Tuljapur", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Dharashiv Rock-Cut Caves", "Explore the ancient 6th-century Buddhist and Jain cave sanctuaries in Balaghat hills.", "Heritage", "2 hours", "Scenic hilltop walks."),
          DestinationItineraryStop("05:00 PM", "Khandoba Temple Sunset", "Evening prayers and sunset views.", "Temple", "1.5 hours", "Peaceful vibes."),
          DestinationItineraryStop("07:00 PM", "Dinner & Local Market", "Explore town bazaar and dine.", "Market", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Ghatshir Bhavani visit"),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Naldurg Water Fort Excursion",
        theme = "Forts & Engineering",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Travel to Naldurg Fort", "Drive to Naldurg (45 km).", "Transit", "1 hour", "Well paved road."),
          DestinationItineraryStop("09:30 AM", "Explore Naldurg Fort & Damni Mahal", "Walk along massive ramparts and see the famous waterfall bastion.", "Fort", "2.5 hours", "Fascinating medieval water engineering."),
          DestinationItineraryStop("12:30 PM", "Lunch at Naldurg", "Local cuisine.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Paranda Fort (Optional)", "Explore the Bahamani-era moated fortress.", "Fort", "2 hours", "Historic cannon exhibits."),
          DestinationItineraryStop("05:00 PM", "Departure", "Head to Solapur or Pune.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: District Museum visit"),
        estimatedBudgetInr = 2000
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Pilgrim Niwas Tuljapur", "Spiritual", "Near Temple", "₹1,200 - ₹2,200 / night", listOf("Clean", "Quiet", "Temple Proximity")),
      DestinationStayRecommendation("Hotel Executive Osmanabad", "Comfort", "Main Road", "₹2,200 - ₹3,800 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel Parijat", "Standard", "Station Road", "₹1,400 - ₹2,400 / night", listOf("AC", "Clean Rooms"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Tuljapur Special Pedha", "Rich milk khoya sweet offered as prasad and local delicacy.", true, true, "Temple Market", "₹250 / kg"),
      DestinationFoodItem("Marathwada Pithla Bhakri", "Gram flour curry with jowar rotis and raw onion.", true, true, "Local Mess", "₹110 - ₹160")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Solapur-Dhule National Highway 52.",
      railAccess = "Dharashiv (Osmanabad) railway station connected to Solapur and Mumbai.",
      airAccess = "Solapur Airport (45 km) or Pune Airport (250 km)."
    )
  )

  val gadchiroli = Destination(
    id = "dest_gadchiroli",
    name = "Gadchiroli",
    state = "Maharashtra",
    district = "Gadchiroli",
    tagline = "Pristine Forests of Dandakaranya, Markanda Temples & Tribal Culture",
    description = "A dense forest district in easternmost Maharashtra known for the ancient Markanda stone temples, pristine wildlife, meandering Wainganga and Pranhita rivers, and rich tribal heritage.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Markanda Temple Complex", "Chhaprala Wildlife Sanctuary", "Permillam Waterfalls", "Wainganga River Ghats", "Madia Gond Tribal Villages", "Bhamragrad Hills", "Loyara Lake", "Gadchiroli Eco Park"),
    sampleBudgetPerDay = 1800,
    category = "Wildlife",
    duration = "3D/2N",
    estimatedPrice = 5400,
    rating = 4.6f,
    highlights = listOf("Ancient Stone Temples", "Dense Forests & Waterfalls", "Tribal Culture", "Wildlife Sanctuaries"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_gadchiroli_markanda",
        name = "Markanda Temple Complex",
        category = "Temple",
        description = "A cluster of 9th-century Nagara-style stone temples dedicated to Lord Shiva on the banks of the Wainganga River, often called the 'Khajuraho of Vidarbha'.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Markandegaon, Chamorshi, Gadchiroli",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning / Mahashivratri",
        mapQuery = "Markanda Temple Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_chhaprala",
        name = "Chhaprala Wildlife Sanctuary",
        category = "Wildlife",
        description = "A rich forest sanctuary nestled between the Pranhita and Wainganga rivers, home to leopards, sloth bears, wild dogs, and rich avifauna.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Chamorshi / Aheri, Gadchiroli",
        visitDuration = "3.5 hours",
        entryFee = "₹100 permit",
        openingHours = "06:00 AM - 05:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Chhaprala Wildlife Sanctuary Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_permillam",
        name = "Permillam Waterfalls",
        category = "Nature",
        description = "A cascading seasonal waterfall tucked amidst deep teak and bamboo forests, perfect for nature photography.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Etapalli, Gadchiroli",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Post-monsoon (September to November)",
        mapQuery = "Permillam Waterfall Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_bhamragrad",
        name = "Bhamragrad Hills & Wildlife",
        category = "Nature",
        description = "Rugged hilly terrain covered in dense tropical forests, home to traditional Madia Gond tribal settlements.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Bhamragrad, Gadchiroli",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Winter months",
        mapQuery = "Bhamragrad Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_wainganga",
        name = "Wainganga River Ghats",
        category = "Nature",
        description = "Serene river banks offering tranquil boat rides and beautiful sunrise and sunset vistas.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Gadchiroli",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Wainganga River Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_ecopark",
        name = "Gadchiroli Eco Park & Botanical Garden",
        category = "Nature",
        description = "Green landscaped park featuring local flora, walking trails, and children play zones.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Gadchiroli Town",
        visitDuration = "1 hour",
        entryFee = "₹10",
        openingHours = "08:00 AM - 07:00 PM",
        bestTime = "Evening",
        mapQuery = "Eco Park Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_tribal_museum",
        name = "Tribal Cultural Heritage Center",
        category = "Museum",
        description = "Exhibits authentic Madia Gond art, musical instruments, traditional attire, and forest crafts.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Gadchiroli",
        visitDuration = "1.5 hours",
        entryFee = "₹10",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Tribal Museum Gadchiroli"
      ),
      DestinationAttraction(
        id = "attr_gadchiroli_temple",
        name = "Hanuman Temple Gadchiroli",
        category = "Temple",
        description = "Popular local shrine visited by devotees for peace and festivities.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Gadchiroli Town",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Evening",
        mapQuery = "Hanuman Temple Gadchiroli"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Markanda Temples & River Ghats",
        theme = "Ancient Architecture",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Gadchiroli", "Local breakfast and tea.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Markanda Temple Complex Excursion", "Marvel at the 9th-century sculptural stone temples on Wainganga river banks.", "Temple", "3 hours", "40 km from Gadchiroli."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Tribal Cultural Heritage Museum", "Learn about Madia Gond traditions and forest arts.", "Museum", "1.5 hours", "Fascinating exhibits."),
          DestinationItineraryStop("05:00 PM", "Wainganga River Sunset", "Enjoy peaceful dusk view over the river.", "Sunset", "1.5 hours", "Great photography spot."),
          DestinationItineraryStop("07:00 PM", "Dinner", "Local dining.", "Food", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Eco park evening stroll"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Chhaprala Sanctuary & Nature",
        theme = "Wildlife & Forests",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Chhaprala Wildlife Sanctuary Safari", "Explore dense forest trails and riverine wildlife.", "Wildlife", "3.5 hours", "Permit required."),
          DestinationItineraryStop("11:30 AM", "Rest and Refresh", "Relax at hotel.", "Rest", "1 hour", "Lunch break."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local food.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Permillam Waterfalls (Seasonal)", "Visit cascading jungle waterfall.", "Nature", "2.5 hours", "Best post-monsoon."),
          DestinationItineraryStop("06:30 PM", "Return to Town", "Evening relaxation.", "Rest", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Local market visit"),
        estimatedBudgetInr = 1900
      ),
      DestinationDayPlan(
        dayNumber = 3,
        title = "Bhamragrad Tribal Hills",
        theme = "Tribal Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Drive to Bhamragrad", "Journey through scenic forest roads.", "Transit", "2 hours", "Scenic hills."),
          DestinationItineraryStop("10:00 AM", "Explore Bhamragrad & Tribal Hamlets", "Interact with local communities and observe eco-crafts.", "Culture", "2.5 hours", "Unique culture."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Packed meal or local dhaba.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head towards Nagpur.", "Transit", "2 hours")
        ),
        alternativeOptions = listOf("Option A: Return directly to Nagpur"),
        estimatedBudgetInr = 1900
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Royal Gadchiroli", "Comfort", "Main Road", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Forest Rest House Chhaprala", "Eco Stay", "Sanctuary", "₹1,000 - ₹1,800 / night", listOf("Nature", "Quiet", "Basic")),
      DestinationStayRecommendation("Hotel Green Park", "Standard", "Town Center", "₹1,400 - ₹2,400 / night", listOf("AC", "Clean Rooms"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Bastar-Style Bamboo Shoot Curry", "Tender bamboo shoots cooked with local spices (tribal specialty).", false, true, "Local Tribal Haat", "₹120"),
      DestinationFoodItem("Vidarbha Zunka Bhakar", "Gram flour curry with crispy jowar flatbread.", true, true, "Gadchiroli Mess", "₹100 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Nagpur-Chandrapur-Gadchiroli highway routes.",
      railAccess = "Chandrapur railway station (88 km) is the nearest major railhead.",
      airAccess = "Dr. Babasaheb Ambedkar International Airport, Nagpur (170 km)."
    )
  )

  val gondia = Destination(
    id = "dest_gondia",
    name = "Gondia",
    state = "Maharashtra",
    district = "Gondia",
    tagline = "Rice City, Navegaon National Park & Lakes of Eastern Vidarbha",
    description = "A picturesque district in eastern Maharashtra known as the 'Rice Bowl' of the state, featuring Navegaon-Nagzira Tiger Reserve, scenic lakes, ancient temples, and rich birdwatching.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Navegaon National Park & Lake", "Nagzira Wildlife Sanctuary", "Itiadoh Dam", "Kachargadh Caves", "Pratapgarh Fort", "Daregaon Bird Sanctuary", "Gondia Rice Mills Precinct", "Shri Surya Mandir"),
    sampleBudgetPerDay = 2000,
    category = "Wildlife",
    duration = "3D/2N",
    estimatedPrice = 6000,
    rating = 4.8f,
    highlights = listOf("Tiger Reserves & Wildlife", "Scenic Lakes & Boating", "Ancient Caves & Forts", "Rice Bowl Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_gondia_navegaon",
        name = "Navegaon National Park & Lake",
        category = "Wildlife",
        description = "A picturesque forest park surrounding a massive 18th-century lake, famous for migratory birds, leopards, sloth bears, and watchtowers.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Navegaon, Gondia",
        visitDuration = "3.5 hours",
        entryFee = "₹50 entry + safari fee",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning & Winter Bird Migration",
        mapQuery = "Navegaon National Park Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_nagzira",
        name = "Nagzira Wildlife Sanctuary",
        category = "Wildlife",
        description = "A lush green oasis nestled in the hills of Gondia-Bhandara, home to tigers, leopards, gaur, sambar, and over 160 bird species.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Nagzira, Gondia / Bhandara border",
        visitDuration = "4 hours",
        entryFee = "₹300 safari permit",
        openingHours = "06:00 AM - 05:00 PM",
        bestTime = "Morning Jeep Safari",
        mapQuery = "Nagzira Wildlife Sanctuary Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_kachargadh",
        name = "Kachargadh Caves",
        category = "Heritage",
        description = "Ancient prehistoric natural rock caves situated inside dense forests, revered as the sacred ancestral origin site of the Gond tribal community.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Salekasa, Gondia",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Kachargadh Caves Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_itiadoh",
        name = "Itiadoh Dam",
        category = "Nature",
        description = "A major irrigation reservoir built across the Garhvi River offering scenic backwaters and sunset viewpoints.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Arjuni Morgaon, Gondia",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Late Afternoon",
        mapQuery = "Itiadoh Dam Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_pratapgarh",
        name = "Pratapgarh Fort Gondia",
        category = "Fort",
        description = "Historic hill fort offering trekking opportunities and panoramic views over the Vidarbha plains.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Gondia Hills",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Pratapgarh Fort Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_surya_mandir",
        name = "Shri Surya Mandir",
        category = "Temple",
        description = "Unique Sun temple known for architectural beauty and peaceful spiritual surroundings.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Gondia Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Sunrise",
        mapQuery = "Surya Mandir Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_bird_sanctuary",
        name = "Daregaon Bird Watching Point",
        category = "Wildlife",
        description = "Wetland habitat attracting thousands of migratory waterfowl, storks, and egrets during winter.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Gondia",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 05:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Daregaon Gondia"
      ),
      DestinationAttraction(
        id = "attr_gondia_market",
        name = "Gondia Grain & Rice Market",
        category = "Market",
        description = "One of Central India's largest trading hubs for premium aromatic rice varieties (Chinnor and Basmati).",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Gondia City",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 07:00 PM",
        bestTime = "Daylight",
        mapQuery = "Gondia Grain Market"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Navegaon Lake & National Park",
        theme = "Wildlife & Lakes",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Gondia", "Local Poha and hot tea.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Navegaon National Park Safari & Lake", "Explore the wildlife park, take a boat ride on Navegaon lake, and climb Dr. Salim Ali Bird Watchtower.", "Wildlife", "3.5 hours", "Carry binoculars for bird watching."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Vidarbha thali with aromatic local rice.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Itiadoh Dam Visit", "Enjoy scenic reservoir views and evening breeze.", "Nature", "2 hours", "Scenic photos."),
          DestinationItineraryStop("05:30 PM", "Sunset at Lake Promenade", "Dusk views over water.", "Sunset", "1 hour", "Relaxing."),
          DestinationItineraryStop("07:00 PM", "Dinner & Rice Market Stroll", "Sample local food and buy aromatic Chinnor rice.", "Market", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Surya Mandir visit"),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Nagzira Tiger Sanctuary Safari",
        theme = "Tiger Reserve",
        stops = listOf(
          DestinationItineraryStop("06:00 AM", "Nagzira Wildlife Sanctuary Safari", "Morning jeep safari into deep teak forests to track tigers, leopards, and deer.", "Wildlife", "4 hours", "Advance booking required."),
          DestinationItineraryStop("11:00 AM", "Return & Refresh", "Check out or rest.", "Rest", "1 hour", "Lunch break."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local dishes.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Kachargadh Prehistoric Caves", "Explore ancient rock caves steeped in tribal lore.", "Heritage", "2.5 hours", "Salekasa tehsil."),
          DestinationItineraryStop("06:30 PM", "Return to Gondia", "Evening leisure.", "Rest", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Pratapgarh Fort trek"),
        estimatedBudgetInr = 2200
      ),
      DestinationDayPlan(
        dayNumber = 3,
        title = "Bird Watching & Departure",
        theme = "Nature & Culture",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Daregaon Wetland Bird Watching", "Spot winter migratory birds and waterfowl.", "Nature", "2 hours", "Early morning best."),
          DestinationItineraryStop("10:00 AM", "Shri Surya Mandir", "Spiritual visit before departure.", "Temple", "1 hour", "Peaceful."),
          DestinationItineraryStop("12:00 PM", "Lunch", "Traditional meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Gondia railway station.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Local sweet tasting"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Navegaon", "Eco Stay", "Navegaon Lake", "₹2,200 - ₹3,800 / night", listOf("Lake View", "AC", "Restaurant")),
      DestinationStayRecommendation("Hotel Skyline Gondia", "Comfort", "Station Road", "₹2,500 - ₹4,200 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Forest Rest House Nagzira", "Wildlife", "Nagzira Sanctuary", "₹1,200 - ₹2,000 / night", listOf("Jungle Stay", "Quiet", "Basic"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Gondia Chinnor Rice & Dal", "Famous fragrant local rice variety served with spicy dal and ghee.", true, true, "Local Mess", "₹120 - ₹180"),
      DestinationFoodItem("Vidarbha Patodi Rassa", "Spicy gram flour dumplings in red gravy.", true, true, "Gondia Dhabas", "₹140 - ₹200")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Nagpur-Raipur National Highway 53.",
      railAccess = "Gondia Junction is a major railway station on Howrah-Nagpur-Mumbai main line.",
      airAccess = "Gondia Birsi Airport / Nagpur Airport (160 km)."
    )
  )

  val bhandara = Destination(
    id = "dest_bhandara",
    name = "Bhandara",
    state = "Maharashtra",
    district = "Bhandara",
    tagline = "District of Lakes, Ambagad Fort & Brass Handicrafts",
    description = "A serene district in eastern Maharashtra known for its numerous sparkling lakes, historic hill forts like Ambagad, rich brass craft tradition, and proximity to Nagzira wildlife.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Ambagad Fort", "Bhandara Lakes Precinct", "Chandsuraj Dam", "Brahmani Temple", "Gawilghur Outposts", "Wainganga River Bridges", "Kohli Fort", "Town Brass Craft Bazaar"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.7f,
    highlights = listOf("Historic Hill Forts", "Sparkling Lakes", "Brass Craftsmanship", "Nature & Wildlife"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_bhandara_ambagad",
        name = "Ambagad Fort",
        category = "Fort",
        description = "A historic hill fort built by the Gond kings and later captured by Marathas, offering scenic trekking routes and sweeping views over lakes and forests.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Tumsar, Bhandara",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Morning Trek",
        mapQuery = "Ambagad Fort Bhandara"
      ),
      DestinationAttraction(
        id = "attr_bhandara_lakes",
        name = "Bhandara Lake Precinct",
        category = "Nature",
        description = "A network of picturesque natural and artificial water bodies attracting lotus blooms and migratory birds.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Bhandara Town Surroundings",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Golden Hour & Sunset",
        mapQuery = "Bhandara Lakes"
      ),
      DestinationAttraction(
        id = "attr_bhandara_chandsuraj",
        name = "Chandsuraj Dam & Reservoir",
        category = "Nature",
        description = "Scenic irrigation dam popular for peaceful picnics, sunset photography, and weekend outings.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Bhandara",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Late Afternoon",
        mapQuery = "Chandsuraj Dam Bhandara"
      ),
      DestinationAttraction(
        id = "attr_bhandara_brahmani",
        name = "Brahmani Temple",
        category = "Temple",
        description = "Ancient riverside temple dedicated to Goddess Brahmani, known for tranquil surroundings and architecture.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Brahmani, Bhandara",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Brahmani Temple Bhandara"
      ),
      DestinationAttraction(
        id = "attr_bhandara_kohli",
        name = "Kohli Fort Ruins",
        category = "Fort",
        description = "Historic fortifications perched on elevated ridges overlooking agricultural plains.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Kohli, Bhandara",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Kohli Fort Bhandara"
      ),
      DestinationAttraction(
        id = "attr_bhandara_brass_bazaar",
        name = "Traditional Brass Craft Bazaar",
        category = "Market",
        description = "Famous shopping precinct for intricate brass and copperware handmade by local artisans.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Bhandara Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "10:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Bhandara Brass Market"
      ),
      DestinationAttraction(
        id = "attr_bhandara_wainganga",
        name = "Wainganga River Bridge Viewpoint",
        category = "Nature",
        description = "Scenic river expanse crossing Bhandara, ideal for sunset photography and evening walks.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Bhandara Highway",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Wainganga Bridge Bhandara"
      ),
      DestinationAttraction(
        id = "attr_bhandara_park",
        name = "Gandhi Park Bhandara",
        category = "Nature",
        description = "Green public park in the heart of town for recreation and relaxation.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Bhandara",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Gandhi Park Bhandara"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Ambagad Fort & Lake Precinct",
        theme = "Forts & Nature",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Bhandara", "Poha and hot tea.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Ambagad Fort Trek", "Explore the historic hill fort near Tumsar and enjoy panoramic valley views.", "Fort", "3 hours", "Wear good walking shoes."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Bhandara Lake Precinct & Chandsuraj Dam", "Visit shimmering lakes and tranquil water reservoirs.", "Nature", "2 hours", "Scenic photography."),
          DestinationItineraryStop("05:30 PM", "Wainganga River Sunset", "Enjoy dusk views from the river bridge.", "Sunset", "1 hour", "Relaxing."),
          DestinationItineraryStop("07:00 PM", "Dinner & Brass Handicraft Shopping", "Shop for authentic brassware and dine out.", "Market", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Brahmani temple visit"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Temples & Departure",
        theme = "Culture & Heritage",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Brahmani Riverside Temple", "Morning prayers at the ancient temple.", "Temple", "1.5 hours", "Peaceful ambiance."),
          DestinationItineraryStop("10:30 AM", "Gandhi Park & Town Stroll", "Relax in local green spaces.", "Nature", "1.5 hours", "Leisurely morning."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Local food.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Departure", "Head to Nagpur or Gondia.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Kohli fort exploration"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Grand Bhandara", "Comfort", "Main Highway", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Surya", "Standard", "Station Road", "₹1,400 - ₹2,400 / night", listOf("AC", "Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Bhandara Special Spicy Misal", "Sprouted moth beans curry topped with farsan and served with pav.", true, true, "Town Chowk Stalls", "₹50 - ₹80"),
      DestinationFoodItem("Vidarbha Thali", "Zunka, bhakri, solkadhi, and seasonal veg.", true, true, "Local Mess", "₹120 - ₹180")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Nagpur-Raipur National Highway 53 (60 km from Nagpur).",
      railAccess = "Bhandara Road railway station on Howrah-Nagpur-Mumbai line.",
      airAccess = "Dr. Babasaheb Ambedkar International Airport, Nagpur (65 km)."
    )
  )

  val bhusawal = Destination(
    id = "dest_bhusawal",
    name = "Bhusawal",
    state = "Maharashtra",
    district = "Jalgaon",
    tagline = "Banana Capital, Railway Hub & Tapi River Heritage",
    description = "A prominent railway junction and commercial city in Khandesh renowned for producing world-famous Basrai bananas, scenic Tapi riverbanks, and historic temples.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Tapi River Ghats", "Bhusawal Banana Plantations", "Changdev Temple (Confluence)", "Thermal Power Station Precinct", "Sant Gadge Baba Mandir", "Khandesh Silk & Textile Market", "Adavad Fort (nearby)", "Patnadevi Heritage"),
    sampleBudgetPerDay = 1700,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.7f,
    highlights = listOf("Banana Plantations", "Major Railway Hub", "Tapi River Scenery", "Khandesh Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_bhusawal_tapi",
        name = "Tapi River Ghats",
        category = "Nature",
        description = "Serene riverbanks along the majestic Tapi River, offering peaceful morning rituals and sunset views.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Tapi River Bank, Bhusawal",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Tapi River Bhusawal"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_bananas",
        name = "Bhusawal Banana Orchards",
        category = "Nature",
        description = "Vast green plantations cultivating world-class sweet Basrai bananas, supplying markets across India.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Bhusawal Rural Belt",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Banana Orchards Bhusawal"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_changdev",
        name = "Changdev Temple (Purna-Tapi Sangam)",
        category = "Temple",
        description = "An ancient 14th-century stone temple situated at the holy confluence of the Purna and Tapi rivers.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Changdev (18 km from Bhusawal)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Changdev Temple Purna Tapi Sangam"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_thermal",
        name = "Bhusawal Thermal Power Station View",
        category = "Landmark",
        description = "Landmark industrial heritage installation illustrating Khandesh's power generation infrastructure.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Deepnagar, Bhusawal",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Daytime",
        mapQuery = "Bhusawal Thermal Power Station"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_gadgebaba",
        name = "Sant Gadge Baba Mandir",
        category = "Temple",
        description = "Revered social-spiritual temple dedicated to social reformer Sant Gadge Baba.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Bhusawal Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Sant Gadge Baba Mandir Bhusawal"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_market",
        name = "Khandesh Textile Bazaar",
        category = "Market",
        description = "Bustling local market famous for cotton textiles, local handicrafts, and fresh produce.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Bhusawal Bazaar",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Bhusawal Market"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_adavad",
        name = "Adavad Fort Ruins",
        category = "Fort",
        description = "Historical fortress remains situated near the Satpura foothills.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Adavad (near Bhusawal)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Adavad Fort Jalgaon"
      ),
      DestinationAttraction(
        id = "attr_bhusawal_park",
        name = "Railway Colony Heritage Park",
        category = "Park",
        description = "Well-maintained British-era railway colony garden featuring old steam locomotive displays.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Railway Colony, Bhusawal",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Railway Colony Bhusawal"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Tapi River & Banana Orchards",
        theme = "Nature & Agriculture",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Bhusawal", "Poha and hot tea near railway station.", "Breakfast", "1 hour", "Station area.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Bhusawal Banana Plantations Tour", "Explore lush banana orchards and learn about Basrai banana cultivation.", "Nature", "2 hours", "Friendly local farmers."),
          DestinationItineraryStop("12:00 PM", "Tapi River Ghats", "Visit peaceful riverbanks and historic shrines.", "Nature", "1.5 hours", "Scenic views."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional Khandeshi Thali with Shev Bhaji.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Changdev Temple Excursion", "Visit the 14th-century stone temple at Purna-Tapi river confluence.", "Temple", "2 hours", "18 km from town."),
          DestinationItineraryStop("06:30 PM", "Railway Heritage Park & Dinner", "Evening stroll and local dining.", "Park", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Thermal power plant viewpoint"),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Khandesh Markets & Departure",
        theme = "Shopping & Culture",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Khandesh Textile Bazaar", "Shop for local fabrics and fresh bananas/chips.", "Market", "2 hours", "Vibrant local commerce."),
          DestinationItineraryStop("11:00 AM", "Sant Gadge Baba Mandir", "Peaceful morning prayers.", "Temple", "1 hour", "Spiritual stop."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Khandeshi meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Bhusawal Junction for onward train.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Adavad fort excursion"),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel President Bhusawal", "Comfort", "Station Road", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Surya Palm", "Standard", "Main Road", "₹1,400 - ₹2,400 / night", listOf("AC", "Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Khandeshi Shev Bhaji & Roti", "Spicy gathiya/shev curry cooked with authentic Khandeshi black masala.", true, true, "Bhusawal Dhabas", "₹130 - ₹200"),
      DestinationFoodItem("Fresh Bhusawal Basrai Bananas", "World-renowned sweet, nutrient-rich bananas.", true, true, "Local Fruit Markets", "₹40 / dozen")
    ),
    transportGuide = DestinationTransportGuide(
      roadAccess = "Connected via Jalgaon-Bhusawal State Highway.",
      railAccess = "Bhusawal Junction is one of the busiest and most important railway divisions in Central India.",
      airAccess = "Jalgaon Airport (30 km) or Aurangabad Airport (160 km)."
    )
  )

  val allBatch6Destinations: List<Destination> = listOf(
    wardha,
    yavatmal,
    washim,
    buldhana,
    hingoli,
    dharashiv,
    gadchiroli,
    gondia,
    bhandara,
    bhusawal
  )
}
