package com.example.data

/**
 * Authoritative Private Bus Dataset for RoamingIQ.
 * Sourced directly from verified private travels schedules (Non-MSRTC).
 * Includes robust city alias normalization (e.g. Sambhajinagar -> Chhatrapati Sambhajinagar).
 */
object PrivateBusData {

  val canonicalLocations: List<LocationCity> = listOf(
    LocationCity("loc_beed", "Beed", "Maharashtra", listOf("Bid", "Bhir", "BEED")),
    LocationCity("loc_pune", "Pune", "Maharashtra", listOf("Poona", "PUN", "Swargate", "Wakad", "Shivajinagar")),
    LocationCity("loc_mumbai", "Mumbai", "Maharashtra", listOf("Bombay", "BOM", "Dadar", "Bandra", "Thane", "Borivali")),
    LocationCity("loc_nashik", "Nashik", "Maharashtra", listOf("Nasik", "ISK")),
    LocationCity("loc_kolhapur", "Kolhapur", "Maharashtra", listOf("KOP", "Kolhapur City")),
    LocationCity("loc_nagpur", "Nagpur", "Maharashtra", listOf("NAG", "Orange City")),
    LocationCity("loc_solapur", "Solapur", "Maharashtra", listOf("Sholapur", "SLP")),
    LocationCity("loc_sambhajinagar", "Chhatrapati Sambhajinagar", "Maharashtra", listOf("Aurangabad", "Chh. Sambhajinagar", "Chhatrapati Sambhajinagar (Aurangabad)", "Sambhajinagar", "IXU")),
    LocationCity("loc_latur", "Latur", "Maharashtra", listOf("LTU")),
    LocationCity("loc_nanded", "Nanded", "Maharashtra", listOf("NDC", "Nanded City")),
    LocationCity("loc_amravati", "Amravati", "Maharashtra", listOf("Amraoti", "AMI")),
    LocationCity("loc_goa", "Goa", "Goa", listOf("Panjim", "Mapusa", "Margao", "GOA", "Calangute", "Vasco")),
    LocationCity("loc_hyderabad", "Hyderabad", "Telangana", listOf("Secunderabad", "HYD", "Cyberabad", "Ameerpet", "Kukatpally")),
    LocationCity("loc_ahmedabad", "Ahmedabad", "Gujarat", listOf("Amdavad", "AMD", "Paldi")),
    LocationCity("loc_indore", "Indore", "Madhya Pradesh", listOf("IDR")),
    LocationCity("loc_yavatmal", "Yavatmal", "Maharashtra", listOf("Yeotmal", "YTL")),
    LocationCity("loc_bengaluru", "Bengaluru", "Karnataka", listOf("Bangalore", "BLR", "Majestic", "Silk Board")),
    LocationCity("loc_delhi", "Delhi", "Delhi NCR", listOf("New Delhi", "DEL", "ISBT Kashmere Gate", "Anand Vihar")),
    LocationCity("loc_jaipur", "Jaipur", "Rajasthan", listOf("Pink City", "JAI", "Sindhi Camp")),
    LocationCity("loc_udaipur", "Udaipur", "Rajasthan", listOf("UDR", "Lake City")),
    LocationCity("loc_chennai", "Chennai", "Tamil Nadu", listOf("Madras", "MAA")),
    LocationCity("loc_kolkata", "Kolkata", "West Bengal", listOf("Calcutta", "CCU"))
  )

  fun normalizeCityIdentifier(input: String): Pair<String, String>? {
    val raw = input.trim().lowercase()
    if (raw.isBlank()) return null
    for (city in canonicalLocations) {
      if (raw == city.name.lowercase()) return Pair(city.id, city.name)
      for (alias in city.aliases) {
        if (raw == alias.lowercase()) return Pair(city.id, city.name)
        if (raw.length >= 3 && (alias.lowercase().startsWith(raw) || raw.startsWith(alias.lowercase()))) {
          return Pair(city.id, city.name)
        }
      }
      if (raw.length >= 3 && city.name.lowercase().startsWith(raw)) {
        return Pair(city.id, city.name)
      }
    }
    return null
  }

  val initialRoutes: List<PrivateBusRoute> = listOf(
    // Beed Routes (9 destinations)
    PrivateBusRoute("route_beed_pune", "loc_beed", "loc_pune", "Beed", "Pune", 250, "6h 30m - 7h 30m"),
    PrivateBusRoute("route_beed_mumbai", "loc_beed", "loc_mumbai", "Beed", "Mumbai", 390, "9h 00m - 9h 45m"),
    PrivateBusRoute("route_beed_nashik", "loc_beed", "loc_nashik", "Beed", "Nashik", 270, "6h 15m - 6h 30m"),
    PrivateBusRoute("route_beed_kolhapur", "loc_beed", "loc_kolhapur", "Beed", "Kolhapur", 380, "8h 45m - 9h 00m"),
    PrivateBusRoute("route_beed_nagpur", "loc_beed", "loc_nagpur", "Beed", "Nagpur", 480, "9h 30m"),
    PrivateBusRoute("route_beed_solapur", "loc_beed", "loc_solapur", "Beed", "Solapur", 180, "3h 40m - 4h 00m"),
    PrivateBusRoute("route_beed_sambhajinagar", "loc_beed", "loc_sambhajinagar", "Beed", "Chhatrapati Sambhajinagar", 130, "4h 30m"),
    PrivateBusRoute("route_beed_latur", "loc_beed", "loc_latur", "Beed", "Latur", 130, "4h 00m"),
    PrivateBusRoute("route_beed_nanded", "loc_beed", "loc_nanded", "Beed", "Nanded", 220, "5h 30m"),

    // Pune Routes (13 destinations)
    PrivateBusRoute("route_pune_mumbai", "loc_pune", "loc_mumbai", "Pune", "Mumbai", 150, "2 - 5 hours"),
    PrivateBusRoute("route_pune_nashik", "loc_pune", "loc_nashik", "Pune", "Nashik", 210, "5 - 7 hours"),
    PrivateBusRoute("route_pune_nagpur", "loc_pune", "loc_nagpur", "Pune", "Nagpur", 710, "14 - 16 hours"),
    PrivateBusRoute("route_pune_amravati", "loc_pune", "loc_amravati", "Pune", "Amravati", 550, "11 - 12 hours"),
    PrivateBusRoute("route_pune_goa", "loc_pune", "loc_goa", "Pune", "Goa", 440, "10 - 12 hours"),
    PrivateBusRoute("route_pune_hyderabad", "loc_pune", "loc_hyderabad", "Pune", "Hyderabad", 560, "10 - 12 hours"),
    PrivateBusRoute("route_pune_kolhapur", "loc_pune", "loc_kolhapur", "Pune", "Kolhapur", 230, "6 - 8 hours"),
    PrivateBusRoute("route_pune_solapur", "loc_pune", "loc_solapur", "Pune", "Solapur", 250, "4 - 6 hours"),
    PrivateBusRoute("route_pune_latur", "loc_pune", "loc_latur", "Pune", "Latur", 330, "6 - 8 hours"),
    PrivateBusRoute("route_pune_nanded", "loc_pune", "loc_nanded", "Pune", "Nanded", 440, "8 - 10 hours"),
    PrivateBusRoute("route_pune_ahmedabad", "loc_pune", "loc_ahmedabad", "Pune", "Ahmedabad", 660, "10 - 12 hours"),
    PrivateBusRoute("route_pune_indore", "loc_pune", "loc_indore", "Pune", "Indore", 590, "10 - 12 hours"),
    PrivateBusRoute("route_pune_yavatmal", "loc_pune", "loc_yavatmal", "Pune", "Yavatmal", 580, "12 - 14 hours")
  )

