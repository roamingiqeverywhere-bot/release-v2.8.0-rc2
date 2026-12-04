package com.example.data

/**
 * Curated destination guides for the 13 expanded Maharashtra regions:
 * Nagpur, Amravati, Akola, Chandrapur, Jalna, Parbhani, Latur,
 * Nanded-Waghala, Jalgaon, Dhule, Ahilyanagar (Ahmednagar), Malegaon, and Nashik.
 */
object CuratedMaharashtraDestinations {

  val nagpur = Destination(
    id = "dest_nagpur",
    name = "Nagpur",
    state = "Maharashtra",
    district = "Nagpur",
    tagline = "Orange City, Zero Mile Marker & Tiger Gateway of India",
    description = "The winter capital of Maharashtra and the geographical center of India. Famed for its lush orange orchards, world-renowned Buddhist monument Deekshabhoomi, historic Sitabuldi Fort, Gorewada International Zoo & Safari, Futala Lake, and fiery Saoji cuisine.",
    bestTimeToVisit = "October to March (Pleasant winter weather; avoid peak summer heat)",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Deekshabhoomi", "Ramtek Temple & Fort", "Sitabuldi Fort", "Futala Lake", "Gorewada International Zoo & Safari", "Zero Mile Stone", "Ambazari Lake & Garden", "Orange Orchards"),
    sampleBudgetPerDay = 2400,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 4800,
    rating = 4.8f,
    highlights = listOf("Historical Sites", "Wildlife & Nature", "Orange City & Food", "Markets & Shopping", "Buddhist Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_nagpur_deekshabhoomi",
        name = "Deekshabhoomi",
        category = "Heritage",
        description = "A sacred monument of Buddhism with the largest hollow stupa in Asia, where Dr. B. R. Ambedkar embraced Buddhism in 1956.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Ramdaspeth, Nagpur",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:30 PM",
        bestTime = "Early Morning & Evening",
        mapQuery = "Deekshabhoomi Nagpur"
      ),
      DestinationAttraction(
        id = "attr_nagpur_ramtek",
        name = "Ramtek Fort Temple",
        category = "Temple",
        description = "An ancient hilltop fortress temple where Lord Rama is believed to have rested, with panoramic valley views and poet Kalidasa's memorial.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Ramtek Hill (45 km from Nagpur)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning hours",
        mapQuery = "Ramtek Fort Temple Nagpur"
      ),
      DestinationAttraction(
        id = "attr_nagpur_sitabuldi",
        name = "Sitabuldi Fort",
        category = "Fort",
        description = "A British-era hill fortress in the center of Nagpur, site of the historic 1817 Battle of Sitabuldi, now maintained by the Indian Army.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Sitabuldi, Central Nagpur",
        visitDuration = "1.5 hours",
        entryFee = "Free (Open on designated national holidays & public days)",
        openingHours = "09:00 AM - 04:00 PM (Check seasonal schedule)",
        bestTime = "Morning",
        mapQuery = "Sitabuldi Fort Nagpur"
      ),
      DestinationAttraction(
        id = "attr_nagpur_futala",
        name = "Futala Lake & Musical Fountains",
        category = "Nature",
        description = "A historic lake built by the Bhonsle kings, famous for vibrant evening promenades, street food, and musical colored fountains.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "West Nagpur",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours (Fountain shows in evening)",
        bestTime = "06:00 PM - 09:00 PM",
        mapQuery = "Futala Lake Nagpur"
      ),
      DestinationAttraction(
        id = "attr_nagpur_gorewada",
        name = "Gorewada Zoo & Night Safari",
        category = "Nature",
        description = "One of India's largest international wildlife safari parks featuring jungle safari, bio-park trails, and wildlife rescue centers.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Gorewada, Katol Road",
        visitDuration = "3 hours",
        entryFee = "₹100 - ₹350 (Safari bus)",
        openingHours = "08:30 AM - 05:00 PM (Closed Mondays)",
        bestTime = "Morning Safari (09:00 AM)",
        mapQuery = "Gorewada Zoo Nagpur"
      ),
      DestinationAttraction(
        id = "attr_nagpur_zero_mile",
        name = "Zero Mile Stone & Heritage Precinct",
        category = "Heritage",
        description = "A historic sandstone monument erected by the British in 1907 marking the exact geographical center point of colonial India.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Civil Lines, Nagpur",
        visitDuration = "45 mins",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Daylight",
        mapQuery = "Zero Mile Stone Nagpur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "City Highlights & Heritage",
        theme = "Culture & Monuments",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Nagpur & Tarri Poha Breakfast", "Start your morning with iconic spicy Tarri Poha and Kadak Chai at Ramji-Shyamji.", "Breakfast", "1 hour", "Order mild tarri if sensitive to spice.", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Visit Deekshabhoomi", "Explore the sacred Buddhist Stupa, tranquil prayer grounds, and museum library.", "Heritage", "2 hours", "Remove shoes before entering."),
          DestinationItineraryStop("12:00 PM", "Zero Mile Stone & Sitabuldi Precinct", "See the geographical center marker of India and nearby historic monuments.", "Heritage", "1 hour", "Walk through Civil Lines."),
          DestinationItineraryStop("01:30 PM", "Lunch - Authentic Saoji Feast", "Experience fiery Saoji chicken, mutton or paneer made with 32 roasted spices.", "Food", "1.5 hours", "Try Puran Singh Saoji or Jagdish Saoji.", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Maharajbagh Zoo & Botanical Gardens", "Stroll through the historic Bhonsle royal gardens and shade trees.", "Nature", "1.5 hours", "Peaceful green sanctuary."),
          DestinationItineraryStop("05:30 PM", "Sunset & Musical Fountains at Futala Lake", "Watch the dusk reflection over the lake while enjoying local evening snacks.", "Sunset", "2 hours", "Famous street food promenade."),
          DestinationItineraryStop("08:00 PM", "Dinner & Santra Barfi Shopping", "Sample fresh Nagpur Orange Barfi and local sweets at Haldiram's.", "Market", "1.5 hours", "Great gift boxes available.", isMeal = true)
        ),
        alternativeOptions = listOf("Option A: Day excursion to Ramtek Fort Temple (45 km)", "Option B: Visit Pench Tiger Reserve border gate"),
        estimatedBudgetInr = 2200
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Wildlife & Orange Groves",
        theme = "Jungle Safari & Orchards",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Ambazari Lake & Boating", "Morning walk along the scenic reservoir and peaceful garden pathways.", "Nature", "1.5 hours", "Boating available."),
          DestinationItineraryStop("10:00 AM", "Gorewada International Zoo & Safari", "Take an open-top safari through natural forest habitats to spot tigers, leopards, and deer.", "Wildlife", "3 hours", "Book safari slot online in advance."),
          DestinationItineraryStop("01:30 PM", "Lunch - Varhadi Thali", "Wholesome Vidarbha meal of Zunka Bhakar, Patodi Rassa, and fresh buttermilk.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Explore Orange Orchards", "Visit Kalmeshwar groves, taste fresh citrus, and purchase authentic Nagpur oranges.", "Orchards", "2 hours", "Best during November-February harvest."),
          DestinationItineraryStop("06:30 PM", "Evening Departure from Nagpur", "Connect via Nagpur Junction or Dr. Babasaheb Ambedkar Airport.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option A: Khindsi Lake water sports (near Ramtek)", "Option B: Raman Science Centre & Planetarium"),
        estimatedBudgetInr = 2500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Radisson Blu Hotel Nagpur", "Luxury", "Wardha Road", "₹6,000 - ₹10,500 / night", listOf("AC", "Pool", "Fine Dining", "WiFi", "Airport Shuttle")),
      DestinationStayRecommendation("Hotel Centre Point", "Comfort", "Ramdaspeth", "₹2,800 - ₹4,500 / night", listOf("AC", "Central Location", "Restaurant", "Parking")),
      DestinationStayRecommendation("Tuli Imperial", "Heritage Comfort", "Ramdaspeth", "₹3,200 - ₹5,200 / night", listOf("AC", "Pool", "Multi-cuisine", "Gym")),
      DestinationStayRecommendation("Urban Transit Hostel & Lodge", "Budget", "Near Nagpur Railway Station", "₹800 - ₹1,400 / night", listOf("Clean Rooms", "WiFi", "24/7 Desk", "Hot Water"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Nagpur Tarri Poha", "Steamed flattened rice topped with spicy chana gravy (tarri), chopped onions, kothimbir, and sev.", true, true, "Ramji-Shyamji Poha, KP Ground", "₹40 - ₹70"),
      DestinationFoodItem("Saoji Mutton / Chicken Curry", "The signature fiery culinary heritage of the Halba Koshti weavers, cooked in deep-roasted spices without added color.", false, true, "Jagdish Saoji Bhojnalaya, Shankar Saoji", "₹240 - ₹420"),
      DestinationFoodItem("Nagpur Santra Barfi (Orange Sweet)", "Rich mawa fudge infused with real orange pulp and zest, a legendary Nagpur delicacy.", true, true, "Haldiram's & Heera Sweets", "₹140 - ₹280 / box"),
      DestinationFoodItem("Patodi Rassa", "Gram flour rolls cooked in a spicy, thin Vidarbha-style red gravy with bhakri.", true, true, "Local Varhadi restaurants", "₹120 - ₹180")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Samruddhi Mahamarg (Mumbai-Nagpur Expressway, 7 hrs), NH44 (North-South corridor), and NH53.",
      byBus = "MSRTC and private luxury sleeper buses operate from Pune, Mumbai, Hyderabad, Raipur, and Jabalpur to Ganesh Peth Bus Station.",
      byTrain = "Nagpur Junction is a major railway terminal linking every corner of India with high-speed Rajdhani, Vande Bharat, and express trains.",
      byAir = "Dr. Babasaheb Ambedkar International Airport (NAG) connects to Mumbai, Delhi, Bengaluru, Pune, Doha, and Sharjah."
    ),
    safetyTips = listOf(
      "Summer temperatures (April to June) can exceed 44°C; carry ample water, oral rehydration salts, and avoid midday outdoor treks.",
      "Book Gorewada zoo and jungle safari permits in advance during weekends and holiday seasons."
    ),
    travelTips = listOf(
      "Best time is October to March when days are mild and pleasant.",
      "Winter season (December-January) is ideal for fresh orange harvesting and birdwatching at Ambazari Lake."
    )
  )

  val amravati = Destination(
    id = "dest_amravati",
    name = "Amravati",
    state = "Maharashtra",
    district = "Amravati",
    tagline = "Sacred Ambadevi Shrine, Melghat Tigers & Satpura Hill Retreats",
    description = "A cultural bastion in the Vidarbha region blessed with the ancient Shakti Peetha of Goddess Ambadevi, the cool Satpura hill retreat of Chikhaldara, the wild biodiversity of Melghat Tiger Reserve, and scenic reservoirs like Upper Wardha Dam.",
    bestTimeToVisit = "October to March (Pleasant weather; monsoon turns Chikhaldara lush green)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Ambadevi Temple", "Chikhaldara Hill Station (~85 km)", "Melghat Tiger Reserve (~95 km)", "Upper Wardha Dam (Simbhora)", "Shri Ekvira Devi Temple", "Gawilgarh Fort (~85 km)", "Chikhaldara Viewpoints", "Kondeshwar Temple"),
    sampleBudgetPerDay = 1900,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.7f,
    highlights = listOf("Ancient Ambadevi Temple", "Chikhaldara Hill Station", "Melghat Tiger Reserve", "Upper Wardha Dam", "Khandesh & Varhadi Cuisine"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_amravati_ambadevi",
        name = "Shri Ambadevi Temple",
        category = "Temple",
        description = "An ancient, highly revered temple dedicated to Goddess Ambadevi, city's presiding deity, associated with the legend of Rukmini's swayamwar.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "City Center, Amravati",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 10:00 PM",
        bestTime = "Morning Pooja & Navratri",
        mapQuery = "Ambadevi Temple Amravati"
      ),
      DestinationAttraction(
        id = "attr_amravati_chikhaldara",
        name = "Chikhaldara Hill Station & Viewpoints",
        category = "Hills",
        description = "The only coffee-growing hill station in Maharashtra, perched at 1,118m with mist-covered cliffs, waterfalls, and panoramic viewpoints like Devi Point and Hurricane Point.",
        imageUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=600",
        locationLabel = "Chikhaldara (85 km north of Amravati)",
        visitDuration = "4-5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Monsoon to Winter",
        mapQuery = "Chikhaldara Hill Station"
      ),
      DestinationAttraction(
        id = "attr_amravati_melghat",
        name = "Melghat Tiger Reserve",
        category = "Nature",
        description = "A sprawling tiger sanctuary in the Satpura range, home to Bengal tigers, leopards, sloth bears, and the rare forest owlet.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Melghat Range (~95 km from city)",
        visitDuration = "4 hours",
        entryFee = "₹150 - ₹500 (Safari)",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning Safari",
        mapQuery = "Melghat Tiger Reserve Amravati"
      ),
      DestinationAttraction(
        id = "attr_amravati_upper_wardha",
        name = "Upper Wardha Dam (Nal Damyanti Sagar)",
        category = "Nature",
        description = "A massive gravity dam on the Wardha River offering scenic backwaters, boating facilities, and peaceful sunset picnic spots.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Simbhora (35 km from city)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Late Afternoon",
        mapQuery = "Upper Wardha Dam Simbhora"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "City Temples & Scenic Reservoirs",
        theme = "Spiritual & City Walk",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Amravati & Breakfast", "Enjoy local Poha and Gulgule with hot chai.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Shri Ambadevi & Ekvira Devi Temple", "Seek blessings at the twin holy shrines in the heart of town.", "Temple", "2 hours"),
          DestinationItineraryStop("11:30 AM", "Kondeshwar Temple & Gorge", "Visit the ancient Shiva temple set amidst rocky waterfalls and streams.", "Nature", "1.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Local Varhadi Thali", "Enjoy spicy Varhadi curry, Zunka Bhakar, and thecha.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Upper Wardha Dam Sunset", "Drive to Simbhora reservoir to watch the sun dip across the wide backwaters.", "Sunset", "2.5 hours"),
          DestinationItineraryStop("07:30 PM", "Amravati Market Stroll & Dinner", "Explore Rajkamal Chowk for handlooms and local snacks.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Chikhaldara Hill Station & Forts",
        theme = "Mist-Covered Hills",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Drive to Chikhaldara (Satpura Hills)", "Scenic winding ghat road climbing to 1,118 meters.", "Drive", "2 hours"),
          DestinationItineraryStop("09:30 AM", "Explore Gawilgarh Fort Ruins", "Walk the vast mountain ramparts overlooking the Melghat forest canopy.", "Fort", "2.5 hours"),
          DestinationItineraryStop("12:30 PM", "Lunch at Chikhaldara", "Homestyle meal featuring local organic vegetables and sweet corn.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Devi Point & Hurricane Point", "Panoramic views of valleys and waterfalls.", "Viewpoint", "2 hours"),
          DestinationItineraryStop("05:00 PM", "Return to Amravati City / Onward Journey", "Descend to Amravati or Badnera Junction.", "Transit", "2 hours")
        ),
        estimatedBudgetInr = 2100
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Grand Mehfil Hotel", "Comfort", "Camp Road, Amravati", "₹2,500 - ₹4,200 / night", listOf("AC", "Pool", "Restaurant", "WiFi")),
      DestinationStayRecommendation("MTDC Resort Chikhaldara", "Hill Resort", "Chikhaldara Plateau", "₹2,200 - ₹3,800 / night", listOf("Valley View", "Cottages", "Restaurant", "Gardens")),
      DestinationStayRecommendation("Hotel Regency", "Budget", "Near Railway Station", "₹900 - ₹1,600 / night", listOf("AC", "WiFi", "Room Service"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Varhadi Thali", "Spicy chickpea and lentil preparations, Patodi rassa, and hot jowar bhakri.", true, true, "Local Khanawals near Rajkamal Chowk", "₹120 - ₹200"),
      DestinationFoodItem("Gulgule & Jalebi", "Deep-fried sweet jaggery-wheat dumplings, an authentic festive Vidarbha sweet.", true, true, "Amravati Old Bazaar", "₹50 - ₹90")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected by NH53 (Surat-Kolkata highway) directly to Nagpur (150 km) and Akola (90 km).",
      byBus = "Central Bus Stand provides frequent MSRTC and private bus services to Pune, Mumbai, and Nagpur.",
      byTrain = "Badnera Junction (approx. 10 km) on the Mumbai-Howrah trunk line connects all major trains. Amravati Terminal handles local expresses.",
      byAir = "Dr. Panjabrao Deshmukh Airport / Nearest major commercial airport is Nagpur (approx. 150 km)."
    ),
    safetyTips = listOf("Take care on winding hill roads when driving between Amravati and Chikhaldara during monsoon.")
  )

  val akola = Destination(
    id = "dest_akola",
    name = "Akola",
    state = "Maharashtra",
    district = "Akola",
    tagline = "Cotton City of Vidarbha, Asadgad Ramparts & Narnala Wildlife",
    description = "A historic commercial and agricultural center famed as the Cotton City of Maharashtra. Home to the medieval Akola Fort (Asadgad), the sacred Raj Rajeshwar Temple on the Morna River, the ancient hill fort of Narnala in the Satpura range, and Katepurna Wildlife Sanctuary.",
    bestTimeToVisit = "October to March (Pleasant winter weather)",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Akola Fort (Asadgad)", "Raj Rajeshwar Temple", "Narnala Fort (~65 km)", "Katepurna Wildlife Sanctuary (~40 km)", "Nila Peth Lake", "Jaferabad Fort", "Umri Dam", "Cotton & Handloom Markets"),
    sampleBudgetPerDay = 1700,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.6f,
    highlights = listOf("Akola Fort (Asadgad)", "Raj Rajeshwar Temple", "Narnala Hill Fort", "Katepurna Wildlife Sanctuary", "Cotton Markets & Textiles"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_akola_fort",
        name = "Akola Fort (Asadgad)",
        category = "Fort",
        description = "A massive medieval fortress with stone ramparts and historic bastion towers (Fateh Burj) located right in the center of Akola city.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "City Center, Akola",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Akola Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_akola_raj_rajeshwar",
        name = "Shri Raj Rajeshwar Temple",
        category = "Temple",
        description = "An ancient Shiva temple with intricate stone sanctum on the banks of the Morna River, the spiritual protector of Akola.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Morna Riverbank, Akola",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning Pooja & Maha Shivratri",
        mapQuery = "Raj Rajeshwar Temple Akola"
      ),
      DestinationAttraction(
        id = "attr_akola_narnala",
        name = "Narnala Fort (Shahnur)",
        category = "Fort",
        description = "A breathtaking 10th-century hill fortress complex comprising three forts (Jafarabad, Narnala, and Teliagarh) in the Satpura range.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Satpura Range (~65 km from Akola)",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 05:30 PM",
        bestTime = "Morning or late afternoon",
        mapQuery = "Narnala Fort Akola"
      ),
      DestinationAttraction(
        id = "attr_akola_katepurna",
        name = "Katepurna Wildlife Sanctuary",
        category = "Nature",
        description = "A rich dry deciduous sanctuary around Katepurna reservoir, famous for the four-horned antelope (Chousingha), blackbucks, and leopard sightings.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Katepurna (~40 km from city)",
        visitDuration = "2.5 hours",
        entryFee = "₹50",
        openingHours = "06:30 AM - 05:30 PM",
        bestTime = "Early Morning",
        mapQuery = "Katepurna Wildlife Sanctuary"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "City Heritage & Sacred Shrines",
        theme = "Forts & Riverfront",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Akola & Breakfast", "Warm Poha with spicy sev and tea.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Raj Rajeshwar Temple", "Offer prayers at the ancient Shiva lingam by the Morna River.", "Temple", "1.5 hours"),
          DestinationItineraryStop("11:00 AM", "Explore Akola Fort (Asadgad)", "Walk through stone ramparts and discover city history.", "Fort", "1.5 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch - Varhadi Cuisine", "Savor spicy Bharli Vangi with hot jowar bhakri and garlic thecha.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Cotton Markets & Nila Peth Lake", "Visit the famous cotton textile wholesale markets and stroll by the lake.", "Market", "2 hours"),
          DestinationItineraryStop("06:30 PM", "Evening at Umri Dam", "Peaceful sunset across the calm reservoir waters.", "Sunset", "1.5 hours"),
          DestinationItineraryStop("08:00 PM", "Dinner & Relax", "Enjoy Puran Poli or spicy Saoji chicken.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Narnala Fort & Wildlife Excursion",
        theme = "Mountain Fort & Wildlife",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Depart for Narnala Fort", "Drive through the rolling Satpura hills towards Shahnur gate.", "Drive", "1.5 hours"),
          DestinationItineraryStop("08:30 AM", "Trek and Explore Narnala Fort", "Walk through historic Mahakali Gate, water cisterns, and mountain bastions.", "Fort", "3 hours", "Wear good walking shoes."),
          DestinationItineraryStop("12:30 PM", "Picnic / Village Lunch", "Simple rustic meal with fresh buttermilk.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Katepurna Wildlife Sanctuary", "Spot blackbucks and migratory waterfowl around the reservoir.", "Nature", "2.5 hours"),
          DestinationItineraryStop("06:00 PM", "Return to Akola / Onward Journey", "Depart via Akola Junction on the main railway line.", "Transit", "1 hour")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Green Oasis", "Comfort", "National Highway 53, Akola", "₹1,800 - ₹3,200 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Ratanlal C. Biyani Hotel", "Comfort", "Station Road", "₹1,500 - ₹2,600 / night", listOf("AC", "Central Location", "Vegetarian Dining")),
      DestinationStayRecommendation("Akola City Inn", "Budget", "Opposite Railway Station", "₹800 - ₹1,400 / night", listOf("Clean Rooms", "24/7 Desk", "Hot Water"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Bharli Vangi with Jowar Bhakri", "Small brinjals stuffed with roasted peanuts, coconut, sesame, and spices in rich gravy.", true, true, "Local Khanawals near Open Theatre", "₹110 - ₹170"),
      DestinationFoodItem("Varhadi Chicken / Mutton", "Spicy Vidarbha curry prepared with black roasted spices.", false, true, "Hotel Rasoi & City Dhabas", "₹220 - ₹360")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Located on NH53 (National Highway) connecting Amravati, Nagpur, and Dhule.",
      byBus = "Central Bus Stand connects to Mumbai, Pune, Nagpur, Nanded, and Indore.",
      byTrain = "Akola Junction is a key railway node on the Mumbai-Nagpur-Howrah mainline.",
      byAir = "Akola domestic airstrip / Nearest commercial airport is Nagpur (approx. 240 km) or Aurangabad (~220 km)."
    ),
    safetyTips = listOf("Carry sunscreen and sun hats when hiking around Narnala Fort ramparts.")
  )

  val chandrapur = Destination(
    id = "dest_chandrapur",
    name = "Chandrapur",
    state = "Maharashtra",
    district = "Chandrapur",
    tagline = "Black Gold Capital, Tadoba Tigers & Ancient Gond Dynasty Forts",
    description = "Known as the City of Black Gold for its coal mines, and globally celebrated as the primary gateway to the renowned Tadoba-Andhari Tiger Reserve. Chandrapur features ancient Gond kingdom stone city walls, revered Mahakali Temple, peaceful lakes, and thick teak forests.",
    bestTimeToVisit = "October to March (Best for Tadoba safaris; pleasant climate)",
    imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=800",
    attractions = listOf("Tadoba-Andhari Tiger Reserve (~45 km)", "Chandrapur Fort & City Walls", "Mahakali Temple", "Ramala Lake", "Dera Dam", "Kawasan Lake", "Tekadi Hill Garden", "Wildlife & Nature Trails"),
    sampleBudgetPerDay = 2800,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 5600,
    rating = 4.9f,
    highlights = listOf("Tadoba Tiger Reserve", "Gond Era Forts", "Mahakali Temple", "Scenic Lakes & Dams", "Forest Biodiversity"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_chandrapur_tadoba",
        name = "Tadoba-Andhari Tiger Reserve",
        category = "Nature",
        description = "One of India's most famous tiger reserves with the highest tiger density, pristine bamboo forests, and frequent big-cat sightings.",
        imageUrl = "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=600",
        locationLabel = "Moharli / Kolara Gate (~45 km from city)",
        visitDuration = "4-5 hours",
        entryFee = "₹1,500 - ₹3,500 (Gypsy safari package)",
        openingHours = "06:00 AM - 10:00 AM & 02:30 PM - 06:00 PM (Closed Tuesdays)",
        bestTime = "Early Morning Safari",
        mapQuery = "Tadoba Andhari Tiger Reserve Moharli"
      ),
      DestinationAttraction(
        id = "attr_chandrapur_fort",
        name = "Chandrapur Fort & Gond Ramparts",
        category = "Fort",
        description = "Extensive 15th-century stone fortification constructed by the Gond kings Khandkya Ballal Shah, with 4 monumental gateway arches.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Old City, Chandrapur",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning or late afternoon",
        mapQuery = "Chandrapur Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_chandrapur_mahakali",
        name = "Mahakali Temple",
        category = "Temple",
        description = "A revered historic temple dedicated to Goddess Mahakali, drawing hundreds of thousands of pilgrims during Chaitra fair.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Jharpat River, Chandrapur",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Mahakali Temple Chandrapur"
      ),
      DestinationAttraction(
        id = "attr_chandrapur_ramala",
        name = "Ramala Lake & Gardens",
        category = "Nature",
        description = "A serene lake in the heart of Chandrapur with walking promenades, boating, and scenic sunset picnic spots.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Chandrapur Town",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset (05:30 PM)",
        mapQuery = "Ramala Lake Chandrapur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Tadoba Jungle Safari & Wildlife",
        theme = "Tiger Tracking in Wilderness",
        stops = listOf(
          DestinationItineraryStop("05:30 AM", "Morning Gypsy Safari in Tadoba", "Enter Moharli gate at dawn for premier tiger, leopard, and wild dog sightings.", "Wildlife", "4 hours", "Book online months in advance."),
          DestinationItineraryStop("10:30 AM", "Return & Forest Resort Breakfast", "Fresh breakfast amidst the natural teak tree groves.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("01:00 PM", "Lunch - Local Varhadi Specialties", "Fiery Vidarbha curry with warm bhakri and buttermilk.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Chandrapur Fort & City Gates", "Explore the ancient Gond kingdom bastions and stone carvings.", "Fort", "2 hours"),
          DestinationItineraryStop("06:00 PM", "Sunset at Ramala Lake", "Stroll along the lakeside garden path and enjoy street snacks.", "Sunset", "1.5 hours"),
          DestinationItineraryStop("08:00 PM", "Dinner & Relax in Chandrapur", "Taste Saoji or Varhadi preparations.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 3500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Heritage Temples & Forest Reservoirs",
        theme = "Spiritual & Nature Serenity",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart", "Hot Poha and Chai before heading out.", "Breakfast", "45 mins", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Darshan at Mahakali Temple", "Offer prayers at the ancient shrine of Goddess Mahakali.", "Temple", "1.5 hours"),
          DestinationItineraryStop("11:00 AM", "Visit Dera Dam & Kawasan Lake", "Quiet nature spot surrounded by thick forest cover and birds.", "Nature", "2 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Local Maharashtrian Thali", "Freshly prepared vegetarian or chicken thali.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Tekadi (Hill Garden) Viewpoint", "Climb the hill garden for panoramic views across Chandrapur city and mines.", "Viewpoint", "1.5 hours"),
          DestinationItineraryStop("06:00 PM", "Evening Departure from Chandrapur", "Board express trains from Chandrapur Station or drive to Nagpur.", "Transit", "1 hour")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Tadoba Jungle Camp", "Luxury Wildlife Resort", "Moharli Gate, Tadoba", "₹8,500 - ₹16,000 / night", listOf("AC", "Safari Bookings", "Pool", "Buffet", "Naturalist")),
      DestinationStayRecommendation("Hotel Siddharth Chandrapur", "Comfort", "Near Bus Stand", "₹1,800 - ₹3,200 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Royal Palace Hotel", "Comfort", "Civil Lines", "₹1,500 - ₹2,500 / night", listOf("AC", "Room Service", "Free Parking"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Varhadi Thali & Saoji Chicken", "Hot, spiced chicken or mutton with thick roasted onion gravy, served with jowar bhakri.", false, true, "Local Khanawals & Tadoba road dhabas", "₹220 - ₹380"),
      DestinationFoodItem("Zunka Bhakar with Thecha", "Thick gram flour curry seasoned with garlic and mustard, paired with fiery green chili thecha.", true, true, "City central eateries", "₹100 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 150 km from Nagpur via State Highway 3. Connected by NH353B.",
      byBus = "Frequent state and private buses connect Chandrapur to Nagpur, Pune, Hyderabad, and Wardha.",
      byTrain = "Chandrapur Railway Station is a major stop on the New Delhi-Chennai main trunk line.",
      byAir = "Dr. Babasaheb Ambedkar International Airport, Nagpur (approx. 145 km) is the nearest commercial airport."
    ),
    safetyTips = listOf(
      "Never disembark from safari gypsies inside Tadoba Tiger Reserve; follow official forest guide rules at all times.",
      "Carry insect repellent and neutral-colored clothing (khaki, olive green) on safaris."
    )
  )

  val jalna = Destination(
    id = "dest_jalna",
    name = "Jalna",
    state = "Maharashtra",
    district = "Jalna",
    tagline = "Steel & Seed Capital, Shivaji Maharaj Killa & Spiritual Shrines",
    description = "Known across India as the Steel City and Seed Capital of Maharashtra. Famed for its historic Jalna Fort (Shivaji Maharaj Killa), the sacred Ambika Mata Temple, Girmala Dam, beautiful Jain shrines, and its strategic proximity to the UNESCO heritage wonders of Ellora, Daulatabad, and Ajanta.",
    bestTimeToVisit = "October to March (Pleasant winter weather)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Jalna Fort (Shivaji Maharaj Killa)", "Ambika Mata Temple", "Jalna Dam (Girmala Dam)", "Kundalika Falls (~25 km, Seasonal)", "Sufi Sant Dargah", "Nandura Madhmeshwar Temple (~18 km)", "Ancient Jain Temples", "Nearby: Ellora & Daulatabad (~65-75 km in CSN)"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.6f,
    highlights = listOf("Jalna Fort (Shivaji Killa)", "Ambika Mata Temple", "Girmala Dam Lake", "Country & Rural Getaways", "Gateway to Ellora & Ajanta"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_jalna_fort",
        name = "Jalna Fort (Shivaji Maharaj Killa)",
        category = "Fort",
        description = "A historic fort associated with Chhatrapati Shivaji Maharaj's campaigns, featuring thick stone ramparts and Persian inscriptions.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Mastgad, Jalna City",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Jalna Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_jalna_ambika_mata",
        name = "Ambika Mata Temple",
        category = "Temple",
        description = "A revered temple in the heart of Jalna attracting devotees from across the region, especially during Navratri festivities.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Jalna City Center",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 09:00 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Ambika Mata Temple Jalna"
      ),
      DestinationAttraction(
        id = "attr_jalna_girmala_dam",
        name = "Jalna Dam (Girmala Reservoir)",
        category = "Nature",
        description = "A scenic reservoir situated on the outskirts of Jalna, popular for weekend family picnics, birdwatching, and evening sunsets.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Girmala (approx. 10 km from Jalna)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Late Afternoon",
        mapQuery = "Girmala Dam Jalna"
      ),
      DestinationAttraction(
        id = "attr_jalna_nearby_ellora",
        name = "Ellora & Daulatabad Excursion (Nearby)",
        category = "Heritage",
        description = "World-famous UNESCO World Heritage Kailasa Temple (Cave 16) and Daulatabad Fort, located approx. 65-75 km west in Chhatrapati Sambhajinagar district.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Chhatrapati Sambhajinagar District (~70 km west)",
        visitDuration = "4-5 hours",
        entryFee = "₹40 (Ellora) / ₹25 (Daulatabad)",
        openingHours = "06:00 AM - 06:00 PM (Closed Tuesdays)",
        bestTime = "Morning",
        mapQuery = "Ellora Caves Maharashtra"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Heritage & Spiritual Trail",
        theme = "City Fort & Shrines",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Jalna & Breakfast", "Fresh Kanda Poha and Misal Pav with tea.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Ambika Mata Temple", "Offer morning prayers at the sacred city deity.", "Temple", "1.5 hours"),
          DestinationItineraryStop("10:30 AM", "Explore Jalna Fort (Shivaji Killa)", "Walk the historic bastion walls and ramparts in Mastgad.", "Fort", "1.5 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch - Marathwada Thali", "Zunka Bhakri, Pithla, and fresh thecha at local restaurant.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Jain Temples & Local Markets", "Admire marble carvings in ancient Jain shrines and browse brass markets.", "Culture", "1.5 hours"),
          DestinationItineraryStop("04:30 PM", "Sunset at Jalna Dam (Girmala)", "Enjoy the quiet lake breeze and evening colors.", "Sunset", "2 hours"),
          DestinationItineraryStop("07:00 PM", "Dinner & Overnight Stay", "Taste local sweet Jalebis and Marathwada dinner.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1400
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Ellora, Grishneshwar & Daulatabad (Nearby)",
        theme = "World Heritage Day Trip",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Depart towards Ellora (~70 km)", "Drive via Jalna-Aurangabad expressway.", "Drive", "1.5 hours"),
          DestinationItineraryStop("08:30 AM", "Explore Ellora Caves (Kailasa Temple)", "Marvel at the monolithic rock-cut wonder carved from top to bottom.", "Heritage", "3 hours"),
          DestinationItineraryStop("12:00 PM", "Darshan at Grishneshwar Jyotirlinga", "Pay respects at one of the 12 sacred Jyotirlinga temples.", "Temple", "1 hour"),
          DestinationItineraryStop("01:30 PM", "Lunch on the Highway", "Maharashtrian meal or Naan Qalia.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Daulatabad Fort (Devagiri)", "Climb the medieval fortress with dark subterranean labyrinth.", "Fort", "2.5 hours"),
          DestinationItineraryStop("06:00 PM", "Return to Jalna City", "Board evening express train or return to hotel.", "Transit", "1.5 hours")
        ),
        estimatedBudgetInr = 1900
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Saffron Jalna", "Comfort", "Near Railway Station", "₹1,800 - ₹3,000 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel Rajdhani", "Comfort", "Devalgaon Raja Road", "₹1,400 - ₹2,400 / night", listOf("AC", "Vegetarian Dining", "Parking")),
      DestinationStayRecommendation("Hotel Galaxy Jalna", "Budget", "Mantha Chowka", "₹700 - ₹1,300 / night", listOf("Clean Rooms", "24/7 Desk", "Hot Water"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Marathwada Pithla Bhakri", "Spiced gram flour curry served piping hot with jowar bhakri and garlic thecha.", true, true, "Local Khanawals near Old Jalna", "₹90 - ₹140"),
      DestinationFoodItem("Jalna Special Street Misal", "Sprouted matki curry with crisp farsan and buttered pav.", true, true, "City central food stalls", "₹60 - ₹90")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Samruddhi Mahamarg (Expressway) and Jalna-Aurangabad Highway (60 km).",
      byBus = "Central Bus Stand connects to Pune, Mumbai, Nashik, Nanded, and Nagpur.",
      byTrain = "Jalna Railway Station is well-connected on the South Central Railway with daily Vande Bharat to Mumbai.",
      byAir = "Chhatrapati Sambhajinagar Airport (IXU, approx. 60 km) is the nearest airport with frequent domestic flights."
    ),
    safetyTips = listOf("Ensure safe distance from slippery reservoir edges during monsoon visits to Kundalika Falls.")
  )

  val parbhani = Destination(
    id = "dest_parbhani",
    name = "Parbhani",
    state = "Maharashtra",
    district = "Parbhani",
    tagline = "Land of Saints, Godavari Shores & Sacred Harmony",
    description = "Known historically as the Land of Saints, Parbhani is nestled along the sacred Godavari River basin. Revered for Shri Sai Baba's birthplace at Pathri, the historic Hazrat Turabul Haq Dargah, the Parad Shivling temple, Sant Janabai's shrine at Gangakhed, and ancient Nemagiri Jain rock carvings at Jintur.",
    bestTimeToVisit = "October to March (Pleasant weather; mild winters)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Mrityunjay Pardeshwar Temple", "Hazrat Turabul Haq Dargah", "Shri Sai Temple (Pathri, ~40 km)", "Sant Janabai Temple (Gangakhed, ~35 km)", "Nemagiri Jain Caves (Jintur, ~45 km)", "Mudgaleshwar Temple (Godavari River)", "Yeldari Dam (~50 km)", "Jintur Fort"),
    sampleBudgetPerDay = 1500,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3000,
    rating = 4.7f,
    highlights = listOf("Land of Saints", "Pathri Sai Baba Birthplace", "Godavari River Temples", "Nemagiri Jain Caves", "Hazrat Turabul Haq Shrine"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_parbhani_pardeshwar",
        name = "Mrityunjay Pardeshwar Temple",
        category = "Temple",
        description = "A renowned temple dedicated to Lord Shiva featuring a unique 250-kg Parad (solidified mercury) Shivling, possessing immense spiritual reverence.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Station Road, Parbhani",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 09:00 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Pardeshwar Temple Parbhani"
      ),
      DestinationAttraction(
        id = "attr_parbhani_turabul_haq",
        name = "Hazrat Turabul Haq Dargah",
        category = "Heritage",
        description = "A revered 19th-century Sufi shrine symbolizing communal harmony, visited by devotees of all faiths, famous for its grand annual Urs.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "City Center, Parbhani",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:00 AM - 10:00 PM",
        bestTime = "Evening Qawwali & Urs",
        mapQuery = "Hazrat Turabul Haq Dargah Parbhani"
      ),
      DestinationAttraction(
        id = "attr_parbhani_pathri",
        name = "Shri Sai Temple (Pathri)",
        category = "Temple",
        description = "Believed and revered as the birthplace of Shri Sai Baba of Shirdi, featuring the family home and sacred commemorative memorial.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Pathri Town (approx. 40 km west)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:30 PM",
        bestTime = "Morning Darshan",
        mapQuery = "Shri Sai Janmasthan Temple Pathri"
      ),
      DestinationAttraction(
        id = "attr_parbhani_nemagiri",
        name = "Nemagiri Jain Caves & Temple (Jintur)",
        category = "Heritage",
        description = "Ancient rock-cut caves and colossal monolithic statues of Jain Tirthankaras dating to the Rashtrakuta era on Nemagiri hill.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Nemagiri Hill, Jintur (~45 km north)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Morning hours",
        mapQuery = "Nemagiri Digambar Jain Sansthan Jintur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Parbhani City & Spiritual Circuit",
        theme = "Sufi & Shiva Shrines",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Parbhani & Breakfast", "Hot Poha, Jalebi, and tea.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Mrityunjay Pardeshwar Temple", "Darshan of the rare Parad Shivling.", "Temple", "1.5 hours"),
          DestinationItineraryStop("11:00 AM", "Visit Hazrat Turabul Haq Dargah", "Experience the serene spiritual courtyards.", "Heritage", "1.5 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch - Marathwada Thali", "Wholesome meal with jowar bhakri, thecha, and dal.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Shri Narsimha Mandir (Pokharni)", "Visit the historic temple dedicated to Lord Narsimha.", "Temple", "1.5 hours"),
          DestinationItineraryStop("06:00 PM", "Local Market Stroll & Dinner", "Explore local shops for cotton textiles and evening sweets.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1300
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Pathri Sai Temple or Jintur Nemagiri",
        theme = "Pilgrim Trail",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Depart for Pathri (~40 km)", "Drive across the peaceful Marathwada countryside.", "Drive", "1 hour"),
          DestinationItineraryStop("08:30 AM", "Darshan at Sai Baba Janmasthan Temple (Pathri)", "Visit the birthplace memorial of Shri Sai Baba.", "Temple", "2.5 hours"),
          DestinationItineraryStop("11:30 AM", "Drive to Gangakhed (Sant Janabai Mandir)", "Pay tribute at the sacred temple on the Godavari River.", "Temple", "1.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch by Godavari River", "Simple local vegetarian meal.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Mudgaleshwar River Island Temple", "Unique temple surrounded by the waters of the Godavari River.", "Nature", "2 hours"),
          DestinationItineraryStop("06:30 PM", "Return to Parbhani / Onward Journey", "Connect to Parbhani Railway Station.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option B: Jintur Fort and Nemagiri Jain Caves (~45 km north)", "Option C: Yeldari Dam & Reservoir"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Nirupam Executive", "Comfort", "Station Road, Parbhani", "₹1,600 - ₹2,800 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel City Palace", "Budget", "Subhash Road", "₹800 - ₹1,500 / night", listOf("Clean Rooms", "24/7 Desk", "Hot Water"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Marathwada Jowar Bhakri & Dal", "Stone-ground jowar flatbread with spicy roasted lentil dal and green chili thecha.", true, true, "Local Khanawals near Bus Stand", "₹80 - ₹130")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via NH61 linking Kalyan, Ahmednagar, Jalna, and Nanded.",
      byBus = "Central Bus Depot provides buses to Pune, Mumbai, Aurangabad, and Hyderabad.",
      byTrain = "Parbhani Junction is a major railway junction on the Secunderabad-Manmad line.",
      byAir = "Nearest commercial airport is Shri Guru Gobind Singh Ji Airport, Nanded (approx. 70 km)."
    ),
    safetyTips = listOf("Dress modestly when visiting active religious shrines and gurudwara/dargah premises.")
  )

  val latur = Destination(
    id = "dest_latur",
    name = "Latur",
    state = "Maharashtra",
    district = "Latur",
    tagline = "Ganj Golai Circular Architecture, Historic Bastions & Caves",
    description = "The premier educational and soybean trading hub of Marathwada. Renowned for the unique 1917 Ganj Golai circular market where 16 roads radiate outwards, the formidable hill forts of Udgir and Ausa, the ancient 6th-century Kharosa Caves, and sacred Siddheshwar Temple.",
    bestTimeToVisit = "October to March (Pleasant winter weather)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Ganj Golai Circular Market", "Siddheshwar & Ratneshwar Temple", "Udgir Fort (~60 km)", "Ausa Fort (~20 km)", "Kharosa Caves (~45 km)", "Udgir Hattibet-Deverjan", "Vrundavan Park (Chakur)", "Nature & Rural Countryside"),
    sampleBudgetPerDay = 1700,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3400,
    rating = 4.7f,
    highlights = listOf("Ganj Golai Circular Architecture", "Udgir & Ausa Forts", "Kharosa Caves", "Siddheshwar Temple", "Marathwada Handlooms"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_latur_ganj_golai",
        name = "Ganj Golai",
        category = "Heritage",
        description = "An iconic 1917 circular marketplace designed with a central clock tower and shrine from which 16 roads radiate outward symmetrically.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Center of Latur City",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours (Market active 09:00 AM - 09:00 PM)",
        bestTime = "Morning or Evening",
        mapQuery = "Ganj Golai Latur"
      ),
      DestinationAttraction(
        id = "attr_latur_siddheshwar",
        name = "Siddheshwar & Ratneshwar Temple",
        category = "Temple",
        description = "An ancient temple complex built by King Tamradhwaj dedicated to Lord Siddharameshwar, featuring exquisite stone carvings.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Latur City",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Morning Pooja",
        mapQuery = "Siddheshwar Temple Latur"
      ),
      DestinationAttraction(
        id = "attr_latur_ausa_fort",
        name = "Ausa Fort",
        category = "Fort",
        description = "A massive square fortress built in a natural depression with a 36-meter deep moat, huge bastions, and royal audience halls.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Ausa (approx. 20 km south of Latur)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning or late afternoon",
        mapQuery = "Ausa Fort Latur"
      ),
      DestinationAttraction(
        id = "attr_latur_udgir_fort",
        name = "Udgir Fort",
        category = "Fort",
        description = "A celebrated historic fort surrounded by a 40-foot deep trench where the Marathas defeated the Nizam in the famous 1760 Battle of Udgir.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Udgir (approx. 60 km east of Latur)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Udgir Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_latur_kharosa_caves",
        name = "Kharosa Caves",
        category = "Heritage",
        description = "Ancient 6th-century rock-cut Buddhist, Jain, and Hindu caves with remarkable Yaksha statues and depictions of mythological legends.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Kharosa Village (~45 km from Latur)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 05:30 PM",
        bestTime = "Daylight",
        mapQuery = "Kharosa Caves Latur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Latur City & Local Exploration",
        theme = "Circular City & Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Latur & Breakfast", "Enjoy hot Poha, Sheera, and local tea.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Ganj Golai Circular Market", "Marvel at the 1917 British architectural marvel and explore the 16 radiating lanes.", "Heritage", "2 hours"),
          DestinationItineraryStop("11:30 AM", "Siddheshwar & Ratneshwar Temple", "Experience the serene atmosphere and historic stone architecture.", "Temple", "1.5 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch - Local Maharashtrian Thali", "Wholesome meal of Shenga chutney, jowar bhakri, and dal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Explore Local Markets & Street Food", "Browse handlooms, pulses, and sample local street chaat.", "Market", "2 hours"),
          DestinationItineraryStop("06:00 PM", "Leisure & Evening Stroll", "Unwind in city gardens or local cafes.", "Leisure", "1.5 hours"),
          DestinationItineraryStop("08:00 PM", "Dinner & Overnight Stay", "Dinner with local delicacies.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Forts & Caves Route (Ausa & Kharosa)",
        theme = "Ancient Bastions & Rock Caves",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Depart for Ausa Fort (~20 km)", "Short drive south towards Ausa.", "Drive", "45 mins"),
          DestinationItineraryStop("09:00 AM", "Explore Ausa Fort", "Trek along the deep moat and massive bastion ramparts.", "Fort", "2.5 hours"),
          DestinationItineraryStop("12:00 PM", "Drive towards Kharosa Caves", "Scenic countryside road towards Kharosa.", "Drive", "1 hour"),
          DestinationItineraryStop("01:00 PM", "Lunch on the Way", "Homestyle meal at local dhaba.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Visit Kharosa Rock-Cut Caves", "Explore ancient 6th-century stone carvings and sculptures.", "Heritage", "2.5 hours"),
          DestinationItineraryStop("05:30 PM", "Return to Latur / Onward Journey", "Head to Latur Railway Station or bus stand.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option B: Udgir Fort and Hattibet-Deverjan (~60 km east)", "Option C: Vrundavan Park at Chakur"),
        estimatedBudgetInr = 1700
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Grand International", "Comfort", "Barshi Road, Latur", "₹2,200 - ₹3,600 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel City Park Latur", "Comfort", "Near Old Bus Stand", "₹1,500 - ₹2,500 / night", listOf("AC", "Vegetarian Dining", "Room Service")),
      DestinationStayRecommendation("Hotel Parth Executive", "Budget", "Subhash Chowk", "₹800 - ₹1,400 / night", listOf("Clean Rooms", "Hot Water", "24/7 Desk"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Latur Shenga Chutney & Bhakri", "Famous dry peanut-garlic chutney served with piping hot jowar bhakri.", true, true, "Available across Ganj Golai eateries", "₹80 - ₹130"),
      DestinationFoodItem("Gulab Jamun & Peda", "Rich milk sweets prepared with fresh local mawa.", true, true, "Local sweet shops near Ganj Golai", "₹60 - ₹110")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected by NH361 and state highways to Solapur, Nanded, Aurangabad, and Pune.",
      byBus = "Latur Central Bus Stand connects to all major cities in Maharashtra, Karnataka, and Telangana.",
      byTrain = "Latur Station and Harangul Station connect with Mumbai, Pune, Hyderabad, and Tirupati.",
      byAir = "Latur Airport (domestic/charter) / Nearest commercial flights from Nanded (~130 km) or Pune (~290 km)."
    ),
    safetyTips = listOf("Start early morning when visiting forts and rock-cut caves to avoid afternoon sun.")
  )

  val nanded = Destination(
    id = "dest_nanded",
    name = "Nanded-Waghala",
    state = "Maharashtra",
    district = "Nanded",
    tagline = "Takht Sachkhand Sri Hazur Sahib, Godavari Riverfront & Ancient Forts",
    description = "A renowned holy city on the banks of the Godavari River. Home to Takht Sachkhand Sri Hazur Sahib (one of the five sacred Takhts in Sikhism where Guru Gobind Singh Ji spent his final days), the historic river-facing Nanded Fort, the massive Vishnupuri Dam, Kandhar Bhuikot Fort, and Mahur Renuka Devi Shakti Peeth.",
    bestTimeToVisit = "November to March (Pleasant weather for sightseeing and pilgrimage)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Takht Sachkhand Sri Hazur Sahib Gurudwara", "Nanded Fort (~4 km)", "Vishnupuri Dam", "Kandhar Bhuikot Fort (~45 km)", "Kaleshwar Temple", "Hottal Siddheshwar Temple (~70 km)", "Mahur Renuka Devi Temple (~75 km)", "Sahastrakund Waterfall (~55 km)"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Takht Sri Hazur Sahib", "Historic Nanded Fort", "Vishnupuri Dam", "Kandhar Fort", "Mahur Shakti Peeth", "Mughlai & Marathi Cuisine"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_nanded_hazur_sahib",
        name = "Takht Sachkhand Sri Hazur Sahib",
        category = "Temple",
        description = "One of the five holy Takhts of Sikhism, the sacred site where the tenth Guru, Sri Guru Gobind Singh Ji, breathed his last in 1708.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Hazur Sahib, Nanded-Waghala",
        visitDuration = "3 hours",
        entryFee = "Free (Langar open to all)",
        openingHours = "Open 24 Hours",
        bestTime = "Morning Pooja & Evening Laser Light Show",
        mapQuery = "Takht Sachkhand Sri Hazur Sahib Nanded"
      ),
      DestinationAttraction(
        id = "attr_nanded_fort",
        name = "Nanded Fort",
        category = "Fort",
        description = "A historic fort surrounded by the Godavari River on three sides, offering picturesque riverfront views and gardens.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Godavari Riverfront, Nanded (~4 km)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Late Afternoon",
        mapQuery = "Nanded Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_nanded_vishnupuri",
        name = "Vishnupuri Dam (Asarjan)",
        category = "Nature",
        description = "One of Asia's largest lift irrigation dams on the Godavari River, featuring peaceful promenades and birdwatching.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Vishnupuri, Nanded",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:30 PM",
        bestTime = "Sunset",
        mapQuery = "Vishnupuri Dam Nanded"
      ),
      DestinationAttraction(
        id = "attr_nanded_kandhar_fort",
        name = "Kandhar Bhuikot Fort",
        category = "Fort",
        description = "A formidable Rashtrakuta-era ground fortress surrounded by a massive water moat and stone bastions.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Kandhar Town (~45 km from Nanded)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Kandhar Fort Nanded"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Spiritual & City Exploration",
        theme = "Gurudwara & Riverfront",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Nanded & Breakfast", "Warm breakfast near Gurudwara.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Darshan at Takht Sachkhand Sri Hazur Sahib", "Pay respects at the inner sanctum, museum, and holy relics of Guru Gobind Singh Ji.", "Temple", "3 hours", "Cover head and remove footwear."),
          DestinationItineraryStop("12:30 PM", "Langar / Hyderabadi Nanded Lunch", "Partake in holy Guru ka Langar or authentic Nanded Biryani.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Visit Nanded Fort on Godavari", "Walk along the river bastions and take in panoramic Godavari views.", "Fort", "1.5 hours"),
          DestinationItineraryStop("04:30 PM", "Head to Vishnupuri Dam", "Watch the evening sunset across Asia's largest lift irrigation lake.", "Sunset", "2 hours"),
          DestinationItineraryStop("07:30 PM", "Laser Light & Sound Show at Hazur Sahib", "Spectacular presentation depicting Sikh history on the Gurudwara grounds.", "Culture", "1.5 hours")
        ),
        estimatedBudgetInr = 1500
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Fort, Nature or Shakti Peeth Day Trip",
        theme = "Historic Excursion",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Depart for Kandhar Fort", "Drive through scenic rural Marathwada.", "Drive", "1 hour"),
          DestinationItineraryStop("09:30 AM", "Explore Kandhar Bhuikot Fort", "Walk along the deep defensive moats and Rashtrakuta stone walls.", "Fort", "2.5 hours"),
          DestinationItineraryStop("12:30 PM", "Lunch on the Way", "Local dhaba meal featuring Zunka Bhakri and Shev Bhaji.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Sahastrakund Waterfall (Painganga River)", "Marvel at the roaring river cataract and surrounding rock formations.", "Nature", "2.5 hours", "Spectacular post-monsoon."),
          DestinationItineraryStop("06:00 PM", "Return to Nanded-Waghala", "Evening departure via Hazur Sahib Nanded railway station.", "Transit", "1.5 hours")
        ),
        alternativeOptions = listOf("Option B: Pilgrimage to Mahur Renuka Devi Shakti Peeth (~75 km north)", "Option C: Visit Hottal Chalukya stone temples (~70 km south)"),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel City Pride Nanded", "Comfort", "Station Road", "₹1,800 - ₹3,000 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Sri Hazur Sahib Yatri Niwas (Sarais)", "Pilgrim Stay", "Near Gurudwara Complex", "₹600 - ₹1,400 / night", listOf("Clean Rooms", "24/7 Hot Water", "Safe Parking", "Close to Shrine")),
      DestinationStayRecommendation("Visawa Palace Hotel", "Comfort", "Airport Road", "₹2,200 - ₹3,800 / night", listOf("AC", "Multi-cuisine", "Spacious Lawns"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Hyderabadi Nanded Biryani", "Fragrant long-grain basmati rice layered with marinated spiced meat and saffron.", false, true, "Local Mughlai eateries near Station", "₹180 - ₹280"),
      DestinationFoodItem("Guru Ka Langar (Prasad)", "Sacred, wholesome dal, roti, sabzi, and kheer prepared with selfless devotion.", true, true, "Takht Sri Hazur Sahib Langar Hall", "Free / Seva"),
      DestinationFoodItem("Zunka Bhakri & Puran Poli", "Traditional sweet jaggery-stuffed flatbread and savory spiced bhakri.", true, true, "Local Khanawals", "₹100 - ₹160")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via NH61 and NH161 with smooth highway links to Aurangabad, Latur, and Hyderabad.",
      byBus = "Regular MSRTC and private luxury coaches operate to Pune, Mumbai, Hyderabad, Nagpur, and Indore.",
      byTrain = "Hazur Sahib Nanded (NED) is an A-1 category railway junction with direct trains to Delhi, Amritsar, Mumbai, and Bangalore.",
      byAir = "Shri Guru Gobind Singh Ji Airport (NDC) has scheduled flights to Mumbai, Hyderabad, and major hubs."
    ),
    safetyTips = listOf(
      "Respect religious customs at Gurudwara Hazur Sahib: cover head at all times, remove footwear, and wash feet before entering.",
      "Follow caution near the rocky edges at Sahastrakund waterfall during high water levels."
    )
  )

  val jalgaon = Destination(
    id = "dest_jalgaon",
    name = "Jalgaon",
    state = "Maharashtra",
    district = "Jalgaon",
    tagline = "Banana City of India, Gold Hub & Gateway to Ajanta Caves",
    description = "Known across the globe as the Banana City for producing two-thirds of Maharashtra's bananas, and the Gold City for pure hallmarked jewelry. Situated at the northern gateway to the UNESCO World Heritage Ajanta Caves, Jalgaon also boasts hot springs at Unapdev, scenic Hatnur Dam on the Tapi River, and Jain Hills.",
    bestTimeToVisit = "October to March (Pleasant climate for touring caves and monuments)",
    imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=800",
    attractions = listOf("Ajanta Caves (UNESCO World Heritage, ~55 km)", "Unapdev Natural Hot Springs (~30 km)", "Hatnur Dam & Tapi Backwaters (~25 km)", "Jain Hills & Gandhi Teerth (~7 km)", "Chalisgaon Ghat Waterfall (~45 km, Seasonal)", "Amalner Fort (~50 km)", "Girna Dam (~55 km)", "Jalgaon Banana Plantations (GI-Tagged)", "Gold Market"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.8f,
    highlights = listOf("Gateway to UNESCO Ajanta Caves", "Jain Hills & Gandhi Teerth", "Unapdev Hot Springs", "GI-Tagged Banana Orchards", "Khandeshi Shev Bhaji"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_jalgaon_ajanta",
        name = "Ajanta Caves (UNESCO World Heritage)",
        category = "Heritage",
        description = "Thirty magnificent Buddhist rock-cut cave monuments dating from the 2nd century BCE, world-renowned for exquisite mural paintings and stone sculptures.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Lenapur, Ajanta (~55 km south of Jalgaon)",
        visitDuration = "4-5 hours",
        entryFee = "₹40 (Indian) / ₹600 (Foreign)",
        openingHours = "09:00 AM - 05:00 PM (Closed Mondays)",
        bestTime = "Morning hours",
        mapQuery = "Ajanta Caves Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_jalgaon_unapdev",
        name = "Unapdev Temple & Hot Springs",
        category = "Nature",
        description = "An ancient temple dedicated to Lord Shiva featuring a permanent natural warm sulfur spring flowing constantly through a carved cow face (Gomukh).",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Dharangaon Taluka (~30 km from city)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Unapdev Temple Jalgaon"
      ),
      DestinationAttraction(
        id = "attr_jalgaon_jain_hills",
        name = "Jain Hills & Gandhi Teerth",
        category = "Heritage",
        description = "A green hill park featuring the world-class Gandhi Research Foundation, multimedia museum, botanical bio-parks, and panoramic viewpoints.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Shirsoli Road (~7 km from city)",
        visitDuration = "2.5 hours",
        entryFee = "₹100 (Museum)",
        openingHours = "09:00 AM - 06:00 PM (Closed Mondays)",
        bestTime = "Morning or late afternoon",
        mapQuery = "Gandhi Teerth Jain Hills Jalgaon"
      ),
      DestinationAttraction(
        id = "attr_jalgaon_hatnur_dam",
        name = "Hatnur Dam",
        category = "Nature",
        description = "A massive dam built across the Tapi River, offering scenic boat rides, backwater views, and tranquil picnic areas.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Tapi River (~25 km north of city)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Late Afternoon",
        mapQuery = "Hatnur Dam Jalgaon"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Heritage & Local Exploration",
        theme = "Culture & Natural Springs",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Jalgaon & Breakfast", "Savor hot Kanda Poha and Banana chips.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Jain Hills & Gandhi Teerth", "Explore the multimedia museum dedicated to Mahatma Gandhi's life.", "Heritage", "2.5 hours"),
          DestinationItineraryStop("12:00 PM", "Explore Unapdev Temple & Hot Springs", "Dip hands in the natural warm sulfur mineral waters.", "Nature", "1.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Authentic Khandeshi Cuisine", "Feast on Khandeshi Shev Bhaji, Vangyache Bharit, and hot bhakri.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Tour Banana Plantations & Gold Market", "Walk through expansive banana groves and browse hallmarked jewelry.", "Market", "1.5 hours"),
          DestinationItineraryStop("05:30 PM", "Hatnur Dam Sunset", "Take in the evening glow across the Tapi River waters.", "Sunset", "2 hours"),
          DestinationItineraryStop("08:00 PM", "Dinner & Relax", "Enjoy Khandeshi dal and local sweets.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1600
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Ajanta Caves UNESCO World Heritage",
        theme = "Monolithic Murals & Sculptures",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Depart for Ajanta Caves (~55 km)", "Drive south towards the Waghur River gorge.", "Drive", "1.5 hours"),
          DestinationItineraryStop("09:00 AM", "Explore Ajanta Caves", "Discover the world-famous Padmapani and Vajrapani frescoes (Cave 1 & 2), and the colossal reclining Buddha (Cave 26).", "Heritage", "4 hours", "ASI audio guides available."),
          DestinationItineraryStop("01:30 PM", "Lunch near Ajanta", "Lunch at MTDC Ajanta restaurant.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Ajanta Viewpoint", "Look down across the horseshoe gorge where John Smith discovered the caves in 1819.", "Viewpoint", "1 hour"),
          DestinationItineraryStop("05:30 PM", "Return to Jalgaon / Onward Journey", "Board trains from Jalgaon or Bhusawal Junction.", "Transit", "1.5 hours")
        ),
        estimatedBudgetInr = 2000
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Royal Palace Jalgaon", "Comfort", "Old Agra Road", "₹1,800 - ₹3,200 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel President Cottage", "Comfort", "Near MIDC", "₹1,500 - ₹2,500 / night", listOf("AC", "Lawn", "Room Service")),
      DestinationStayRecommendation("Hotel Plaza Jalgaon", "Budget", "Opposite Railway Station", "₹800 - ₹1,400 / night", listOf("Clean Rooms", "24/7 Desk", "Hot Water"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Khandeshi Shev Bhaji", "Crispy fried gram flour sev immersed in fiery, rich roasted onion-coconut rassa.", true, true, "Hotel Shivam & local eateries", "₹100 - ₹160"),
      DestinationFoodItem("Khandeshi Vangyache Bharit & Puri", "Smoked roasted eggplant mashed with spring onions, garlic, and peanuts.", true, true, "Authentic Khandesh khanawals", "₹110 - ₹170"),
      DestinationFoodItem("GI-Tagged Jalgaon Bananas", "Naturally sweet, aromatic bananas harvested fresh from local groves.", true, true, "Fruit markets across city", "₹40 - ₹60 / dozen")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected by NH53 (Asian Highway 46) linking Dhule, Jalgaon, and Nagpur.",
      byBus = "MSRTC Central Bus Stand connects to Mumbai, Pune, Nashik, Surat, and Indore.",
      byTrain = "Jalgaon Junction and neighboring Bhusawal Junction (25 km) form one of India's biggest rail nodes.",
      byAir = "Jalgaon Domestic Airport (JLG) / Chhatrapati Sambhajinagar Airport (approx. 160 km)."
    ),
    safetyTips = listOf(
      "Flash photography is strictly prohibited inside Ajanta Caves to preserve ancient pigments.",
      "Wear slip-on shoes since shoes must be removed before entering cave shrines."
    )
  )

  val dhule = Destination(
    id = "dest_dhule",
    name = "Dhule",
    state = "Maharashtra",
    district = "Dhule",
    tagline = "Historic Laling Fort, Panzara River & Khandeshi Culture",
    description = "A well-planned historic city on the banks of the Panzara River, planned by legendary engineer Sir M. Visvesvaraya. Dhule is known for ancient Laling Fort, the brass-craft heritage of Songir Fort, the lofty trekking pinnacles of Salher-Mulher in the Satpura-Sahyadri junction, and authentic Khandeshi gastronomy.",
    bestTimeToVisit = "October to March (Pleasant weather)",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Laling Fort (~10 km)", "Songir Fort & Brasscrafts (~25 km)", "Salher & Mulher Forts (~50 km)", "Shree Kalika Mata Temple", "Deopur Jama Masjid", "Panzara River Banks", "Shirpur Model Town (~45 km)", "Satpuda Range Gateway", "Handloom & Spices Market"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.6f,
    highlights = listOf("Historic Laling Fort", "Songir Fort Brass Heritage", "Salher Fort Treks", "Shree Kalika Mata Temple", "Khandeshi Culture & Food"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_dhule_laling",
        name = "Laling Fort",
        category = "Fort",
        description = "An ancient hill fortress dating to the 14th century Faruqi dynasty perched atop Laling hill, with sweeping valley vistas and Hemadpanthi temple ruins.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Laling Hill (approx. 10 km south of Dhule)",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Early Morning or Sunset",
        mapQuery = "Laling Fort Dhule"
      ),
      DestinationAttraction(
        id = "attr_dhule_songir",
        name = "Songir Fort",
        category = "Fort",
        description = "A historic fort famous for its underground water tanks and the traditional village brassware metalcrafts made at the foot of the hill.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Songir (~25 km north of Dhule)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 05:30 PM",
        bestTime = "Morning",
        mapQuery = "Songir Fort Dhule"
      ),
      DestinationAttraction(
        id = "attr_dhule_kalika_mata",
        name = "Shree Kalika Mata Temple",
        category = "Temple",
        description = "A revered ancient temple dedicated to Goddess Kalika Mata, attracting thousands of devotees during Navratri.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Dhule City",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "06:00 AM - 09:00 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Shree Kalika Mata Temple Dhule"
      ),
      DestinationAttraction(
        id = "attr_dhule_salher",
        name = "Salher Fort (Nearby Trek)",
        category = "Fort",
        description = "The highest fort in Maharashtra (1,567 meters), site of the historic 1672 Battle of Salher where Shivaji Maharaj defeated the Mughals in an open field.",
        imageUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=600",
        locationLabel = "Baglan / Satpuda Border (~50 km west)",
        visitDuration = "4-5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Early Morning",
        mapQuery = "Salher Fort Maharashtra"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "History, Temples & Local Culture",
        theme = "City Heritage & Forts",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Dhule & Breakfast", "Enjoy spicy Khandeshi poha and chai.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Shree Kalika Mata Temple", "Offer morning prayers at the historic shrine.", "Temple", "1 hour"),
          DestinationItineraryStop("10:30 AM", "Explore Deopur Architecture & Riverfront", "Walk through the planned avenues by Sir Visvesvaraya and Panzara riverbank.", "Heritage", "1.5 hours"),
          DestinationItineraryStop("12:30 PM", "Lunch - Authentic Khandeshi Thali", "Savor Dal Baati, Shev Bhaji, and hot jowar bhakri.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Visit Dhule Handloom & Chilli Markets", "Explore authentic spices, agricultural products, and handloom fabrics.", "Market", "2 hours"),
          DestinationItineraryStop("05:00 PM", "Drive to Songir Fort (Sunset)", "Short trek for sunset views and visit local brass artisans.", "Sunset", "2 hours"),
          DestinationItineraryStop("08:00 PM", "Dinner & Overnight Stay", "Taste spicy Khandeshi chicken or vegetarian curries.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1400
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Laling Fort & Nature Trail",
        theme = "Mountain Fortresses",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Breakfast & Depart for Laling Fort", "Drive south along NH52.", "Drive", "30 mins"),
          DestinationItineraryStop("08:00 AM", "Trek and Explore Laling Fort", "Hike up the stone hill ramparts, see ancient cisterns and Hemadpanthi temple.", "Fort", "3.5 hours", "Carry water bottle."),
          DestinationItineraryStop("12:30 PM", "Lunch on the Highway", "Dhaba meal with hot tandoor rotis and local dal.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:30 PM", "Explore Shirpur Heritage / Modern Complex", "Visit the modern model town of Shirpur and its educational campuses.", "Explore", "2 hours"),
          DestinationItineraryStop("06:00 PM", "Return to Dhule / Onward Journey", "Connect to Dhule station or bus terminus.", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option B: Challenging trek to Salher & Mulher Forts (~50 km west)"),
        estimatedBudgetInr = 1700
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Jhankar Palace", "Comfort", "Old Agra Road, Dhule", "₹1,600 - ₹2,800 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel Rasraj Dhule", "Comfort", "Near Bus Stand", "₹1,400 - ₹2,200 / night", listOf("AC", "Vegetarian Dining", "Room Service")),
      DestinationStayRecommendation("Hotel Amit Executive", "Budget", "Sakri Road", "₹800 - ₹1,300 / night", listOf("Clean Rooms", "24/7 Desk", "Hot Water"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Khandeshi Dal Baati", "Baked wheat dough balls dipped in pure ghee, served with spicy dal and garlic chutney.", true, true, "Local Khanawals near Agra Road", "₹120 - ₹180"),
      DestinationFoodItem("Khandeshi Shev Bhaji & Thecha", "Spiced crunchy gram flour noodles in rich red curry, accompanied by raw onion and lime.", true, true, "Dhule Street Food stalls", "₹90 - ₹140")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Strategically located at the junction of NH52 (Indore-Solapur), NH53 (Surat-Nagpur), and NH60 (Pune-Dhule).",
      byBus = "Central Bus Stand connects extensively to Mumbai, Pune, Nashik, Surat, and Indore.",
      byTrain = "Dhule Railway Station connects via Chalisgaon Junction (approx. 50 km) on the central railway network.",
      byAir = "Nearest commercial airports are Nashik Ozar Airport (~130 km) and Indore Airport (~250 km)."
    ),
    safetyTips = listOf("Wear sturdy trekking shoes for climbing the rocky trails of Laling and Salher forts.")
  )

  val ahilyanagar = Destination(
    id = "dest_ahilyanagar",
    name = "Ahilyanagar (Ahmednagar)",
    state = "Maharashtra",
    district = "Ahilyanagar",
    tagline = "Ahmednagar Fort Heritage, Shirdi Spiritual Corridor & Bhandardara",
    description = "Historically named Ahmednagar and officially renamed Ahilyanagar in honor of Punyashlok Ahilyabai Holkar. Famed for its monumental 15th-century oval fort where Jawaharlal Nehru penned 'The Discovery of India', the global spiritual shrine of Shri Sai Baba at Shirdi, doorless Shani Shingnapur, and the breathtaking hills and waterfalls of Bhandardara.",
    bestTimeToVisit = "October to March (Monsoon is spectacular for Bhandardara waterfalls)",
    imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=800",
    attractions = listOf("Ahmednagar Fort & Leaders Quarters", "Shri Sai Baba Temple (Shirdi, ~85 km)", "Shri Shani Shingnapur Temple (~35 km)", "Bhandardara & Arthur Lake (~120 km)", "Randha Falls & Wilson Dam (~120 km)", "Chand Bibi Palace (Salabat Khan Tomb)", "Harishchandragad Fort (~110 km)", "Mula Dam (~35 km)", "Cavalry Tank Museum"),
    sampleBudgetPerDay = 2200,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 4400,
    rating = 4.8f,
    highlights = listOf("Historic Ahmednagar Fort", "Shirdi Sai Baba Temple", "Shani Shingnapur", "Bhandardara Waterfalls", "Chand Bibi Palace"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_ahilyanagar_fort",
        name = "Ahmednagar Fort",
        category = "Fort",
        description = "An imposing 15th-century oval fortress with 24 massive bastions and a deep moat, where national leaders including Nehru were imprisoned during the 1942 Quit India movement.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Cantonment, Ahilyanagar",
        visitDuration = "2 hours",
        entryFee = "₹10",
        openingHours = "09:00 AM - 05:30 PM",
        bestTime = "Morning",
        mapQuery = "Ahmednagar Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_ahilyanagar_shirdi",
        name = "Shri Sai Baba Temple (Shirdi - In District)",
        category = "Temple",
        description = "One of India's most visited and revered spiritual sanctuaries, the Samadhi Mandir of the 19th-century saint Shri Sai Baba.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Shirdi Town (approx. 85 km north in district)",
        visitDuration = "3 hours",
        entryFee = "Free (VIP darshan passes available online)",
        openingHours = "04:00 AM - 11:00 PM",
        bestTime = "Early Morning Kakad Aarti",
        mapQuery = "Shri Sai Baba Sansthan Temple Shirdi"
      ),
      DestinationAttraction(
        id = "attr_ahilyanagar_shani_shingnapur",
        name = "Shri Shani Shingnapur Temple (In District)",
        category = "Temple",
        description = "A globally famous open-air temple dedicated to Lord Shani (Saturn), located in a village where houses famously have no doors or locks.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Shingnapur (~35 km from Ahilyanagar)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning or Saturday",
        mapQuery = "Shani Shingnapur Temple"
      ),
      DestinationAttraction(
        id = "attr_ahilyanagar_bhandardara",
        name = "Bhandardara, Arthur Lake & Randha Falls",
        category = "Nature",
        description = "A pristine Sahyadri hill retreat featuring Mount Kalsubai (highest peak in Maharashtra), Wilson Dam, Arthur Lake, and the roaring Randha Falls.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Akole Taluka (~120 km northwest)",
        visitDuration = "4-5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "July to October (Monsoon cascades)",
        mapQuery = "Bhandardara Arthur Lake"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "History, Forts & Local City Heritage",
        theme = "Fortress & Palace Heights",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Ahilyanagar & Breakfast", "Enjoy Misal Pav and Poha.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Ahmednagar Fort", "Tour the historic leaders' quarters where Discovery of India was written.", "Fort", "2 hours"),
          DestinationItineraryStop("11:30 AM", "Chand Bibi Palace (Salabat Khan Tomb)", "Climb the hill octagonal tomb for 360-degree views over the Deccan plateau.", "Heritage", "1.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Maharashtrian Cuisine", "Pithla Bhakri, Kala Masala Chicken, and solkadhi.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Cavalry Tank Museum", "Asia's only tank museum housing vintage armaments from World War I & II.", "Museum", "2 hours"),
          DestinationItineraryStop("06:00 PM", "Mula Dam Sunset", "Peaceful lakeside breeze and twilight colors.", "Sunset", "1.5 hours"),
          DestinationItineraryStop("08:00 PM", "Dinner & Relax", "Sample local sweets and jowar bhakri.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1800
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Spiritual Corridor (Shirdi & Shani Shingnapur)",
        theme = "Pilgrim Trail",
        stops = listOf(
          DestinationItineraryStop("07:00 AM", "Depart towards Shirdi (~85 km)", "Drive north along the smooth highway.", "Drive", "1.5 hours"),
          DestinationItineraryStop("08:30 AM", "Darshan at Shri Sai Baba Temple (Shirdi)", "Experience the spiritual sanctum, Dwarkamai, and Chavadi.", "Temple", "3 hours"),
          DestinationItineraryStop("12:30 PM", "Prasad Bhojan at Shirdi Mega-Kitchen", "Warm wholesome prasad meal at Asia's largest solar kitchen.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Drive to Shani Shingnapur (~60 km)", "Visit the unique doorless village and open-air shrine.", "Temple", "2 hours"),
          DestinationItineraryStop("05:30 PM", "Return to Ahilyanagar / Onward Journey", "Connect to Pune (120 km) or Mumbai (240 km).", "Transit", "1.5 hours")
        ),
        alternativeOptions = listOf("Option B: Eco-trip to Bhandardara, Wilson Dam, and Randha Falls (~120 km)"),
        estimatedBudgetInr = 2400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Yash Grand", "Comfort", "Station Road, Ahilyanagar", "₹2,200 - ₹3,800 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("St. Laurn The Spiritual Resort (Shirdi)", "Luxury", "Shirdi, Ahilyanagar District", "₹4,500 - ₹8,000 / night", listOf("AC", "Pool", "Spa", "Pure Veg Dining")),
      DestinationStayRecommendation("MTDC Resort Bhandardara", "Nature Resort", "Arthur Lake, Bhandardara", "₹2,500 - ₹4,500 / night", listOf("Lake View", "Cottages", "Restaurant", "Gardens"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Ahilyanagar Kala Masala Chicken / Mutton", "Specialty black curry cooked with roasted onions, dry coconut, and stone spices.", false, true, "City Dhabas & Khanawals", "₹240 - ₹380"),
      DestinationFoodItem("Shirdi Laddu Prasad", "Sacred boondi ladoos enriched with pure ghee, cashews, and cardamom.", true, true, "Shirdi Sansthan Prasad Counters", "₹50 - ₹100 / packet")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 120 km from Pune via Pune-Ahmednagar Highway (2.5 hrs). Approx. 240 km from Mumbai.",
      byBus = "Tarakpur Bus Stand connects frequently to Pune, Mumbai, Nashik, Shirdi, and Aurangabad.",
      byTrain = "Ahmednagar Railway Station (ANG) connects directly to Mumbai, Pune, Delhi, and Bangalore.",
      byAir = "Shirdi International Airport (SAG, approx. 85 km) or Pune International Airport (approx. 120 km)."
    ),
    safetyTips = listOf("Pre-book Shirdi Sai Baba darshan passes online during weekends and festival periods to avoid long queues.")
  )

  val malegaon = Destination(
    id = "dest_malegaon",
    name = "Malegaon",
    state = "Maharashtra",
    district = "Nashik",
    tagline = "Textile Capital of North Maharashtra, Mosques & Delectable Mughlai Cuisine",
    description = "A bustling commercial powerhouse on the banks of the Girna and Mosam rivers, famous across India for its sprawling powerloom textile markets, majestic Jamia Masjid, distinct cultural identity, rich Mughlai street cuisine (famous Malegaon Chicken), and proximity to historic Sahyadri forts like Mulher and Harishchandragad foothills.",
    bestTimeToVisit = "October to March (Pleasant winter temperatures)",
    imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800",
    attractions = listOf("Jamia Masjid Malegaon", "Malegaon Textile & Powerloom Markets", "Haji Malang Dargah (Nearby, ~25 km)", "Muslim Talao", "Mulher Fort (~50 km)", "Chandai Mata Mandir (~25 km)", "Darna Dam & Satana Hills (~40 km)", "Faizane Aam Masjid", "Local Food Bazaars"),
    sampleBudgetPerDay = 1600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.6f,
    highlights = listOf("Powerloom Textile Markets", "Jamia Masjid Architecture", "World-Famous Malegaon Cuisine", "Mulher Fort History", "Handloom Bazaars"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_malegaon_jamia_masjid",
        name = "Jamia Masjid Malegaon",
        category = "Heritage",
        description = "One of the most prominent and spacious mosques in northern Maharashtra, known for its elegant minarets, arched pavilions, and spiritual serenity.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "City Center, Malegaon",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:00 AM - 10:00 PM",
        bestTime = "Morning or Evening",
        mapQuery = "Jamia Masjid Malegaon"
      ),
      DestinationAttraction(
        id = "attr_malegaon_textiles",
        name = "Malegaon Textile & Powerloom Bazaars",
        category = "Shopping",
        description = "A massive trading hub with thousands of powerlooms producing affordable cotton fabrics, sarees, dress materials, and shirting sold across India.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Powerloom Ward, Malegaon",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "10:00 AM - 08:30 PM",
        bestTime = "Afternoon shopping",
        mapQuery = "Textile Market Malegaon"
      ),
      DestinationAttraction(
        id = "attr_malegaon_mulher_fort",
        name = "Mulher Fort (Nearby Excursion)",
        category = "Fort",
        description = "A twin hill fort in the Baglan region with rich Maratha history, scenic trekking paths, rock-cut reservoirs, and panoramic plateau views.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Baglan Taluka (approx. 45-50 km from Malegaon)",
        visitDuration = "3.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning",
        mapQuery = "Mulher Fort Maharashtra"
      ),
      DestinationAttraction(
        id = "attr_malegaon_muslim_talao",
        name = "Muslim Talao (Lakeside Walk)",
        category = "Nature",
        description = "A peaceful lakeside spot inside Malegaon city ideal for evening walks, family recreation, and photography.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Malegaon City",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Muslim Talao Malegaon"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "City Tour, Culture & Textile Shopping",
        theme = "Textiles & Gastronomy",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Malegaon & Breakfast", "Chai, Bun Maska, and fresh local snacks.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:00 AM", "Visit Jamia Masjid", "Admire the Islamic architectural grandeur and tranquil courtyard.", "Heritage", "1.5 hours"),
          DestinationItineraryStop("11:00 AM", "Explore Textile & Handloom Markets", "Walk through wholesale markets for fabrics, sarees, and textiles.", "Shopping", "2.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Famous Malegaon Chicken & Biryani", "Savor spicy Malegaon special chicken gravy with hot tandoor naan.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:30 PM", "Visit Muslim Talao & Local Walking Tour", "Stroll by the lake and explore local bazaars for spices and footwear.", "Explore", "2 hours"),
          DestinationItineraryStop("06:00 PM", "Evening Street Food at Qidwai Road", "Sample Seekh Kebabs, Tandoori, and Falooda.", "Food", "2 hours", isMeal = true),
          DestinationItineraryStop("08:30 PM", "Dinner & Relax", "Enjoy Sulemani Chai and local sweets.", "Dinner", "1 hour", isMeal = true)
        ),
        estimatedBudgetInr = 1400
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Nearby Nature & Fort Excursion",
        theme = "Mountain Forts & Lakes",
        stops = listOf(
          DestinationItineraryStop("07:30 AM", "Breakfast & Depart for Mulher Fort (~45 km)", "Drive towards the scenic Baglan hill ranges.", "Drive", "1 hour"),
          DestinationItineraryStop("08:30 AM", "Trek and Explore Mulher Fort", "Climb the ancient ramparts, water cisterns, and temples atop the plateau.", "Fort", "3.5 hours", "Carry water and sturdy shoes."),
          DestinationItineraryStop("12:30 PM", "Village Lunch on the Way", "Homestyle meal featuring fresh local produce.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("02:00 PM", "Explore Darna Dam / Satana Hills", "Scenic lakeside and foothill landscapes.", "Nature", "2.5 hours"),
          DestinationItineraryStop("06:00 PM", "Return to Malegaon / Manmad Junction", "Board connecting trains from Manmad (~35 km).", "Transit", "1 hour")
        ),
        alternativeOptions = listOf("Option B: Visit Chandai Mata Mandir & Haji Malang Dargah (~25 km)"),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Royal Palace Malegaon", "Comfort", "Camp Road, Malegaon", "₹1,500 - ₹2,500 / night", listOf("AC", "Restaurant", "WiFi", "Parking")),
      DestinationStayRecommendation("Hotel Surya Executive", "Budget", "Near Old Bus Stand", "₹800 - ₹1,400 / night", listOf("Clean Rooms", "Hot Water", "24/7 Desk")),
      DestinationStayRecommendation("Manmad Railway Junction Hotels", "Transit", "Manmad (35 km)", "₹1,000 - ₹2,000 / night", listOf("Quick Rail Transit", "AC", "Dining"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Malegaon Chicken & Mutton Biryani", "The city's legendary spicy red chicken curry paired with fragrant layered biryani.", false, true, "Local eateries near Qidwai Road", "₹140 - ₹240"),
      DestinationFoodItem("Seekh Kebabs & Tandoori", "Charcoal-grilled spiced minced meat skewers served with mint chutney and onions.", false, true, "Street food stalls near Old City", "₹80 - ₹150"),
      DestinationFoodItem("Sulemani Chai & Falooda", "Spiced black tea with mint or sweet rich basil-seed falooda.", true, true, "Local tea stalls and juice centers", "₹20 - ₹60")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Situated directly on NH52 (Mumbai-Agra Highway) connecting Nashik, Dhule, and Indore.",
      byBus = "Regular MSRTC and private luxury sleeper buses run to Mumbai, Pune, Nashik, and Aurangabad.",
      byTrain = "Nearest major railway junction is Manmad Junction (approx. 35 km), connecting all major national lines.",
      byAir = "Nashik Airport (Ozar, approx. 85 km) or CSMIA Mumbai (approx. 280 km)."
    ),
    safetyTips = listOf("Textile markets are bustling; keep valuables secure when walking through narrow crowded lanes.")
  )

  val nashik = Destination(
    id = "dest_nashik",
    name = "Nashik",
    state = "Maharashtra",
    district = "Nashik",
    tagline = "Wine Capital of India, Trimbakeshwar Jyotirlinga & Ramayana Heritage",
    description = "A holy riverfront city on the sacred Godavari and the Wine Capital of India. Celebrated for Trimbakeshwar (one of the 12 sacred Jyotirlingas), Ramkund and Panchavati (central to the Ramayana epic), the ancient Pandavleni Buddhist caves, Anjaneri (birthplace of Lord Hanuman), and world-class vineyards like Sula.",
    bestTimeToVisit = "October to March (Pleasant weather; monsoon is lush for waterfalls & treks)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Trimbakeshwar Shiva Temple (~28 km)", "Ramkund & Panchavati", "Sula Vineyards & Winery", "Pandavleni Buddhist Caves", "Anjaneri Fort (~20 km)", "Kalaram Temple", "Gangapur Dam & Boat Club", "Saptashrungi Devi Temple (~60 km)", "Harihar Fort (~40 km)", "Dugarwadi Waterfall (~30 km)"),
    sampleBudgetPerDay = 2600,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 5200,
    rating = 4.9f,
    highlights = listOf("Trimbakeshwar Jyotirlinga", "Ramkund & Panchavati", "Sula Vineyards & Wine Tours", "Pandavleni Rock Caves", "Anjaneri Hanuman Birthplace"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_nashik_trimbakeshwar",
        name = "Trimbakeshwar Shiva Temple",
        category = "Temple",
        description = "One of the 12 sacred Jyotirlingas of Lord Shiva, featuring a three-faced lingam representing Brahma, Vishnu, and Rudra, at the origin of the Godavari River.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Trimbak (~28 km west of Nashik)",
        visitDuration = "2.5 hours",
        entryFee = "Free (VIP pass ₹200)",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Trimbakeshwar Shiva Temple Nashik"
      ),
      DestinationAttraction(
        id = "attr_nashik_ramkund",
        name = "Ramkund & Panchavati",
        category = "Temple",
        description = "The sacred bathing ghat on the Godavari River where Lord Rama, Sita, and Lakshmana stayed during their exile, home to the ancient Sita Gumpha cave.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Panchavati, Old Nashik",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Morning Pooja & Evening Godavari Aarti",
        mapQuery = "Ramkund Panchavati Nashik"
      ),
      DestinationAttraction(
        id = "attr_nashik_sula",
        name = "Sula Vineyards & Winery",
        category = "Unique Experience",
        description = "India's pioneer winery offering vineyard walking tours, wine tastings, barrel cellar visits, and picturesque open-air Italian dining.",
        imageUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=600",
        locationLabel = "Gangapur-Savargaon Road (~12 km)",
        visitDuration = "3 hours",
        entryFee = "₹400 - ₹600 (Includes wine tasting & tour)",
        openingHours = "11:30 AM - 08:30 PM",
        bestTime = "Afternoon & Sunset",
        mapQuery = "Sula Vineyards Nashik"
      ),
      DestinationAttraction(
        id = "attr_nashik_pandavleni",
        name = "Pandavleni Buddhist Caves",
        category = "Heritage",
        description = "A group of 24 rock-cut Hinayana Buddhist caves dating back to the 2nd century BCE carved high on the Trirashmi hill overlooking Nashik city.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Nashik-Mumbai Highway (NH160)",
        visitDuration = "2 hours",
        entryFee = "₹25",
        openingHours = "08:00 AM - 05:30 PM",
        bestTime = "Morning (Climb before heat)",
        mapQuery = "Pandav Leni Caves Nashik"
      ),
      DestinationAttraction(
        id = "attr_nashik_anjaneri",
        name = "Anjaneri Fort & Hill",
        category = "Fort",
        description = "A holy mountain fort considered the birthplace of Lord Hanuman, featuring ancient Jain and Hindu temples, plateau ponds, and trekking trails.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Near Trimbak (~20 km from city)",
        visitDuration = "3.5 hours",
        entryFee = "Free",
        openingHours = "Daylight",
        bestTime = "Morning Trek",
        mapQuery = "Anjaneri Fort Nashik"
      ),
      DestinationAttraction(
        id = "attr_nashik_kalaram",
        name = "Kalaram Temple",
        category = "Temple",
        description = "An iconic 18th-century temple built entirely of black stone dedicated to Lord Rama, Lakshmana, and Sita, prominent in the Indian freedom and social reform movements.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Panchavati, Nashik",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "05:30 AM - 10:00 PM",
        bestTime = "Morning or Evening",
        mapQuery = "Kalaram Temple Nashik"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Spiritual & Heritage Tour",
        theme = "Jyotirlinga & Ramayana Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Depart for Trimbakeshwar Temple (~28 km)", "Drive west through Brahmagiri hill foothills.", "Drive", "45 mins"),
          DestinationItineraryStop("08:45 AM", "Darshan at Trimbakeshwar Jyotirlinga", "Seek blessings at the sacred three-faced Shiva lingam.", "Temple", "2.5 hours", "Strict dress code inside sanctum."),
          DestinationItineraryStop("11:30 AM", "Anjaneri Hill Fort Views", "Admire the mountain birthplace of Lord Hanuman and sacred groves.", "Nature", "1.5 hours"),
          DestinationItineraryStop("01:30 PM", "Lunch - Authentic Maharashtrian Thali", "Savor spicy Misal Pav or traditional vegetarian thali.", "Food", "1 hour", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Pandavleni Buddhist Caves", "Climb the scenic stone steps to explore 2,000-year-old rock-cut stupas and viharas.", "Heritage", "2 hours"),
          DestinationItineraryStop("05:30 PM", "Kalaram Temple & Panchavati Riverfront", "Walk through Ramkund ghats and attend the peaceful Godavari evening aarti.", "Temple", "2 hours"),
          DestinationItineraryStop("08:00 PM", "Explore Nashik Road Market & Dinner", "Sample Nashik chivda, fresh grapes, and local dinner.", "Dinner", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 2200
      ),
      DestinationDayPlan(
        dayNumber = 2,
        title = "Vineyards, Lakes & Relaxation",
        theme = "Wine Capital & Waterfalls",
        stops = listOf(
          DestinationItineraryStop("08:30 AM", "Breakfast at Hotel", "Fresh Misal Pav and filter coffee.", "Breakfast", "45 mins", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Sula Vineyards Tour & Wine Tasting", "Guided walk through grape vines, barrel aging room, and premium wine tasting.", "Unique Experience", "3 hours"),
          DestinationItineraryStop("12:30 PM", "Gangapur Dam & Boat Club Lunch", "Scenic lakeside lunch overlooking the clear waters of Gangapur Dam.", "Food", "2 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Vaitarna Dam / Dugarwadi Waterfall", "Scenic drive to natural waterfalls and panoramic lake lookouts.", "Nature", "2.5 hours", "Waterfalls best in monsoon."),
          DestinationItineraryStop("06:30 PM", "Return to City & Buy Local Produce", "Purchase famous Nashik table grapes, raisins, and wine bottles.", "Market", "1.5 hours")
        ),
        alternativeOptions = listOf("Option B: Pilgrimage to Saptashrungi Devi Shakti Peeth (Vani, ~60 km)", "Option C: Thrilling rock-cut stair trek to Harihar Fort (~40 km)"),
        estimatedBudgetInr = 2800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("The Source at Sula", "Luxury Vineyard Resort", "Gangapur Dam Road", "₹8,500 - ₹16,000 / night", listOf("Vineyard Views", "Infinity Pool", "Spa", "Tasting Room", "AC")),
      DestinationStayRecommendation("The Gateway Hotel Ambad Nashik", "Luxury", "Ambad Industrial Area", "₹5,000 - ₹9,500 / night", listOf("AC", "Pool", "Gardens", "Multi-cuisine", "Gym")),
      DestinationStayRecommendation("Hotel Panchavati Yatri", "Comfort", "CBS, Old Agra Road", "₹1,800 - ₹3,200 / night", listOf("AC", "Central Location", "Vegetarian Restaurant", "WiFi")),
      DestinationStayRecommendation("Nashik Backpacker Hostel", "Budget", "Near Gangapur Road", "₹700 - ₹1,400 / night", listOf("Bunk Beds", "WiFi", "Café", "Lounge"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Nashik Special Misal Pav", "Spicy sprouted moth bean curry with signature rassa, topped with sev, served with pav and curd.", true, true, "Sadhana Chulivarcha, Shamsundar, George", "₹80 - ₹140"),
      DestinationFoodItem("Kanda Bhaji & Vada Pav", "Crisp onion fritters and spiced potato patties fried fresh on roadside stalls.", true, true, "Panchavati ghats & CBS", "₹30 - ₹60"),
      DestinationFoodItem("Fresh Sula Wine & Cheese Platter", "Award-winning Indian Sauvignon Blanc and Dindori Reserve Shiraz paired with artisanal cheeses.", true, true, "Sula Tasting Room", "₹400 - ₹800"),
      DestinationFoodItem("Makhmali Peda & Nashik Chivda", "Velvety milk pedas and crunchy savory flattened rice chivda.", true, true, "Kondaji Chivda & local sweet marts", "₹120 - ₹220 / box")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 165 km from Mumbai via NH160 (Mumbai-Nashik Expressway, 3.5 hrs). Approx. 210 km from Pune via NH60.",
      byBus = "Frequent MSRTC Shivshahi, Shivneri, and luxury private buses from Mumbai (Dadar, Borivali, Thane) and Pune (Shivajinagar).",
      byTrain = "Nashik Road Railway Station is a major stop on the Central Railway mainline with Vande Bharat and Panchavati Express.",
      byAir = "Nashik Airport (Ozar, approx. 20 km) operates domestic flights to Delhi, Hyderabad, and Bengaluru."
    ),
    safetyTips = listOf(
      "Observe strict temple dress codes (dhoti/kurta without leather items) for inner sanctum entry at Trimbakeshwar.",
      "Harihar Fort trek features steep 80-degree vertical rock-cut stairs; avoid during heavy monsoon downpours."
    ),
    travelTips = listOf(
      "Best time is October to March for pleasant sightseeing, and August-September for lush green waterfalls.",
      "Nashik is the grape harvest capital of India; visit vineyards between January and March for live grape stomping."
    )
  )

  val bhandardara = Destination(
    id = "dest_bhandardara",
    name = "Bhandardara",
    state = "Maharashtra",
    district = "Ahmednagar",
    tagline = "Serene Lakes, Majestic Waterfalls & Highest Peak Camping",
    description = "A breathtaking hill resort village nestled in the Sahyadri ranges, famous for Arthur Lake, Wilson Dam, cascading waterfalls, fireflies camping, and the trek to Kalsubai, Maharashtra's highest peak.",
    bestTimeToVisit = "June to March (June-September for waterfalls & fireflies; Oct-Feb for camping)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Wilson Dam & Arthur Lake", "Randha Falls", "Umbrella Falls", "Kalsubai Peak", "Ratangad Fort", "Ajinkyatara / Harishchandragad", "Fireflies Valley (May-June)"),
    sampleBudgetPerDay = 2200,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 4400,
    rating = 4.9f,
    highlights = listOf("Wilson Dam & Arthur Lake", "Randha & Umbrella Waterfalls", "Kalsubai Peak Trek", "Fireflies Camping", "Konkan Kada Sunset"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_bhandardara_wilson",
        name = "Wilson Dam & Arthur Lake",
        category = "Nature",
        description = "One of the oldest earthen dams in India built across the Pravara River, feeding the serene expanse of Arthur Lake surrounded by forested mountains.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Bhandardara Village",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning & Sunset",
        mapQuery = "Wilson Dam Bhandardara"
      ),
      DestinationAttraction(
        id = "attr_bhandardara_randha",
        name = "Randha Falls",
        category = "Nature",
        description = "A magnificent 170-foot roaring waterfall where the Pravara River plunges into a stunning gorge, especially majestic during the monsoon.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Pravara River (11 km from Bhandardara)",
        visitDuration = "1 hour",
        entryFee = "Free",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Monsoon (July - October)",
        mapQuery = "Randha Falls Bhandardara"
      ),
      DestinationAttraction(
        id = "attr_bhandardara_kalsubai",
        name = "Kalsubai Peak (Highest in MH)",
        category = "Adventure",
        description = "The Everest of Maharashtra standing tall at 1,646 meters, offering a thrilling trek to the summit temple amidst clouds and panoramic Sahyadri vistas.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Bari Village (Base)",
        visitDuration = "4-5 hours trek",
        entryFee = "Free",
        openingHours = "Sunrise to Sunset",
        bestTime = "Early Morning (Start at 04:30 AM)",
        mapQuery = "Kalsubai Peak Bari"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Lakeside Serenity & Waterfalls",
        theme = "Nature & Dams",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Arrive in Bhandardara & Breakfast", "Hot Poha, Misal, and tea by Arthur Lake.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Visit Wilson Dam & Garden", "Stroll through historic terraced gardens and dam spillways.", "Nature", "1.5 hours"),
          DestinationItineraryStop("11:30 AM", "Randha Waterfalls", "Witness the mighty Pravara River plunge.", "Waterfall", "1 hour"),
          DestinationItineraryStop("01:00 PM", "Konkan / Village Thali Lunch", "Freshly prepared rural Maharashtrian meal.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Boating on Arthur Lake", "Relax on calm crystal waters.", "Boating", "1.5 hours"),
          DestinationItineraryStop("05:30 PM", "Sunset by Lake Shore", "Enjoy campfires and golden hour views.", "Sunset", "1.5 hours")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Bhandardara", "Resort", "Lake Shore", "₹2,500 - ₹4,500 / night", listOf("Lake View", "Restaurant", "Parking", "Lawns"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Rural Maharashtrian Thali", "Jowar Bhakri, Thecha, Pithla, and local river fish curry.", true, true, "Local lakeside dhabas", "₹150 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 165 km from Mumbai and 170 km from Pune via Igatpuri - Ghoti or Nashik highway.",
      byBus = "MSRTC buses to Igatpuri or Sangamner, then local jeeps to Bhandardara.",
      byTrain = "Nearest railway station is Igatpuri (45 km)."
    )
  )

  val lonavala = Destination(
    id = "dest_lonavala",
    name = "Lonavala",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Twin Hill Stations, Foggy Valleys & Crispy Chikkis",
    description = "Maharashtra's premier hill station famous for lush green valleys, roaring monsoon waterfalls, historic hill fortresses like Lohagad and Visapur, and sweet chikki treats.",
    bestTimeToVisit = "October to May (Monsoon for lush greenery and waterfalls)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Tiger's Leap", "Bhushi Dam", "Karla & Bhaja Caves", "Lohagad Fort", "Lonavala Lake", "Ryewood Park", "Celebrity Wax Museum"),
    sampleBudgetPerDay = 2500,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 5000,
    rating = 4.8f,
    highlights = listOf("Scenic Viewpoints", "Dams & Waterfalls", "Ancient Rock-Cut Caves", "Forts & Trekking", "Chikki Confectioneries"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_lonavala_tigers_leap",
        name = "Tiger's Leap (Wagh Aali)",
        category = "Viewpoint",
        description = "A dramatic cliff-top viewpoint overlooking a 650-meter drop into the valley below, resembling a leaping tiger.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Kurvande Village (8 km from Lonavala)",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning & Sunset",
        mapQuery = "Tiger Leap Lonavala"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Waterfalls & Viewpoints",
        theme = "Scenic Hills",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Arrive in Lonavala", "Hot Chai and Vada Pav.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Tiger's Leap & Echo Point", "Breathtaking valley panoramas.", "Viewpoint", "2 hours")
        ),
        estimatedBudgetInr = 2000
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Fariyas Resort Lonavala", "Luxury", "Frichley Hills", "₹7,000 - ₹12,000 / night", listOf("Pool", "Spa", "Water Park", "Dining"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Maganlal Chikki", "Traditional peanut and jaggery brittle.", true, true, "Original Maganlal Store", "₹100 - ₹300")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Mumbai-Pune Expressway (NH48), approx. 85 km from Pune and 95 km from Mumbai.",
      byTrain = "Lonavala Railway Station is a major stop on the Mumbai-Pune railway line."
    )
  )

  val mahabaleshwar = Destination(
    id = "dest_mahabaleshwar",
    name = "Mahabaleshwar",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Strawberries, Misty Peaks & Royal Heritage",
    description = "The queen of Maharashtra's hill stations known for sprawling strawberry farms, breathtaking cliff viewpoints, ancient temples, and colonial heritage.",
    bestTimeToVisit = "October to June (Strawberry season from November to April)",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Arthur's Seat", "Venna Lake", "Mapro Garden", "Pratapgad Fort", "Lingmala Waterfall", "Elephant's Head Point", "Old Mahabaleshwar"),
    sampleBudgetPerDay = 2800,
    category = "Hills",
    duration = "3D/2N",
    estimatedPrice = 8400,
    rating = 4.9f,
    highlights = listOf("Strawberry Farms", "Spectacular Viewpoints", "Venna Lake Boating", "Pratapgad Fort History"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_mahabaleshwar_arthurs_seat",
        name = "Arthur's Seat",
        category = "Viewpoint",
        description = "Known as the Queen of all viewpoints, offering mesmerizing geological layers of the Savitri River valley.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Mahabaleshwar",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Arthur Seat Mahabaleshwar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Viewpoints & Venna Lake",
        theme = "Scenic Hills",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Arthur's Seat Viewpoint", "Stunning cliff views.", "Viewpoint", "2 hours")
        ),
        estimatedBudgetInr = 2200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Le Méridien Mahabaleshwar Resort & Spa", "Luxury", "Mahabaleshwar", "₹10,000 - ₹18,000 / night", listOf("Pool", "Spa", "Forest Views"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Fresh Strawberries with Cream", "Freshly picked Mahabaleshwar strawberries topped with thick fresh cream.", true, true, "Mapro Garden", "₹150 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 120 km from Pune and 260 km from Mumbai via NH48.",
      byBus = "MSRTC buses from Pune and Mumbai."
    )
  )

  val matheran = Destination(
    id = "dest_matheran",
    name = "Matheran",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Asia's Only Automobile-Free Hill Station",
    description = "A tranquil eco-sensitive hill station perched in the Western Ghats where vehicles are completely banned, accessible via horse ride, hand-pulled rickshaw, or the heritage toy train.",
    bestTimeToVisit = "October to May (Pleasant weather; lush in monsoon)",
    imageUrl = "https://images.unsplash.com/photo-1626621341517-bbf3d9990a23?w=800",
    attractions = listOf("Panorama Point", "Charlotte Lake", "Echo Point", "Louisa Point", "Neral-Matheran Toy Train", "Prabal Fort view"),
    sampleBudgetPerDay = 2400,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4800,
    rating = 4.8f,
    highlights = listOf("Zero Vehicle Pollution", "Heritage Toy Train", "30+ Viewpoints", "Peaceful Forest Trails"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_matheran_charlotte",
        name = "Charlotte Lake",
        category = "Nature",
        description = "A serene lake supplying drinking water to Matheran, flanked by Lord Peth temple and lush green picnic spots.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Matheran",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Charlotte Lake Matheran"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Forest Trails & Lake",
        theme = "Eco Hill Station",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Toy Train arrival & Charlotte Lake walk", "Scenic stroll around lake.", "Nature", "2 hours")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("The Byke Heritage Matheran", "Heritage", "Matheran", "₹4,500 - ₹7,500 / night", listOf("Heritage", "Pool", "Lawns"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Chikki & Local Vada Pav", "Local roadside snacks.", true, true, "Central Bazaar", "₹40 - ₹100")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Drive up to Dasturi Naka (parking area), then walk or take horse/rickshaw 2.5 km into Matheran.",
      byTrain = "Neral Junction connects to Matheran via Heritage Narrow Gauge Toy Train."
    )
  )

  val panchgani = Destination(
    id = "dest_panchgani",
    name = "Panchgani",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Tableland Plateaus, Boarding Schools & Valley Vistas",
    description = "A picturesque hill station nestled amidst five hills, renowned for Asia's second-longest mountain plateau (Table Land), colonial boarding schools, strawberry farms, and cool breezes.",
    bestTimeToVisit = "September to May",
    imageUrl = "https://images.unsplash.com/photo-1615836245347-f54d35508a8b?w=800",
    attractions = listOf("Table Land", "Sydney Point", "Parsi Point", "Mapro Garden", "Devil's Kitchen", "Dhom Dam"),
    sampleBudgetPerDay = 2300,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4600,
    rating = 4.8f,
    highlights = listOf("Table Land Plateau", "Sydney & Parsi Viewpoints", "Strawberry Farms", "Pleasant Climate"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_panchgani_tableland",
        name = "Table Land",
        category = "Viewpoint",
        description = "A vast laterite rock plateau offering sweeping 360-degree views of valleys, towns, and Krishna river water bodies.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Panchgani",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Sunset",
        mapQuery = "Table Land Panchgani"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Table Land & Viewpoints",
        theme = "Plateau Views",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Table Land Horse Ride & Exploration", "Explore expansive plateau.", "Adventure", "2 hours")
        ),
        estimatedBudgetInr = 1800
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Ravine Hotel Panchgani", "Resort", "Sydney Point", "₹4,500 - ₹8,000 / night", listOf("Valley View", "Pool", "Tennis", "Dining"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Strawberry Milkshake & Cream", "Fresh local milk blended with farm strawberries.", true, true, "Mapro Garden", "₹120 - ₹220")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 100 km from Pune and 250 km from Mumbai via NH48.",
      byBus = "Regular buses from Pune and Mumbai."
    )
  )

  val igatpuri = Destination(
    id = "dest_igatpuri",
    name = "Igatpuri",
    state = "Maharashtra",
    district = "Nashik",
    tagline = "Meditation Capital, Sahyadri Forts & Waterfall Valleys",
    description = "A stunning hill station in the Western Ghats renowned for the Vipassana International Meditation Academy, misty mountain passes, ancient forts, and roaring waterfalls.",
    bestTimeToVisit = "June to March (Monsoon for waterfalls; Oct-Feb for meditation & trekking)",
    imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=800",
    attractions = listOf("Dhamma Giri Meditation Centre", "Bhatsa River Valley", "Camel Valley", "Tringalwadi Fort", "Kalsubai Peak base", "Vaitarna Dam"),
    sampleBudgetPerDay = 2100,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 4200,
    rating = 4.8f,
    highlights = listOf("Vipassana Dhamma Giri", "Sahyadri Mountain Passes", "Waterfalls & Gorges", "Fort Treks"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_igatpuri_dhammagiri",
        name = "Dhamma Giri Vipassana Centre",
        category = "Spiritual",
        description = "One of the world's largest meditation centers teaching Vipassana meditation, featuring a golden pagoda visible from miles away.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Igatpuri",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Dhamma Giri Igatpuri"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Meditation & Valleys",
        theme = "Spiritual & Nature",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Visit Dhamma Giri Golden Pagoda", "Peaceful campus tour.", "Spiritual", "2 hours")
        ),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Manas Resort with Pet Aqua Jungle", "Resort", "Mumbai-Nashik Highway", "₹5,500 - ₹9,500 / night", listOf("Pet Friendly", "Pool", "Lawns"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Misal Pav & Hot Chai", "Spicy Maharashtrian breakfast.", true, true, "Railway Station Stalls", "₹50 - ₹90")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 120 km from Mumbai and 250 km from Pune via NH160.",
      byTrain = "Igatpuri Railway Station is well-connected on Central Railway."
    )
  )

  val jawhar = Destination(
    id = "dest_jawhar",
    name = "Jawhar",
    state = "Maharashtra",
    district = "Palghar",
    tagline = "Tribal Art Heritage, Waterfalls & Palace Retreats",
    description = "A quiet hill station in Palghar district famous for Warli tribal paintings, Jai Vilas royal palace, cascading waterfalls, and dense teak forests.",
    bestTimeToVisit = "July to February (Monsoon for waterfalls; winter for pleasant weather)",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Jai Vilas Palace", "Dabhosa Waterfall", "Hanuman Point", "Sunset Point", "Khurshed Pahad", "Warli Art Villages"),
    sampleBudgetPerDay = 1800,
    category = "Culture",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.7f,
    highlights = listOf("Warli Painting Heritage", "Jai Vilas Palace", "Dabhosa Waterfall Adventure", "Tribal Culture"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_jawhar_palace",
        name = "Jai Vilas Palace",
        category = "Heritage",
        description = "A pink stone royal palace built atop a hill by the tribal kings of Jawhar, showcasing grand architecture and valley views.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Jawhar",
        visitDuration = "1.5 hours",
        entryFee = "₹50",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Morning",
        mapQuery = "Jai Vilas Palace Jawhar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Palace & Waterfalls",
        theme = "Tribal Heritage",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Jai Vilas Palace Tour", "Explore royal heritage.", "Heritage", "1.5 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Dabhosa Waterfall Resort", "Eco-Resort", "Dabhosa", "₹3,000 - ₹5,500 / night", listOf("Waterfall View", "Adventure Sports", "Camping"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Tribal Maharashtrian Thali", "Local organic grains, vegetables, and chicken curry.", true, true, "Local Homestays", "₹140 - ₹240")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 140 km from Mumbai and 80 km from Nashik.",
      byBus = "MSRTC buses from Thane, Palghar, and Nashik."
    )
  )

  val panhala = Destination(
    id = "dest_panhala",
    name = "Panhala",
    state = "Maharashtra",
    district = "Kolhapur",
    tagline = "Historic Hill Fort, Baji Prabhu Deshpande Valor & Sahyadri Vistas",
    description = "A magnificent hill fort town near Kolhapur steeped in Maratha history, famous for Shivaji Maharaj's historic escape to Vishalgarh and Baji Prabhu Deshpande's supreme sacrifice at Pavankhind.",
    bestTimeToVisit = "October to March (Pleasant weather)",
    imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=800",
    attractions = listOf("Panhala Fort", "Teen Darwaza", "Sajjakothi", "Ambarkot", "Pawan Khind (~35 km)", "Prachandgad Fort"),
    sampleBudgetPerDay = 1900,
    category = "Fort",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.9f,
    highlights = listOf("Maratha Empire History", "Panhala Fort Ramparts", "Sajja Kothi", "Scenic Hill Views"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_panhala_fort",
        name = "Panhala Fort",
        category = "Fort",
        description = "One of the largest and most strategic hill forts in the Deccan, witness to legendary Maratha battles and Shivaji Maharaj's rule.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Panhala (20 km from Kolhapur)",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 07:00 PM",
        bestTime = "Morning",
        mapQuery = "Panhala Fort Kolhapur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Fort Exploration",
        theme = "Maratha History",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Panhala Fort & Teen Darwaza", "Explore historic bastions.", "Fort", "3 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Holiday Resort Panhala", "Resort", "Fort Hill", "₹2,200 - ₹4,000 / night", listOf("Fort View", "Restaurant", "Gardens"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Kolhapuri Tambda & Pandhra Rassa", "Spicy red and white mutton gravies served with bhakri.", false, true, "Local Panhala Dhabas", "₹200 - ₹350")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 20 km northwest of Kolhapur city.",
      byBus = "Frequent ST buses and auto-rickshaws from Kolhapur Central Bus Stand."
    )
  )

  val karla = Destination(
    id = "dest_karla",
    name = "Karla & Bhaja Caves",
    state = "Maharashtra",
    district = "Pune",
    tagline = "2,000-Year-Old Rock-Cut Buddhist Caves & Temples",
    description = "Home to the largest rock-cut Chaitya (prayer hall) in India dating back to the 1st century BCE, alongside the revered Ekvira Devi temple and nearby Bhaja rock caves.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Karla Buddhist Caves", "Ekvira Devi Temple", "Bhaja Rock-Cut Caves", "Bedse Caves", "Lonavala proximity"),
    sampleBudgetPerDay = 1800,
    category = "Heritage",
    duration = "1D/1N",
    estimatedPrice = 3200,
    rating = 4.8f,
    highlights = listOf("Ancient Buddhist Architecture", "Ekvira Devi Temple", "Intricate Stone Carvings", "Historic Stupas"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_karla_caves",
        name = "Karla Caves & Chaityagriha",
        category = "Heritage",
        description = "A complex of ancient Buddhist rock-cut caves featuring magnificent wooden ribbed ceilings and massive stone pillars.",
        imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f443b782?w=600",
        locationLabel = "Karla Village (Near Lonavala)",
        visitDuration = "2.5 hours",
        entryFee = "₹25",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Karla Caves Lonavala"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Caves & Temples",
        theme = "Ancient Heritage",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Karla Caves & Ekvira Temple Climb", "Explore ancient rock architecture.", "Heritage", "3 hours")
        ),
        estimatedBudgetInr = 1400
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Resort Villa Karla", "Resort", "Karla Phata", "₹2,500 - ₹4,500 / night", listOf("AC", "Pool", "Dining"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Vada Pav & Nimbu Pani", "Crispy snack at cave foothills.", true, true, "Cave Footpath Stalls", "₹40 - ₹80")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 10 km from Lonavala and 55 km from Pune via NH48.",
      byBus = "Local buses and autos from Lonavala or Malavli railway station."
    )
  )

  val torna = Destination(
    id = "dest_torna",
    name = "Torna Fort (Prachandgad)",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Shivaji Maharaj's First Historic Conquest",
    description = "The highest hill fort in Pune district, famously captured by Chhatrapati Shivaji Maharaj at age 16 in 1646, marking the birth of Hindavi Swarajya.",
    bestTimeToVisit = "June to February (Monsoon for lush green mist; winter for trekking)",
    imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=800",
    attractions = listOf("Torna Fort (Prachandgad)", "Zunjar Machi", "Bini Darwaza", "Menghai Goddess Temple", "Rajgad Fort view"),
    sampleBudgetPerDay = 1700,
    category = "Fort",
    duration = "1D/1N",
    estimatedPrice = 3000,
    rating = 4.9f,
    highlights = listOf("First Fort Captured by Shivaji Maharaj", "Thrilling Trekking Trails", "Zunjar Machi Ridge", "Historical Bastions"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_torna_fort",
        name = "Torna Fort (Prachandgad)",
        category = "Fort",
        description = "A massive historic fortress standing at 1,405 meters, featuring sheer cliff edges, ancient gates, and sprawling stone plateaus.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Velha Taluka (50 km southwest of Pune)",
        visitDuration = "4-5 hours trek",
        entryFee = "Free",
        openingHours = "Sunrise to Sunset",
        bestTime = "Early Morning Trek",
        mapQuery = "Torna Fort Velha Pune"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Fort Trek",
        theme = "Maratha Forts",
        stops = listOf(
          DestinationItineraryStop("06:00 AM", "Base Village Velha & Trek Start", "Challenging morning trek up Torna.", "Trek", "4 hours")
        ),
        estimatedBudgetInr = 1200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Velha Agro Tourism Farmstay", "Homestay", "Velha Base", "₹1,200 - ₹2,200 / night", listOf("Home Cooked Food", "Village Stay", "Guide"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Zunka Bhakar & Pitla", "Traditional farmer meal.", true, true, "Velha Base Dhabas", "₹90 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 50 km from Pune via Panshet - Velha road.",
      byBus = "ST buses from Pune Swargate to Velha village."
    )
  )

  val satara = Destination(
    id = "dest_satara",
    name = "Satara",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Land of Forts, Waterfalls & Kaas Plateau",
    description = "Nestled in the Satara district of Maharashtra, Satara is famed for the UNESCO-recognized Kaas Plateau (Valley of Flowers), Ajinkyatara Fort, Thoseghar Waterfalls, Sajjangad Fort, and delicious Kandi Peda.",
    bestTimeToVisit = "June to February (Monsoon for waterfalls and Kaas flowers; winter for trekking)",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Kaas Plateau", "Thoseghar Waterfalls", "Ajinkyatara Fort", "Sajjangad Fort", "Urmodi Dam", "Nataraja Temple", "Chafal Temple", " Yawateshwar"),
    sampleBudgetPerDay = 2200,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 4400,
    rating = 4.8f,
    highlights = listOf("Valley of Flowers", "Waterfalls", "Maratha Forts", "Kandi Peda Sweets"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_kaas",
        name = "Kaas Plateau",
        category = "Nature",
        description = "A UNESCO World Heritage biodiversity hotspot that blooms with thousands of wild endemic flower varieties during post-monsoon.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "22 km from Satara city",
        visitDuration = "3 hours",
        entryFee = "₹150",
        openingHours = "07:00 AM - 06:00 PM (September-October peak)",
        bestTime = "Morning 08:00 AM",
        mapQuery = "Kaas Plateau Satara"
      ),
      DestinationAttraction(
        id = "attr_thoseghar",
        name = "Thoseghar Waterfalls",
        category = "Nature",
        description = "A series of scenic waterfalls plunging into a deep green canyon, with the highest fall dropping over 500 meters.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Thoseghar Village (26 km from Satara)",
        visitDuration = "2 hours",
        entryFee = "₹30",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "July to October (Monsoon)",
        mapQuery = "Thoseghar Waterfalls Satara"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Kaas Plateau & Sajjangad",
        theme = "Floral Biodiversity & Maratha History",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast & Arrive Satara", "Poha and Kandi Peda tasting.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Kaas Plateau Flora Trek", "Explore blooming endemic wild flowers.", "Nature", "3 hours"),
          DestinationItineraryStop("01:00 PM", "Lunch in Satara Town", "Authentic Satari mutton / veg thali.", "Food", "1.5 hours", isMeal = true),
          DestinationItineraryStop("03:00 PM", "Sajjangad Fort", "Visit Samarth Ramdas Swami shrine.", "Fort", "2 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Manas Executive", "Hotel", "Main Highway Satara", "₹2,000 - ₹3,500 / night", listOf("AC", "Restaurant", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Satari Kandi Peda", "Traditional brown milk peda flavoured with cardamom and nutmeg.", true, true, "Rajwada Sweet Mart", "₹180 - ₹300 / box")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 115 km from Pune via NH48.",
      byBus = "Frequent MSRTC buses from Pune Swargate and Mumbai."
    )
  )

  val sangli = Destination(
    id = "dest_sangli",
    name = "Sangli",
    state = "Maharashtra",
    district = "Sangli",
    tagline = "Turmeric Capital & Krishna River City",
    description = "Known as the Turmeric Capital of India, Sangli sits on the banks of the Krishna River and features historic temples, Sangli Fort, and Sagareshwar Wildlife Sanctuary.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Sangli Fort", "Ganpati Temple", "Sagareshwar Sanctuary", "Krishna Ghat", "Dandoba Hills"),
    sampleBudgetPerDay = 2000,
    category = "Heritage",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.7f,
    highlights = listOf("Turmeric Market", "Krishna River", "Temples", "Wildlife Sanctuary"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_sangli_ganpati",
        name = "Sangli Ganpati Temple",
        category = "Temple",
        description = "A magnificent black stone temple dedicated to Lord Ganesha located by the Krishna riverbank.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Sangli City",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 09:00 PM",
        bestTime = "Morning",
        mapQuery = "Sangli Ganpati Temple"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Temples & River Ghats",
        theme = "Culture & Heritage",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Sangli Ganpati Temple", "Darshan and architecture tour.", "Temple", "1.5 hours"),
          DestinationItineraryStop("01:00 PM", "Local Lunch", "Traditional Maharashtrian cuisine.", "Food", "1.5 hours", isMeal = true)
        ),
        estimatedBudgetInr = 1300
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Sangli Executive", "Hotel", "Station Road", "₹1,800 - ₹3,000 / night", listOf("AC", "Dining", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Sangli Bhadang & Misal", "Spicy puffed rice snack and local misal.", true, true, "Bazaar spice shops", "₹80 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 240 km from Pune via NH48.",
      byBus = "Regular MSRTC buses from Pune and Kolhapur."
    )
  )

  val thane = Destination(
    id = "dest_thane",
    name = "Thane",
    state = "Maharashtra",
    district = "Thane",
    tagline = "City of Lakes & Gateway to Konkan",
    description = "Flanked by 35 picturesque lakes and the majestic Yeoor Hills / Sanjay Gandhi National Park, Thane offers urban convenience combined with nature retreats.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Upvan Lake", "Yeoor Hills", "Masunda Lake", "Kopineshwar Temple", "Suraj Water Park"),
    sampleBudgetPerDay = 2500,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 5000,
    rating = 4.8f,
    highlights = listOf("Scenic Lakes", "Yeoor Hills", "Temples", "Shopping & Dining"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_upvan",
        name = "Upvan Lake",
        category = "Nature",
        description = "A scenic lake nestled against the backdrop of Yeoor Hills, famous for evening walks and cultural festivals.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "West Thane",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Upvan Lake Thane"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Lakes & Hills",
        theme = "Urban Nature",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Upvan Lake Morning Walk", "Fresh breeze and lake views.", "Nature", "2 hours")
        ),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Fortune Park Lake City", "Hotel", "Upvan Thane", "₹4,000 - ₹7,000 / night", listOf("Pool", "AC", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Thane Misal Pav", "Spicy sprouted moth bean curry with farsan.", true, true, "Mamledar Misal Thane", "₹90 - ₹140")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Well connected via Eastern Express Highway from Mumbai.",
      byBus = "TMT and BEST buses across Mumbai metropolitan region."
    )
  )

  val navimumbai = Destination(
    id = "dest_navimumbai",
    name = "Navi Mumbai",
    state = "Maharashtra",
    district = "Thane / Raigad",
    tagline = "Planned Metropolis & Flamingo Paradise",
    description = "A meticulously planned modern city across the Thane Creek, featuring Central Park Kharghar, Belapur Fort, Pandavkada Waterfalls, and seasonal migratory flamingos.",
    bestTimeToVisit = "November to February",
    imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
    attractions = listOf("Central Park Kharghar", "Pandavkada Waterfall", "Nerul Balaji Temple", "Parsik Hill", "Belapur Fort"),
    sampleBudgetPerDay = 2600,
    category = "Modern",
    duration = "2D/1N",
    estimatedPrice = 5200,
    rating = 4.8f,
    highlights = listOf("Modern Architecture", "Central Park", "Flamingos", "Waterfalls"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_kharghar_park",
        name = "Central Park Kharghar",
        category = "Nature",
        description = "One of the largest planned urban parks in Asia with lush lawns, walking tracks, and botanical gardens.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Sector 23 Kharghar",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning / Evening",
        mapQuery = "Central Park Kharghar Navi Mumbai"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Gardens & Hills",
        theme = "Planned City Exploration",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Kharghar Central Park", "Stroll through manicured gardens.", "Nature", "2.5 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Four Points by Sheraton", "Hotel", "Vashi Navi Mumbai", "₹5,000 - ₹8,500 / night", listOf("Pool", "AC", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Mumbai Street Chaat & Pav Bhaji", "Famous Maharashtrian street food.", true, true, "Sector 17 Vashi", "₹120 - ₹250")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Connected via Sion-Panvel Expressway and Eastern Freeway.",
      byBus = "NMMT and BEST bus services."
    )
  )

  val palghar = Destination(
    id = "dest_palghar",
    name = "Palghar",
    state = "Maharashtra",
    district = "Palghar",
    tagline = "Tribal Art, Pristine Beaches & Forts",
    description = "A coastal and forested district known for Kelva Beach, Shirgaon Fort, Dabhosa Waterfall, and rich Warli tribal art traditions.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Kelva Beach", "Shirgaon Fort", "Dabhosa Waterfall", "Mahim Beach", "Kelva Dam"),
    sampleBudgetPerDay = 1800,
    category = "Beach",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.7f,
    highlights = listOf("Kelva Beach", "Warli Art", "Coastal Forts", "Waterfalls"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_kelva",
        name = "Kelva Beach",
        category = "Beach",
        description = "An expansive 7 km long beach fringed with suru trees and an ancient fort in the sea.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Palghar Coast",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Kelva Beach Palghar"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Beach & Forts",
        theme = "Coastal Breeze",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Kelva Beach Stroll", "Enjoy clean sands and suru groves.", "Beach", "2 hours")
        ),
        estimatedBudgetInr = 1200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Kelva Beach Resort", "Resort", "Kelva Shore", "₹2,200 - ₹3,800 / night", listOf("Sea View", "AC", "Meals"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Koli Seafood Thali", "Fresh catch cooked in coconut masala.", false, true, "Kelva Beach shacks", "₹250 - ₹400")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 110 km from Mumbai via NH48.",
      byBus = "ST buses from Mumbai and Thane."
    )
  )

  val sindhudurg = Destination(
    id = "dest_sindhudurg",
    name = "Sindhudurg",
    state = "Maharashtra",
    district = "Sindhudurg",
    tagline = "Sea Forts & Undiscovered Konkan Coast",
    description = "Home to the legendary invincible sea fort built by Chhatrapati Shivaji Maharaj, Sindhudurg features crystal clear waters, scuba diving in Malvan, and pristine white sands.",
    bestTimeToVisit = "October to May",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Sindhudurg Sea Fort", "Tarkarli Beach", "Chipi Airport", "Devbagh Sangam", "Sindhudurg Fort Scuba"),
    sampleBudgetPerDay = 2400,
    category = "Beach",
    duration = "3D/2N",
    estimatedPrice = 7200,
    rating = 4.9f,
    highlights = listOf("Sea Forts", "Scuba Diving", "Pristine Beaches", "Malvani Cuisine"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_sindhudurg_fort",
        name = "Sindhudurg Sea Fort",
        category = "Fort",
        description = "An impregnable fortress built on Kurte island by Chhatrapati Shivaji Maharaj in 1664.",
        imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=600",
        locationLabel = "Malvan Coast",
        visitDuration = "2.5 hours",
        entryFee = "₹50 (Boat ride extra)",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Morning boat ride",
        mapQuery = "Sindhudurg Fort Malvan"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Sea Fort & Tarkarli Beach",
        theme = "Maratha Naval Glory",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Boat to Sindhudurg Fort", "Explore historic ramparts and Shivaji foot/hand prints.", "Fort", "2.5 hours")
        ),
        estimatedBudgetInr = 1600
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Tarkarli Beach Resort", "Resort", "Tarkarli Beach", "₹2,500 - ₹4,500 / night", listOf("Beachfront", "AC", "Restaurant"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Malvani Kombdi Vade", "Spicy chicken curry served with fluffy crispy fried multigrain puris.", false, true, "Malvan local khanawal", "₹220 - ₹350")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 390 km from Mumbai via NH66.",
      byBus = "MSRTC sleeper buses from Mumbai and Pune to Malvan/Kudal."
    )
  )

  val lonar = Destination(
    id = "dest_lonar",
    name = "Lonar Crater",
    state = "Maharashtra",
    district = "Buldhana",
    tagline = "Prehistoric Meteorite Crater Lake",
    description = "A unique geo-heritage site formed by a hyper-velocity meteorite impact 50,000 years ago, featuring a saline-soda lake and ancient Hemadpanthi temples.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Lonar Crater Lake", "Daitya Sudan Temple", "Amman Temple", "Gomukh Temple", "Wagh Mahadeo Temple"),
    sampleBudgetPerDay = 1900,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.8f,
    highlights = listOf("Meteorite Crater", "Alkaline Lake", "Ancient Temples", "Bird Watching"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_lonar_lake",
        name = "Lonar Crater Lake",
        category = "Nature",
        description = "A stunning greenish lake inside a massive impact crater with unique saline and alkaline ecology.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Lonar Town, Buldhana",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Lonar Crater Lake Buldhana"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Crater Trek & Temples",
        theme = "Geo-Heritage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Descent into Crater", "Guided trek along the crater rim and lake shore.", "Nature", "3 hours")
        ),
        estimatedBudgetInr = 1200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("MTDC Lonar Resort", "Resort", "Near Crater Rim", "₹1,800 - ₹3,000 / night", listOf("AC", "Dining", "Garden"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Varhadi Thali", "Spicy Vidarbha style curries with jowar bhakri.", true, true, "Lonar town eateries", "₹120 - ₹220")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 150 km from Chhatrapati Sambhajinagar.",
      byBus = "MSRTC buses from Jalna, Sambhajinagar, and Buldhana."
    )
  )

  val chiplun = Destination(
    id = "dest_chiplun",
    name = "Chiplun",
    state = "Maharashtra",
    district = "Ratnagiri",
    tagline = "Gateway to Konkan & Vashishti River",
    description = "Situated on the banks of the Vashishti River, Chiplun is famous for Parshuram Temple, Koyna Hydroelectric Dam, Vashishti river boating, and Alphonso mango orchards.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
    attractions = listOf("Parshuram Temple", "Vashishti River", "Koyna Dam", "Sawatsada Waterfall", "Gopalgad Fort nearby"),
    sampleBudgetPerDay = 2000,
    category = "Nature",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.8f,
    highlights = listOf("Vashishti River", "Parshuram Temple", "Konkani Hospitality", "Mango Orchards"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_parshuram",
        name = "Parshuram Temple",
        category = "Temple",
        description = "An ancient hilltop temple dedicated to Lord Parshuram, the sixth avatar of Vishnu overlooking the Vashishti river valley.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Chiplun Town",
        visitDuration = "1.5 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 08:00 PM",
        bestTime = "Morning",
        mapQuery = "Parshuram Temple Chiplun"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Temples & River Views",
        theme = "Konkan Heritage",
        stops = listOf(
          DestinationItineraryStop("09:00 AM", "Parshuram Temple Visit", "Architectural and spiritual tour.", "Temple", "1.5 hours")
        ),
        estimatedBudgetInr = 1300
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Riverview Resort Chiplun", "Resort", "Vashishti River Bank", "₹3,500 - ₹6,000 / night", listOf("River View", "Pool", "AC", "Dining"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Konkani Fish Thali", "Fresh river fish and coastal spices.", false, true, "Abhiruchi Hotel Chiplun", "₹200 - ₹350")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 250 km from Pune and Mumbai via NH66.",
      byBus = "Frequent MSRTC and private sleeper buses."
    )
  )

  val shirdi = Destination(
    id = "dest_shirdi",
    name = "Shirdi",
    state = "Maharashtra",
    district = "Ahilyanagar (Ahmednagar)",
    tagline = "Abode of Sai Baba & Spiritual Sanctuary",
    description = "One of India's most revered pilgrimage destinations, Shirdi draws millions of devotees to the holy shrine of Shri Sai Baba.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Sai Baba Samadhi Mandir", "Dwarkamai", "Chavadi", "Sai Teerth Theme Park", "Wet N Joy Water Park"),
    sampleBudgetPerDay = 1800,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Sai Baba Shrine", "Spiritual Peace", "Museum", "Theme Parks"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_sai_mandir",
        name = "Sai Baba Samadhi Mandir",
        category = "Temple",
        description = "The sacred shrine housing the Samadhi of Shri Sai Baba, visited by thousands daily.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Temple Complex Shirdi",
        visitDuration = "2 hours",
        entryFee = "Free (VIP darshan options available)",
        openingHours = "04:00 AM - 11:00 PM",
        bestTime = "Early morning Kakad Aarti",
        mapQuery = "Sai Baba Samadhi Mandir Shirdi"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Darshan & Holy Sites",
        theme = "Divine Pilgrimage",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Sai Baba Temple Darshan", "Seek blessings at the Samadhi Mandir.", "Temple", "2 hours")
        ),
        estimatedBudgetInr = 1200
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Sun-n-Sand Shirdi", "Hotel", "Near Temple Shirdi", "₹3,500 - ₹6,500 / night", listOf("Pool", "Pure Veg", "AC", "Shuttle"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Satvik Thali & Prasad Bhojanalaya", "Clean vegetarian meals and temple prasad.", true, true, "Sansthan Bhakta Niwas", "₹80 - ₹150")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 250 km from Mumbai and 185 km from Pune.",
      byBus = "MSRTC and private AC buses directly to Shirdi Bus Stand."
    )
  )

  val trimbakeshwar = Destination(
    id = "dest_trimbakeshwar",
    name = "Trimbakeshwar",
    state = "Maharashtra",
    district = "Nashik",
    tagline = "Sacred Jyotirlinga & Source of Godavari",
    description = "An ancient holy town nestled at the foot of Brahmagiri mountain, famous for hosting one of the 12 sacred Jyotirlingas of Lord Shiva and the origin of the holy Godavari River.",
    bestTimeToVisit = "September to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Trimbakeshwar Jyotirlinga Temple", "Brahmagiri Mountain", "Kushavarta Kund", "Anjaneri Hill", "Gangadwar"),
    sampleBudgetPerDay = 2000,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.8f,
    highlights = listOf("Jyotirlinga Shrine", "Brahmagiri Trek", "Godavari Origin", "Spiritual Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_trimbak_temple",
        name = "Trimbakeshwar Shiva Temple",
        category = "Temple",
        description = "A majestic black stone temple built by Balaji Baji Rao featuring unique three-faced linga representing Brahma, Vishnu, and Shiva.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Trimbak Town (28 km from Nashik)",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Morning",
        mapQuery = "Trimbakeshwar Shiva Temple Nashik"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Jyotirlinga & Kushavarta Kund",
        theme = "Spiritual Devotion",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Trimbakeshwar Temple Darshan", "Seek blessings at the sacred Jyotirlinga.", "Temple", "2 hours")
        ),
        estimatedBudgetInr = 1300
      )
    ),
    stayRecommendations = listOf(
      DestinationStayRecommendation("Hotel Sai Yatri Trimbak", "Hotel", "Near Temple", "₹2,000 - ₹3,500 / night", listOf("AC", "Pure Veg", "WiFi"))
    ),
    localFoodGuide = listOf(
      DestinationFoodItem("Traditional Maharashtrian Thali", "Puran Poli and wholesome vegetarian dishes.", true, true, "Trimbak Bazaar eateries", "₹120 - ₹220")
    ),
    transportGuide = DestinationTransportGuide(
      byRoad = "Approx. 28 km from Nashik city via good state highways.",
      byBus = "Frequent MSRTC buses from Nashik CBS and Central Railway Station."
    )
  )

  val newMaharashtraDestinations: List<Destination> = listOf(
    nagpur,
    amravati,
    akola,
    chandrapur,
    jalna,
    parbhani,
    latur,
    nanded,
    jalgaon,
    dhule,
    ahilyanagar,
    malegaon,
    nashik,
    bhandardara,
    lonavala,
    mahabaleshwar,
    matheran,
    panchgani,
    igatpuri,
    jawhar,
    panhala,
    karla,
    torna,
    satara,
    sangli,
    thane,
    navimumbai,
    palghar,
    sindhudurg,
    lonar,
    chiplun,
    shirdi,
    trimbakeshwar
  )
}

