package com.example.data

/**
 * Curated destination guides for Batch 10 of Maharashtra destinations (91 to 104):
 * Igatpuri, Trimbakeshwar, Bhandardara, Malshej Ghat, Matheran, Khandala, Lonavala,
 * Mahabaleshwar, Panchgani, Bhimashankar, Jejuri, Morgaon, Alandi, and Pandharpur.
 */
object CuratedMaharashtraBatch10 {

  val igatpuri = Destination(
    id = "dest_igatpuri_monsoon",
    name = "Igatpuri",
    state = "Maharashtra",
    district = "Nashik",
    tagline = "Misty Sahyadri Hills, Vipassana & Waterfalls",
    description = "A breathtaking hill station in the Sahyadri mountains renowned for Vipassana International Academy, ancient forts like Tringalwadi, waterfalls, and lush greenery.",
    bestTimeToVisit = "July to February",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Vipassana International Academy (Dhma Giri)", "Tringalwadi Fort", "Bhatsa River Valley", "Camel Valley", "Kalsubai Peak (Base)", "Dhammakunda"),
    sampleBudgetPerDay = 2200,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4400,
    rating = 4.9f,
    highlights = listOf("World's Largest Meditation Center", "Sahyadri Mountain Passes", "Monsoon Waterfalls"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_dhamma_giri",
        name = "Vipassana International Academy (Dhamma Giri)",
        category = "Heritage",
        description = "The world's largest Vipassana meditation center featuring the majestic golden pagoda and serene spiritual ambiance.",
        imageUrl = "https://images.unsplash.com/photo-1548013146-72479768bada?w=600",
        locationLabel = "Igatpuri",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Morning",
        mapQuery = "Dhamma Giri Igatpuri"
      ),
      DestinationAttraction(
        id = "attr_tringalwadi",
        name = "Tringalwadi Fort",
        category = "Fort",
        description = "A hill fortress perched at 3,000 feet offering sweeping views of the Konkan-Nashik trade route and backwaters.",
        imageUrl = "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=600",
        locationLabel = "Tringalwadi Village (10 km from Igatpuri)",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 06:00 PM",
        bestTime = "Morning Trek",
        mapQuery = "Tringalwadi Fort Igatpuri"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Meditation & Valley Views",
        theme = "Hills & Peace",
        stops = listOf(
          DestinationItineraryStop("08:00 AM", "Breakfast in Igatpuri", "Hot Misal Pav and tea.", "Breakfast", "1 hour", isMeal = true),
          DestinationItineraryStop("09:30 AM", "Dhamma Giri Golden Pagoda", "Tour the meditation center.", "Heritage", "2 hours")
        ),
        estimatedBudgetInr = 2000
      )
    ),
    stayRecommendations = listOf(DestinationStayRecommendation("Manas Resort Igatpuri", "Luxury", "Mumbai-Nashik Highway", "₹4,500 - ₹8,500 / night", listOf("AC", "Pool", "Pet Friendly", "Views"))),
    localFoodGuide = listOf(DestinationFoodItem("Igatpuri Misal Pav", "Spicy sprout curry topped with farsan and pav.", true, true, "Local Highway Dhabas", "₹80 - ₹140")),
    transportGuide = DestinationTransportGuide(byRoad = "On NH 160 between Mumbai and Nashik.", byBus = "MSRTC and luxury buses from Mumbai and Nashik.", byTrain = "Igatpuri Railway Station (IGP) is well connected.", byAir = "Nashik Airport (Ozar, 75 km) or Mumbai (120 km).")
  )

  val trimbakeshwar = Destination(
    id = "dest_trimbakeshwar_jyotirlinga",
    name = "Trimbakeshwar",
    state = "Maharashtra",
    district = "Nashik",
    tagline = "Sacred Jyotirlinga & Birthplace of Godavari",
    description = "An ancient temple town at the foot of Brahmagiri mountain, housing one of the 12 sacred Jyotirlingas and the origin of the holy Godavari River.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Trimbakeshwar Shiva Temple", "Brahmagiri Mountain Trek", "Kushavarta Kund", "Anjaneri Hills (Hanuman Birthplace)", "Ganga Dwari"),
    sampleBudgetPerDay = 1800,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Jyotirlinga Shrine", "River Godavari Source", "Brahmagiri Trek"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_trimbak_temple",
        name = "Trimbakeshwar Shiva Temple",
        category = "Temple",
        description = "A majestic black basalt temple built by Peshwa Balaji Baji Rao, featuring a unique three-faced lingam representing Brahma, Vishnu, and Rudra.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Trimbak Town Center",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:30 AM - 09:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Trimbakeshwar Shiva Temple Nashik"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Temple & Kushavarta", theme = "Spiritual", stops = listOf(DestinationItineraryStop("06:00 AM", "Trimbakeshwar Darshan", "Temple visit.", "Temple", "2.5 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Hotel Sai Yatri Trimbak", "Comfort", "Near Temple", "₹1,800 - ₹3,200 / night", listOf("AC", "Pure Veg", "Hot Water")))
  )

  val bhandardara = Destination(
    id = "dest_bhandardara_camping",
    name = "Bhandardara",
    state = "Maharashtra",
    district = "Ahmednagar",
    tagline = "Wilson Dam, Arthur Lake & Fireflies Camping",
    description = "A pristine hill resort nestled in the Sahyadris featuring Arthur Lake, Wilson Dam, Randha Waterfalls, and famous seasonal firefly festivals.",
    bestTimeToVisit = "June to February",
    imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=800",
    attractions = listOf("Wilson Dam", "Arthur Lake", "Randha Falls", "Umbarnde Waterfalls", "Ratangad Fort", "Kalsubai Peak"),
    sampleBudgetPerDay = 2000,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4000,
    rating = 4.9f,
    highlights = listOf("Arthur Lake Boating", "Historic Wilson Dam", "Firefly Camping"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_wilson_dam",
        name = "Wilson Dam & Umbrella Falls",
        category = "Nature",
        description = "One of India's oldest dams built across the Pravara River, featuring cascading umbrella waterfalls during monsoon releases.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Bhandardara",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 06:00 PM",
        bestTime = "Monsoon (August-September)",
        mapQuery = "Wilson Dam Bhandardara"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Lake & Dam Tour", theme = "Nature", stops = listOf(DestinationItineraryStop("09:00 AM", "Wilson Dam & Umbrella Falls", "Sightseeing.", "Nature", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("MTDC Bhandardara", "Resort", "Lake Shore", "₹2,500 - ₹4,000 / night", listOf("Lake View", "Restaurant")))
  )

  val malshej = Destination(
    id = "dest_malshej",
    name = "Malshej Ghat",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Cloud-Kissed Mountain Passes & Flamingos",
    description = "A spectacular mountain pass in the Western Ghats famous for misty winding roads, roaring waterfalls, deep gorges, and migratory flamingos.",
    bestTimeToVisit = "July to March",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Malshej Waterfalls", "Pimpalgaon Joga Dam (Flamingos)", "Harishchandragad Fort (Base)", "Ajoba Hill Fort", "Darkoba Peak"),
    sampleBudgetPerDay = 1900,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 3800,
    rating = 4.8f,
    highlights = listOf("Waterfall Highway", "Migratory Flamingos", "Mountain Vistas"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_malshej_falls",
        name = "Malshej Ghat Waterfalls",
        category = "Nature",
        description = "Dozens of seasonal waterfalls cascading directly over the highway cliff edges during monsoon months.",
        imageUrl = "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=600",
        locationLabel = "Kalyan-Ahmednagar Highway",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "Open 24 Hours",
        bestTime = "Monsoon (July-October)",
        mapQuery = "Malshej Ghat Waterfalls"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Ghats & Waterfalls", theme = "Nature", stops = listOf(DestinationItineraryStop("09:00 AM", "Malshej Waterfall Viewpoints", "Enjoy misty mountain vistas.", "Nature", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("MTDC Malshej Ghat", "Resort", "Ghat View", "₹2,200 - ₹3,800 / night", listOf("Valley Views", "Restaurant")))
  )

  val matheran = Destination(
    id = "dest_matheran_heritage_train",
    name = "Matheran",
    state = "Maharashtra",
    district = "Raigad",
    tagline = "Asia's Only Automobile-Free Hill Station",
    description = "A charming British-era hill station where vehicles are strictly banned, accessible by a historic toy train, horses, or walking trails with 38 viewpoints.",
    bestTimeToVisit = "October to May",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Panorama Point", "Echo Point", "Charlotte Lake", "Louisa Point", "Neral-Matheran Toy Train", "Hart Point"),
    sampleBudgetPerDay = 2400,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4800,
    rating = 4.9f,
    highlights = listOf("Zero Vehicle Pollution", "Historic Toy Train", "Sunset & Sunrise Points"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_panorama_point",
        name = "Panorama Point (Matheran)",
        category = "Nature",
        description = "Known as Porcupine Point, offering 360-degree panoramic views of the surrounding valley, distant peaks, and magnificent sunsets.",
        imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=600",
        locationLabel = "Matheran Hill",
        visitDuration = "2 hours",
        entryFee = "₹50 (Municipal entry)",
        openingHours = "Open 24 Hours",
        bestTime = "Sunset",
        mapQuery = "Panorama Point Matheran"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Viewpoints & Lake Walk", theme = "Hills", stops = listOf(DestinationItineraryStop("09:00 AM", "Charlotte Lake Stroll", "Peaceful lake walk.", "Nature", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("The Byke Heritage Matheran", "Heritage Resort", "Main Road", "₹4,000 - ₹7,500 / night", listOf("Heritage", "Pool", "Pure Veg")))
  )

  val khandala = Destination(
    id = "dest_khandala",
    name = "Khandala",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Scenic Valley Twin of Lonavala",
    description = "A premier hill station adjacent to Lonavala famous for Duke's Nose cliff, Bhushi Dam proximity, Tiger's Leap, and historic forts.",
    bestTimeToVisit = "July to March",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Duke's Nose (Nagphani)", "Tiger's Leap", "Khandala Ghat Viewpoint", "Rajmachi Fort (View)", "Bhivpuri Waterfall"),
    sampleBudgetPerDay = 2500,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 5000,
    rating = 4.8f,
    highlights = listOf("Cliffs & Valleys", "Monsoon Waterfalls", "Easy Access from Mumbai-Pune"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_dukes_nose",
        name = "Duke's Nose (Nagphani)",
        category = "Hills",
        description = "A towering cliff resembling the nose of the Duke of Wellington, popular for trekking, rock climbing, and deep valley views.",
        imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=600",
        locationLabel = "Khandala",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "06:00 AM - 06:00 PM",
        bestTime = "Morning",
        mapQuery = "Dukes Nose Khandala"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber =-1, title = "Duke's Nose Trek", theme = "Adventure", stops = listOf(DestinationItineraryStop("08:00 AM", "Trek to Duke's Nose", "Climb ridge.", "Adventure", "3 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("The Dukes Retreat Khandala", "Luxury Resort", "Old Mumbai-Pune Highway", "₹5,000 - ₹9,500 / night", listOf("Pool", "Valleys", "Spa")))
  )

  val lonavala = Destination(
    id = "dest_lonavala_expanded",
    name = "Lonavala",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Chikki Capital & Sahyadri Gateway",
    description = "Maharashtra's most popular hill station renowned for crunchy peanut chikki, Karla and Bhaja Buddhist caves, and scenic valley waterfalls.",
    bestTimeToVisit = "June to March",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Bhushi Dam", "Karla Caves & Bhaja Caves", "Lonavala Lake", "Tiger's Leap", "Wax Museum", "Celebrity Wax Museum"),
    sampleBudgetPerDay = 2500,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 5000,
    rating = 4.9f,
    highlights = listOf("Famous Chikki & Fudge", "Ancient Buddhist Caves", "Monsoon Waterfalls"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_karla_caves",
        name = "Karla Caves",
        category = "Heritage",
        description = "Ancient rock-cut Buddhist cave complex dating back to 2nd century BCE featuring a massive Chaitya hall with carved pillars.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Karla, Lonavala",
        visitDuration = "2 hours",
        entryFee = "₹25",
        openingHours = "09:00 AM - 05:00 PM",
        bestTime = "Morning",
        mapQuery = "Karla Caves Lonavala"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Caves & Bhushi Dam", theme = "Heritage", stops = listOf(DestinationItineraryStop("09:00 AM", "Karla Caves Visit", "Explore ancient architecture.", "Heritage", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Fariyas Resort Lonavala", "Luxury", "Frichley Hills", "₹6,000 - ₹11,000 / night", listOf("Water Park", "Pool", "Spa")))
  )

  val mahabaleshwar_hills = Destination(
    id = "dest_mahabaleshwar_hills",
    name = "Mahabaleshwar (Expanded)",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Strawberry Capital & Queen of Hill Stations",
    description = "The premier hill resort of Western India famed for strawberry farms, dense evergreen forests, ancient temples, and sweeping valley viewpoints.",
    bestTimeToVisit = "October to June",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Venna Lake", "Arthur's Seat", "Mapro Garden", "Pratapgad Fort", "Lingmala Waterfall", "Elephant's Head Point"),
    sampleBudgetPerDay = 2800,
    category = "Hills",
    duration = "3D/2N",
    estimatedPrice = 8400,
    rating = 4.9f,
    highlights = listOf("Strawberry Farms & Cream", "Over 30 Scenic Viewpoints", "Boating on Venna Lake"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_mapro_garden",
        name = "Mapro Garden Mahabaleshwar",
        category = "Food",
        description = "Famed farm gardens offering fresh strawberry cream, wood-fired pizzas, chocolate factory tours, and gift shops.",
        imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=600",
        locationLabel = "Ghodavali, Mahabaleshwar",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "08:00 AM - 10:00 PM",
        bestTime = "Evening",
        mapQuery = "Mapro Garden Mahabaleshwar"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Viewpoints & Mapro", theme = "Hills", stops = listOf(DestinationItineraryStop("09:00 AM", "Arthur's Seat Viewpoint", "Lookout over Savitri valley.", "Nature", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Le Méridien Mahabaleshwar Resort & Spa", "Luxury", "Satara", "₹9,000 - ₹16,000 / night", listOf("Pool", "Forest Views", "Spa")))
  )

  val panchgani = Destination(
    id = "dest_panchgani_tableland",
    name = "Panchgani",
    state = "Maharashtra",
    district = "Satara",
    tagline = "Table Land Plateaus & Boarding School Town",
    description = "A picturesque hill station surrounded by five hills, renowned for Asia's second-longest mountain plateau Table Land, strawberry farms, and colonial schools.",
    bestTimeToVisit = "September to May",
    imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=800",
    attractions = listOf("Table Land", "Sydney Point", "Parsi Point", "Devil's Kitchen", "Mapro Garden Panchgani"),
    sampleBudgetPerDay = 2400,
    category = "Hills",
    duration = "2D/1N",
    estimatedPrice = 4800,
    rating = 4.8f,
    highlights = listOf("Volcanic Laterite Plateau", "Panoramic Valley Views", "Strawberry Stalls"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_table_land",
        name = "Table Land Panchgani",
        category = "Nature",
        description = "A massive flat laterite mountain plateau offering horse riding, toy train rides, and sweeping views of Krishna valley.",
        imageUrl = "https://images.unsplash.com/photo-1598091383021-15ddea10925d?w=600",
        locationLabel = "Panchgani",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "07:00 AM - 07:00 PM",
        bestTime = "Sunset",
        mapQuery = "Table Land Panchgani"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Table Land & Parsi Point", theme = "Hills", stops = listOf(DestinationItineraryStop("09:00 AM", "Table Land Horse Riding", "Explore plateau.", "Nature", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Ravine Hotel Panchgani", "Resort", "Cliffs", "₹4,000 - ₹7,500 / night", listOf("Pool", "Tennis", "Valley Views")))
  )

  val bhimashankar = Destination(
    id = "dest_bhimashankar",
    name = "Bhimashankar",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Jyotirlinga Shrine & Giant Squirrel Sanctuary",
    description = "A sacred pilgrimage site nestled in dense Sahyadri forests where the Bhima River originates, also home to the endangered Shekaru (Giant Indian Squirrel).",
    bestTimeToVisit = "August to February",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Bhimashankar Jyotirlinga Temple", "Gupt Bhima (River Source)", "Bhimashankar Wildlife Sanctuary", "Manachar Fort", "Nagphani Peak"),
    sampleBudgetPerDay = 1800,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3600,
    rating = 4.9f,
    highlights = listOf("Shiva Jyotirlinga", "Giant Squirrel Sanctuary", "Dense Forest Treks"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_bhimashankar_temple",
        name = "Bhimashankar Jyotirlinga Temple",
        category = "Temple",
        description = "An exquisite Nagara-style stone temple combining ancient and Maratha architecture, dedicated to Lord Shiva.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Bhimashankar Hills",
        visitDuration = "2.5 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:30 PM",
        bestTime = "Morning",
        mapQuery = "Bhimashankar Jyotirlinga Temple Pune"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Temple & Sanctuary", theme = "Spiritual", stops = listOf(DestinationItineraryStop("08:00 AM", "Temple Darshan", "Seek blessings.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("MTDC Bhimashankar", "Resort", "Near Temple", "₹2,000 - ₹3,500 / night", listOf("Forest", "Restaurant")))
  )

  val jejuri = Destination(
    id = "dest_jejuri",
    name = "Jejuri",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Golden Khandoba Shrine & Bhandara Festivity",
    description = "A famous temple town perched on a hill dedicated to Khandoba, where devotees celebrate by showering yellow turmeric powder (Bhandara) creating a golden spectacle.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Khandoba Hill Temple", "Karha River", "Ancient Deepmala Stone Pillars", "Jejuri Town Bazaar"),
    sampleBudgetPerDay = 1500,
    category = "Temple",
    duration = "1D/1N",
    estimatedPrice = 1500,
    rating = 4.8f,
    highlights = listOf("Golden Turmeric Festival", "Hilltop Fortress Temple", "Maratha Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_jejuri_temple",
        name = "Khandoba Temple Jejuri",
        category = "Temple",
        description = "A revered hilltop fort-like temple dedicated to Lord Khandoba, drenched in golden turmeric powder during joyous festivals.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Jejuri Hill, Pune District",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Khandoba Temple Jejuri"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Jejuri Darshan", theme = "Temple", stops = listOf(DestinationItineraryStop("09:00 AM", "Khandoba Hill Climb & Darshan", "Experience turmeric rituals.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Jejuri Pilgrim Lodge", "Budget", "Near Temple", "₹1,000 - ₹2,000 / night", listOf("Clean", "Proximity")))
  )

  val morgaon = Destination(
    id = "dest_morgaon_mayureshwar",
    name = "Morgaon",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Mayureshwar Temple & Ashtavinayak Headquarter",
    description = "The principal starting and ending point of the sacred Ashtavinayak pilgrimage, housing the magnificent Mayureshwar Ganesha temple.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Sri Mayureshwar Temple", "Karha River Bank", "Morgaon Village Bazaar"),
    sampleBudgetPerDay = 1500,
    category = "Temple",
    duration = "1D/1N",
    estimatedPrice = 1500,
    rating = 4.9f,
    highlights = listOf("Ashtavinayak Headquarter", "Black Stone Ganesha Idol", "Spiritual Heritage"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_mayureshwar",
        name = "Sri Mayureshwar Temple Morgaon",
        category = "Temple",
        description = "A historic stone temple with four gateways and boundary walls resembling a fort, dedicated to Lord Ganesha as Mayureshwar.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Morgaon, Baramati Taluka",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 10:00 PM",
        bestTime = "Morning",
        mapQuery = "Mayureshwar Temple Morgaon"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Mayureshwar Darshan", theme = "Temple", stops = listOf(DestinationItineraryStop("09:00 AM", "Mayureshwar Temple Visit", "Darshan & prayers.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Bhakta Niwas Morgaon", "Pilgrim Stay", "Temple Complex", "₹1,000 - ₹1,800 / night", listOf("Clean", "食堂")))
  )

  val alandi = Destination(
    id = "dest_alandi_dnyaneshwar",
    name = "Alandi",
    state = "Maharashtra",
    district = "Pune",
    tagline = "Sanctuary of Sant Dnyaneshwar & Holy Indrayani",
    description = "A profoundly sacred spiritual town on the banks of the Indrayani River where the 13th-century saint poet Sant Dnyaneshwar took his Sanjeevan Samadhi.",
    bestTimeToVisit = "October to March",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Sant Dnyaneshwar Maharaj Sanadhi Temple", "Indrayani River Ghats", "Jnyaneshwar Museum", "Alandi Bazaar"),
    sampleBudgetPerDay = 1500,
    category = "Temple",
    duration = "1D/1N",
    estimatedPrice = 1500,
    rating = 4.9f,
    highlights = listOf("Varkari Spiritual Center", "Indrayani River Ghats", "Samadhi Shrine"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_alandi_samadhi",
        name = "Sant Dnyaneshwar Samadhi Temple",
        category = "Temple",
        description = "The holy resting place and temple of Sant Dnyaneshwar, attracting millions of Varkari pilgrims annually.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Alandi, Pune",
        visitDuration = "2 hours",
        entryFee = "Free",
        openingHours = "05:00 AM - 09:00 PM",
        bestTime = "Morning Aarti",
        mapQuery = "Sant Dnyaneshwar Samadhi Temple Alandi"
      )
    ),
    dayItinerary = listOf(DestinationDayPlan(dayNumber = 1, title = "Alandi Pilgrimage", theme = "Spiritual", stops = listOf(DestinationItineraryStop("09:00 AM", "Samadhi Mandir Darshan", "Visit temple & ghats.", "Temple", "2 hours")))),
    stayRecommendations = listOf(DestinationStayRecommendation("Alandi Bhakta Niwas", "Pilgrim Lodge", "Near Ghats", "₹1,000 - ₹2,000 / night", listOf("Clean", "Peaceful")))
  )

  val pandharpur = Destination(
    id = "dest_pandharpur",
    name = "Pandharpur",
    state = "Maharashtra",
    district = "Solapur",
    tagline = "Abode of Lord Vitthal & Varkari Capital",
    description = "The spiritual capital of Maharashtra situated on the Bhima River (Chandrabhaga), housing the revered Vitthal-Rukmini temple where millions gather for Ashadhi Ekadashi.",
    bestTimeToVisit = "October to July",
    imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800",
    attractions = listOf("Vitthal-Rukmini Temple", "Chandrabhaga River Ghats", "Vishnupad Temple", "Pundalik Temple", "Sant Tukaram Maharaj Bhavan"),
    sampleBudgetPerDay = 1600,
    category = "Temple",
    duration = "2D/1N",
    estimatedPrice = 3200,
    rating = 4.9f,
    highlights = listOf("Vitthal-Rukmini Shrine", "Chandrabhaga River Ghats", "Varkari Tradition"),
    richAttractions = listOf(
      DestinationAttraction(
        id = "attr_vitthal_temple",
        name = "Vitthal-Rukmini Temple Pandharpur",
        category = "Temple",
        description = "The historic and deeply revered temple dedicated to Lord Vitthal (Vithoba) and Goddess Rukmini, focal point of the annual Wari pilgrimage.",
        imageUrl = "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=600",
        locationLabel = "Pandharpur Town Center",
        visitDuration = "3 hours",
        entryFee = "Free",
        openingHours = "04:00 AM - 11:00 PM",
        bestTime = "Early Morning",
        mapQuery = "Vitthal Rukmini Temple Pandharpur"
      )
    ),
    dayItinerary = listOf(
      DestinationDayPlan(
        dayNumber = 1,
        title = "Vitthal Darshan & Ghats",
        theme = "Spiritual",
        stops = listOf(
          DestinationItineraryStop("06:00 AM", "Vitthal Temple Darshan", "Seek blessings.", "Temple", "3 hours"),
          DestinationItineraryStop("10:00 AM", "Chandrabhaga Ghat Stroll", "Riverside prayers.", "Nature", "1.5 hours")
        ),
        estimatedBudgetInr = 1500
      )
    ),
    stayRecommendations = listOf(DestinationStayRecommendation("Pandharpur Bhakta Niwas", "Pilgrim Stay", "Near Temple", "₹1,200 - ₹2,500 / night", listOf("AC", "Clean", "Dining")))
  )

  val allBatch10Destinations: List<Destination> = listOf(
    igatpuri, trimbakeshwar, bhandardara, malshej, matheran, khandala, lonavala,
    mahabaleshwar_hills, panchgani, bhimashankar, jejuri, morgaon, alandi, pandharpur
  )
}