  fun getInitialBusSchedules(): List<BusItem> {
    val list = mutableListOf<BusItem>()

    // ==========================================
    // SOURCE: BEED (Image 1)
    // ==========================================

    // Beed -> Pune
    list.add(
      BusItem(
        id = "sch_beed_pune_1", operatorId = "op_sangitam", operatorName = "Sangitam Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Pune",
        departureTime = "10:00 PM", arrivalTime = "05:30 AM", duration = "7h 30m",
        fareInr = 649, minFareInr = 649, maxFareInr = 750, typicalCapacity = "21 seats",
        routeId = "route_beed_pune", boardingPoints = listOf("Shivaji Chowk, Beed (10:00 PM)", "Bypass Point (10:15 PM)"),
        droppingPoints = listOf("Wakad (5:00 AM)", "Swargate (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_pune_2", operatorId = "op_yuvraaj", operatorName = "Yuvraaj Luxury Bus",
        busType = "AC Sleeper", origin = "Beed", destination = "Pune",
        departureTime = "10:30 PM", arrivalTime = "05:00 AM", duration = "6h 30m",
        fareInr = 571, minFareInr = 571, maxFareInr = 700, typicalCapacity = "31 seats",
        routeId = "route_beed_pune", boardingPoints = listOf("Jalna Road, Beed (10:30 PM)"),
        droppingPoints = listOf("Hadapsar (4:45 AM)", "Swargate (5:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_pune_3", operatorId = "op_sapna", operatorName = "Sapna Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Pune",
        departureTime = "07:30 PM", arrivalTime = "02:59 AM", duration = "7h 29m",
        fareInr = 1200, minFareInr = 1200, maxFareInr = 1400, typicalCapacity = "30 seats",
        routeId = "route_beed_pune", boardingPoints = listOf("Sapna Travels Office, Beed (7:30 PM)"),
        droppingPoints = listOf("Kharadi (2:30 AM)", "Swargate (2:59 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_pune_4", operatorId = "op_azeem", operatorName = "Azeem Tours & Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Pune",
        departureTime = "10:00 PM", arrivalTime = "05:00 AM", duration = "7h 00m",
        fareInr = 800, minFareInr = 800, maxFareInr = 950, typicalCapacity = "30 seats",
        routeId = "route_beed_pune", boardingPoints = listOf("Old Bus Stand, Beed (10:00 PM)"),
        droppingPoints = listOf("Wakad (4:45 AM)", "Swargate (5:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_pune_5", operatorId = "op_india", operatorName = "India Travels",
        busType = "AC Seater/Sleeper", origin = "Beed", destination = "Pune",
        departureTime = "08:30 PM", arrivalTime = "04:00 AM", duration = "7h 30m",
        fareInr = 700, minFareInr = 700, maxFareInr = 850, typicalCapacity = "30 seats",
        routeId = "route_beed_pune", boardingPoints = listOf("Subhash Road, Beed (8:30 PM)"),
        droppingPoints = listOf("Viman Nagar (3:30 AM)", "Swargate (4:00 AM)")
      )
    )

    // Beed -> Mumbai
    list.add(
      BusItem(
        id = "sch_beed_mumbai_1", operatorId = "op_rsyadav", operatorName = "RS Yadav Smart Bus",
        busType = "AC Sleeper", origin = "Beed", destination = "Mumbai",
        departureTime = "09:30 PM", arrivalTime = "07:00 AM", duration = "9h 30m",
        fareInr = 750, minFareInr = 750, maxFareInr = 950, typicalCapacity = "32 seats",
        routeId = "route_beed_mumbai", boardingPoints = listOf("Beed Bus Depot (9:30 PM)"),
        droppingPoints = listOf("Vashi, Navi Mumbai (6:15 AM)", "Dadar, Mumbai (7:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_mumbai_2", operatorId = "op_saharagold", operatorName = "Sahara Gold Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Mumbai",
        departureTime = "08:45 PM", arrivalTime = "06:30 AM", duration = "9h 45m",
        fareInr = 700, minFareInr = 700, maxFareInr = 900, typicalCapacity = "30 seats",
        routeId = "route_beed_mumbai", boardingPoints = listOf("Sahara Office, Beed (8:45 PM)"),
        droppingPoints = listOf("Mankhurd (5:45 AM)", "Sion, Mumbai (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_mumbai_3", operatorId = "op_maharaja", operatorName = "Maharaja Tours & Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Mumbai",
        departureTime = "09:00 PM", arrivalTime = "06:45 AM", duration = "9h 45m",
        fareInr = 750, minFareInr = 750, maxFareInr = 1000, typicalCapacity = "36 seats",
        routeId = "route_beed_mumbai", boardingPoints = listOf("Jalna Naka, Beed (9:00 PM)"),
        droppingPoints = listOf("Chembur (6:15 AM)", "Borivali (7:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_mumbai_4", operatorId = "op_sapna", operatorName = "Sapna Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Mumbai",
        departureTime = "10:00 PM", arrivalTime = "07:00 AM", duration = "9h 00m",
        fareInr = 800, minFareInr = 800, maxFareInr = 1100, typicalCapacity = "30 seats",
        routeId = "route_beed_mumbai", boardingPoints = listOf("Beed Bypass (10:00 PM)"),
        droppingPoints = listOf("Vashi (6:00 AM)", "Dadar (7:00 AM)")
      )
    )

    // Beed -> Nashik
    list.add(
      BusItem(
        id = "sch_beed_nashik_1", operatorId = "op_nisarg", operatorName = "Nisarg Travels",
        busType = "AC Seater", origin = "Beed", destination = "Nashik",
        departureTime = "07:00 AM", arrivalTime = "01:30 PM", duration = "6h 30m",
        fareInr = 500, minFareInr = 500, maxFareInr = 650, typicalCapacity = "40 seats",
        routeId = "route_beed_nashik", boardingPoints = listOf("Nisarg Travels, Beed (7:00 AM)"),
        droppingPoints = listOf("Dwarka Circle, Nashik (1:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_nashik_2", operatorId = "op_sr", operatorName = "S.R. Travels",
        busType = "AC Seater/Sleeper", origin = "Beed", destination = "Nashik",
        departureTime = "09:00 PM", arrivalTime = "03:30 AM", duration = "6h 30m",
        fareInr = 600, minFareInr = 600, maxFareInr = 800, typicalCapacity = "30 seats",
        routeId = "route_beed_nashik", boardingPoints = listOf("SR Office, Beed (9:00 PM)"),
        droppingPoints = listOf("Mumbai Naka, Nashik (3:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_nashik_3", operatorId = "op_humsafar", operatorName = "Humsafar Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Nashik",
        departureTime = "10:30 PM", arrivalTime = "04:45 AM", duration = "6h 15m",
        fareInr = 650, minFareInr = 650, maxFareInr = 850, typicalCapacity = "32 seats",
        routeId = "route_beed_nashik", boardingPoints = listOf("Beed Bypass (10:30 PM)"),
        droppingPoints = listOf("CBS Bus Stand, Nashik (4:45 AM)")
      )
    )

    // Beed -> Kolhapur
    list.add(
      BusItem(
        id = "sch_beed_kolhapur_1", operatorId = "op_classic", operatorName = "Classic Bus & Transport",
        busType = "AC Sleeper", origin = "Beed", destination = "Kolhapur",
        departureTime = "09:00 PM", arrivalTime = "05:56 AM", duration = "8h 56m",
        fareInr = 745, minFareInr = 745, maxFareInr = 950, typicalCapacity = "30 seats",
        routeId = "route_beed_kolhapur", boardingPoints = listOf("Classic Office, Beed (9:00 PM)"),
        droppingPoints = listOf("Kawala Naka, Kolhapur (5:56 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_kolhapur_2", operatorId = "op_sangitam", operatorName = "Sangitam Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Kolhapur",
        departureTime = "08:30 PM", arrivalTime = "05:30 AM", duration = "9h 00m",
        fareInr = 700, minFareInr = 700, maxFareInr = 900, typicalCapacity = "32 seats",
        routeId = "route_beed_kolhapur", boardingPoints = listOf("Sangitam Office, Beed (8:30 PM)"),
        droppingPoints = listOf("Central Bus Stand, Kolhapur (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_kolhapur_3", operatorId = "op_golden", operatorName = "Golden Tours & Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Kolhapur",
        departureTime = "09:15 PM", arrivalTime = "06:00 AM", duration = "8h 45m",
        fareInr = 750, minFareInr = 750, maxFareInr = 1000, typicalCapacity = "30 seats",
        routeId = "route_beed_kolhapur", boardingPoints = listOf("Beed Bus Depot (9:15 PM)"),
        droppingPoints = listOf("Tawade Hotel, Kolhapur (6:00 AM)")
      )
    )

    // Beed -> Nagpur
    list.add(
      BusItem(
        id = "sch_beed_nagpur_1", operatorId = "op_khurana", operatorName = "Khurana Travel Services",
        busType = "AC Sleeper", origin = "Beed", destination = "Nagpur",
        departureTime = "09:00 PM", arrivalTime = "06:30 AM", duration = "9h 30m",
        fareInr = 1400, minFareInr = 1400, maxFareInr = 1800, typicalCapacity = "36 seats",
        routeId = "route_beed_nagpur", boardingPoints = listOf("Khurana Travels, Beed (9:00 PM)"),
        droppingPoints = listOf("Dharampeth (6:00 AM)", "Ganeshpeth, Nagpur (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_nagpur_2", operatorId = "op_akshay", operatorName = "Akshay Tours & Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Nagpur",
        departureTime = "08:45 PM", arrivalTime = "06:15 AM", duration = "9h 30m",
        fareInr = 1300, minFareInr = 1300, maxFareInr = 1700, typicalCapacity = "32 seats",
        routeId = "route_beed_nagpur", boardingPoints = listOf("Subhash Road, Beed (8:45 PM)"),
        droppingPoints = listOf("Chatrapati Square, Nagpur (6:15 AM)")
      )
    )

    // Beed -> Solapur
    list.add(
      BusItem(
        id = "sch_beed_solapur_1", operatorId = "op_hans", operatorName = "Hans Travels",
        busType = "AC Seater", origin = "Beed", destination = "Solapur",
        departureTime = "09:50 AM", arrivalTime = "01:30 PM", duration = "3h 40m",
        fareInr = 519, minFareInr = 519, maxFareInr = 650, typicalCapacity = "40 seats",
        routeId = "route_beed_solapur", boardingPoints = listOf("Hans Office, Beed (9:50 AM)"),
        droppingPoints = listOf("Old Pune Naka, Solapur (1:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_solapur_2", operatorId = "op_yuvraaj", operatorName = "Yuvraaj Travels",
        busType = "AC Seater", origin = "Beed", destination = "Solapur",
        departureTime = "01:30 PM", arrivalTime = "05:30 PM", duration = "4h 00m",
        fareInr = 550, minFareInr = 550, maxFareInr = 700, typicalCapacity = "32 seats",
        routeId = "route_beed_solapur", boardingPoints = listOf("Beed Bypass (1:30 PM)"),
        droppingPoints = listOf("Solapur Bus Stand (5:30 PM)")
      )
    )

    // Beed -> Chhatrapati Sambhajinagar (Aurangabad)
    list.add(
      BusItem(
        id = "sch_beed_sambhajinagar_1", operatorId = "op_sangitam", operatorName = "Sangitam Travels",
        busType = "AC Seater", origin = "Beed", destination = "Chhatrapati Sambhajinagar",
        departureTime = "08:00 AM", arrivalTime = "12:30 PM", duration = "4h 30m",
        fareInr = 450, minFareInr = 450, maxFareInr = 600, typicalCapacity = "40 seats",
        routeId = "route_beed_sambhajinagar", boardingPoints = listOf("Sangitam Office, Beed (8:00 AM)"),
        droppingPoints = listOf("CIDCO Bus Stand, Sambhajinagar (12:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_sambhajinagar_2", operatorId = "op_azeem", operatorName = "Azeem Tours & Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Chhatrapati Sambhajinagar",
        departureTime = "09:00 PM", arrivalTime = "01:30 AM", duration = "4h 30m",
        fareInr = 600, minFareInr = 600, maxFareInr = 750, typicalCapacity = "32 seats",
        routeId = "route_beed_sambhajinagar", boardingPoints = listOf("Old Bus Stand, Beed (9:00 PM)"),
        droppingPoints = listOf("Baba Petrol Pump, Sambhajinagar (1:30 AM)")
      )
    )

    // Beed -> Latur
    list.add(
      BusItem(
        id = "sch_beed_latur_1", operatorId = "op_india", operatorName = "India Travels",
        busType = "AC Seater", origin = "Beed", destination = "Latur",
        departureTime = "07:30 AM", arrivalTime = "11:30 AM", duration = "4h 00m",
        fareInr = 400, minFareInr = 400, maxFareInr = 550, typicalCapacity = "40 seats",
        routeId = "route_beed_latur", boardingPoints = listOf("Subhash Road, Beed (7:30 AM)"),
        droppingPoints = listOf("Gandhi Chowk, Latur (11:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_latur_2", operatorId = "op_nisarg", operatorName = "Nisarg Travels",
        busType = "AC Seater", origin = "Beed", destination = "Latur",
        departureTime = "02:30 PM", arrivalTime = "06:30 PM", duration = "4h 00m",
        fareInr = 450, minFareInr = 450, maxFareInr = 600, typicalCapacity = "32 seats",
        routeId = "route_beed_latur", boardingPoints = listOf("Nisarg Travels, Beed (2:30 PM)"),
        droppingPoints = listOf("Latur Bus Stand (6:30 PM)")
      )
    )

    // Beed -> Nanded
    list.add(
      BusItem(
        id = "sch_beed_nanded_1", operatorId = "op_maharaja", operatorName = "Maharaja Tours & Travels",
        busType = "AC Sleeper", origin = "Beed", destination = "Nanded",
        departureTime = "08:30 PM", arrivalTime = "02:00 AM", duration = "5h 30m",
        fareInr = 650, minFareInr = 650, maxFareInr = 850, typicalCapacity = "32 seats",
        routeId = "route_beed_nanded", boardingPoints = listOf("Jalna Naka, Beed (8:30 PM)"),
        droppingPoints = listOf("Workshop Corner, Nanded (2:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_beed_nanded_2", operatorId = "op_sr", operatorName = "S.R. Travels",
        busType = "AC Seater", origin = "Beed", destination = "Nanded",
        departureTime = "06:30 AM", arrivalTime = "12:00 PM", duration = "5h 30m",
        fareInr = 500, minFareInr = 500, maxFareInr = 700, typicalCapacity = "40 seats",
        routeId = "route_beed_nanded", boardingPoints = listOf("SR Office, Beed (6:30 AM)"),
        droppingPoints = listOf("Gurudwara Gate, Nanded (12:00 PM)")
      )
    )

    // ==========================================
    // SOURCE: PUNE (Image 2)
    // ==========================================

    // Pune -> Mumbai
    list.add(
      BusItem(
        id = "sch_pune_mumbai_1", operatorId = "op_purple", operatorName = "Purple Bus",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Mumbai",
        departureTime = "03:20 AM", arrivalTime = "06:50 AM", duration = "3h 30m",
        fareInr = 189, minFareInr = 189, maxFareInr = 999, typicalCapacity = "20 - 42 seats",
        routeId = "route_pune_mumbai", boardingPoints = listOf("Swargate (3:20 AM)", "Wakad (3:55 AM)"),
        droppingPoints = listOf("Dadar, Mumbai (6:50 AM)", "Borivali (7:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_mumbai_2", operatorId = "op_intrcity", operatorName = "IntrCity SmartBus",
        busType = "AC Sleeper", origin = "Pune", destination = "Mumbai",
        departureTime = "05:00 AM", arrivalTime = "08:30 AM", duration = "3h 30m",
        fareInr = 350, minFareInr = 350, maxFareInr = 999, typicalCapacity = "36 seats",
        routeId = "route_pune_mumbai", boardingPoints = listOf("Hinjewadi (5:00 AM)"),
        droppingPoints = listOf("Vashi (7:45 AM)", "Sion (8:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_mumbai_3", operatorId = "op_vrl", operatorName = "VRL Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Mumbai",
        departureTime = "10:30 AM", arrivalTime = "02:30 PM", duration = "4h 00m",
        fareInr = 450, minFareInr = 450, maxFareInr = 999, typicalCapacity = "36 seats",
        routeId = "route_pune_mumbai", boardingPoints = listOf("Swargate (10:30 AM)", "Katraj (11:00 AM)"),
        droppingPoints = listOf("Chembur (2:00 PM)", "Borivali (2:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_mumbai_4", operatorId = "op_neeta", operatorName = "Neeta Tours & Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Mumbai",
        departureTime = "08:15 PM", arrivalTime = "11:45 PM", duration = "3h 30m",
        fareInr = 250, minFareInr = 250, maxFareInr = 850, typicalCapacity = "40 seats",
        routeId = "route_pune_mumbai", boardingPoints = listOf("Pune Station (8:15 PM)", "Wakad (8:45 PM)"),
        droppingPoints = listOf("Dadar (11:45 PM)")
      )
    )
    list.add(
      BusItem(
        id = "b2", operatorId = "op_cityflo", operatorName = "Cityflo (private)",
        busType = "AC Seater", origin = "Pune", destination = "Mumbai",
        departureTime = "06:00 AM", arrivalTime = "09:15 AM", duration = "3h 15m",
        fareInr = 189, minFareInr = 189, maxFareInr = 650, typicalCapacity = "32 seats",
        routeId = "route_pune_mumbai", boardingPoints = listOf("Baner (6:00 AM)", "Hinjewadi (6:20 AM)"),
        droppingPoints = listOf("BKC, Mumbai (9:15 AM)"),
        sourceStatus = "OPERATOR_MANAGED",
        verificationStatus = "OPERATOR_VERIFIED"
      )
    )

    // Pune -> Nashik
    list.add(
      BusItem(
        id = "sch_pune_nashik_1", operatorId = "op_prasanna", operatorName = "Prasanna Purple",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Nashik",
        departureTime = "11:30 PM", arrivalTime = "05:30 AM", duration = "6h 00m",
        fareInr = 495, minFareInr = 495, maxFareInr = 800, typicalCapacity = "20 - 40 seats",
        routeId = "route_pune_nashik", boardingPoints = listOf("Swargate (11:30 PM)", "Bhosari (12:05 AM)"),
        droppingPoints = listOf("Dwarka Circle, Nashik (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nashik_2", operatorId = "op_shrinath", operatorName = "Shrinath Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nashik",
        departureTime = "08:00 AM", arrivalTime = "01:30 PM", duration = "5h 30m",
        fareInr = 500, minFareInr = 500, maxFareInr = 800, typicalCapacity = "36 seats",
        routeId = "route_pune_nashik", boardingPoints = listOf("Shivajinagar (8:00 AM)"),
        droppingPoints = listOf("CBS Bus Stand, Nashik (1:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nashik_3", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Nashik",
        departureTime = "01:00 PM", arrivalTime = "07:00 PM", duration = "6h 00m",
        fareInr = 550, minFareInr = 550, maxFareInr = 800, typicalCapacity = "36 seats",
        routeId = "route_pune_nashik", boardingPoints = listOf("Nashik Phata (1:20 PM)"),
        droppingPoints = listOf("Mumbai Naka, Nashik (7:00 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nashik_4", operatorId = "op_orange", operatorName = "Orange Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nashik",
        departureTime = "09:30 PM", arrivalTime = "03:30 AM", duration = "6h 00m",
        fareInr = 600, minFareInr = 600, maxFareInr = 800, typicalCapacity = "32 seats",
        routeId = "route_pune_nashik", boardingPoints = listOf("Swargate (9:30 PM)"),
        droppingPoints = listOf("Dwarka Circle, Nashik (3:30 AM)")
      )
    )

    // Pune -> Nagpur
    list.add(
      BusItem(
        id = "sch_pune_nagpur_1", operatorId = "op_prasanna", operatorName = "Prasanna Purple",
        busType = "AC Sleeper", origin = "Pune", destination = "Nagpur",
        departureTime = "04:00 PM", arrivalTime = "06:30 AM", duration = "14h 30m",
        fareInr = 1000, minFareInr = 1000, maxFareInr = 1600, typicalCapacity = "24 - 40 seats",
        routeId = "route_pune_nagpur", boardingPoints = listOf("Swargate (4:00 PM)", "Wagholi (4:45 PM)"),
        droppingPoints = listOf("Ganeshpeth, Nagpur (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nagpur_2", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nagpur",
        departureTime = "07:00 PM", arrivalTime = "10:00 AM", duration = "15h 00m",
        fareInr = 1100, minFareInr = 1100, maxFareInr = 1600, typicalCapacity = "36 seats",
        routeId = "route_pune_nagpur", boardingPoints = listOf("Shivajinagar (7:00 PM)"),
        droppingPoints = listOf("Dharampeth (9:30 AM)", "Nagpur Railway Station (10:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nagpur_3", operatorId = "op_shatabdi", operatorName = "Shatabdi Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nagpur",
        departureTime = "10:00 PM", arrivalTime = "01:30 PM", duration = "15h 30m",
        fareInr = 1000, minFareInr = 1000, maxFareInr = 1500, typicalCapacity = "36 seats",
        routeId = "route_pune_nagpur", boardingPoints = listOf("Kharadi (10:30 PM)"),
        droppingPoints = listOf("Chatrapati Square, Nagpur (1:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nagpur_4", operatorId = "op_mahalaxmi", operatorName = "Mahalaxmi Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nagpur",
        departureTime = "05:30 PM", arrivalTime = "08:30 AM", duration = "15h 00m",
        fareInr = 1100, minFareInr = 1100, maxFareInr = 1600, typicalCapacity = "32 seats",
        routeId = "route_pune_nagpur", boardingPoints = listOf("Hadapsar (5:45 PM)"),
        droppingPoints = listOf("Ganeshpeth Bus Stand (8:30 AM)")
      )
    )

    // Pune -> Amravati
    list.add(
      BusItem(
        id = "sch_pune_amravati_1", operatorId = "op_prasanna", operatorName = "Prasanna Purple",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Amravati",
        departureTime = "04:30 PM", arrivalTime = "03:30 AM", duration = "11h 00m",
        fareInr = 639, minFareInr = 639, maxFareInr = 1000, typicalCapacity = "24 - 40 seats",
        routeId = "route_pune_amravati", boardingPoints = listOf("Swargate (4:30 PM)"),
        droppingPoints = listOf("Rajkamal Chowk, Amravati (3:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_amravati_2", operatorId = "op_intrcity", operatorName = "IntrCity SmartBus",
        busType = "AC Sleeper", origin = "Pune", destination = "Amravati",
        departureTime = "06:30 PM", arrivalTime = "05:30 AM", duration = "11h 00m",
        fareInr = 750, minFareInr = 750, maxFareInr = 1000, typicalCapacity = "36 seats",
        routeId = "route_pune_amravati", boardingPoints = listOf("Viman Nagar (7:00 PM)"),
        droppingPoints = listOf("Panchavati, Amravati (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_amravati_3", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Amravati",
        departureTime = "08:30 PM", arrivalTime = "08:00 AM", duration = "11h 30m",
        fareInr = 700, minFareInr = 700, maxFareInr = 1000, typicalCapacity = "36 seats",
        routeId = "route_pune_amravati", boardingPoints = listOf("Hadapsar (8:45 PM)"),
        droppingPoints = listOf("Badnera Road (7:40 AM)", "Rajkamal Chowk (8:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_amravati_4", operatorId = "op_svr", operatorName = "SVR Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Amravati",
        departureTime = "05:30 PM", arrivalTime = "05:00 AM", duration = "11h 30m",
        fareInr = 650, minFareInr = 650, maxFareInr = 950, typicalCapacity = "32 seats",
        routeId = "route_pune_amravati", boardingPoints = listOf("Wagholi (6:00 PM)"),
        droppingPoints = listOf("Amravati Bypass (5:00 AM)")
      )
    )

    // Pune -> Goa
    list.add(
      BusItem(
        id = "sch_pune_goa_1", operatorId = "op_intrcity", operatorName = "IntrCity SmartBus",
        busType = "AC Sleeper", origin = "Pune", destination = "Goa",
        departureTime = "06:00 PM", arrivalTime = "04:30 AM", duration = "10h 30m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1500, typicalCapacity = "20 - 40 seats",
        routeId = "route_pune_goa", boardingPoints = listOf("Swargate (6:00 PM)", "Katraj (6:30 PM)"),
        droppingPoints = listOf("Mapusa (4:00 AM)", "Panjim (4:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_goa_2", operatorId = "op_purple", operatorName = "Purple Bus",
        busType = "AC Sleeper", origin = "Pune", destination = "Goa",
        departureTime = "07:30 PM", arrivalTime = "06:00 AM", duration = "10h 30m",
        fareInr = 950, minFareInr = 950, maxFareInr = 1500, typicalCapacity = "36 seats",
        routeId = "route_pune_goa", boardingPoints = listOf("Swargate (7:30 PM)", "Chandani Chowk (8:00 PM)"),
        droppingPoints = listOf("Panjim (5:30 AM)", "Margao (6:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_goa_3", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Goa",
        departureTime = "08:00 PM", arrivalTime = "06:30 AM", duration = "10h 30m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1450, typicalCapacity = "36 seats",
        routeId = "route_pune_goa", boardingPoints = listOf("Katraj (8:20 PM)"),
        droppingPoints = listOf("Mapusa (6:00 AM)", "Panjim (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_goa_4", operatorId = "op_falcon", operatorName = "Falcon Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Goa",
        departureTime = "09:30 PM", arrivalTime = "08:00 AM", duration = "10h 30m",
        fareInr = 950, minFareInr = 950, maxFareInr = 1500, typicalCapacity = "32 seats",
        routeId = "route_pune_goa", boardingPoints = listOf("Wakad (9:00 PM)", "Swargate (9:30 PM)"),
        droppingPoints = listOf("Panjim (7:30 AM)", "Margao (8:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "b1", operatorId = "op_vrl", operatorName = "VRL Travels (private)",
        busType = "AC Sleeper", origin = "Pune", destination = "Goa",
        departureTime = "09:00 PM", arrivalTime = "07:30 AM", duration = "10h 30m",
        fareInr = 1250, minFareInr = 900, maxFareInr = 1500, typicalCapacity = "20 - 40 seats",
        routeId = "route_pune_goa", boardingPoints = listOf("Swargate (9:00 PM)", "Katraj (9:30 PM)"),
        droppingPoints = listOf("Mapusa (6:45 AM)", "Panjim (7:30 AM)"),
        occupiedSeats = mutableListOf("L1", "L3", "U2", "U5"),
        sourceStatus = "OPERATOR_MANAGED",
        verificationStatus = "OPERATOR_VERIFIED"
      )
    )

    // Pune -> Hyderabad
    list.add(
      BusItem(
        id = "sch_pune_hyderabad_1", operatorId = "op_intrcity", operatorName = "IntrCity SmartBus",
        busType = "AC Sleeper", origin = "Pune", destination = "Hyderabad",
        departureTime = "07:00 PM", arrivalTime = "05:30 AM", duration = "10h 30m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1500, typicalCapacity = "24 - 40 seats",
        routeId = "route_pune_hyderabad", boardingPoints = listOf("Swargate (7:00 PM)", "Hadapsar (7:30 PM)"),
        droppingPoints = listOf("Miyapur (5:00 AM)", "Ameerpet, Hyderabad (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_hyderabad_2", operatorId = "op_orange", operatorName = "Orange Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Hyderabad",
        departureTime = "08:30 PM", arrivalTime = "07:00 AM", duration = "10h 30m",
        fareInr = 950, minFareInr = 950, maxFareInr = 1500, typicalCapacity = "36 seats",
        routeId = "route_pune_hyderabad", boardingPoints = listOf("Kharadi Bypass (9:00 PM)"),
        droppingPoints = listOf("KPHB (6:30 AM)", "Lakdikapool, Hyderabad (7:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_hyderabad_3", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Hyderabad",
        departureTime = "09:30 PM", arrivalTime = "08:30 AM", duration = "11h 00m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1400, typicalCapacity = "36 seats",
        routeId = "route_pune_hyderabad", boardingPoints = listOf("Hadapsar (9:45 PM)"),
        droppingPoints = listOf("Kukatpally (8:00 AM)", "Secunderabad (8:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_hyderabad_4", operatorId = "op_srs", operatorName = "SRS Travels (private)",
        busType = "AC Sleeper", origin = "Pune", destination = "Hyderabad",
        departureTime = "08:00 PM", arrivalTime = "06:30 AM", duration = "10h 30m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1450, typicalCapacity = "36 seats",
        routeId = "route_pune_hyderabad", boardingPoints = listOf("Swargate (8:00 PM)"),
        droppingPoints = listOf("Gachibowli (6:00 AM)", "Mehdipatnam (6:30 AM)")
      )
    )

    // Pune -> Kolhapur
    list.add(
      BusItem(
        id = "sch_pune_kolhapur_1", operatorId = "op_rk", operatorName = "RK Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Kolhapur",
        departureTime = "06:30 AM", arrivalTime = "12:30 PM", duration = "6h 00m",
        fareInr = 400, minFareInr = 400, maxFareInr = 850, typicalCapacity = "30 - 42 seats",
        routeId = "route_pune_kolhapur", boardingPoints = listOf("Swargate (6:30 AM)", "Katraj (7:00 AM)"),
        droppingPoints = listOf("Kawala Naka, Kolhapur (12:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_kolhapur_2", operatorId = "op_vishal", operatorName = "Vishal Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Kolhapur",
        departureTime = "10:00 AM", arrivalTime = "04:30 PM", duration = "6h 30m",
        fareInr = 450, minFareInr = 450, maxFareInr = 900, typicalCapacity = "36 seats",
        routeId = "route_pune_kolhapur", boardingPoints = listOf("Katraj (10:15 AM)"),
        droppingPoints = listOf("Central Bus Stand, Kolhapur (4:30 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_kolhapur_3", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Kolhapur",
        departureTime = "06:00 PM", arrivalTime = "12:30 AM", duration = "6h 30m",
        fareInr = 500, minFareInr = 500, maxFareInr = 900, typicalCapacity = "36 seats",
        routeId = "route_pune_kolhapur", boardingPoints = listOf("Swargate (6:00 PM)"),
        droppingPoints = listOf("Tawade Hotel, Kolhapur (12:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_kolhapur_4", operatorId = "op_vrl", operatorName = "VRL Travels (private)",
        busType = "AC Sleeper", origin = "Pune", destination = "Kolhapur",
        departureTime = "09:30 PM", arrivalTime = "04:00 AM", duration = "6h 30m",
        fareInr = 550, minFareInr = 550, maxFareInr = 900, typicalCapacity = "36 seats",
        routeId = "route_pune_kolhapur", boardingPoints = listOf("Swargate (9:30 PM)", "Katraj (10:00 PM)"),
        droppingPoints = listOf("Kolhapur Bypass (4:00 AM)")
      )
    )

    // Pune -> Solapur
    list.add(
      BusItem(
        id = "sch_pune_solapur_1", operatorId = "op_balaji", operatorName = "Balaji Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Solapur",
        departureTime = "07:00 AM", arrivalTime = "11:30 AM", duration = "4h 30m",
        fareInr = 350, minFareInr = 350, maxFareInr = 650, typicalCapacity = "30 - 40 seats",
        routeId = "route_pune_solapur", boardingPoints = listOf("Hadapsar (7:00 AM)"),
        droppingPoints = listOf("Old Pune Naka, Solapur (11:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_solapur_2", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Solapur",
        departureTime = "12:00 PM", arrivalTime = "05:00 PM", duration = "5h 00m",
        fareInr = 450, minFareInr = 450, maxFareInr = 700, typicalCapacity = "36 seats",
        routeId = "route_pune_solapur", boardingPoints = listOf("Swargate (12:00 PM)"),
        droppingPoints = listOf("Solapur Bus Stand (5:00 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_solapur_3", operatorId = "op_sai", operatorName = "Sai Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Solapur",
        departureTime = "06:30 PM", arrivalTime = "11:00 PM", duration = "4h 30m",
        fareInr = 400, minFareInr = 400, maxFareInr = 700, typicalCapacity = "36 seats",
        routeId = "route_pune_solapur", boardingPoints = listOf("Hadapsar (6:45 PM)"),
        droppingPoints = listOf("Old Pune Naka, Solapur (11:00 PM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_solapur_4", operatorId = "op_vishal", operatorName = "Vishal Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Solapur",
        departureTime = "09:00 PM", arrivalTime = "01:30 AM", duration = "4h 30m",
        fareInr = 450, minFareInr = 450, maxFareInr = 700, typicalCapacity = "36 seats",
        routeId = "route_pune_solapur", boardingPoints = listOf("Swargate (9:00 PM)"),
        droppingPoints = listOf("Solapur Bypass (1:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "b5", operatorId = "op_svr", operatorName = "SVR Travels",
        busType = "Non-AC Seater", origin = "Pune", destination = "Solapur",
        departureTime = "08:00 AM", arrivalTime = "12:30 PM", duration = "4h 30m",
        fareInr = 350, minFareInr = 350, maxFareInr = 600, typicalCapacity = "40 seats",
        routeId = "route_pune_solapur", boardingPoints = listOf("Hadapsar (8:15 AM)"),
        droppingPoints = listOf("Solapur Central (12:30 PM)"),
        sourceStatus = "OPERATOR_MANAGED",
        verificationStatus = "OPERATOR_VERIFIED"
      )
    )

    // Pune -> Latur
    list.add(
      BusItem(
        id = "sch_pune_latur_1", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Latur",
        departureTime = "08:00 PM", arrivalTime = "02:30 AM", duration = "6h 30m",
        fareInr = 500, minFareInr = 500, maxFareInr = 1000, typicalCapacity = "30 - 40 seats",
        routeId = "route_pune_latur", boardingPoints = listOf("Swargate (8:00 PM)", "Hadapsar (8:30 PM)"),
        droppingPoints = listOf("Gandhi Chowk, Latur (2:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_latur_2", operatorId = "op_sai", operatorName = "Sai Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Latur",
        departureTime = "09:30 PM", arrivalTime = "04:00 AM", duration = "6h 30m",
        fareInr = 550, minFareInr = 550, maxFareInr = 1000, typicalCapacity = "36 seats",
        routeId = "route_pune_latur", boardingPoints = listOf("Hadapsar (9:45 PM)"),
        droppingPoints = listOf("Latur Bus Stand (4:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_latur_3", operatorId = "op_rk", operatorName = "RK Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Latur",
        departureTime = "10:30 PM", arrivalTime = "05:30 AM", duration = "7h 00m",
        fareInr = 550, minFareInr = 550, maxFareInr = 1000, typicalCapacity = "36 seats",
        routeId = "route_pune_latur", boardingPoints = listOf("Swargate (10:30 PM)"),
        droppingPoints = listOf("Shivaji Chowk, Latur (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_latur_4", operatorId = "op_balaji", operatorName = "Balaji Travels (private)",
        busType = "AC Sleeper", origin = "Pune", destination = "Latur",
        departureTime = "09:00 PM", arrivalTime = "03:30 AM", duration = "6h 30m",
        fareInr = 500, minFareInr = 500, maxFareInr = 950, typicalCapacity = "36 seats",
        routeId = "route_pune_latur", boardingPoints = listOf("Hadapsar (9:20 PM)"),
        droppingPoints = listOf("Latur Central Stand (3:30 AM)")
      )
    )

    // Pune -> Nanded
    list.add(
      BusItem(
        id = "sch_pune_nanded_1", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nanded",
        departureTime = "08:30 PM", arrivalTime = "05:00 AM", duration = "8h 30m",
        fareInr = 600, minFareInr = 600, maxFareInr = 1200, typicalCapacity = "30 - 40 seats",
        routeId = "route_pune_nanded", boardingPoints = listOf("Swargate (8:30 PM)", "Hadapsar (9:00 PM)"),
        droppingPoints = listOf("Workshop Corner, Nanded (5:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nanded_2", operatorId = "op_shatabdi", operatorName = "Shatabdi Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nanded",
        departureTime = "10:00 PM", arrivalTime = "06:30 AM", duration = "8h 30m",
        fareInr = 650, minFareInr = 650, maxFareInr = 1200, typicalCapacity = "36 seats",
        routeId = "route_pune_nanded", boardingPoints = listOf("Hadapsar (10:15 PM)"),
        droppingPoints = listOf("Gurudwara Gate, Nanded (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nanded_3", operatorId = "op_sai", operatorName = "Sai Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Nanded",
        departureTime = "09:00 PM", arrivalTime = "05:30 AM", duration = "8h 30m",
        fareInr = 600, minFareInr = 600, maxFareInr = 1150, typicalCapacity = "36 seats",
        routeId = "route_pune_nanded", boardingPoints = listOf("Kharadi (9:30 PM)"),
        droppingPoints = listOf("Nanded Railway Station (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_nanded_4", operatorId = "op_balaji", operatorName = "Balaji Travels (private)",
        busType = "AC Sleeper", origin = "Pune", destination = "Nanded",
        departureTime = "09:30 PM", arrivalTime = "06:00 AM", duration = "8h 30m",
        fareInr = 600, minFareInr = 600, maxFareInr = 1100, typicalCapacity = "36 seats",
        routeId = "route_pune_nanded", boardingPoints = listOf("Hadapsar (9:45 PM)"),
        droppingPoints = listOf("Workshop Corner (6:00 AM)")
      )
    )

    // Pune -> Ahmedabad
    list.add(
      BusItem(
        id = "sch_pune_ahmedabad_1", operatorId = "op_prasanna", operatorName = "Prasanna Purple",
        busType = "AC Sleeper", origin = "Pune", destination = "Ahmedabad",
        departureTime = "06:30 PM", arrivalTime = "05:00 AM", duration = "10h 30m",
        fareInr = 856, minFareInr = 856, maxFareInr = 1400, typicalCapacity = "24 - 40 seats",
        routeId = "route_pune_ahmedabad", boardingPoints = listOf("Swargate (6:30 PM)", "Wakad (7:15 PM)"),
        droppingPoints = listOf("Paldi, Ahmedabad (5:00 AM)", "Geeta Mandir (5:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_ahmedabad_2", operatorId = "op_intrcity", operatorName = "IntrCity SmartBus",
        busType = "AC Sleeper", origin = "Pune", destination = "Ahmedabad",
        departureTime = "08:00 PM", arrivalTime = "06:30 AM", duration = "10h 30m",
        fareInr = 950, minFareInr = 950, maxFareInr = 1400, typicalCapacity = "36 seats",
        routeId = "route_pune_ahmedabad", boardingPoints = listOf("Wakad (8:30 PM)"),
        droppingPoints = listOf("Iscon Cross Roads (6:00 AM)", "Paldi (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_ahmedabad_3", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Ahmedabad",
        departureTime = "09:30 PM", arrivalTime = "08:00 AM", duration = "10h 30m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1400, typicalCapacity = "36 seats",
        routeId = "route_pune_ahmedabad", boardingPoints = listOf("Shivajinagar (9:30 PM)"),
        droppingPoints = listOf("C.G. Road (7:45 AM)", "Paldi (8:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_ahmedabad_4", operatorId = "op_shrinath", operatorName = "Shrinath Travels (private)",
        busType = "AC Sleeper", origin = "Pune", destination = "Ahmedabad",
        departureTime = "07:15 PM", arrivalTime = "05:45 AM", duration = "10h 30m",
        fareInr = 856, minFareInr = 856, maxFareInr = 1350, typicalCapacity = "36 seats",
        routeId = "route_pune_ahmedabad", boardingPoints = listOf("Swargate (7:15 PM)", "Wakad (8:00 PM)"),
        droppingPoints = listOf("Shahi Baug, Ahmedabad (5:45 AM)")
      )
    )

    // Pune -> Indore
    list.add(
      BusItem(
        id = "sch_pune_indore_1", operatorId = "op_shatabdi", operatorName = "Shatabdi Travels",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Indore",
        departureTime = "05:30 PM", arrivalTime = "04:00 AM", duration = "10h 30m",
        fareInr = 700, minFareInr = 700, maxFareInr = 1200, typicalCapacity = "24 - 40 seats",
        routeId = "route_pune_indore", boardingPoints = listOf("Swargate (5:30 PM)", "Nashik Phata (6:15 PM)"),
        droppingPoints = listOf("Rajendra Nagar, Indore (4:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_indore_2", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Indore",
        departureTime = "08:00 PM", arrivalTime = "06:30 AM", duration = "10h 30m",
        fareInr = 800, minFareInr = 800, maxFareInr = 1200, typicalCapacity = "36 seats",
        routeId = "route_pune_indore", boardingPoints = listOf("Bhosari (8:30 PM)"),
        droppingPoints = listOf("Sarwate Bus Stand, Indore (6:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_indore_3", operatorId = "op_prasanna", operatorName = "Prasanna Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Indore",
        departureTime = "10:00 PM", arrivalTime = "08:30 AM", duration = "10h 30m",
        fareInr = 750, minFareInr = 750, maxFareInr = 1200, typicalCapacity = "36 seats",
        routeId = "route_pune_indore", boardingPoints = listOf("Shivajinagar (10:00 PM)"),
        droppingPoints = listOf("Vijay Nagar, Indore (8:30 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_indore_4", operatorId = "op_jagadamba", operatorName = "Jagadamba Travels (private)",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Indore",
        departureTime = "06:30 PM", arrivalTime = "05:00 AM", duration = "10h 30m",
        fareInr = 700, minFareInr = 700, maxFareInr = 1150, typicalCapacity = "36 seats",
        routeId = "route_pune_indore", boardingPoints = listOf("Swargate (6:30 PM)"),
        droppingPoints = listOf("Navlakha Square, Indore (5:00 AM)")
      )
    )

    // Pune -> Yavatmal
    list.add(
      BusItem(
        id = "sch_pune_yavatmal_1", operatorId = "op_prasanna", operatorName = "Prasanna Purple",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Yavatmal",
        departureTime = "06:30 PM", arrivalTime = "07:00 AM", duration = "12h 30m",
        fareInr = 849, minFareInr = 849, maxFareInr = 1300, typicalCapacity = "24 - 40 seats",
        routeId = "route_pune_yavatmal", boardingPoints = listOf("Swargate (6:30 PM)", "Hadapsar (7:00 PM)"),
        droppingPoints = listOf("Bus Stand, Yavatmal (7:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_yavatmal_2", operatorId = "op_kaveri", operatorName = "Kaveri Travels",
        busType = "AC Sleeper", origin = "Pune", destination = "Yavatmal",
        departureTime = "08:30 PM", arrivalTime = "09:00 AM", duration = "12h 30m",
        fareInr = 900, minFareInr = 900, maxFareInr = 1300, typicalCapacity = "36 seats",
        routeId = "route_pune_yavatmal", boardingPoints = listOf("Wagholi (9:00 PM)"),
        droppingPoints = listOf("Darwha Road, Yavatmal (9:00 AM)")
      )
    )
    list.add(
      BusItem(
        id = "sch_pune_yavatmal_3", operatorId = "op_mahalaxmi", operatorName = "Mahalaxmi Travels (private)",
        busType = "AC Seater / AC Sleeper", origin = "Pune", destination = "Yavatmal",
        departureTime = "07:30 PM", arrivalTime = "08:00 AM", duration = "12h 30m",
        fareInr = 850, minFareInr = 850, maxFareInr = 1250, typicalCapacity = "32 seats",
        routeId = "route_pune_yavatmal", boardingPoints = listOf("Hadapsar (8:00 PM)"),
        droppingPoints = listOf("Shivaji Chowk, Yavatmal (8:00 AM)")
      )
    )

    return list
  }
}
