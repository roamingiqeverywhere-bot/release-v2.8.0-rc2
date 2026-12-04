package com.example.data

/**
 * Curated destination guides for Batch 7 of Maharashtra destinations (61 to 70):
 * Akole, Morgaon (Baramati), Bhor, Chalisgaon, Anjarle, Alandi (Dehu),
 * Wai, Pratapgad, Mahad, and Shrivardhan (extended).
 */
object CuratedMaharashtraBatch7 {

  val akole = Destination(
    id = "dest_akole",
    name = "Akole",
    state = "Maharashtra",
    district = "Ahilyanagar (Ahmednagar)",
    tagline = "Gateway to Kalsubai Peak, Ghatghar Dam & Pravara Valley",
    description = "A scenic mountainous taluka in Ahmednagar district nestled in the Sahyadri ranges. Famed for Ghatghar scenic dam, Bhandardara backwaters, Arthur Lake, Amruteshwar Temple in Ratanwadi, and trekking trails to Kalsubai and Ratangad.",
    bestTimeToVisit = "June to March (Lush greenery in monsoon; pleasant winter)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Amruteshwar Temple Ratanwadi", "Ghatghar Dam & Kokankada View", "Kalsubai Peak Trek", "Ratangad Fort", "Wilson Dam", "Randha Falls", "Bhandardara Lake", "Sandhan Valley"),
    sampleBudgetPerDay = 1800,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.8f,
    highlights = listOf("Ancient Temples", "Sahyadri Treks", "Waterfalls & Dams", "Valley Views"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_akole_amruteshwar",
        name = "Amruteshwar Temple Ratanwadi",
        category = "Temple",
        description = "An exquisite 9th-century Hemadpanti Shiva temple built by the Silhara dynasty, featuring intricate stone carvings and wooden pillars.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Ratanwadi, Akole",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Amruteshwar Temple Ratanwadi Akole"
      ),
      DestinationAttraction(
        id = "attr_akole_ghatghar",
        name = "Ghatghar Dam & Viewpoints",
        category = "Nature",
        description = "A massive engineering marvel situated on the edge of the Sahyadri escarpment, offering breathtaking views into Konkan valleys.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Ghatghar, Akole",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Post-monsoon / Morning",
        mapQuery = "Ghatghar Dam Akole"
      ),
      DestinationAttraction(
        id = "attr_akole_ratangad",
        name = "Ratangad Fort",
        category = "Fort",
        description = "A historic hill fortress overlooking Bhandardara lake, famous for its natural rock 'nedhe' (eye) and panoramic views.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Ratanwadi / Akole",
        visitDuration = "4 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Early Morning Trek",
        mapQuery = "Ratangad Fort Ratanwadi"
      ),
      DestinationAttraction(
        id = "attr_akole_sandhan",
        name = "Sandhan Valley",
        category = "Adventure",
        description = "The 'Valley of Shadows', a spectacular canyon in the Sahyadri range known for rappelling, camping, and deep rock crevices.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Samrad, Akole",
        visitDuration = "4 hours",
        entryFee = "Trek registration",
        openingHours = "Daylight (Guided treks recommended)",
        bestTime = "October to May",
        mapQuery = "Sandhan Valley Samrad Akole"
      ),
      DestinationAttraction(
        id = "attr_akole_randha",
        name = "Randha Falls",
        category = "Nature",
        description = "A magnificent 170-foot waterfall on the Pravara River plunging into a deep gorge.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Bhandardara, Akole",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Monsoon & Post-monsoon",
        mapQuery = "Randha Falls Bhandardara"
      ),
      DestinationAttraction(
        id = "attr_akole_wilson_dam",
        name = "Wilson Dam & Arthur Lake",
        category = "Nature",
        description = "One of India's oldest earth dams built in 1910, featuring cascading overflow channels and serene boat rides.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Bhandardara, Akole",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Evening",
        mapQuery = "Wilson Dam Bhandardara"
      ),
      DestinationAttraction(
        id = "attr_akole_umbrella_falls",
        name = "Umbrella Falls",
        category = "Nature",
        description = "Unique umbrella-shaped waterfall created when water gushes out of Wilson dam sluice gates during monsoon/spillway overflow.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Bhandardara",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Seasonal (Monsoon months)",
        bestTime = "July to October",
        mapQuery = "Umbrella Falls Bhandardara"
      ),
      DestinationAttraction(
        id = "attr_akole_town_temple",
        name = "Akole Town Marleshwar Temple",
        category = "Temple",
        description = "Revered local shrine reflecting traditional architecture and peaceful spiritual vibes.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Akole Town Center",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Akole Town Temple"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Ancient Temples & Bhandardara Lakes",
        theme = "Heritage & Waters",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Akole", "Poha and hot chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Visit Amruteshwar Temple Ratanwadi", "Explore the 9th-century Hemadpanti stone carvings by boat across lake or scenic drive.", "Temple", "2.5 hours", "Scenic boat ride available."),
          DestinationItineraryStop("12:30 PM", "Lunch near Bhandardara", "Local Maharashtrian Thali with fresh lake fish or vegetarian meal.", "Food", "1.5 hours", "Lake view restaurants.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Wilson Dam & Umbrella Falls", "Walk along historic dam structure and enjoy waterfall vistas.", "Nature", "2 hours", "Great photo spots."),
          DestinationItineraryStop("05:00 PM", "Randha Falls Sunset", "Witness the roaring waterfall at dusk.", "Sunset", "1 hour", "Mesmerizing views."),
          DestinationItineraryStop("07:00 PM", "Dinner & Lakeside Camp", "Enjoy local dinner and stargazing.", "Food", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Ghatghar viewpoint visit"),
        estimatedBudgetInr = 1700
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Ratangad Trek or Sandhan Valley",
        theme = "Adventure & Treks",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Ratangad Fort Trek", "Morning trek to Ratangad fort and natural rock needle eye.", "Trek", "4 hours", "Carry water and snacks."),
          DestinationItineraryStop("11:30 AM", "Return & Refresh", "Pack bags and check out.", "Rest", "1 hour", "Rest at base."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local Maharashtrian meal.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Nashik or Pune.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Sandhan Valley canyon walk"),
        estimatedBudgetInr = 1900
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Bhandardara", "Comfort", "Lake Shore", "₹2,500 - ₹4,200 / night", listOf("Lake View", "AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Anand Resort Bhandardara", "Scenic", "Near Wilson Dam", "₹2,000 - ₹3,500 / night", listOf("Mountain View", "Restaurant", "Garden")),
      DestinationStayRecommendation("Samrad Village Campsite", "Adventure", "Sandhan Valley Base", "₹1,000 - ₹1,800 / night", listOf("Tents", "Campfire", "Meals"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Bhandardara Lake Fish Curry", "Fresh catch from Arthur Lake cooked in spicy Konkani-Khandeshi masala.", false, true, "Lakeside Eateries", "₹220 - ₹320"),
      DestinationFoodItem("Maharashtrian Pithla Bhakri", "Gram flour curry with jowar roti and raw onion.", true, true, "Local Mess", "₹110 - ₹160")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Nashik-Pune Highway and Akole-Sangamner roads.",
      byBus = "MSRTC buses available from Akole and Sangamner bus stands.",
      byTrain = "Nashik Road (75 km) or Igatpuri (45 km) are nearest railheads.",
      byAir = "Nashik Airport (80 km) or Pune Airport (160 km)."
    )
  )

  val morgaon = Destination(
    id = "dest_morgaon",
    name = "Morgaon (Baramati)",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Prime Ashtavinayak Shrine of Mayureshwar & Agricultural Hub",
    description = "A spiritually significant town in Pune district housing the Mayureshwar Temple, the starting and ending point of the revered Ashtavinayak pilgrimage tour. Surrounded by fertile agricultural plains of Baramati.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Mayureshwar Temple Morgaon", "Baramati Nira River Ghats", "Karha River Confluence", "Bhuleshwar Ancient Temple", "Sharad Pawar Agricultural Science Center", "Baramati MIDC Precinct", "Malegaon Fort (Baramati)", "Morgaon Sanctuary"),
    sampleBudgetPerDay = 1700,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.8f,
    highlights = listOf("Ashtavinayak Pilgrimage", "Ancient Temples", "Agri-Tourism", "River Confluence"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_morgaon_mayureshwar",
        name = "Mayureshwar Temple Morgaon",
        category = "Temple",
        description = "The premier temple of the Ashtavinayak circuit, dedicated to Lord Ganesha as Mayureshwar, featuring black stone architecture and four gateways guarded by Nandi.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Morgaon, Baramati",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 10:00 PM",
        bestTime = "Early Morning Darshan",
        mapQuery = "Mayureshwar Temple Morgaon"
      ),
      DestinationAttraction(
        id = "attr_morgaon_bhuleshwar",
        name = "Bhuleshwar Ancient Temple",
        category = "Temple",
        description = "A 13th-century hill-top Shiva temple built with black basalt rock, featuring exquisite carvings and secret underground chambers.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Malshiras / Bhuleshwar Hills",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning / Sunset",
        mapQuery = "Bhuleshwar Temple Baramati"
      ),
      DestinationAttraction(
        id = "attr_morgaon_nira",
        name = "Nira River Ghats Baramati",
        category = "Nature",
        description = "Serene riverside ghats along the Nira River offering peaceful evening walks and ritual gatherings.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Baramati Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Nira River Baramati"
      ),
      DestinationAttraction(
        id = "attr_morgaon_malegaon_baramati",
        name = "Malegaon Fort Baramati",
        category = "Fort",
        description = "Historic fort ruins depicting Maratha empire administration and defense structures.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Malegaon, Baramati",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Malegaon Fort Baramati"
      ),
      DestinationAttraction(
        id = "attr_morgaon_agri",
        name = "Agricultural Technology Park Baramati",
        category = "Education",
        description = "State-of-the-art agricultural demonstration center showcasing advanced drip irrigation, horticulture, and dairy farming.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Baramati",
        visitDuration = "2 hours",
        entryFee = "₹20",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Krishi Vigyan Kendra Baramati"
      ),
      DestinationAttraction(
        id = "attr_morgaon_siddheshwar",
        name = "Siddheshwar Temple Baramati",
        category = "Temple",
        description = "Ancient riverside temple dedicated to Lord Shiva with serene stone steps.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Baramati",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening Aarti",
        mapQuery = "Siddheshwar Temple Baramati"
      ),
      DestinationAttraction(
        id = "attr_morgaon_market",
        name = "Baramati Jaggery Market",
        category = "Market",
        description = "One of Maharashtra's largest wholesale jaggery (gul) trading markets, known for pure organic cane jaggery.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Baramati Market Yard",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 07:00 PM",
        bestTime = "Daylight",
        mapQuery = "Baramati Jaggery Market"
      ),
      DestinationAttraction(
        id = "attr_morgaon_park",
        name = "Gandhi Park Morgaon",
        category = "Nature",
        description = "Town garden providing pleasant recreation and relaxation for pilgrims and visitors.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Morgaon",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Gandhi Park Morgaon"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Mayureshwar Darshan & Bhuleshwar",
        theme = "Temple Circuit",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Morgaon", "Local Poha and misal.", "Breakfast", "1 hour", "Near temple.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Mayureshwar Temple Morgaon", "Perform sacred darshan at the prime Ashtavinayak shrine.", "Temple", "2.5 hours", "Traditional attire preferred."),
          DestinationItineraryStop("12:00 PM", "Travel to Bhuleshwar Hills", "Scenic drive to the 13th-century hilltop Shiva temple.", "Transit", "45 mins", "Winding hill road."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", "Local eateries.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Bhuleshwar Temple Exploration", "Admire exquisite rock-cut bas-relief sculptures and ancient sanctum.", "Temple", "2 hours", "Panoramic valley views."),
          DestinationItineraryStop("06:00 PM", "Nira River Ghats Sunset", "Evening stroll by the river.", "Sunset", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Agricultural Tech Park tour"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Baramati Agri & Jaggery Tour",
        theme = "Culture & Markets",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Baramati Jaggery Market", "Explore wholesale cane jaggery market and buy organic gul.", "Market", "1.5 hours", "Fascinating local trade."),
          DestinationItineraryStop("10:30 AM", "Agricultural Technology Park", "Learn about modern greenhouse farming and dairy innovations.", "Education", "2 hours", "KVK Baramati campus."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Local Maharashtrian meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Departure", "Head to Pune or Solapur.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Siddheshwar temple visit"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Vidya Baramati", "Comfort", "Station Road", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("MTDC Pilgrim Niwas Morgaon", "Spiritual", "Near Temple", "₹1,000 - ₹1,800 / night", listOf("Clean", "Quiet", "Temple Proximity")),
      DestinationStayRecommendation("Hotel Executive Baramati", "Standard", "MIDC Road", "₹1,500 - ₹2,500 / night", listOf("AC", "Clean Rooms"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Baramati Organic Jaggery (Gul)", "Pure golden sugarcane jaggery infused with dry fruits and cardamom.", true, true, "Baramati Market Yard", "₹80 / kg"),
      DestinationFoodItem("Maharashtrian Puran Poli", "Sweet flatbread served with warm cow ghee and amti.", true, true, "Local Mess", "₹60")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Pune-Solapur Highway and Daund-Baramati roads.",
      byBus = "Frequent MSRTC buses from Pune Swargate and Baramati bus stand.",
      byTrain = "Baramati and Daund railway junctions provide excellent rail connectivity.",
      byAir = "Pune International Airport (85 km)."
    )
  )

  val bhor = Destination(
    id = "dest_bhor",
    name = "Bhor",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Royal Capital of Pant Sachiv, Rajgad Fort & Bhatghar Dam",
    description = "A historically illustrious hill town in Pune district, serving as the former capital of the princely state of Bhor ruled by the Pant Sachiv dynasty. Famous for Rajgad and Torna forts, Bhatghar lake, and grand royal palaces.",
    bestTimeToVisit = "June to March",
    imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=800",
    attractions = listOf("Rajgad Fort", "Torna Fort", "Bhor Rajwada (Palace)", "Bhatghar Dam & Lake", "Nira Deoghar Dam", "Kapurhol Ghats", "Shiva Temple Bhor", "Kenjalgad Fort (nearby)"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Maratha Capital Forts", "Royal Palace", "Scenic Dams", "Sahyadri Treks"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_bhor_rajgad",
        name = "Rajgad Fort",
        category = "Fort",
        description = "The premier capital fort of Chhatrapati Shivaji Maharaj for over 25 years, featuring massive machis (plateau bastions), Sanjivani Machi, and Padmavati temple.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Gunjavane, Bhor",
        visitDuration = "5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Early Morning Trek (Monsoon/Winter)",
        mapQuery = "Rajgad Fort Bhor Pune"
      ),
      DestinationAttraction(
        id = "attr_bhor_torna",
        name = "Torna Fort (Prachandgad)",
        category = "Fort",
        description = "The first fort captured by Shivaji Maharaj at age 16 in 1646, standing as the highest hill fort in Pune district.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Velhe / Bhor border",
        visitDuration = "4 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning Trek",
        mapQuery = "Torna Fort Pune"
      ),
      DestinationAttraction(
        id = "attr_bhor_palace",
        name = "Bhor Rajwada (Pant Sachiv Palace)",
        category = "Heritage",
        description = "The historic royal palace of the Pant Sachiv rulers showcasing grand colonial-Maratha architecture, royal durbars, and historical artifacts.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Bhor Town",
        visitDuration = "1.5 hours",
        entryFee = "₹50",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Bhor Rajwada Palace"
      ),
      DestinationAttraction(
        id = "attr_bhor_bhatghar",
        name = "Bhatghar Dam & Reservoir",
        category = "Nature",
        description = "A massive British-era gravity dam built across the Yelwandi River, creating a vast shimmering blue lake surrounded by hills.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Bhor, Pune",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Sunset",
        mapQuery = "Bhatghar Dam Bhor"
      ),
      DestinationAttraction(
        id = "attr_bhor_nira",
        name = "Nira Deoghar Dam Backwaters",
        category = "Nature",
        description = "Scenic backwater expanse nestled in Sahyadri foothills, popular for photography and quiet picnics.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Bhor taluka",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Post-monsoon",
        mapQuery = "Nira Deoghar Dam Bhor"
      ),
      DestinationAttraction(
        id = "attr_bhor_shiva_temple",
        name = "Bhor Rameshwar Temple",
        category = "Temple",
        description = "Ancient riverside stone temple featuring intricate architecture and calm spiritual ambiance.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Bhor Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Rameshwar Temple Bhor"
      ),
      DestinationAttraction(
        id = "attr_bhor_market",
        name = "Bhor Town Bazaar",
        category = "Market",
        description = "Traditional local market offering Maharashtrian handlooms, spices, and fresh local produce.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Bhor",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Bhor Market"
      ),
      DestinationAttraction(
        id = "attr_bhor_park",
        name = "Rajwada Garden",
        category = "Nature",
        description = "Public garden near the royal palace offering green lawns and leisure spots.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Bhor",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Rajwada Garden Bhor"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Royal Palace & Bhatghar Lake",
        theme = "History & Scenery",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Bhor", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Bhor Rajwada (Pant Sachiv Palace)", "Explore the historic royal palace, durbar hall, and royal heirlooms.", "Heritage", "2 hours", "Guided tour available."),
          DestinationItineraryStop("12:00 PM", "Bhor Rameshwar Temple", "Visit the ancient riverside temple.", "Temple", "1 hour", "Peaceful vibes."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Bhatghar Dam & Reservoir", "Walk along the British-era dam wall and enjoy blue lake vistas.", "Nature", "2 hours", "Great photo opportunities."),
          DestinationItineraryStop("06:00 PM", "Sunset over Lake", "Evening relaxation by the backwaters.", "Sunset", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Nira Deoghar backwaters visit"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Rajgad or Torna Fort Trek",
        theme = "Fort Trekking",
        stops = listOf(
          DestinationItineraryStop("06:30 AM", "Rajgad Fort Trek", "Drive to Gunjavane base and embark on the historic trek to Rajgad fort.", "Trek", "5 hours", "Sturdy trekking shoes required."),
          DestinationItineraryStop("12:00 PM", "Descent & Refresh", "Return to base village.", "Rest", "1 hour", "Rest."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Authentic Maharashtrian rural meal at base dhaba.", "Food", "1.5 hours", "Zunka bhakar.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head back to Pune.", "Transit", "1.5 hours")
        ),
        alternativeOptions = listOf("Option A: Torna fort trek"),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Royal Palace Bhor", "Comfort", "Near Rajwada", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("MTDC Holiday Resort Bhatghar", "Scenic", "Lake View", "₹2,000 - ₹3,500 / night", listOf("Lake View", "Garden", "Meals")),
      DestinationStayRecommendation("Base Village Homestay Rajgad", "Budget", "Gunjavane", "₹800 - ₹1,500 / night", listOf("Home Cooked Food", "Basic", "Authentic"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Bhor Rural Zunka Bhakar", "Traditional Maharashtrian gram flour curry with crispy jowar rotis and raw onion.", true, true, "Base Village Dhabas", "₹110 - ₹160"),
      DestinationFoodItem("Ukadiche Modak", "Steamed rice dumplings stuffed with fresh coconut and jaggery.", true, true, "Bhor Sweet Marts", "₹30 / pc")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Pune-Bangalore Highway (NH 48) via Kapurhol to Bhor (50 km from Pune).",
      byBus = "Frequent MSRTC buses from Pune Swargate bus stand to Bhor.",
      byTrain = "Pune Junction (52 km).",
      byAir = "Pune International Airport (65 km)."
    )
  )

  val chalisgaon = Destination(
    id = "dest_chalisgaon",
    name = "Chalisgaon",
    state = "Maharashtra",
    district = "Jalgaon",
    tagline = "Gateway to Patnadevi, Pitalkhora Rock-Cut Caves & Kanakeshwar",
    description = "A historic taluka in Jalgaon district located at the foothills of the Ajanta and Satmala ranges. Famed for the ancient 2nd-century BC Pitalkhora Buddhist caves, Patnadevi forest sanctuary, and historic temples.",
    bestTimeToVisit = "October to March (Post-monsoon waterfalls are spectacular)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Pitalkhora Rock-Cut Caves", "Patnadevi Temple & Forest", "Kanakeshwar Temple", "Ghatburdhan Waterfalls", "Bhadgaon Road Temples", "Hateshwar Temple", "Chalisgaon Fort Ruins", "Girna Dam (nearby)"),
    sampleBudgetPerDay = 1700,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.8f,
    highlights = listOf("Ancient Buddhist Caves", "Sahyadri & Satmala Forests", "Historic Temples", "Scenic Waterfalls"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_chalisgaon_pitalkhora",
        name = "Pitalkhora Rock-Cut Caves",
        category = "Heritage",
        description = "One of the oldest groups of rock-cut Buddhist caves in India, dating from the 2nd century BC, featuring magnificent Chaitya halls, Viharas, and ancient elephant sculptures.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Satmala Hills, Chalisgaon",
        visitDuration = "3.5 hours",
        entryFee = "₹25",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Morning (Short hike down the ravine)",
        mapQuery = "Pitalkhora Caves Chalisgaon"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_patnadevi",
        name = "Patnadevi Temple & Forest",
        category = "Temple",
        description = "An ancient temple dedicated to Goddess Patnadevi, set amidst a dense wildlife sanctuary where mathematician Bhaskaracharya lived and wrote astronomical treatises.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Patna, Chalisgaon",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Patnadevi Temple Chalisgaon"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_kanakeshwar",
        name = "Kanakeshwar Temple",
        category = "Temple",
        description = "Historic stone temple known for serene spiritual environment and beautiful surrounding hills.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Chalisgaon",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Kanakeshwar Temple Chalisgaon"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_waterfall",
        name = "Patna Waterfalls",
        category = "Nature",
        description = "Stunning seasonal forest waterfalls cascading over basalt rocks inside Patnadevi sanctuary.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Patna Forest",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Monsoon & Post-monsoon",
        mapQuery = "Patna Waterfall Chalisgaon"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_hateshwar",
        name = "Hateshwar Temple",
        category = "Temple",
        description = "Revered local shrine dedicated to Lord Shiva, popular during Maha Shivratri.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Chalisgaon Town",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening Aarti",
        mapQuery = "Hateshwar Temple Chalisgaon"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_girna",
        name = "Girna Dam Viewpoint",
        category = "Nature",
        description = "Picturesque reservoir offering serene water views and bird watching.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Nandgaon / Chalisgaon border",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Sunset",
        mapQuery = "Girna Dam Chalisgaon"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_market",
        name = "Chalisgaon Town Bazaar",
        category = "Market",
        description = "Bustling Khandeshi market offering local cotton textiles, spices, and sweets.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Chalisgaon",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Chalisgaon Market"
      ),
      DestinationAttraction(
        id = "attr_chalisgaon_park",
        name = "Gandhi Udyan Chalisgaon",
        category = "Nature",
        description = "Green public park in the town center for relaxation.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Chalisgaon",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Gandhi Udyan Chalisgaon"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Pitalkhora Rock-Cut Buddhist Caves",
        theme = "Ancient Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Chalisgaon", "Poha and hot chai.", "Breakfast", "1 hour", "Station road.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Pitalkhora Caves Excursion", "Drive to Satmala hills and explore the magnificent 2nd-century BC rock-cut Buddhist caves and waterfall ravine.", "Heritage", "3.5 hours", "Carry water and wear walking shoes."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Traditional Khandeshi meal.", "Food", "1.5 hours", "Local dhaba.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Kanakeshwar Temple Visit", "Explore the historic stone temple.", "Temple", "1.5 hours", "Peaceful surroundings."),
          DestinationItineraryStop("05:00 PM", "Hateshwar Temple Evening Aarti", "Witness evening prayers in town.", "Temple", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Girna Dam sunset visit"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Patnadevi Sanctuary & Waterfalls",
        theme = "Forests & History",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Patnadevi Temple & Forest Sanctuary", "Drive to Patnadevi forest, visit ancient temple and historic astronomy heritage site.", "Heritage", "2.5 hours", "Rich biodiversity."),
          DestinationItineraryStop("11:30 AM", "Patna Forest Waterfalls", "Explore cascading forest streams and waterfalls.", "Nature", "1.5 hours", "Scenic views."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Khandeshi Thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Jalgaon or Dhule.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Town textile market shopping"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel President Chalisgaon", "Comfort", "Station Road", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Hotel Raj Palace", "Standard", "Main Road", "₹1,200 - ₹2,200 / night", listOf("Clean Rooms", "24/7 Desk")),
      DestinationStayRecommendation("Forest Rest House Patnadevi", "Eco Stay", "Patna Forest", "₹1,000 - ₹1,800 / night", listOf("Nature", "Quiet"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Khandeshi Shev Bhaji & Bajra Bhakri", "Spicy gathiya curry with pearl millet flatbread and black masala.", true, true, "Chalisgaon Dhabas", "₹120 - ₹180"),
      DestinationFoodItem("Khandeshi Bharit", "Smoky roasted eggplant preparation with garlic and peanut oil.", true, true, "Local Mess", "₹110 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Dhule-Chalisgaon State Highway and Aurangabad-Chalisgaon roads.",
      byBus = "Frequent MSRTC buses from Chalisgaon bus stand.",
      byTrain = "Chalisgaon Junction is a major railway station on Mumbai-Bhusawal line.",
      byAir = "Jalgaon Airport (70 km) or Aurangabad Airport (90 km)."
    )
  )

  val anjarle = Destination(
    id = "dest_anjarle",
    name = "Anjarle",
    state = "Maharashtra",
    district = "Ratnagiri",
    tagline = "Kadyavarcha Ganpati, Pristine Beaches & Olive Ridley Turtles",
    description = "A serene coastal village in Ratnagiri district renowned for the cliffside 'Kadyavarcha Ganpati' temple, untouched white-sand beaches, coconut-betel nut groves, and Olive Ridley turtle nesting conservation.",
    bestTimeToVisit = "October to May (Turtle hatching season December to March)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Kadyavarcha Ganpati Temple", "Anjarle Beach", "Suvarnadurg Fort (Boat view)", "Jog River Estuary", "Turtle Nesting Conservation Point", "Kanakadurga Fort", "Ganesh Mandir Beach", "Local Coconut Groves"),
    sampleBudgetPerDay = 1700,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.9f,
    highlights = listOf("Cliffside Ganesha Temple", "Pristine Turtle Beach", "Konkan Backwaters", "Seafood & Hospitality"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_anjarle_ganpati",
        name = "Kadyavarcha Ganpati Temple",
        category = "Temple",
        description = "A famous 18th-century cliffside temple dedicated to Lord Ganesha, perched atop a hill overlooking the Arabian Sea and Jog river mouth.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Cliff Hill, Anjarle",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning / Sunset",
        mapQuery = "Kadyavarcha Ganpati Temple Anjarle"
      ),
      DestinationAttraction(
        id = "attr_anjarle_beach",
        name = "Anjarle Beach",
        category = "Beach",
        description = "A pristine, clean, and uncrowded white-sand beach flanked by green hills and gentle blue waves.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Anjarle Shoreline",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Early Morning & Sunset",
        mapQuery = "Anjarle Beach Ratnagiri"
      ),
      DestinationAttraction(
        id = "attr_anjarle_turtles",
        name = "Turtle Nesting Conservation Point",
        category = "Nature",
        description = "Protected coastal nesting site where Olive Ridley sea turtles lay eggs, with annual hatchling release festivals in winter.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Anjarle Beach",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "December to March (Morning hatchling release)",
        mapQuery = "Turtle Nesting Anjarle"
      ),
      DestinationAttraction(
        id = "attr_anjarle_suvarnadurg",
        name = "Suvarnadurg Sea Fort (Viewpoint)",
        category = "Fort",
        description = "Historic Maratha sea fort built on an island off the coast of Harnai-Anjarle, former naval base of Kanhoji Angre.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Harnai / Anjarle Coast",
        visitDuration = "1.5 hours",
        entryFee = "Free (Boat hire available)",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Suvarnadurg Fort Harnai Anjarle"
      ),
      DestinationAttraction(
        id = "attr_anjarle_jog_river",
        name = "Jog River Estuary",
        category = "Nature",
        description = "Scenic river meeting the sea, surrounded by mangrove forests and local fishing boats.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Anjarle Creek",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Jog River Anjarle"
      ),
      DestinationAttraction(
        id = "attr_anjarle_kanakadurga",
        name = "Kanakadurga Fort",
        category = "Fort",
        description = "Smaller land fort adjacent to Suvarnadurg complex overlooking the fish market and harbour.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Harnai",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Kanakadurga Fort Harnai"
      ),
      DestinationAttraction(
        id = "attr_anjarle_market",
        name = "Harnai Fish Market",
        category = "Market",
        description = "Famous evening fish auction market where fresh catch is auctioned right on the beach.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Harnai (3 km from Anjarle)",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "04:30 PM - 06:30 PM",
        bestTime = "Evening",
        mapQuery = "Harnai Fish Market"
      ),
      DestinationAttraction(
        id = "attr_anjarle_grove",
        name = "Anjarle Palm Groves",
        category = "Nature",
        description = "Dense shaded plantations of coconut and betel nut providing tranquil village walks.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Anjarle Village",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Anjarle Village"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Cliffside Ganesha & Pristine Beach",
        theme = "Spiritual & Coastal",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Anjarle", "Hot Poha and Ukadiche Modak with tea.", "Breakfast", "1 hour", "Village homestay.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Kadyavarcha Ganpati Temple", "Visit the famous cliffside Ganesha temple with sweeping sea views.", "Temple", "1.5 hours", "Stairs leading up hill."),
          DestinationItineraryStop("11:30 AM", "Anjarle Beach Stroll", "Walk along the white sand beach and explore turtle nesting zones.", "Beach", "2 hours", "Clean coastal air."),
          DestinationItineraryStop("01:30 PM", "Lunch - Authentic Konkani Seafood", "Fresh Surmai / Pomfret fish thali with Solkadhi and rice.", "Food", "1.5 hours", "Local beachside homestay.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Jog River Estuary & Mangroves", "Explore the scenic river mouth and local fishing boats.", "Nature", "1.5 hours", "Peaceful views."),
          DestinationItineraryStop("05:30 PM", "Sunset at Anjarle Beach", "Watch the golden sun sink into the Arabian Sea.", "Sunset", "1.5 hours", "Stunning photography.")
        ),
        alternativeOptions = listOf("Option A: Visit Suvarnadurg fort viewpoint"),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Harnai Fish Market & Departure",
        theme = "Culture & Market",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Explore Anjarle Palm Groves", "Morning walk through coconut and betel nut plantations.", "Nature", "1.5 hours", "Refreshing breeze."),
          DestinationItineraryStop("11:00 AM", "Kanakadurga Fort Visit", "Explore historic coastal fort and harbour views.", "Fort", "1 hour", "Near Harnai."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Konkani vegetarian thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Dapoli or Mumbai/Pune.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Extended beach relaxation"),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Anjarle Beach Homestay", "Homestay", "Near Beach", "₹1,800 - ₹3,000 / night", listOf("Sea View", "Home Cooked Seafood", "WiFi", "Verandah")),
      DestinationStayRecommendation("Konkan Nest Resort", "Comfort", "Anjarle Village", "₹2,200 - ₹3,800 / night", listOf("AC", "Garden", "Restaurant", "Parking")),
      DestinationStayRecommendation("Green Palm Villa", "Villa", "Plantation Road", "₹2,500 - ₹4,000 / night", listOf("Ac", "Kitchenette", "Peaceful"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Surmai Fry", "Kingfish marinated in spicy red kachri masala and shallow fried.", false, true, "Anjarle Beach Stalls", "₹240 - ₹350"),
      DestinationFoodItem("Solkadhi", "Digestive pink drink made from fresh coconut milk and kokum.", true, true, "All Konkani Meals", "₹40")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Mumbai-Goa Highway (NH 66) via Mahad-Dapoli-Anjarle (220 km from Mumbai).",
      byBus = "MSRTC buses from Dapoli and Mumbai to Anjarle.",
      byTrain = "Khed railway station (45 km).",
      byAir = "Pune Airport (180 km) or Mumbai Airport (220 km)."
    )
  )

  val alandi = Destination(
    id = "dest_alandi",
    name = "Alandi (Dehu)",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Sacred Varkari Pilgrimage Center of Sant Dnyaneshwar & Sant Tukaram",
    description = "Profoundly sacred twin pilgrimage towns on the banks of the Indrayani River near Pune. Alandi houses the Samadhi shrine of Sant Dnyaneshwar, while Dehu is the holy birthplace and abode of Sant Tukaram Maharaj.",
    bestTimeToVisit = "October to March (Ashadhi & Kartiki Ekadashi festivals are grand)",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Sant Dnyaneshwar Maharaj Sansthan Alandi", "Indrayani River Ghats", "Sant Tukaram Maharaj Sansthan Dehu", "Bhandara Hill Dehu", "Chopada Mandir", "Ajintha Ghat", "Vishram Bagh Alandi", "Pune Sant Trail"),
    sampleBudgetPerDay = 1600,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.9f,
    highlights = listOf("Varkari Spiritual Heritage", "Holy Samadhi Shrines", "Indrayani River Ghats", "Devotional Bhajans"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_alandi_samadhi",
        name = "Sant Dnyaneshwar Samadhi Temple Alandi",
        category = "Temple",
        description = "The holy sanctum and Samadhi shrine of 13th-century saint Sant Dnyaneshwar who wrote Dnyaneshwari, drawing millions of Varkari pilgrims.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Alandi Town, Pune",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "04:00 AM - 10:00 PM",
        bestTime = "Early Morning / Dindi Days",
        mapQuery = "Sant Dnyaneshwar Samadhi Alandi"
      ),
      DestinationAttraction(
        id = "attr_alandi_indrayani",
        name = "Indrayani River Ghats Alandi",
        category = "Nature",
        description = "Sacred river ghats where devotees take holy dips, perform daily aartis, and feed fish in tranquil waters.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Alandi Riverfront",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset Aarti (07:00 PM)",
        mapQuery = "Indrayani River Ghats Alandi"
      ),
      DestinationAttraction(
        id = "attr_dehu_tukaram",
        name = "Sant Tukaram Maharaj Sansthan Dehu",
        category = "Temple",
        description = "The revered temple and sanctum dedicated to Saint Tukaram, composer of immortal Abhangas, located in twin town Dehu.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Dehu Town (15 km from Alandi)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning",
        mapQuery = "Sant Tukaram Temple Dehu"
      ),
      DestinationAttraction(
        id = "attr_dehu_bhandara",
        name = "Bhandara Hill Dehu",
        category = "Temple",
        description = "Scenic hilltop shrine where Sant Tukaram composed his abhangas and experienced divine visions.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Bhandara Hill, Dehu",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Sunset",
        mapQuery = "Bhandara Hill Dehu"
      ),
      DestinationAttraction(
        id = "attr_alandi_chopada",
        name = "Chopada Mandir",
        category = "Temple",
        description = "Historic temple where original manuscripts of Dnyaneshwari were kept.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Alandi",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Chopada Mandir Alandi"
      ),
      DestinationAttraction(
        id = "attr_alandi_vishrambagh",
        name = "Vishram Bagh Alandi",
        category = "Nature",
        description = "Tranquil garden park providing shaded walks and peaceful resting places for pilgrims.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Alandi",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Vishram Bagh Alandi"
      ),
      DestinationAttraction(
        id = "attr_alandi_market",
        name = "Alandi Pilgrim Bazaar",
        category = "Market",
        description = "Spiritual marketplace offering tulsi mala, religious books, brass idols, and local sweets.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Alandi Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "08:00 AM - 09:00 PM",
        bestTime = "Daylight",
        mapQuery = "Alandi Market"
      ),
      DestinationAttraction(
        id = "attr_alandi_ghat_footpath",
        name = "Indrayani River Promenade",
        category = "Nature",
        description = "Paved riverside walkway connecting major ghats with seating areas.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Alandi Riverbank",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning / Evening",
        mapQuery = "Indrayani Promenade Alandi"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Alandi Samadhi & Indrayani Ghats",
        theme = "Spiritual Devotion",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Alandi", "Hot Poha and Chai.", "Breakfast", "1 hour", "Near temple.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Sant Dnyaneshwar Samadhi Darshan", "Pay homage at the sacred Samadhi shrine and temple courtyards.", "Temple", "2.5 hours", "Traditional Maharashtrian attire preferred."),
          DestinationItineraryStop("11:30 AM", "Indrayani River Ghats Stroll", "Walk along holy ghats and witness devotional chanting.", "Nature", "1.5 hours", "Peaceful ambiance."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional vegetarian Maharashtrian Thali.", "Food", "1.5 hours", "Pure veg pilgrim meal.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Chopada Mandir & Vishram Bagh", "Visit historic manuscript temple and relaxing garden.", "Culture", "2 hours", "Quiet walks."),
          DestinationItineraryStop("06:30 PM", "Indrayani River Aarti", "Participate in the grand evening river aarti.", "Aarti", "1.5 hours", "Mesmerizing oil lamps.")
        ),
        alternativeOptions = listOf("Option A: Pilgrim bazaar shopping"),
        estimatedBudgetInr = 1400
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Dehu Sant Tukaram & Bhandara Hill",
        theme = "Twin Town Pilgrimage",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Travel to Dehu", "Drive to twin town Dehu (15 km from Alandi).", "Transit", "30 mins", "Well paved road."),
          DestinationItineraryStop("09:15 AM", "Sant Tukaram Maharaj Sansthan Dehu", "Perform darshan at the holy birthplace and temple of Sant Tukaram.", "Temple", "2.5 hours", "Spiritual serenity."),
          DestinationItineraryStop("12:00 PM", "Bhandara Hill Dehu", "Visit hilltop shrine where saint composed abhangas.", "Temple", "1.5 hours", "Scenic valley views."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Pure veg thali in Dehu.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Pune railway station or airport.", "Transit", "45 mins")
        ),
        alternativeOptions = listOf("Option A: Return to Alandi for evening prayers"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Bhakta Niwas Alandi", "Spiritual", "Near Samadhi Temple", "₹800 - ₹1,500 / night", listOf("Clean", "Quiet", "Pilgrim Proximity")),
      DestinationStayRecommendation("Hotel Alandi Residency", "Comfort", "Main Road", "₹2,000 - ₹3,300 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("MTDC Pilgrim House Pune", "Standard", "Dehu Road", "₹1,200 - ₹2,200 / night", listOf("Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Pilgrim Pure Veg Thali", "Wholesome Maharashtrian vegetarian thali with chapati, dal, sabzi, and solkadhi.", true, true, "Alandi Bhojnalayas", "₹100 - ₹160"),
      DestinationFoodItem("Alandi Special Pedha", "Fresh milk khoya sweet offered as temple prasad.", true, true, "Temple Street Shops", "₹220 / kg")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Pune-Nashik Highway and Alandi-Dehu road (20 km from Pune city).",
      byBus = "Frequent PMPML city buses and MSRTC buses from Pune Swargate and Shivajinagar.",
      byTrain = "Pune Junction (22 km) or Pimpri railway station (12 km).",
      byAir = "Pune International Airport (15 km)."
    )
  )

  val wai = Destination(
    id = "dest_wai",
    name = "Wai",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Dakshin Kashi of Maharashtra, Temples on Krishna Ghats & Film Shooting Hub",
    description = "An ancient temple town on the banks of the Krishna River in Satara district, famously known as 'Dakshin Kashi' due to its over 100 stone temples, magnificent ghats, and backdrop of majestic forts like Dhom and Pandavgad.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Wai Krishna Ghats & Temples", "Ganpati Mandir Wai", "Dhom Dam & Backwaters", "Pandavgad Fort", "Menavali Ghat & Nana Fadnavis Wada", "Mahaganpati Temple", "Kaleshwari Temple", "Kamalgad Fort"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Dakshin Kashi Temples", "Historic Krishna Ghats", "Menavali Wada Heritage", "Film Shooting Location"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_wai_ghats",
        name = "Wai Krishna Ghats & Temples",
        category = "Temple",
        description = "A magnificent cluster of seven historic stone ghats along the Krishna River adorned with intricately carved Hemadpanti Shiva temples.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Krishna Riverbank, Wai",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Early Morning & Sunset Aarti",
        mapQuery = "Wai Krishna Ghats Satara"
      ),
      DestinationAttraction(
        id = "attr_wai_menavali",
        name = "Menavali Ghat & Nana Fadnavis Wada",
        category = "Heritage",
        description = "Historic heritage precinct featuring the grand wada of Peshwa minister Nana Fadnavis, a scenic riverside temple, and vintage film shooting location.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Menavali Village (3 km from Wai)",
        visitDuration = "2 hours",
        entryFee = "₹30",
        openingHours = "09:00 AM - 06:00 PM",
        bestTime = "Morning / Golden Hour",
        mapQuery = "Menavali Wada Nana Fadnavis Wai"
      ),
      DestinationAttraction(
        id = "attr_wai_dhom_dam",
        name = "Dhom Dam & Water Sports",
        category = "Nature",
        description = "A picturesque reservoir built on the Krishna River offering speed boat rides, jet skiing, and panoramic Sahyadri hill views.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Dhom, Wai",
        visitDuration = "2 hours",
        entryFee = "Free (Water sports ticket extra)",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Late Afternoon",
        mapQuery = "Dhom Dam Wai Satara"
      ),
      DestinationAttraction(
        id = "attr_wai_pandavgad",
        name = "Pandavgad Fort",
        category = "Fort",
        description = "Ancient hill fort associated with Mahabharata legends and Maratha history, offering a moderate trek and plateau views.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Wai",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning Trek",
        mapQuery = "Pandavgad Fort Wai"
      ),
      DestinationAttraction(
        id = "attr_wai_ganpati",
        name = "Dholya Ganpati Temple Wai",
        category = "Temple",
        description = "A renowned 18th-century temple housing a gigantic 10-foot monolithic idol of Lord Ganesha right on the Krishna riverbank.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Ganpati Ghat, Wai",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Morning / Evening",
        mapQuery = "Dholya Ganpati Temple Wai"
      ),
      DestinationAttraction(
        id = "attr_wai_kaleshwari",
        name = "Kaleshwari Temple",
        category = "Temple",
        description = "Historic riverside Shiva temple showcasing traditional stone architecture.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Wai",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Kaleshwari Temple Wai"
      ),
      DestinationAttraction(
        id = "attr_wai_market",
        name = "Wai Town Bazaar",
        category = "Market",
        description = "Traditional town market offering local strawberries, raspberries, spices, and handmade crafts.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Wai",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Wai Market"
      ),
      DestinationAttraction(
        id = "attr_wai_park",
        name = "Krishna River Promenade",
        category = "Nature",
        description = "Beautified river walkway linking major ghats with steps and seating areas.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Wai",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Evening",
        mapQuery = "Krishna River Promenade Wai"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Dakshin Kashi Ghats & Menavali Wada",
        theme = "Temples & Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Wai", "Hot Poha and local tea.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Wai Krishna Ghats & Dholya Ganpati", "Explore the historic stone ghats and worship the giant Ganpati idol.", "Temple", "2.5 hours", "Stunning architecture."),
          DestinationItineraryStop("11:30 AM", "Menavali Ghat & Nana Fadnavis Wada", "Visit the historic Peshwa wada and riverside shooting location.", "Heritage", "2 hours", "Fascinating Maratha history."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Dhom Dam Water Sports", "Enjoy boating and scenic reservoir views.", "Nature", "2 hours", "Fun water activities."),
          DestinationItineraryStop("06:00 PM", "Evening Aarti at Krishna Ghat", "Witness the serene river aarti.", "Aarti", "1 hour", "Peaceful chants.")
        ),
        alternativeOptions = listOf("Option A: Pandavgad Fort trek"),
        estimatedBudgetInr = 1700
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Pandavgad Fort & Strawberry Farms",
        theme = "Treks & Nature",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Pandavgad Fort Trek", "Morning trek to the historic hill fort.", "Trek", "3 hours", "Great views of Wai valley."),
          DestinationItineraryStop("11:00 AM", "Visit Strawberry Farms", "Explore local farms on the way to Mahabaleshwar/Wai and taste fresh berries.", "Farm", "1.5 hours", "Seasonal fresh fruit."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local cuisine.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Pune or Satara.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Local market shopping"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Krishna Valley Wai", "Comfort", "River Road", "₹2,200 - ₹3,800 / night", listOf("River View", "AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("MTDC Holiday Resort Wai", "Scenic", "Near Dhom Dam", "₹2,000 - ₹3,500 / night", listOf("Lake View", "Garden", "Meals")),
      DestinationStayRecommendation("Wai Heritage Wada Stay", "Heritage", "Old Town", "₹2,500 - ₹4,200 / night", listOf("Antique Decor", "Authentic", "Quiet"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Wai Special Kande Poha & Misal", "Traditional spicy breakfast snack served with farsan.", true, true, "Wai Town Stalls", "₹50 - ₹80"),
      DestinationFoodItem("Fresh Strawberry with Cream", "Freshly harvested Satara-Wai strawberries topped with fresh dairy cream.", true, true, "Wai Farms & Cafes", "₹120 - ₹200")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Pune-Bangalore Highway (NH 48) via Shirwal/Surur to Wai (80 km from Pune).",
      byBus = "Frequent MSRTC buses from Pune Swargate and Satara bus stand.",
      byTrain = "Pune Junction (80 km) or Satara railway station (35 km).",
      byAir = "Pune International Airport (90 km)."
    )
  )

  val allBatch7Destinations: List<Destination> = listOf(
    akole,
    morgaon,
    bhor,
    chalisgaon,
    anjarle,
    alandi,
    wai
  )
}
