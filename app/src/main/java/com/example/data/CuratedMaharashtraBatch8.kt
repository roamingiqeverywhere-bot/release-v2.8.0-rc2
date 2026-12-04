package com.example.data

/**
 * Curated destination guides for Batch 8 of Maharashtra destinations (68 to 77):
 * Karad, Satara, Phaltan, Patan, Mahad (Raigad), Pen, Karjat, Khopoli, Panvel, and Vasai.
 */
object CuratedMaharashtraBatch8 {

  val karad = Destination(
    id = "dest_karad",
    name = "Karad",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Preeti Sangam of Krishna-Koyna & Historic Maratha Legacy",
    description = "A historically prominent town in Satara district situated at the holy confluence (Sangam) of the Krishna and Koyna rivers. Famed for Preeti Sangam memorial of Yashwantrao Chavan, Sadashivgad fort, and agricultural prosperity.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Preeti Sangam (Krishna-Koyna Confluence)", "Sadashivgad Fort", "Santeshwar Temple", "Krishnai Temple", "Yawaleshwar Temple", "Chaphal Shri Ram Temple (nearby)", "Koyna Hydroelectric Project", "Karad Town Bazaar"),
    sampleBudgetPerDay = 1700,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.8f,
    highlights = listOf("Holy River Confluence", "Maratha History", "Memorial Gardens", "Agricultural Hub"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_karad_sangam",
        name = "Preeti Sangam (Krishna-Koyna Confluence)",
        category = "Nature",
        description = "The sacred spot where the Krishna and Koyna rivers meet, featuring landscaped riverside gardens and the memorial of Maharashtra's first Chief Minister Yashwantrao Chavan.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Karad Riverfront",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Early Morning & Sunset",
        mapQuery = "Preeti Sangam Karad"
      ),
      DestinationAttraction(
        id = "attr_karad_sadashivgad",
        name = "Sadashivgad Fort Karad",
        category = "Fort",
        description = "Historic hill fort offering panoramic vantage views over the Krishna-Koyna valley and surrounding sugarcane fields.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Sadashivgad Hills, Karad",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning Trek",
        mapQuery = "Sadashivgad Fort Karad"
      ),
      DestinationAttraction(
        id = "attr_karad_chaphal",
        name = "Chaphal Shri Ram Temple",
        category = "Temple",
        description = "Historic temple established by Samarth Ramdas Swami, spiritual guru of Chhatrapati Shivaji Maharaj.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Chaphal (18 km from Karad)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Chaphal Ram Mandir Satara"
      ),
      DestinationAttraction(
        id = "attr_karad_santeshwar",
        name = "Santeshwar Temple Karad",
        category = "Temple",
        description = "Ancient riverside temple dedicated to Lord Shiva with stone steps leading to the water.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Karad Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Santeshwar Temple Karad"
      ),
      DestinationAttraction(
        id = "attr_karad_market",
        name = "Karad Jaggery & Spice Market",
        category = "Market",
        description = "Bustling town market famous for organic jaggery, peanuts, and Kolhapuri jaggery blocks.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Karad Bazaar",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Karad Market"
      ),
      DestinationAttraction(
        id = "attr_karad_park",
        name = "Krishna River Promenade",
        category = "Nature",
        description = "Beautified river walkway offering tranquil green spaces and exercise tracks.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Karad",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Evening",
        mapQuery = "Karad Promenade"
      ),
      DestinationAttraction(
        id = "attr_karad_krishnai",
        name = "Krishnai Temple Karad",
        category = "Temple",
        description = "Revered temple on riverbanks dedicated to Goddess Krishnai.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Karad",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Krishnai Temple Karad"
      ),
      DestinationAttraction(
        id = "attr_karad_museum",
        name = "Yashwantrao Chavan Memorial Museum",
        category = "Museum",
        description = "Exhibits chronicling the political and social life of leader Yashwantrao Chavan.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Preeti Sangam, Karad",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Yashwantrao Chavan Museum Karad"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Preeti Sangam & Sadashivgad",
        theme = "Rivers & Forts",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Karad", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Preeti Sangam Confluence & Museum", "Visit the Krishna-Koyna meeting point and Chavan memorial museum.", "Heritage", "2.5 hours", "Scenic gardens."),
          DestinationItineraryStop("11:30 AM", "Santeshwar Temple Visit", "Explore ancient riverside temple.", "Temple", "1 hour", "Peaceful vibes."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Sadashivgad Fort Trek", "Trek up Sadashivgad for panoramic views of sugarcane fields and river valleys.", "Fort", "2.5 hours", "Great sunset views."),
          DestinationItineraryStop("06:30 PM", "Evening Stroll at River Promenade", "Relax by the riverbank.", "Nature", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Chaphal Ram Mandir excursion"),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Chaphal Heritage & Market",
        theme = "Temples & Shopping",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Chaphal Shri Ram Temple Excursion", "Visit the historic temple established by Samarth Ramdas Swami.", "Temple", "2 hours", "18 km from Karad."),
          DestinationItineraryStop("11:00 AM", "Karad Town Spice & Jaggery Market", "Shop for organic jaggery and local spices.", "Market", "1.5 hours", "Vibrant local bazaar."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Maharashtrian meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Pune, Kolhapur or Mumbai via NH 48.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Extended river park visit"),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Sangam Karad", "Comfort", "Sangam Area", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Pankaj", "Standard", "Main Road", "₹1,400 - ₹2,400 / night", listOf("Clean Rooms", "24/7 Desk")),
      DestinationStayRecommendation("Hotel Executive Karad", "Comfort", "Highway NH 48", "₹2,000 - ₹3,300 / night", listOf("AC", "Parking", "Restaurant"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Karad Special Jaggery & Peanuts", "Pure organic jaggery blocks paired with roasted peanuts.", true, true, "Karad Market", "₹90 / kg"),
      DestinationFoodItem("Kolhapuri-Style Misal Pav", "Fiery sprouted moth bean curry topped with farsan.", true, true, "Karad Stalls", "₹60 - ₹90")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Directly situated on Pune-Bangalore National Highway (NH 48), 160 km from Pune.",
      byBus = "Frequent MSRTC and luxury buses from Pune, Mumbai, and Kolhapur.",
      byTrain = "Karad railway station on Pune-Miraj section.",
      byAir = "Kolhapur Airport (70 km) or Pune Airport (170 km)."
    )
  )

  val satara = Destination(
    id = "dest_satara_valley",
    name = "Satara",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Land of Ajinkyatara, Kaas Plateau Valley of Flowers & Sajjangad",
    description = "A historically illustrious Maratha capital city nestled in the Sahyadri mountains. Famed for the UNESCO-recognized Kaas Plateau (Valley of Flowers), Sajjangad fort of Samarth Ramdas, Ajinkyatara fort, and Thoseghar waterfalls.",
    bestTimeToVisit = "August to March (Kaas Plateau blooms in September; waterfalls in monsoon)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Kaas Plateau (Valley of Flowers)", "Sajjangad Fort", "Ajinkyatara Fort", "Thoseghar Waterfalls", "Chhatrapati Shivaji Maharaj Museum", "Natraj Mandir", "Kas Lake", "Vajreshwari Waterfalls"),
    sampleBudgetPerDay = 2000,
    category = "Nature",
    duration = "3D/2N",
    estimatedPrice = 6000,
    rating = 4.9f,
    highlights = listOf("UNESCO Kaas Plateau", "Maratha Hill Forts", "Spectacular Waterfalls", "Royal Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_satara_kaas",
        name = "Kaas Plateau (Valley of Flowers)",
        category = "Nature",
        description = "A UNESCO World Heritage biodiversity hotspot featuring over 850 species of wild flowering plants carpeting the plateau in vibrant hues during September-October.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Kaas Plateau (22 km from Satara)",
        visitDuration = "3 hours",
        entryFee = "₹150 (Online booking required)",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "September to October (Morning bloom)",
        mapQuery = "Kaas Plateau Satara"
      ),
      DestinationAttraction(
        id = "attr_satara_sajjangad",
        name = "Sajjangad Fort",
        category = "Fort",
        description = "Historic hill fort housing the samadhi shrine of saint Samarth Ramdas Swami, attracting thousands of spiritual seekers and trekkers.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Sajjangad, Satara",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Morning / Mahaprasad hours",
        mapQuery = "Sajjangad Fort Satara"
      ),
      DestinationAttraction(
        id = "attr_satara_ajinkyatara",
        name = "Ajinkyatara Fort",
        category = "Fort",
        description = "A massive 16th-century hill fort perched right above Satara city offering panoramic views of the entire Satara valley and surrounding mountain ranges.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Satara City",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Sunrise & Sunset",
        mapQuery = "Ajinkyatara Fort Satara"
      ),
      DestinationAttraction(
        id = "attr_satara_thoseghar",
        name = "Thoseghar Waterfalls",
        category = "Nature",
        description = "A breathtaking series of waterfalls plunging from heights up to 500 meters amidst deep green valleys, especially spectacular during monsoon.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Thoseghar (20 km from Satara)",
        visitDuration = "2 hours",
        entryFee = "₹30",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "July to November",
        mapQuery = "Thoseghar Waterfalls Satara"
      ),
      DestinationAttraction(
        id = "attr_satara_museum",
        name = "Chhatrapati Shivaji Maharaj Museum",
        category = "Museum",
        description = "Royal museum showcasing Maratha weaponry, artifacts, textiles, and historical portraits of Satara royal house.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Satara City",
        visitDuration = "1.5 hours",
        entryFee = "₹20",
        openingHours = "10:00 AM - 05:30 PM (Closed Mondays)",
        bestTime = "Daylight",
        mapQuery = "Shivaji Museum Satara"
      ),
      DestinationAttraction(
        id = "attr_satara_natraj",
        name = "Natraj Mandir Satara",
        category = "Temple",
        description = "A unique temple dedicated to Lord Nataraja (Shiva) featuring classical dance sculptures and peaceful gardens.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Satara",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Natraj Mandir Satara"
      ),
      DestinationAttraction(
        id = "attr_satara_kandhi_peda",
        name = "Satara Kandi Peda Bazaar",
        category = "Market",
        description = "Famous sweet market street in Satara known for its signature brown caramelized milk Kandi Pedas.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Rajpath, Satara",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 09:00 PM",
        bestTime = "Daylight",
        mapQuery = "Satara Peda Market Rajpath"
      ),
      DestinationAttraction(
        id = "attr_satara_kas_lake",
        name = "Kas Lake Reservoir",
        category = "Nature",
        description = "Scenic lake supplying water to Satara, surrounded by wooded hills and flowering meadows.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Kaas Road",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Kas Lake Satara"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Ajinkyatara Fort & City Heritage",
        theme = "Forts & Culture",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Satara", "Hot Kandi Peda and Chai.", "Breakfast", "1 hour", "Rajpath.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Ajinkyatara Fort Trek", "Climb or drive up to Ajinkyatara fort for panoramic city views.", "Fort", "2 hours", "Scenic vantage points."),
          DestinationItineraryStop("12:00 PM", "Chhatrapati Shivaji Maharaj Museum", "Explore Maratha history and royal artifacts.", "Museum", "1.5 hours", "Rich exhibits."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional Satara Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Natraj Mandir & Town Stroll", "Visit the unique dance temple and shop for Kandi Pedas.", "Temple", "2 hours", "Buy famous pedas."),
          DestinationItineraryStop("06:30 PM", "Dinner & Relax", "Dine at city center.", "Food", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Kas Lake evening stroll"),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Kaas Plateau Valley of Flowers",
        theme = "Nature & Biodiversity",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Drive to Kaas Plateau", "Morning drive to the UNESCO Valley of Flowers.", "Nature", "3 hours", "Advance permit required."),
          DestinationItineraryStop("11:30 AM", "Kas Lake Viewpoint", "Enjoy pristine lake reflections and forest trails.", "Nature", "1.5 hours", "Tranquil scenery."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Packed meal or local café near Kaas.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Sajjangad Fort Visit", "Drive to Sajjangad fort and pay respects at Samarth Ramdas Samadhi.", "Fort", "2.5 hours", "Spiritual ambiance."),
          DestinationItineraryStop("06:30 PM", "Return to Satara", "Dinner and rest.", "Rest", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Thoseghar waterfalls excursion"),
        estimatedBudgetInr = 2100
      ),
      DestinationDayPlan(
        dayNumber = 3,
        title = "Thoseghar Waterfalls & Departure",
        theme = "Waterfalls & Valleys",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Thoseghar Waterfalls", "Visit the roaring canyon waterfalls and viewing platforms.", "Nature", "2.5 hours", "Spectacular views."),
          DestinationItineraryStop("11:30 AM", "Return to City", "Pack bags and buy sweets.", "Shopping", "1 hour", "Pedha shopping."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Local thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Departure", "Head to Pune or Mumbai via NH 48.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Vajreshwari waterfalls visit"),
        estimatedBudgetInr = 1700
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Manas Regency Satara", "Comfort", "Powai Naka", "₹2,500 - ₹4,200 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Radhika Palace", "Comfort", "Near Bus Stand", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "Clean Rooms")),
      DestinationStayRecommendation("MTDC Holiday Resort Satara", "Scenic", "Kaas Road", "₹2,200 - ₹3,800 / night", listOf("Nature View", "Garden", "Quiet"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Satara Kandi Peda", "Rich brown caramelized milk fudge crafted with pure khoya and sugar.", true, true, "Rajpath Sweet Marts", "₹320 / kg"),
      DestinationFoodItem("Satara Special Mutton Bhakri", "Spicy Khandeshi-style mutton curry served with jowar rotis.", false, true, "Satara Dhabas", "₹240 - ₹350")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Pune-Bangalore National Highway (NH 48), 110 km south of Pune.",
      byBus = "Frequent MSRTC and luxury buses from Pune Swargate and Mumbai.",
      byTrain = "Satara railway station on Pune-Miraj line.",
      byAir = "Pune International Airport (120 km) or Kolhapur Airport (130 km)."
    )
  )

  val phaltan = Destination(
    id = "dest_phaltan",
    name = "Phaltan",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Royal Capital of Nimbalkars, Historic Palaces & Pomegranate Orchards",
    description = "A historic town in Satara district, former princely capital of the Nimbalkar dynasty. Famed for the magnificent Phaltan Royal Palace, Ajinkyatara links, and vast pomegranate and sugarcane orchards.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Phaltan Royal Palace (Jal Mandir)", "Maloji Raje Mhal", "Shriram Temple Phaltan", "Girvi Fort", "Aundh Museum (nearby)", "Pomegranate Orchards", "Dhavaleshwar Temple", "Phaltan Town Bazaar"),
    sampleBudgetPerDay = 1700,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.7f,
    highlights = listOf("Royal Nimbalkar Palace", "Maratha History", "Pomegranate Orchards", "Ancient Temples"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_phaltan_palace",
        name = "Phaltan Royal Palace (Jal Mandir)",
        category = "Heritage",
        description = "A magnificent water palace built in the center of a lake, serving as the ancestral seat of the Nimbalkar royal family.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Phaltan Town",
        visitDuration = "1.5 hours",
        entryFee = "₹50 (Exterior & heritage precinct)",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Morning / Evening",
        mapQuery = "Phaltan Royal Palace Jal Mandir"
      ),
      DestinationAttraction(
        id = "attr_phaltan_shriram",
        name = "Shriram Temple Phaltan",
        category = "Temple",
        description = "An exquisite 17th-century stone temple built in Hemadpanti style with fine carvings and spacious courtyards.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Phaltan",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Shriram Temple Phaltan"
      ),
      DestinationAttraction(
        id = "attr_phaltan_orchards",
        name = "Phaltan Pomegranate Orchards",
        category = "Farm",
        description = "Vast commercial orchards cultivating export-quality sweet red pomegranates, offering agritourism farm tours.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Phaltan Rural Belt",
        visitDuration = "2 hours",
        entryFee = "Free (Fruit picking charges apply)",
        openingHours = "Daylight",
        bestTime = "Harvest season (October-February)",
        mapQuery = "Pomegranate Orchards Phaltan"
      ),
      DestinationAttraction(
        id = "attr_phaltan_girvi",
        name = "Girvi Fort",
        category = "Fort",
        description = "Historic Maratha-era fort ruins depicting regional defense history and strategic vantage points.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Girvi, Phaltan",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Girvi Fort Phaltan"
      ),
      DestinationAttraction(
        id = "attr_phaltan_dhavaleshwar",
        name = "Dhavaleshwar Temple",
        category = "Temple",
        description = "Ancient riverside Shiva temple known for peaceful spiritual surroundings.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Phaltan",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Dhavaleshwar Temple Phaltan"
      ),
      DestinationAttraction(
        id = "attr_phaltan_market",
        name = "Phaltan Town Bazaar",
        category = "Market",
        description = "Traditional market offering fresh pomegranates, jaggery, and local handlooms.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Phaltan",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Phaltan Market"
      ),
      DestinationAttraction(
        id = "attr_phaltan_maloji",
        name = "Maloji Raje Mhal",
        category = "Heritage",
        description = "Historic royal mansion displaying Nimbalkar dynasty history and architecture.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Phaltan",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "10:00 AM - 05:00 PM",
        bestTime = "Daylight",
        mapQuery = "Maloji Raje Mhal Phaltan"
      ),
      DestinationAttraction(
        id = "attr_phaltan_park",
        name = "Rajendra Park Phaltan",
        category = "Nature",
        description = "Public town garden for evening leisure and relaxation.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Phaltan",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Rajendra Park Phaltan"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Royal Water Palace & Shriram Temple",
        theme = "Royal Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Phaltan", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Phaltan Royal Palace (Jal Mandir)", "Explore the gorgeous water palace and Nimbalkar heritage estate.", "Heritage", "2 hours", "Fascinating architecture."),
          DestinationItineraryStop("11:30 AM", "Shriram Temple Phaltan", "Visit the 17th-century Hemadpanti stone temple.", "Temple", "1 hour", "Intricate stone carvings."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Pomegranate Farm Tour", "Visit local orchards and taste fresh sweet pomegranates.", "Farm", "2 hours", "Agritourism experience."),
          DestinationItineraryStop("06:00 PM", "Rajendra Park & Town Stroll", "Evening relaxation in town.", "Nature", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Girvi fort excursion"),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Temples & Market Departure",
        theme = "Culture & Shopping",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Dhavaleshwar Temple", "Morning prayers at the ancient riverside shrine.", "Temple", "1.5 hours", "Peaceful vibes."),
          DestinationItineraryStop("10:30 AM", "Phaltan Bazaar", "Shop for fresh fruits, jaggery, and local spices.", "Market", "1.5 hours", "Vibrant bazaar."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Local meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Pune or Satara.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Maloji Raje Mhal visit"),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Jakatdar Phaltan", "Comfort", "Station Road", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Ajinkyatara Hotel Phaltan", "Standard", "Main Road", "₹1,400 - ₹2,400 / night", listOf("Clean Rooms", "24/7 Desk")),
      DestinationStayRecommendation("Phaltan Agro Farmstay", "Farmstay", "Orchard Belt", "₹2,000 - ₹3,500 / night", listOf("Organic Food", "Farm Tours", "Quiet"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Fresh Phaltan Pomegranates", "Export-quality sweet ruby-red pomegranate arils.", true, true, "Phaltan Orchards & Market", "₹120 / kg"),
      DestinationFoodItem("Maharashtrian Pithla Bhakri", "Gram flour curry with jowar rotis.", true, true, "Local Mess", "₹110 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Pune-Baramati-Phaltan and Satara-Phaltan highways (110 km from Pune).",
      byBus = "Frequent MSRTC buses from Pune Swargate and Satara bus stand.",
      byTrain = "Baramati (35 km) or Nira railway station (30 km).",
      byAir = "Pune International Airport (115 km)."
    )
  )

  val patan = Destination(
    id = "dest_patan",
    name = "Patan",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Koyna Dam, Shivsagar Lake & Sahyadri Wild Valleys",
    description = "A mountainous taluka in Satara district dominated by the massive Koyna Dam and its expansive Shivsagar backwaters lake. Famed for lush Sahyadri forests, wildlife corridors, and scenic hill roads.",
    bestTimeToVisit = "October to March (Spectacular monsoon waterfalls and post-monsoon greenery)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Koyna Dam & Shivsagar Lake", "Nehru Garden Koyna", "Patan Fort Ruins", "Vasota Fort (Koyna backwaters)", "Chandoli National Park (border)", "Koyna Wildlife Sanctuary", "Helwak Ghats", "Morbe Dam view"),
    sampleBudgetPerDay = 1800,
    category = "Nature",
    duration = "3D/2N",
    estimatedPrice = 5400,
    rating = 4.9f,
    highlights = listOf("Koyna Hydroelectric Dam", "Shivsagar Backwater Boating", "Vasota Jungle Fort Trek", "Wildlife Sanctuaries"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_patan_koyna_dam",
        name = "Koyna Dam & Shivsagar Lake",
        category = "Nature",
        description = "One of Maharashtra's largest rubble-concrete dams on the Koyna River, creating the 50-km long scenic Shivsagar reservoir surrounded by dense Sahyadri hills.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Koynanagar, Patan",
        visitDuration = "3 hours",
        entryFee = "Free (Dam viewpoint registration)",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Post-monsoon / Sunset",
        mapQuery = "Koyna Dam Shivsagar Lake Satara"
      ),
      DestinationAttraction(
        id = "attr_patan_vasota",
        name = "Vasota Fort (Vyasgad)",
        category = "Fort",
        description = "A legendary hill and jungle fort nestled deep inside the Koyna Wildlife Sanctuary, accessible via a thrilling boat ride across Shivsagar lake followed by a dense forest trek.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Bamnoli / Koyna Lake, Patan",
        visitDuration = "6 hours",
        entryFee = "₹300 forest permit + boat hire",
        openingHours = "06:00 AM - 03:00 PM (Guided treks only)",
        bestTime = "October to February (Early morning)",
        mapQuery = "Vasota Fort Koyna Lake Satara"
      ),
      DestinationAttraction(
        id = "attr_patan_wildlife",
        name = "Koyna Wildlife Sanctuary",
        category = "Wildlife",
        description = "A dense tropical evergreen forest sanctuary recognized as a UNESCO World Heritage site, home to tigers, leopards, barking deer, and giant Indian squirrels.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Patan Taluka, Satara",
        visitDuration = "4 hours",
        entryFee = "₹100 entry permit",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Koyna Wildlife Sanctuary Patan"
      ),
      DestinationAttraction(
        id = "attr_patan_nehru_garden",
        name = "Nehru Garden Koynanagar",
        category = "Nature",
        description = "A terraced hilltop garden overlooking the Koyna dam spillways and valley below, featuring manicured lawns and fountains.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Koynanagar, Patan",
        visitDuration = "1.5 hours",
        entryFee = "₹20",
        openingHours = "08:00 AM - 07:00 PM",
        bestTime = "Sunset",
        mapQuery = "Nehru Garden Koynanagar"
      ),
      DestinationAttraction(
        id = "attr_patan_helwak",
        name = "Helwak Ghats",
        category = "Nature",
        description = "Winding mountain pass connecting Patan to Chiplun through dense forest canopy and misty waterfalls.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Helwak, Patan",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Monsoon",
        mapQuery = "Helwak Ghat Patan"
      ),
      DestinationAttraction(
        id = "attr_patan_fort",
        name = "Patan Fort Ruins",
        category = "Fort",
        description = "Historic fort remnants overlooking the Koyna valley offering short hikes and historical exploration.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Patan Town",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Patan Fort Satara"
      ),
      DestinationAttraction(
        id = "attr_patan_market",
        name = "Patan Town Bazaar",
        category = "Market",
        description = "Local hill market offering mountain produce, spices, and Konkani-Satara handicrafts.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Patan",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Patan Market Satara"
      ),
      DestinationAttraction(
        id = "attr_patan_river_park",
        name = "Koyna Riverfront Park",
        category = "Nature",
        description = "Riverside promenade in Patan town for peaceful evening strolls.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Patan",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Patan River Park"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Koyna Dam & Nehru Garden",
        theme = "Engineering & Nature",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Patan", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Koyna Dam Viewpoint & Shivsagar Lake", "Explore the massive dam structure and shimmering blue backwaters.", "Nature", "2.5 hours", "Scenic views."),
          DestinationItineraryStop("12:00 PM", "Nehru Garden Koynanagar", "Relax in the terraced hilltop garden overlooking dam spillways.", "Nature", "1.5 hours", "Beautiful landscaping."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional Satara Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Patan Fort Ruins Hike", "Short trek to Patan fort remnants for valley views.", "Fort", "2 hours", "Great afternoon activity."),
          DestinationItineraryStop("06:30 PM", "Dinner", "Local dining.", "Food", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Helwak ghat drive"),
        estimatedBudgetInr = 1700
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Vasota Jungle Fort Trek & Boat Ride",
        theme = "Adventure & Wildlife",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Vasota Fort Expedition", "Boat ride across Shivsagar lake followed by guided trek through Koyna sanctuary to Vasota fort.", "Trek", "6 hours", "Permit and boat booking required."),
          DestinationItineraryStop("01:30 PM", "Packed Lunch / Lake Camp", "Enjoy lunch amidst forest surroundings.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Return Boat Ride", "Scenic boat trip back across Shivsagar reservoir.", "Nature", "1.5 hours", "Stunning lake reflections."),
          DestinationItineraryStop("06:00 PM", "Rest & Dinner", "Relax after the thrilling trek.", "Rest", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Koyna wildlife sanctuary safari"),
        estimatedBudgetInr = 2400
      ),
      DestinationDayPlan(
        dayNumber = 3,
        title = "Helwak Ghats & Departure",
        theme = "Mountain Passes",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Helwak Ghat Drive", "Drive through misty mountain passes and forest canopy.", "Nature", "2 hours", "Breathtaking mountain scenery."),
          DestinationItineraryStop("11:00 AM", "Patan Bazaar Shopping", "Buy local hill produce and spices.", "Market", "1 hour", "Local shopping."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Maharashtrian meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Karad or Pune.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Extended lake relaxation"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Koynanagar", "Comfort", "Lake View", "₹2,500 - ₹4,000 / night", listOf("Lake View", "AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Koyna Wildernest Resort", "Eco Stay", "Sanctuary Edge", "₹2,200 - ₹3,600 / night", listOf("Nature Stay", "Quiet", "Meals")),
      DestinationStayRecommendation("Hotel Sahyadri Patan", "Standard", "Town Center", "₹1,400 - ₹2,400 / night", listOf("Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Satara Special Mutton Thali", "Spicy rustic mutton curry with bhakri and solkadhi.", false, true, "Patan Dhabas", "₹250 - ₹380"),
      DestinationFoodItem("Kandhi Peda", "Caramelized milk sweet from Satara district.", true, true, "Local Sweet Marts", "₹320 / kg")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Karad-Helwak-Chiplun State Highway (35 km west of Karad).",
      byBus = "MSRTC buses from Karad and Satara bus stands to Koynanagar/Patan.",
      byTrain = "Karad railway station (35 km).",
      byAir = "Kolhapur Airport (100 km) or Pune Airport (170 km)."
    )
  )

  val mahad = Destination(
    id = "dest_mahad",
    name = "Mahad",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Capital Fort of Chhatrapati Shivaji Maharaj & Chavdar Tale",
    description = "A historically monumental town in Raigad district nestled in the Konkan-Sahyadri foothills. Famed as the coronation capital of Chhatrapati Shivaji Maharaj at Raigad Fort, and Dr. B. R. Ambedkar's historic Mahad Satyagraha at Chavdar Tale.",
    bestTimeToVisit = "October to March (Monsoon offers majestic waterfalls on Raigad ropeway)",
    imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=800",
    attractions = listOf("Raigad Fort & Ropeway", "Chavdar Tale (Tank)", "Lingana Fort", "Birwadi Fort", "Gandharvapuri Caves", "Mahad Town Ghats", "Varandha Ghat", "Koteshwar Temple"),
    sampleBudgetPerDay = 1900,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 5.0f,
    highlights = listOf("Raigad Coronation Capital", "Historic Chavdar Tale", "Sahyadri Ropeway", "Varandha Ghat Scenery"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_mahad_raigad",
        name = "Raigad Fort & Aerial Ropeway",
        category = "Fort",
        description = "The magnificent hill fortress and capital of Chhatrapati Shivaji Maharaj crowned in 1674, featuring the royal throne, Takmak Tok execution cliff, Ganga Sagar lake, and modern aerial ropeway.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Raigad Hills, Mahad",
        visitDuration = "5 hours",
        entryFee = "₹25 + Ropeway ticket (₹400 return)",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Raigad Fort Mahad Raigad"
      ),
      DestinationAttraction(
        id = "attr_mahad_chavdar",
        name = "Chavdar Tale (Tank)",
        category = "Heritage",
        description = "The historic public water tank in Mahad where Dr. B. R. Ambedkar led the historic Satyagraha for untouchable water rights on March 20, 1927.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Mahad Town Center",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Daylight",
        mapQuery = "Chavdar Tale Mahad"
      ),
      DestinationAttraction(
        id = "attr_mahad_varandha",
        name = "Varandha Ghat Pass",
        category = "Nature",
        description = "A dramatic mountain pass connecting Konkan to Pune through dense evergreen rainforests, plunging waterfalls, and misty cliffs.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Varandha Ghat, Mahad",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours (Caution in heavy monsoon)",
        bestTime = "Post-monsoon / Morning",
        mapQuery = "Varandha Ghat Mahad"
      ),
      DestinationAttraction(
        id = "attr_mahad_gandharvapuri",
        name = "Gandharvapuri Rock-Cut Caves",
        category = "Heritage",
        description = "Ancient rock-cut Buddhist cave ruins situated in the hills near Mahad.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Gandharvapuri, Mahad",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Gandharvapuri Caves Mahad"
      ),
      DestinationAttraction(
        id = "attr_mahad_birwadi",
        name = "Birwadi Fort",
        category = "Fort",
        description = "Historic fortification ruins overlooking the Savitri river valley.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Birwadi, Mahad",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Birwadi Fort Mahad"
      ),
      DestinationAttraction(
        id = "attr_mahad_koteshwar",
        name = "Koteshwar Temple Mahad",
        category = "Temple",
        description = "Ancient riverside Shiva temple situated on the banks of the Savitri River.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Mahad",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Koteshwar Temple Mahad"
      ),
      DestinationAttraction(
        id = "attr_mahad_market",
        name = "Mahad Town Bazaar",
        category = "Market",
        description = "Bustling Konkani market offering local rice, kokum, cashews, and spices.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Mahad",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Mahad Market"
      ),
      DestinationAttraction(
        id = "attr_mahad_savitri",
        name = "Savitri River Promenade",
        category = "Nature",
        description = "Scenic riverside walkway along the Savitri River in Mahad town.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Mahad",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Savitri River Mahad"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Raigad Fort Coronation Capital",
        theme = "Maratha Imperial History",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Mahad", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Raigad Fort via Aerial Ropeway", "Take the thrilling cable car ropeway up to Raigad fort, explore royal throne, Ganga Sagar lake, and Takmak Tok.", "Fort", "4.5 hours", "Magnificent historical capital."),
          DestinationItineraryStop("01:30 PM", "Lunch at Base / Hilltop", "Maharashtrian Thali.", "Food", "1.5 hours", "Local eateries.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Descent & Visit Chavdar Tale", "Return to town and visit the historic Chavdar Tale memorial of Dr. B. R. Ambedkar.", "Heritage", "1.5 hours", "Deep historical significance."),
          DestinationItineraryStop("05:30 PM", "Savitri River Sunset", "Evening stroll by the riverbank.", "Sunset", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Trek up Raigad fort steps"),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Varandha Ghat Pass & Departure",
        theme = "Mountain Rainforests",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Varandha Ghat Scenic Drive", "Drive through the breathtaking Varandha Ghat pass with waterfalls and misty rainforests.", "Nature", "2.5 hours", "Stunning mountain scenery."),
          DestinationItineraryStop("11:30 AM", "Koteshwar Temple & Town Bazaar", "Visit ancient temple and shop for Konkani cashews and kokum.", "Culture", "1.5 hours", "Local shopping."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Konkani Seafood Thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Departure", "Head to Mumbai or Pune via NH 66.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Gandharvapuri caves visit"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Raigad", "Comfort", "Fort Base", "₹2,200 - ₹3,800 / night", listOf("Mountain View", "AC", "Restaurant", "Parking")),
      DestinationStayRecommendation("Hotel Pratap Raigad", "Comfort", "Mahad Town", "₹2,000 - ₹3,400 / night", listOf("AC", "Restaurant", "WiFi")),
      DestinationStayRecommendation("MTDC Resort Mahad", "Standard", "Highway NH 66", "₹1,500 - ₹2,500 / night", listOf("Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Pomfret Fry", "Fresh pomfret fish marinated in spicy red masala and shallow fried.", false, true, "Mahad Restaurants", "₹280 - ₹400"),
      DestinationFoodItem("Ukadiche Modak", "Steamed rice flour dumplings stuffed with coconut and jaggery.", true, true, "Local Sweet Marts", "₹30 / pc")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Mumbai-Goa Highway (NH 66) and Pune-Mahad Varandha Ghat road (130 km from Pune, 160 km from Mumbai).",
      byBus = "Frequent MSRTC buses from Mumbai Parel, Thane, and Pune Swargate.",
      byTrain = "Mangaon railway station (25 km).",
      byAir = "Pune Airport (135 km) or Mumbai Airport (165 km)."
    )
  )

  val pen = Destination(
    id = "dest_pen",
    name = "Pen",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "World-Famous Ganesha Idol Sculpting Capital & Historic Forts",
    description = "A renowned artisan town in Raigad district famous globally for crafting exquisite clay and plaster-of-Paris Ganesha idols exported worldwide. Surrounded by historic forts like Kamat and scenic Konkan countryside.",
    bestTimeToVisit = "October to March (July to September is peak idol making season)",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Pen Ganesha Idol Sculpting Workshops", "Kamat Fort Ruins", "Dabolkarwadi Artisan Village", "Jite Megalithic Site", "Baleshwar Temple", "Amba River Ghats", "Sati Chaitya Precinct", "Pen Town Spice Market"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.8f,
    highlights = listOf("Ganesha Idol Art Hub", "Master Artisan Studios", "Ancient Forts", "Konkan Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_pen_studios",
        name = "Pen Ganesha Artisan Studios",
        category = "Culture",
        description = "The heart of Ganesha sculpture making where over 500 family workshops handcraft world-famous clay idols for Ganesh Chaturthi.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Rave / Vadkhal / Pen",
        visitDuration = "2.5 hours",
        entryFee = "Free (Artisan interaction permitted)",
        openingHours = "09:00 AM - 06:00 PM",
        bestTime = "June to August (Active sculpting season)",
        mapQuery = "Pen Ganesha Idol Workshops Raigad"
      ),
      DestinationAttraction(
        id = "attr_pen_kamat_fort",
        name = "Kamat Fort Ruins",
        category = "Fort",
        description = "Historic fortification ruins offering scenic views over the Amba river valley and surrounding hills.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Pen",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Kamat Fort Pen Raigad"
      ),
      DestinationAttraction(
        id = "attr_pen_jite",
        name = "Jite Megalithic Burial Site",
        category = "Heritage",
        description = "Fascinating prehistoric archaeological megalithic stone circles dating back thousands of years.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Jite, Pen",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Jite Megalithic Site Pen"
      ),
      DestinationAttraction(
        id = "attr_pen_baleshwar",
        name = "Baleshwar Temple Pen",
        category = "Temple",
        description = "Ancient stone temple dedicated to Lord Shiva featuring traditional Konkani architecture.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Pen Town",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Baleshwar Temple Pen"
      ),
      DestinationAttraction(
        id = "attr_pen_amba_river",
        name = "Amba River Ghats",
        category = "Nature",
        description = "Peaceful riverbanks flowing through Pen taluka towards the Arabian Sea creek.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Pen",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Amba River Pen"
      ),
      DestinationAttraction(
        id = "attr_pen_market",
        name = "Pen Town Bazaar",
        category = "Market",
        description = "Vibrant local market offering Konkani rice, cashews, kokum, and artisan miniature crafts.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Pen",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Pen Market"
      ),
      DestinationAttraction(
        id = "attr_pen_dabolkarwadi",
        name = "Dabolkarwadi Artisan Village",
        category = "Culture",
        description = "Specialized artisan hamlet where master sculptors mold clay into divine forms.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Dabolkarwadi, Pen",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "09:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Dabolkarwadi Pen"
      ),
      DestinationAttraction(
        id = "attr_pen_park",
        name = "Pen Municipal Garden",
        category = "Nature",
        description = "Town park providing green lawns and relaxation areas.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Pen",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Pen Garden"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Ganesha Sculpting Studios & Temples",
        theme = "Artisans & Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Pen", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Pen Ganesha Artisan Workshops Tour", "Visit master sculpting studios in Rave and Dabolkarwadi to witness intricate idol making.", "Culture", "3 hours", "Fascinating master craftsmanship."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Traditional Konkani Thali.", "Food", "1.5 hours", "Local restaurant.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Baleshwar Temple Visit", "Explore the ancient stone Shiva temple.", "Temple", "1 hour", "Peaceful surroundings."),
          DestinationItineraryStop("04:00 PM", "Kamat Fort Ruins", "Explore historic fort remnants and valley views.", "Fort", "1.5 hours", "Short hike."),
          DestinationItineraryStop("06:00 PM", "Amba River Sunset", "Evening stroll by the riverbank.", "Sunset", "1 hour", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Jite megalithic site visit"),
        estimatedBudgetInr = 1400
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Jite Megaliths & Market Departure",
        theme = "Archaeology & Shopping",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Jite Megalithic Site", "Explore prehistoric stone circles and archaeological landmarks.", "Heritage", "1.5 hours", "Ancient history."),
          DestinationItineraryStop("10:30 AM", "Pen Town Bazaar Shopping", "Buy miniature Ganesha clay souvenirs, Konkani cashews, and spices.", "Market", "1.5 hours", "Unique souvenirs."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Konkani meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Mumbai, Alibag, or Pune.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Extended studio visits"),
        estimatedBudgetInr = 1300
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Pen Executive", "Comfort", "Mumbai-Goa Highway", "₹2,000 - ₹3,400 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Gurudatta Pen", "Standard", "Town Center", "₹1,200 - ₹2,200 / night", listOf("Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Prawn Masala", "Fresh river/sea prawns cooked in spicy coconut and kokum gravy.", false, true, "Pen Restaurants", "₹220 - ₹320"),
      DestinationFoodItem("Ukadiche Modak", "Steamed sweet dumplings.", true, true, "Pen Sweet Marts", "₹30 / pc")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Mumbai-Goa Highway (NH 66) via Vadkhal Naka (75 km south of Mumbai).",
      byBus = "Frequent MSRTC buses from Mumbai Parel, Thane, and Alibag to Pen.",
      byTrain = "Pen railway station on Konkan Railway Diva-Roha section.",
      byAir = "Mumbai International Airport (70 km)."
    )
  )

  val karjat = Destination(
    id = "dest_karjat",
    name = "Karjat",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Waterfalls, Kondana Ancient Caves & Ulhas Valley Hill Station",
    description = "A picturesque hill valley taluka in Raigad district nestled in the Sahyadri ranges. Famed for breathtaking monsoon waterfalls, ancient 1st-century BC Kondana Buddhist caves, river rafting on Ulhas river, and scenic farm villas.",
    bestTimeToVisit = "June to March (Paradise during monsoon rains)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Kondana Buddhist Caves", "Bhivpuri Waterfalls", "Ulhas Valley Trek", "Peth Fort (Kothaligad)", "Bhorundeshwar Temple", "ND Studio Film City", "Bahiri Cave", "Songiri Fort"),
    sampleBudgetPerDay = 2000,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.8f,
    highlights = listOf("Ancient Rock Caves", "Monsoon Waterfalls", "Sahyadri Fort Treks", "Film City & Nature"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_karjat_kondana",
        name = "Kondana Buddhist Caves",
        category = "Heritage",
        description = "A group of 16 rock-cut Buddhist caves dating back to the 1st century BC, featuring magnificent Chaitya hall, stupas, and ancient pillar carvings tucked inside a forest ravine.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Kondana Village, Karjat",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning Jungle Hike",
        mapQuery = "Kondana Caves Karjat"
      ),
      DestinationAttraction(
        id = "attr_karjat_bhivpuri",
        name = "Bhivpuri Waterfalls",
        category = "Nature",
        description = "A spectacular multi-tiered waterfall cascading down green mountain cliffs, highly popular for weekend picnics and waterfall rappelling.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Bhivpuri, Karjat",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "July to October (Monsoon)",
        mapQuery = "Bhivpuri Waterfalls Karjat"
      ),
      DestinationAttraction(
        id = "attr_karjat_kothaligad",
        name = "Peth Fort (Kothaligad)",
        category = "Fort",
        description = "The 'Beacon Fort' known for its distinctive pinnacle shape, internal rock-cut staircase leading to the summit, and panoramic views of Bhimashankar hills.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Peth / Karjat",
        visitDuration = "4 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Early Morning Trek",
        mapQuery = "Kothaligad Peth Fort Karjat"
      ),
      DestinationAttraction(
        id = "attr_karjat_nd_studio",
        name = "ND Studio Film City",
        category = "Entertainment",
        description = "Spansive film and television studio complex created by art director Nitin Desai, featuring massive movie sets and palaces.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Karjat Town",
        visitDuration = "2.5 hours",
        entryFee = "₹300 - ₹500",
        openingHours = "10:00 AM - 06:00 PM",
        bestTime = "Daylight",
        mapQuery = "ND Studio Karjat"
      ),
      DestinationAttraction(
        id = "attr_karjat_ulhas",
        name = "Ulhas Valley River Rafting & Trails",
        category = "Adventure",
        description = "Scenic valley where the Ulhas River cuts through mountain gorges, offering white-water river rafting during monsoon spillage.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Ulhas Valley, Karjat",
        visitDuration = "3 hours",
        entryFee = "Rafting operator fees apply",
        openingHours = "Monsoon season only",
        bestTime = "August to September",
        mapQuery = "Ulhas Valley Karjat"
      ),
      DestinationAttraction(
        id = "attr_karjat_bhorundeshwar",
        name = "Bhorundeshwar Temple",
        category = "Temple",
        description = "Ancient cave temple dedicated to Lord Shiva situated inside a rocky cliffside cavern.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Karjat",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Bhorundeshwar Temple Karjat"
      ),
      DestinationAttraction(
        id = "attr_karjat_market",
        name = "Karjat Town Organic Market",
        category = "Market",
        description = "Local hill market offering organic farm vegetables, honey, and local handicrafts.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Karjat Station Road",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Karjat Market"
      ),
      DestinationAttraction(
        id = "attr_karjat_river_park",
        name = "Ulhas Riverfront Garden",
        category = "Nature",
        description = "Green riverside park in Karjat town for relaxing evening walks.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Karjat",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Karjat River Park"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Kondana Buddhist Caves & Bhivpuri Falls",
        theme = "Caves & Waterfalls",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Karjat", "Hot Poha and Chai near station.", "Breakfast", "1 hour", "Station road.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Kondana Buddhist Caves Trek", "Scenic jungle trek to the 1st-century BC rock-cut caves and cascading ravine.", "Heritage", "3.5 hours", "Carry water and sturdy shoes."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Traditional Maharashtrian Thali.", "Food", "1.5 hours", "Local dhaba.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Bhivpuri Waterfalls Visit", "Enjoy the multi-tiered waterfalls and scenic cliff views.", "Nature", "2 hours", "Great photo spots."),
          DestinationItineraryStop("05:00 PM", "Bhorundeshwar Cave Temple", "Visit the unique cliffside cave shrine.", "Temple", "1 hour", "Spiritual serenity."),
          DestinationItineraryStop("06:30 PM", "Dinner & Farm Villa Stay", "Check in at resort or farm villa.", "Rest", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: ND Studio tour"),
        estimatedBudgetInr = 1900
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Kothaligad (Peth) Beacon Fort Trek",
        theme = "Fort Adventure",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Kothaligad Peth Fort Trek", "Morning trek up the famous beacon fort with internal rock-cut staircase.", "Trek", "4 hours", "Thrilling summit climb."),
          DestinationItineraryStop("11:30 AM", "Descent & Refresh", "Return to base village.", "Rest", "1 hour", "Rest."),
          DestinationItineraryStop("01:00 PM", "Lunch", "Rural Maharashtrian meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Mumbai or Pune via Karjat railway station.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Ulhas valley river rafting"),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("The Saltt Karjat", "Luxury Resort", "Near River", "₹4,500 - ₹7,500 / night", listOf("Pool", "Spa", "Fine Dining", "WiFi", "Mountain View")),
      DestinationStayRecommendation("Karjat Hill Resort", "Comfort", "Valley Road", "₹2,500 - ₹4,200 / night", listOf("AC", "Garden", "Restaurant", "Parking")),
      DestinationStayRecommendation("Green Valley Villa Karjat", "Villa", "Base Hills", "₹3,000 - ₹5,000 / night", listOf("Private Pool", "Kitchenette", "Lawn"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Karjat Special Rural Zunka Bhakar", "Spicy gram flour zunka with jowar bhakri and raw onion.", true, true, "Karjat Base Dhabas", "₹120 - ₹170"),
      DestinationFoodItem("Bhivpuri Fried Fish", "Fresh river fish shallow fried with spicy green chili masala.", false, true, "Local Dhabas", "₹220 - ₹320")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Mumbai-Pune Expressway (via Chowk/Khalapur) or Kalyan-Karjat highway (65 km from Thane, 100 km from Mumbai).",
      byBus = "MSRTC buses from Karjat bus stand to nearby towns.",
      byTrain = "Karad / Karjat is a major railway junction on Central Railway Mumbai suburban and mainline.",
      byAir = "Mumbai International Airport (75 km) or Pune Airport (105 km)."
    )
  )

  val khopoli = Destination(
    id = "dest_khopoli",
    name = "Khopoli",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Theme Park Capital of Imagicaa, Duke's Nose & Waterfalls",
    description = "A bustling industrial and tourist hill town at the base of the Bhor Ghat on the Mumbai-Pune Expressway. Famed for Imagicaa Theme & Water Park, Zenith Waterfall, Duke's Nose hiking trail, and industrial heritage.",
    bestTimeToVisit = "June to March",
    imageUrl = "https://images.unsplash.com/photo-1513151233558-d860c5398176?w=800",
    attractions = listOf("Imagicaa Theme & Water Park", "Zenith Waterfalls", "Duke's Nose (Nagphani) Viewpoint", "Pali Bhuteshwar Temple (nearby)", "Tatas Hydroelectric Lake", "Varasgaon Dam view", "Mahalakshmi Temple Khopoli", "Khandala Ghats base"),
    sampleBudgetPerDay = 2500,
    category = "Adventure",
    duration = "2D/1N",
    estimatedPrice = 6500,
    rating = 4.8f,
    highlights = listOf("Imagicaa Theme Park", "Zenith Jungle Waterfall", "Duke's Nose Trek", "Expressway Hub"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_khopoli_imagicaa",
        name = "Imagicaa Theme & Water Park",
        category = "Entertainment",
        description = "India's premier international-standard theme park featuring thrilling roller coasters, water slides, family rides, and live entertainment shows.",
        imageUrl = "https://images.unsplash.com/photo-1513151233558-d860c5398176?w=600",
        locationLabel = "Mumbai-Pune Expressway, Khopoli",
        visitDuration = "Full Day (6-7 hours)",
        entryFee = "₹1,499 - ₹2,499 (Park ticket)",
        openingHours = "10:30 AM - 08:00 PM",
        bestTime = "Morning entry for full rides",
        mapQuery = "Imagicaa Theme Park Khopoli"
      ),
      DestinationAttraction(
        id = "attr_khopoli_zenith",
        name = "Zenith Waterfalls",
        category = "Nature",
        description = "A majestic cascading forest waterfall tucked away in the Sahyadri foothills, extremely popular for monsoon bathing and nature photography.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Khopoli Forest",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Monsoon & Post-monsoon",
        mapQuery = "Zenith Waterfall Khopoli"
      ),
      DestinationAttraction(
        id = "attr_khopoli_dukes_nose",
        name = "Duke's Nose (Nagphani) Viewpoint",
        category = "Adventure",
        description = "A dramatic cliff resembling the nose of Wellington (Duke of Wellington), offering thrilling rock climbing, rappelling, and sweeping valley views.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Khandala / Khopoli Ghat",
        visitDuration = "4 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Early Morning Hike",
        mapQuery = "Dukes Nose Khandala Khopoli"
      ),
      DestinationAttraction(
        id = "attr_khopoli_mahalakshmi",
        name = "Mahalakshmi Temple Khopoli",
        category = "Temple",
        description = "Revered hilltop temple dedicated to Goddess Mahalakshmi overlooking the industrial and mountain landscape.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Khopoli",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Mahalakshmi Temple Khopoli"
      ),
      DestinationAttraction(
        id = "attr_khopoli_tata_lake",
        name = "Tata Hydroelectric Reservoir",
        category = "Nature",
        description = "Historic hydroelectric lake created by Tata Power in the early 20th century, surrounded by dense greenery.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Khopoli",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Sunset",
        mapQuery = "Tata Lake Khopoli"
      ),
      DestinationAttraction(
        id = "attr_khopoli_market",
        name = "Khopoli Town Bazaar",
        category = "Market",
        description = "Bustling town market offering local snacks, hardware crafts, and fresh produce.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Khopoli",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "09:00 AM - 08:00 PM",
        bestTime = "Daylight",
        mapQuery = "Khopoli Market"
      ),
      DestinationAttraction(
        id = "attr_khopoli_park",
        name = "Shivaji Park Khopoli",
        category = "Nature",
        description = "Town park for local recreation and evening strolls.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Khopoli",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Shivaji Park Khopoli"
      ),
      DestinationAttraction(
        id = "attr_khopoli_bhor_ghat",
        name = "Bhor Ghat Viewpoint",
        category = "Nature",
        description = "Historic mountain pass connecting Mumbai and Pune with sweeping expressway bridges.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Old Mumbai-Pune Highway",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Bhor Ghat Viewpoint Khopoli"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Imagicaa Theme & Water Park",
        theme = "Entertainment & Thrills",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Khopoli", "Hot Poha and Chai.", "Breakfast", "1 hour", "Expressway hotel.", isMeal = true),
          DestinationItineraryStop("10:30 AM", "Imagicaa Theme Park Day Pass", "Experience world-class roller coasters, 4D simulators, water rides, and live stunt shows.", "Entertainment", "6 hours", "Full day excitement."),
          DestinationItineraryStop("06:30 PM", "Evening Dinner at Theme Park Village", "Enjoy multi-cuisine dining at Imagicaa restaurants.", "Food", "2 hours", "Themed restaurants.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Zenith waterfalls visit (monsoon)"),
        estimatedBudgetInr = 3200
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Duke's Nose Trek & Zenith Waterfall",
        theme = "Adventure & Nature",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Duke's Nose (Nagphani) Hike", "Morning hike up the famous cliff near Khandala-Khopoli ghat.", "Trek", "3.5 hours", "Stunning valley views."),
          DestinationItineraryStop("11:30 AM", "Zenith Waterfalls Bath", "Refresh yourself in the cascading jungle waterfall.", "Nature", "2 hours", "Monsoon favorite."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Maharashtrian Thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Mumbai or Pune via Expressway.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Tata lake relaxation"),
        estimatedBudgetInr = 2100
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Novotel Imagicaa Khopoli", "Luxury Resort", "Imagicaa Complex", "₹6,000 - ₹10,500 / night", listOf("Pool", "Spa", "Theme Park Access", "Fine Dining", "WiFi")),
      DestinationStayRecommendation("The Dukes Retreat Khandala-Khopoli", "Resort", "Ghat Road", "₹4,500 - ₹7,200 / night", listOf("Valley View", "Pool", "Restaurant", "Garden")),
      DestinationStayRecommendation("Hotel Khopoli Residency", "Comfort", "Town Center", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Khopoli Highway Misal Pav", "Spicy sprouted moth bean curry with crunchy farsan and buttered pav.", true, true, "Expressway Food Courts", "₹80 - ₹120"),
      DestinationFoodItem("Chikki & Fudge", "Lonavala-Khopoli style peanut chikki and chocolate fudge.", true, true, "Highway Sweet Marts", "₹150 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Directly connected via Mumbai-Pune Expressway and Old Mumbai-Pune Highway (70 km from Mumbai, 80 km from Pune).",
      byBus = "Frequent MSRTC and Shivneri AC buses between Mumbai and Pune stop at Khopoli/Khalapur.",
      byTrain = "Khopoli is the terminus of Central Railway suburban Mumbai local trains.",
      byAir = "Mumbai Airport (70 km) or Pune Airport (85 km)."
    )
  )

  val panvel = Destination(
    id = "dest_panvel",
    name = "Panvel",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Gateway of Konkan, Karnala Bird Sanctuary & Prabalgad Forts",
    description = "A major transit and historical city in Raigad district serving as the eastern gateway to Mumbai and Konkan. Famed for Karnala Bird Sanctuary, Prabalgad and Matheran foothills, ancient Ballaleshwar temple in Pali nearby, and bustling markets.",
    bestTimeToVisit = "October to March (Bird watching peak in winter)",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Karnala Bird Sanctuary & Fort", "Prabalgad & Irshalgad Forts", "Panvel Ballaleshwar Temple (Pali nearby)", "Cidco Urban Haat", "Gadeshwar Dam & Lake", "Adai Waterfalls", "Smart City Promenade", "Old Panvel Walled Town"),
    sampleBudgetPerDay = 1900,
    category = "Wildlife",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.8f,
    highlights = listOf("Karnala Sanctuary & Fort", "Prabalgad Pinnacle Treks", "Gadeshwar Lake", "Konkan Gateway"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_panvel_karnala",
        name = "Karnala Bird Sanctuary & Fort",
        category = "Wildlife",
        description = "A lush protected forest sanctuary surrounding the historic Karnala hill fort (Funnel Hill), home to over 220 species of resident and migratory birds.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Mumbai-Goa Highway, Panvel",
        visitDuration = "4 hours",
        entryFee = "₹50",
        openingHours = "07:00 AM - 05:00 PM",
        bestTime = "Early Morning (November to February)",
        mapQuery = "Karnala Bird Sanctuary Panvel"
      ),
      DestinationAttraction(
        id = "attr_panvel_prabalgad",
        name = "Prabalgad & Irshalgad Forts",
        category = "Fort",
        description = "Dramatic Sahyadri hill fortresses offering thrilling trekking experiences, sheer rock cliffs, and iconic neighbor Kalavantin Durg pinnacle.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Thakurwadi / Panvel",
        visitDuration = "5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Early Morning Trek",
        mapQuery = "Prabalgad Fort Panvel"
      ),
      DestinationAttraction(
        id = "attr_panvel_gadeshwar",
        name = "Gadeshwar Dam & Lake",
        category = "Nature",
        description = "A serene artificial reservoir nestled amidst green hills, popular for peaceful nature walks, birdwatching, and sunset picnics.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Panvel",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Sunset",
        mapQuery = "Gadeshwar Dam Panvel"
      ),
      DestinationAttraction(
        id = "attr_panvel_ballaleshwar",
        name = "Ballaleshwar Ashtavinayak Temple Pali",
        category = "Temple",
        description = "A revered Ashtavinayak Ganesha temple located in Pali (30 km from Panvel), famous for its bell cast in Europe and twin sanctums.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Pali, Raigad (near Panvel)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Morning / Evening",
        mapQuery = "Ballaleshwar Temple Pali Raigad"
      ),
      DestinationAttraction(
        id = "attr_panvel_adai",
        name = "Adai Waterfalls",
        category = "Nature",
        description = "A scenic seasonal waterfall near Panvel popular among local nature lovers during monsoon.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Adai, Panvel",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "July to October",
        mapQuery = "Adai Waterfall Panvel"
      ),
      DestinationAttraction(
        id = "attr_panvel_market",
        name = "Old Panvel Walled Town Bazaar",
        category = "Market",
        description = "Historic trading bazaar offering brassware, spices, Konkani rice, and textiles.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Old Panvel",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "09:00 AM - 09:00 PM",
        bestTime = "Daylight",
        mapQuery = "Old Panvel Market"
      ),
      DestinationAttraction(
        id = "attr_panvel_urban_haat",
        name = "CIDCO Urban Haat",
        category = "Market",
        description = "Cultural craft bazaar showcasing handlooms, pottery, and tribal artifacts from across India.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "CBD Belapur / Panvel",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "10:00 AM - 09:00 PM",
        bestTime = "Evening",
        mapQuery = "CIDCO Urban Haat Belapur Panvel"
      ),
      DestinationAttraction(
        id = "attr_panvel_park",
        name = "Central Park Panvel",
        category = "Nature",
        description = "Urban green park with jogging tracks, fountains, and children's play zones.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Panvel",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Central Park Panvel"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Karnala Bird Sanctuary & Fort Trek",
        theme = "Wildlife & Trekking",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Panvel", "Hot Poha and Chai.", "Breakfast", "1 hour", "Town center.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Karnala Bird Sanctuary & Fort Trek", "Explore the protected forest sanctuary and hike up to Karnala Funnel Hill fort.", "Wildlife", "4 hours", "Carry binoculars for bird spotting."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Traditional Konkani Thali.", "Food", "1.5 hours", "Local highway restaurant.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Gadeshwar Dam & Lake", "Relax by the serene artificial reservoir surrounded by hills.", "Nature", "2 hours", "Peaceful sunset views."),
          DestinationItineraryStop("06:30 PM", "Old Panvel Bazaar Stroll", "Explore historic town market and dine out.", "Market", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Prabalgad fort trek"),
        estimatedBudgetInr = 1700
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Pali Ballaleshwar Temple Excursion",
        theme = "Temple Pilgrimage",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Drive to Pali Ashtavinayak", "Scenic drive to Pali (30 km) to visit the revered Ballaleshwar Ganesha temple.", "Temple", "2.5 hours", "Beautiful Konkan road."),
          DestinationItineraryStop("12:00 PM", "Return to Panvel & Urban Haat", "Visit CIDCO Urban Haat for artisan crafts.", "Market", "1.5 hours", "Handicraft shopping."),
          DestinationItineraryStop("01:30 PM", "Lunch", "Maharashtrian meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Departure", "Head to Mumbai or Pune via Panvel terminus.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Adai waterfalls visit"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Four Points by Sheraton Panvel", "Luxury", "Near Expressway", "₹5,500 - ₹9,000 / night", listOf("Pool", "Spa", "Fine Dining", "WiFi")),
      DestinationStayRecommendation("Hotel Panvel Palace", "Comfort", "Station Road", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "Parking", "WiFi")),
      DestinationStayRecommendation("Hotel Executive Inn", "Standard", "Old Mumbai-Pune Road", "₹1,500 - ₹2,500 / night", listOf("Clean Rooms", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Prawn Curry", "Fresh prawns cooked in tangy coconut and raw mango curry.", false, true, "Panvel Restaurants", "₹240 - ₹350"),
      DestinationFoodItem("Panvel Special Misal Pav", "Spicy sprout curry with farsan.", true, true, "Town Chowk Stalls", "₹60 - ₹90")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Major transit hub connected via Mumbai-Pune Expressway, Sion-Panvel Expressway, and NH 66 (40 km east of Mumbai).",
      byBus = "Extensive MSRTC, NMMT, and BEST bus connectivity from Mumbai, Thane, Pune, and Navi Mumbai.",
      byTrain = "Panvel is a major railway terminus connecting Konkan Railway, Central, and Harbour lines.",
      byAir = "Navi Mumbai International Airport (upcoming) / Mumbai International Airport (42 km)."
    )
  )

  val vasai = Destination(
    id = "dest_vasai",
    name = "Vasai",
    state = "Maharashtra",
    district = "Palghar",
    tagline = "Historic Vasai Fort, Portuguese Heritage & Coastal Beaches",
    description = "A historically profound coastal city in Palghar district north of Mumbai, famous for the magnificent 16th-century Vasai Fort (Bassein Fort) built by the Portuguese, serene beaches, and banana/flower farming.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Vasai Fort (Bassein Fort)", "Rajodi Beach", "Bhuigaon Beach", "Papdy Church (Our Lady of Grace)", "Nirmal Village", "Vasai Creek Mangroves", "Ghodbunder Fort (nearby)", "Kelve Beach (nearby)"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Portuguese Bassein Fort", "Scenic Coastal Beaches", "Ancient Churches", "East Indian Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_vasai_fort",
        name = "Vasai Fort (Bassein Fort)",
        category = "Heritage",
        description = "A massive 16th-century Portuguese fortress featuring stone ramparts, ruined cathedrals, bell towers, secret tunnels, and lush banyan tree overgrowth, famous as a Bollywood film shoot location.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Vasai West",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:30 PM",
        bestTime = "Morning or Golden Hour",
        mapQuery = "Vasai Fort Bassein Fort"
      ),
      DestinationAttraction(
        id = "attr_vasai_rajodi",
        name = "Rajodi Beach",
        category = "Beach",
        description = "A long, clean black-and-golden sand beach popular for sunset walks, camel rides, and beachside shacks serving East Indian seafood.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Rajodi, Vasai West",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Rajodi Beach Vasai West"
      ),
      DestinationAttraction(
        id = "attr_vasai_bhuigaon",
        name = "Bhuigaon Beach",
        category = "Beach",
        description = "A secluded and pristine white-sand beach flanked by dense suru (casuarina) tree plantations and calm blue waters.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Bhuigaon, Vasai West",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Early Morning & Sunset",
        mapQuery = "Bhuigaon Beach Vasai"
      ),
      DestinationAttraction(
        id = "attr_vasai_papdy",
        name = "Papdy Church (Our Lady of Grace)",
        category = "Heritage",
        description = "A historic 16th-century Catholic church reflecting Portuguese baroque architecture and deep local Christian heritage.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Papdy, Vasai West",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Sunday Mass / Evening",
        mapQuery = "Papdy Church Vasai"
      ),
      DestinationAttraction(
        id = "attr_vasai_nirmal",
        name = "Nirmal Village & Samadhi",
        category = "Heritage",
        description = "Historic village known for Saint Nivruttinath Samadhi and traditional East Indian community lifestyle.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Nirmal, Vasai",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Nirmal Village Vasai"
      ),
      DestinationAttraction(
        id = "attr_vasai_creek",
        name = "Vasai Creek Mangroves",
        category = "Nature",
        description = "Expansive tidal mangrove wetlands supporting rich birdlife and local fishing boats.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Vasai Creek",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Vasai Creek"
      ),
      DestinationAttraction(
        id = "attr_vasai_market",
        name = "Vasai West Market",
        category = "Market",
        description = "Bustling market offering fresh bananas, vegetables, flowers, and East Indian bottle masala spices.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Vasai Station West",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "08:00 AM - 09:00 PM",
        bestTime = "Daylight",
        mapQuery = "Vasai West Market"
      ),
      DestinationAttraction(
        id = "attr_vasai_park",
        name = "Vasai Municipal Promenade",
        category = "Nature",
        description = "Beautified coastal walkway for evening leisure.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Vasai",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Evening",
        mapQuery = "Vasai Promenade"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Vasai Fort (Bassein Fort) & Bhuigaon Beach",
        theme = "Portuguese Ruins & Beaches",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Vasai West", "Hot Poha and local tea.", "Breakfast", "1 hour", "Station area.", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Vasai Fort (Bassein Fort) Exploration", "Explore the sprawling 16th-century Portuguese fortress ruins, cathedrals, and stone bastions.", "Heritage", "3 hours", "Stunning photography and history."),
          DestinationItineraryStop("12:30 PM", "Lunch - East Indian Cuisine", "Authentic East Indian pork vindaloo or fish curry with fugads.", "Food", "1.5 hours", "Local East Indian restaurants.", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Papdy Church", "Visit the historic 16th-century church.", "Heritage", "1 hour", "Peaceful architecture."),
          DestinationItineraryStop("04:00 PM", "Bhuigaon Beach Sunset", "Unwind on the pristine white-sand beach flanked by suru trees.", "Beach", "2 hours", "Serene coastal sunset."),
          DestinationItineraryStop("07:00 PM", "Dinner", "Seafood dining.", "Food", "1.5 hours", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Rajodi beach shacks"),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Rajodi Beach & Spice Market",
        theme = "Coastal Leisure",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Rajodi Beach Morning Walk", "Enjoy sea breeze and beachside serenity.", "Beach", "1.5 hours", "Refreshing morning."),
          DestinationItineraryStop("10:30 AM", "Vasai West Market & Bottle Masala Shopping", "Buy authentic East Indian bottle masala and local bananas.", "Market", "1.5 hours", "Culinary souvenir."),
          DestinationItineraryStop("12:30 PM", "Lunch", "Seafood thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Departure", "Head to Mumbai via Vasai Road railway station.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Nirmal village visit"),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Royal Hometel Suites Vasai", "Comfort", "Vasai West", "₹3,200 - ₹5,500 / night", listOf("AC", "Pool", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Green Park Hotel Vasai", "Standard", "Station Road", "₹1,800 - ₹2,800 / night", listOf("AC", "Clean Rooms", "24/7 Desk")),
      DestinationStayRecommendation("Vasai Beach Villa", "Villa", "Bhuigaon Beach", "₹3,500 - ₹6,000 / night", listOf("Beachfront", "Kitchenette", "Lawn"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("East Indian Bottle Masala Pork / Chicken", "Complex artisanal spice blend cooked with pork or chicken.", false, true, "Vasai East Indian Homes & Eateries", "₹220 - ₹350"),
      DestinationFoodItem("Fugads & Panrolls", "Traditional East Indian festive fried pastries and coconut rolls.", true, true, "Vasai Bakeries", "₹40 / pc")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Western Express Highway and Ghodbunder Road (50 km north of Mumbai).",
      byBus = "VVMT and MSRTC buses connecting Vasai to Mumbai and Thane.",
      byTrain = "Vasai Road is a major railway junction on Western Railway mainline and Vasai-Roha chord line.",
      byAir = "Mumbai International Airport (45 km)."
    )
  )

  val allBatch8Destinations: List<Destination> = listOf(
    karad,
    satara,
    phaltan,
    patan,
    mahad,
    pen,
    karjat,
    khopoli,
    panvel,
    vasai
  )
}
