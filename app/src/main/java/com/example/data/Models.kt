package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatCurrentChatTimestamp(date: Date = Date()): String {
  return try {
    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
    sdf.format(date)
  } catch (e: Exception) {
    "Just now"
  }
}

data class LocationCity(
  val id: String,
  val name: String,
  val state: String,
  val aliases: List<String> = emptyList(),
  val isActive: Boolean = true,
  val isStopPoint: Boolean = false
)

data class Route(
  val routeId: String,
  val originLocationId: String,
  val destinationLocationId: String,
  val originName: String,
  val destinationName: String,
  val routeStops: List<String> = emptyList(),
  val isActive: Boolean = true
)

data class ScheduledTrip(
  val tripId: String,
  val operatorId: String,
  val operatorName: String,
  val busId: String,
  val routeId: String,
  val originCity: String,
  val destinationCity: String,
  val journeyDate: String,
  val departureTime: String,
  val arrivalTime: String,
  val duration: String,
  val busCategory: String, // AC_SLEEPER, NON_AC_SLEEPER, AC_SEATER, NON_AC_SEATER
  val layoutType: String,
  val fareInr: Int,
  val publicationStatus: String = "PUBLISHED",
  val inventorySource: String = "OPERATOR_MANAGED",
  val rating: Float = 4.5f,
  val availableSeatsCount: Int = 20,
  val amenities: List<String> = listOf("AC", "Charging", "Water", "Live Tracking")
)

data class PickupDropPoint(
  val pointId: String,
  val tripId: String,
  val name: String,
  val addressLandmark: String,
  val scheduledTime: String,
  val sequenceOrder: Int,
  val isPickup: Boolean
)

data class SeatItem(
  val seatId: String,
  val label: String,
  val deck: String = "LOWER", // "LOWER", "UPPER", "SINGLE_DECK"
  val seatType: String = "SLEEPER", // "SLEEPER", "SEATER"
  val fareInr: Int = 1250,
  var status: String = "AVAILABLE", // "AVAILABLE", "OCCUPIED", "HELD", "BLOCKED"
  val positionRow: Int = 1,
  val positionCol: Int = 1,
  val isDoubleBerth: Boolean = false,
  val isWindow: Boolean = false,
  val section: String = "SINGLE" // "SINGLE", "DOUBLE", "REAR"
)

data class BusTemplate(
  val templateId: String,
  val name: String,
  val busCategory: String, // "SLEEPER", "SEATER", "HYBRID"
  val totalCapacity: Int, // 44 for Sleeper, 45 for Seater
  val seats: List<SeatItem>,
  val isApproved: Boolean = true,
  val isCustom: Boolean = false,
  val description: String = ""
)

data class SearchValidationResult(
  val isValid: Boolean,
  val errorMessage: String = ""
)

data class DestinationAttraction(
  val id: String,
  val name: String,
  val category: String, // Beach, Fort, Temple, Nature, Heritage, Viewpoint, Water Sports
  val description: String,
  val imageUrl: String,
  val locationLabel: String,
  val visitDuration: String = "1-2 hours",
  val entryFee: String = "Free",
  val openingHours: String = "Open 24 Hours / Daylight",
  val bestTime: String = "Early Morning or Sunset",
  val mapQuery: String = ""
)

data class DestinationItineraryStop(
  val time: String,
  val title: String,
  val description: String,
  val category: String = "Sightseeing",
  val duration: String = "1.5 hours",
  val travelTip: String = "",
  val isMeal: Boolean = false,
  val imageUrl: String = ""
)

data class DestinationDayPlan(
  val dayNumber: Int,
  val title: String,
  val theme: String = "Coastline & Exploration",
  val stops: List<DestinationItineraryStop> = emptyList(),
  val alternativeOptions: List<String> = emptyList(),
  val estimatedBudgetInr: Int = 1800
)

data class DestinationStayRecommendation(
  val name: String,
  val category: String,
  val location: String,
  val priceRange: String,
  val amenities: List<String> = listOf("WiFi", "AC", "Sea View", "Home Cooked Meals"),
  val imageUrl: String = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=500"
)

data class DestinationFoodItem(
  val name: String,
  val description: String,
  val isVeg: Boolean = false,
  val isSpecialty: Boolean = true,
  val recommendedPlaces: String = "Local coastal eateries & thali houses",
  val estimatedPrice: String = "₹150 - ₹350",
  val imageUrl: String = "https://images.unsplash.com/photo-1546069901-ba9599a7e63c?w=500"
)

data class DestinationTransportGuide(
  val byRoad: String,
  val byBus: String = "Regular MSRTC and private bus services available.",
  val byTrain: String = "Nearest railway station accessible via major rail links.",
  val byAir: String = "Nearest domestic/international airport well connected.",
  val byFerry: String = "",
  val localGettingAround: String = "Auto-rickshaws, rental two-wheelers, and local taxis are readily available."
)

data class Destination(
  val id: String,
  val name: String,
  val state: String,
  val tagline: String,
  val description: String,
  val bestTimeToVisit: String,
  val imageUrl: String,
  val attractions: List<String>,
  val sampleBudgetPerDay: Int,
  val category: String = "Beach", // Beach, Hills, Heritage, Nature, Adventure
  val duration: String = "3D/2N",
  val estimatedPrice: Int = 6000,
  val rating: Float = 4.8f,
  val district: String = "",
  val highlights: List<String> = emptyList(),
  val richAttractions: List<DestinationAttraction> = emptyList(),
  val dayItinerary: List<DestinationDayPlan> = emptyList(),
  val stayRecommendations: List<DestinationStayRecommendation> = emptyList(),
  val localFoodGuide: List<DestinationFoodItem> = emptyList(),
  val transportGuide: DestinationTransportGuide? = null,
  val safetyTips: List<String> = emptyList(),
  val travelTips: List<String> = emptyList(),
  val isCuratedGuide: Boolean = true,
  val lastVerifiedDate: String = "October 2026",
  var accessType: String = "FREE", // FREE, INDIVIDUAL_PURCHASE, SUBSCRIPTION, PREMIUM, ADMIN_ONLY
  var individualPriceInr: Int = 99,
  var isPublishedItinerary: Boolean = true,
  val latitude: Double? = null,
  val longitude: Double? = null
)

data class PrivateBusRoute(
  val id: String,
  val originCityId: String,
  val destinationCityId: String,
  val originName: String,
  val destinationName: String,
  val distanceKm: Int = 0,
  val estDuration: String = "",
  var isActive: Boolean = true,
  val lastUpdated: String = "31 Oct 2026"
)

data class BusItem(
  val id: String,
  val operatorId: String,
  val operatorName: String,
  val busType: String,
  val origin: String,
  val destination: String,
  val departureTime: String,
  val arrivalTime: String,
  val duration: String,
  val fareInr: Int,
  val rating: Float = 4.4f,
  var availableSeats: Int = 14,
  val templateId: String = if (busType.contains("Seater", ignoreCase = true)) "TEMPLATE_SEATER_45" else "TEMPLATE_SLEEPER_44",
  val sourceStatus: String = "OPERATOR_MANAGED", // LIVE, OPERATOR_MANAGED, CURATED, ASSISTED_ONLY
  val amenities: List<String> = listOf("AC", "Sleeper", "Charging", "Water"),
  val occupiedSeats: MutableList<String> = mutableListOf("L1", "L3", "U2", "U5"),
  val blockedSeats: MutableList<String> = mutableListOf(),
  val customSeatPrices: MutableMap<String, Int> = mutableMapOf(),
  val boardingPoints: List<String> = listOf("Main Bus Stand", "Highway Bypass"),
  val droppingPoints: List<String> = listOf("City Central Stand", "Railway Station"),
  val minFareInr: Int = fareInr,
  val maxFareInr: Int = fareInr,
  val typicalCapacity: String = "30 - 40 seats",
  val dataSource: String = "REFERENCE_SCHEDULE", // REFERENCE_SCHEDULE, OPERATOR_PORTAL, LIVE_API
  val verificationStatus: String = "OPERATOR_VERIFIED", // OPERATOR_VERIFIED, INDICATIVE, PENDING
  var isActive: Boolean = true,
  val lastUpdated: String = "31 Oct 2026",
  val bookingMode: String = "ASSISTED_BOOKING", // DIRECT_API, ASSISTED_BOOKING
  val isLiveConnected: Boolean = false,
  val liveAvailableSeats: Int? = null,
  val routeId: String = ""
) {
  val operator: String get() = operatorName
  val type: String get() = busType
  val price: String get() = if (minFareInr == maxFareInr) "₹$minFareInr" else "₹$minFareInr – ₹$maxFareInr"
  val indicativeFareText: String get() = if (minFareInr == maxFareInr) "₹$minFareInr" else "₹$minFareInr – ₹$maxFareInr"
}

data class RoomOption(
  val id: String,
  val name: String,
  val guests: String,
  val bedType: String,
  val pricePerNightInr: Int,
  val features: List<String> = emptyList(),
  val description: String = "Comfortable climate-controlled room with premium mattress, ensuite bathroom, and fiber WiFi.",
  val imageUrl: String = "https://images.unsplash.com/photo-1590490360182-c33d57733427?w=600",
  var availableCount: Int = 4,
  val mealPlan: String = "Room Only", // Room Only, Breakfast Included
  val isRefundable: Boolean = true,
  val propertyId: String = "",
  val adultCapacity: Int = 2,
  val childCapacity: Int = 1,
  val numBeds: Int = 1,
  val baseGuestsIncluded: Int = 2,
  val roomTypeCategory: String = "ROOM", // "ROOM" (unit) or "BED" (hostel dormitory bed)
  var isActive: Boolean = true,
  val photos: List<String> = listOf(imageUrl)
) {
  val maxGuests: String get() = guests
  val amenities: List<String> get() = features
}

data class PropertyService(
  val id: String,
  val propertyId: String = "",
  val title: String,
  val description: String,
  val imageUrl: String = "https://images.unsplash.com/photo-1544620347-c4fd4a3d5957?w=600",
  val priceInr: Int,
  val pricingUnit: String = "PER_PERSON", // PER_PERSON, PER_HOUR, PER_DAY, PER_STAY, PER_VEHICLE
  var isAvailable: Boolean = true
)

data class StayReview(
  val authorName: String,
  val rating: Float,
  val date: String,
  val comment: String
)

data class StayItem(
  val id: String,
  val operatorId: String,
  val name: String,
  val category: String, // Hotel, Resort, Homestay, Hostel, Villa, Guesthouse
  val location: String,
  val pricePerNightInr: Int,
  val rating: Float,
  val reviewsCount: Int = 1290,
  val imageUrl: String,
  val images: List<String> = listOf(
    imageUrl,
    "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800",
    "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?w=800",
    "https://images.unsplash.com/photo-1520250497591-112f2f40a3f4?w=800"
  ),
  val amenities: List<String>,
  val rooms: MutableList<RoomOption> = mutableListOf(),
  val services: MutableList<PropertyService> = mutableListOf(),
  val policies: String = "Free cancellation up to 48 hrs before check-in. Check-in 2:00 PM, Check-out 11:00 AM.",
  val sourceStatus: String = "OPERATOR_MANAGED", // LIVE, OPERATOR_MANAGED, CURATED, DEMO, ASSISTED_ONLY
  val fullAddress: String = "Calangute Beach Road, North Goa, 403516",
  val description: String = "Premier coastal property offering panoramic Arabian Sea views, serene garden courtyards, fast WiFi, and direct beach trail access.",
  val reviews: List<StayReview> = listOf(
    StayReview("Vikram Mehta", 5.0f, "2 days ago", "Incredible beachside location! The room was spotless, staff super helpful with scooter rentals."),
    StayReview("Sneha Rao", 4.5f, "1 week ago", "Loved the breakfast spread and peaceful sundeck. Very close to Calangute yet quiet at night."),
    StayReview("Karan Johar", 4.8f, "2 weeks ago", "Great high-speed WiFi for workation. The pool is well maintained. Will definitely book again.")
  ),
  var isApproved: Boolean = true,
  var publicationStatus: String = "PUBLISHED", // DRAFT, PENDING_APPROVAL, PUBLISHED, REJECTED, SUSPENDED, ARCHIVED
  val city: String = "Goa",
  val state: String = "Goa",
  val pinCode: String = "403516",
  val country: String = "India",
  val checkInTime: String = "2:00 PM",
  val checkOutTime: String = "11:00 AM",
  val contactPhone: String = "+91 98765 43210",
  val contactEmail: String = "stay@roamingiq.in",
  val starCategory: Int = 4,
  val smokingPolicy: String = "Non-smoking inside rooms",
  val childPolicy: String = "Children under 5 stay free",
  val petPolicy: String = "Pets allowed on request",
  val createdBy: String = "operator", // "admin" or "operator"
  var assignedOperatorId: String = operatorId
) {
  val type: String get() = category
  val price: String get() = "₹$pricePerNightInr"
}

data class PackageDeparture(
  val id: String = "dep_${System.currentTimeMillis()}",
  val departureDate: String,
  val availableSlots: Int = 15,
  val totalCapacity: Int = 20,
  val status: String = "AVAILABLE", // AVAILABLE, SOLD_OUT, CLOSED
  val bookingDeadline: String = "3 days before departure",
  val priceInr: Int? = null
)

data class ActivityItem(
  val id: String,
  val title: String,
  val category: String,
  val location: String,
  val duration: String,
  val priceInr: Int,
  val rating: Float = 4.5f,
  val difficulty: String,
  val imageUrl: String,
  val description: String,
  val highlights: List<String> = listOf("Professional instructor", "All safety gear included", "Underwater photography"),
  val discountedPriceInr: Int = (priceInr * 0.85).toInt(),
  val originalPriceInr: Int = (priceInr * 1.2).toInt(),
  val destination: String = if (location.contains(",")) location.split(",").last().trim() else location,
  val gallery: List<String> = listOf(imageUrl),
  val galleryUrls: List<String> = listOf(imageUrl),
  val inclusions: List<String> = listOf("Safety gear", "Certified instructor", "First aid kit"),
  val isGroupBooking: Boolean = true,
  val isStandalone: Boolean = true,
  val isPackageLinked: Boolean = false,
  val linkedPackageId: String? = null,
  val availabilityType: String = "ADMIN_MANAGED", // ADMIN_MANAGED or EXTERNALLY_VERIFIED
  val isExternallyVerified: Boolean = false,
  val availableSlots: Int = 15,
  val maxCapacity: Int = 15,
  val schedules: List<String> = listOf("09:00 AM", "02:00 PM"),
  val availableSchedules: List<String> = listOf("09:00 AM - 12:00 PM", "02:00 PM - 05:00 PM"),
  val durationHours: Int = 3,
  val status: String = "PUBLISHED"
)

enum class BudgetFeasibility {
  WITHIN_BUDGET,
  OVER_BUDGET,
  NEEDS_VERIFICATION
}

data class PackageLineItem(
  val id: String,
  val title: String,
  val category: String, // STAY, TRANSPORT, ACTIVITIES, MEALS, BUFFER, FEE
  val description: String = "",
  val quantity: Int = 1,
  val unitPriceInr: Int = 0,
  val totalPriceInr: Int = 0,
  val sourceStatus: String = "OPERATOR_MANAGED",
  val inventoryRefId: String? = null
)

data class TravelPackage(
  val id: String,
  val title: String,
  val destination: String,
  val durationDays: Int,
  val priceInr: Int,
  val category: String,
  val organizer: String,
  val imageUrl: String,
  val includesStay: Boolean = true,
  val includesTransport: Boolean = true,
  val maxGroupSize: Int = 20,
  val bookedCount: Int = 0,
  val isRoamingIQOrganized: Boolean = true,
  val itineraryDays: List<String> = listOf("Day 1: Arrival & North Goa", "Day 2: South Goa & Beaches", "Day 3: Panjim & Departure"),
  val inclusions: List<String> = listOf("3-star resort stay", "Daily breakfast & dinner", "Guided AC transport", "Watersports ticket"),
  val exclusions: List<String> = listOf("Flight/train tickets", "Personal expenses", "Camera fees"),
  val origin: String = "Pune",
  val startDate: String = "2026-11-28",
  val totalPriceInr: Int = priceInr,
  val travellersCount: Int = 2,
  val lineItems: List<PackageLineItem> = emptyList(),
  val inventorySource: String = "OPERATOR_MANAGED",
  val isCustomAiGenerated: Boolean = false,
  val budgetFeasibility: String = "WITHIN_BUDGET",
  val feasibilityNotes: String = "",
  // Enhanced package attributes
  val rating: Float = 4.8f,
  val description: String = "Curated scenic travel package with verified stays and experiences.",
  val discountedPriceInr: Int = (priceInr * 0.85).toInt(),
  val originalPriceInr: Int = (priceInr * 1.25).toInt(),
  val gallery: List<String> = listOf(imageUrl),
  val galleryUrls: List<String> = listOf(imageUrl),
  val highlights: List<String> = listOf("Curated stays", "Verified local experiences", "Round-the-clock coordinator support"),
  val terms: List<String> = listOf("Valid Government ID required", "Minimum age 18 for group trips"),
  val cancellationPolicy: String = "Free cancellation up to 7 days before departure. 50% refund up to 72 hours before departure.",
  val minGroupSize: Int = 1,
  val isFeatured: Boolean = false,
  val isTrending: Boolean = false,
  val isRecommended: Boolean = false,
  val isFavourite: Boolean = false,
  val status: String = "PUBLISHED", // PUBLISHED, DRAFT, ARCHIVED
  val bookingDeadlineDays: Int = 3,
  val departures: List<PackageDeparture> = listOf(PackageDeparture(departureDate = startDate, availableSlots = maxOf(1, maxGroupSize - bookedCount), totalCapacity = maxGroupSize)),
  val durationNights: Int = (durationDays - 1).coerceAtLeast(0),
  // Preserve the backend's structured day-by-day itinerary when editing package metadata.
  val itinerary: List<Map<String, Any>> = emptyList()
) {
  fun getPricing(travelers: Int = 1): PackagePricingBreakdown =
    calculatePackagePricing(priceInr, discountedPriceInr, originalPriceInr, travelers)
}

data class PackagePricingBreakdown(
  val originalPricePerPerson: Int,
  val discountPerPerson: Int,
  val netPricePerPerson: Int,
  val discountPercent: Int,
  val travelersCount: Int,
  val totalOriginalPrice: Int,
  val totalDiscount: Int,
  val totalPayablePrice: Int
)

fun calculatePackagePricing(
  priceInr: Int,
  discountedPriceInr: Int? = null,
  originalPriceInr: Int? = null,
  travelersCount: Int = 1
): PackagePricingBreakdown {
  val pax = maxOf(1, travelersCount)
  val netUnit = when {
    discountedPriceInr != null && discountedPriceInr > 0 -> discountedPriceInr
    else -> (priceInr * 0.85).toInt()
  }
  val resolvedOriginal = when {
    originalPriceInr != null && originalPriceInr > netUnit -> originalPriceInr
    priceInr > netUnit -> priceInr
    else -> (netUnit + 3000)
  }
  val discountUnit = (resolvedOriginal - netUnit).coerceAtLeast(0)
  val discountPercent = if (resolvedOriginal > 0) ((discountUnit.toDouble() / resolvedOriginal) * 100).toInt() else 0

  return PackagePricingBreakdown(
    originalPricePerPerson = resolvedOriginal,
    discountPerPerson = discountUnit,
    netPricePerPerson = netUnit,
    discountPercent = discountPercent,
    travelersCount = pax,
    totalOriginalPrice = resolvedOriginal * pax,
    totalDiscount = discountUnit * pax,
    totalPayablePrice = netUnit * pax
  )
}

data class PostCommentItem(
  val id: String = "comm_${System.currentTimeMillis()}",
  val authorName: String,
  val authorAvatar: String,
  val commentText: String,
  val timestamp: String = "Just now",
  val isVerifiedTraveller: Boolean = false
)

data class SocialPost(
  val id: String,
  val authorName: String,
  val authorHandle: String,
  val authorAvatar: String,
  val destinationTag: String,
  val caption: String,
  val imageUrl: String,
  val likesCount: Int,
  val commentsCount: Int,
  val timestamp: String,
  val isVerifiedTraveller: Boolean = false,
  val postType: String = "PHOTO", // PHOTO, CAROUSEL, VIDEO, STORY, EXPERIENCE, TEXT
  val mediaUrls: List<String> = listOf(imageUrl),
  val isVideo: Boolean = false,
  val packageTagId: String = "",
  val packageTagTitle: String = "",
  val hashtags: List<String> = emptyList(),
  val isLiked: Boolean = false,
  val isSaved: Boolean = false,
  val commentsList: List<PostCommentItem> = emptyList(),
  val authorId: String = ""
)

data class DirectChatMessage(
  val id: String = "msg_${System.currentTimeMillis()}",
  val senderId: String,
  val senderName: String,
  val receiverId: String,
  val messageText: String,
  val mediaUrl: String = "",
  val timestamp: String = "Just now",
  val isDelivered: Boolean = true,
  val isRead: Boolean = false,
  val isOutgoing: Boolean = true
)

data class DirectConversationItem(
  val id: String,
  val otherUserId: String,
  val otherUserName: String,
  val otherUserAvatar: String,
  val lastMessageText: String,
  val lastMessageTime: String,
  val unreadCount: Int = 0
)

data class ChatConnectionRequest(
  val requestId: String = "req_${System.currentTimeMillis()}",
  val senderId: String,
  val senderName: String,
  val senderAvatar: String = "",
  val receiverId: String,
  val receiverName: String,
  val receiverAvatar: String = "",
  val message: String = "Hey, let's connect and share travel itineraries!",
  var status: String = "PENDING", // PENDING, ACCEPTED, DECLINED
  val timestamp: String = "Just now"
)

data class DiscoverableTraveler(
  val userId: String,
  val name: String,
  val username: String,
  val avatar: String = "",
  val bio: String = "Passionate explorer",
  val travelStyle: String = "Solo & Adventure",
  val homeCity: String = "Pune, Maharashtra",
  val recentDestination: String = "Mahabaleshwar",
  val isVerified: Boolean = true,
  val tripsCount: Int = 4,
  val followersCount: Int = 120
)

data class RoamingWalletInfo(
  val userId: String,
  var balanceInr: Double = 2850.0,
  var rewardCoins: Int = 1450,
  var linkedUpiId: String = "akash@okhdfcbank",
  var memberTier: String = "Gold Nomad",
  var totalKmExplored: Int = 2450,
  var visitedPlaces: List<String> = listOf("Mahabaleshwar", "Alibaug", "Lonavala", "Ganpatipule", "Goa"),
  var completedTrips: Int = 5
)

data class WalletTransaction(
  val id: String = "txn_${System.currentTimeMillis()}",
  val title: String,
  val amountInr: Double,
  val isCredit: Boolean,
  val date: String = "28 Nov 2026",
  val description: String,
  val type: String = "CASHBACK"
)

data class TravelerBadge(
  val id: String,
  val title: String,
  val description: String,
  val iconEmoji: String,
  val isUnlocked: Boolean = true,
  val rewardCoins: Int = 100
)

data class GroupTripMemberItem(
  val userId: String,
  val userName: String,
  val userAvatar: String = "",
  val joinedDate: String = "Confirmed traveler",
  val role: String = "Confirmed Explorer",
  val isVerifiedTraveller: Boolean = true,
  val name: String = userName,
  val avatarUrl: String = userAvatar
)

data class GroupTripAnnouncementItem(
  val id: String,
  val title: String,
  val body: String,
  val timestamp: String,
  val authorName: String = "Trip Coordinator",
  val isPinned: Boolean = false,
  val content: String = body
)

data class GroupTripMessageItem(
  val id: String,
  val senderId: String,
  val senderName: String,
  val senderAvatar: String = "",
  val messageText: String,
  val mediaUrl: String = "",
  val timestamp: String = "Just now",
  val isMe: Boolean = false
)

data class GroupTripCommunity(
  val packageId: String,
  val tripTitle: String,
  val destination: String,
  val departureDate: String,
  val maxCapacity: Int,
  val confirmedCount: Int,
  val isAuthorizedMember: Boolean,
  val members: List<GroupTripMemberItem> = emptyList(),
  val announcements: List<GroupTripAnnouncementItem> = emptyList(),
  val messages: List<GroupTripMessageItem> = emptyList()
)

data class PackageProposalItem(
  val id: String = "item_${System.currentTimeMillis()}",
  val title: String,
  val category: String, // STAY, TRANSPORT, ACTIVITY, MEALS, MARGIN, FEE
  val costInr: Int
)

data class CustomPackageProposal(
  val proposalId: String,
  val requestId: String,
  val title: String,
  val destination: String,
  val durationDays: Int,
  val totalPriceInr: Int,
  val pricePerPersonInr: Int,
  val travellersCount: Int = 2,
  val inclusions: List<String> = listOf("Curated stay", "Local transport", "Guided tours"),
  val exclusions: List<String> = listOf("Flights/trains", "Personal expenses"),
  val itineraryDays: List<DestinationDayPlan> = emptyList(),
  val items: List<PackageProposalItem> = emptyList(),
  val accommodationSummary: String = "3-Star Resort / Premium Homestay",
  val transportSummary: String = "Private AC Cab Transfers",
  val activitiesSummary: String = "Guided sightseeing & water sports",
  val cancellationPolicy: String = "Free cancellation up to 72 hours before trip start date.",
  val documents: List<String> = emptyList(),
  var status: String = "SENT", // SENT, REVISED, ACCEPTED, REJECTED
  val sentAt: String = "Just now",
  val assignedConsultantName: String = "RoamingIQ Travel Specialist"
)

data class PackageBooking(
  val bookingId: String,
  val packageId: String,
  val packageTitle: String,
  val destination: String,
  val customerId: String = "user_01",
  val customerName: String = "Akash Wanve",
  val travelDate: String,
  val travellersCount: Int,
  val totalAmountInr: Int,
  val paymentMethod: String, // "RAZORPAY" or "DIRECT_UPI"
  val paymentStatus: String, // PENDING_PAYMENT, AWAITING_UPI_VERIFICATION, CONFIRMED, REJECTED, CANCELLED
  val bookingReference: String,
  val createdAt: String = "2026-11-01"
)

data class CustomTripRequest(
  val id: String,
  val requestNumber: String,
  val destination: String,
  val startDate: String,
  val isFlexibleDates: Boolean = false,
  val durationDays: Int,
  val travellersCount: Int = 2,
  val adultsCount: Int = 2,
  val childrenCount: Int = 0,
  val startingCity: String = "Pune",
  val budgetInr: Int = 6000,
  val isPerPersonBudget: Boolean = false,
  val preferredAccommodationType: String = "Resort", // Resort, Villa, Hotel, Hostel, Homestay
  val travelPreferences: List<String> = listOf("Beach", "Nightlife"),
  val activitiesInterests: List<String> = listOf("Water sports", "Sightseeing"),
  val transportRequired: String = "Private AC Cab", // Self Arranged, Private AC Cab, Volvo Bus, Train, Flight
  val notes: String = "",
  var status: String = "REQUESTED", // REQUESTED, UNDER_REVIEW, IN_PROGRESS, PROPOSAL_SENT, REVISION_REQUESTED, ACCEPTED, PAYMENT_PENDING, CONFIRMED, REJECTED, CANCELLED, COMPLETED
  val createdAt: String = "2026-11-01",
  val assignedConsultantName: String = "RoamingIQ Lead Consultant",
  var proposal: CustomPackageProposal? = null,
  val userId: String = ""
)

data class BookingRecord(
  val bookingId: String,
  val userId: String = "user_01",
  var itemTitle: String,
  val category: String, // BUS, STAY, ACTIVITY, PACKAGE
  var amountPaidInr: Int = 0,
  var status: String, // REQUESTED, PENDING_CONFIRMATION, CONFIRMED, REJECTED, CANCELLED, COMPLETED, REFUND_PENDING, REFUNDED
  var date: String = "2026-11-28",
  val referenceNumber: String = bookingId,
  val operatorId: String = "op_01",
  var datesSubtitle: String = "",
  var guestName: String = "Akash Wanve",
  val itemId: String = "",
  val subItemId: String = "", // e.g. roomId or seatNumber
  var quantity: Int = 1,
  var paymentMode: String = "Direct UPI",
  var adminNotes: String = "",
  var cancellationReason: String = "",
  var cancelledBy: String = "",
  var cancelledAt: String = "",
  var isInventoryRestored: Boolean = false
) {
  val id: String get() = bookingId
  val title: String get() = itemTitle
  val amount: String get() = "₹$amountPaidInr"

  constructor(
    id: String,
    title: String,
    category: String,
    datesSubtitle: String,
    status: String,
    amount: String,
    guestName: String = "Akash Wanve",
    operatorId: String = "op_01",
    itemId: String = "",
    subItemId: String = "",
    quantity: Int = 1
  ) : this(
    bookingId = id,
    userId = "user_01",
    itemTitle = title,
    category = category,
    amountPaidInr = amount.replace("₹", "").replace(",", "").trim().toIntOrNull() ?: 0,
    status = status,
    date = "2026-11-28",
    referenceNumber = id,
    operatorId = operatorId,
    datesSubtitle = datesSubtitle,
    guestName = guestName,
    itemId = itemId,
    subItemId = subItemId,
    quantity = quantity,
    paymentMode = "Direct UPI"
  )
}

data class OperatorProfile(
  val operatorId: String,
  val businessName: String,
  val category: String, // Individual, Hotel, Hostel, Resort, Villa, Homestay, Travel Operator, Other
  val contactName: String = "Operator Lead",
  val contactEmail: String = "operator@roamingiq.in",
  val mobileNumber: String = "+91 9876543210",
  val address: String = "Main Market Road",
  val city: String = "Goa",
  val state: String = "Goa",
  val pinCode: String = "403516",
  val country: String = "India",
  val gstin: String = "30AAAAA0000A1Z5",
  val website: String = "https://roamingiq.in",
  val documents: List<String> = listOf("business_license.pdf", "pan_card.pdf"),
  var status: String = "APPROVED", // PENDING_APPROVAL, APPROVED, REJECTED, SUSPENDED
  var adminReviewNote: String = "Verified by RoamingIQ compliance",
  var reviewedBy: String = "admin_01",
  var reviewedAt: String = "2026-11-20",
  var commissionPercentage: Int = 12
)

data class BookingEvent(
  val eventId: String,
  val bookingId: String,
  val fromStatus: String,
  val toStatus: String,
  val actorId: String,
  val actorRole: String, // CUSTOMER, OPERATOR, ADMIN, SYSTEM
  val timestamp: String,
  val note: String
)

data class PaymentProviderConfig(
  var googlePayEnabled: Boolean = true,
  var phonePeEnabled: Boolean = true,
  var paytmEnabled: Boolean = true,
  var bhimEnabled: Boolean = true,
  var qrUpiEnabled: Boolean = true,
  var razorpayEnabled: Boolean = false
)

data class PlatformSettings(
  var defaultCommissionRate: Int = 12,
  var supportedCities: List<String> = listOf("Goa", "Pune", "Mumbai", "Lonavala", "Gokarna", "Manali", "Jaipur"),
  var cancellationWindowHours: Int = 48,
  var serviceFeePercentage: Int = 0,
  var paymentProviders: PaymentProviderConfig = PaymentProviderConfig()
)

data class AuditLogEntry(
  val logId: String,
  val action: String,
  val actorId: String,
  val timestamp: String,
  val details: String
)

data class SettlementRecord(
  val settlementId: String,
  val period: String,
  val grossAmountInr: Int,
  val commissionInr: Int,
  val netPayableInr: Int,
  val status: String, // Paid, Pending
  val date: String
) {
  val id: String get() = settlementId
  val netPayable: String get() = "₹$netPayableInr"
}

data class CouponResult(
  val isValid: Boolean,
  val discountAmount: Int,
  val message: String
)

data class PaymentVerificationResult(
  val isVerified: Boolean,
  val transactionId: String,
  val gatewayStatus: String,
  val message: String
)



data class PackageCategory(
  val id: String,
  val name: String,
  val description: String,
  val imageUrl: String,
  val icon: String = "Explore",
  val displayOrder: Int = 0,
  var isActive: Boolean = true,
  var isPublished: Boolean = true,
  var isFeatured: Boolean = false,
  val timestamp: String = "2026-10-27"
)

data class PackageAttraction(
  val name: String,
  val description: String,
  val imageUrl: String,
  val location: String,
  val openingHours: String = "9:00 AM - 6:00 PM",
  val entryFeeInr: Int = 0
)

data class PackagePlace(
  val name: String,
  val description: String,
  val imageUrl: String,
  val location: String,
  val duration: String = "2 hours",
  val mapLink: String = ""
)

data class PackageRestaurant(
  val name: String,
  val cuisine: String,
  val description: String,
  val imageUrl: String,
  val priceRange: String = "₹₹",
  val address: String = ""
)

data class PackageActivity(
  val title: String,
  val description: String,
  val imageUrl: String,
  val duration: String = "3 hours",
  val priceEstimateInr: Int = 1500,
  val isIncluded: Boolean = true
)

data class PackageNightlife(
  val name: String,
  val type: String, // Club, Live Music, Night Market, Sunset Point
  val description: String,
  val imageUrl: String,
  val ageRestriction: String = "21+",
  val indicativePriceInr: Int = 2000
)

data class ItineraryItem(
  val dayNumber: Int,
  val startTime: String,
  val endTime: String,
  val title: String,
  val description: String,
  val location: String,
  val imageUrl: String,
  val duration: String,
  val estimatedCostInr: Int = 0,
  val isIncluded: Boolean = true
)

data class PackageInvoice(
  val invoiceNumber: String,
  val bookingId: String,
  val customerName: String,
  val packageName: String,
  val dateIssued: String,
  val basePriceInr: Int,
  val taxAmountInr: Int,
  val feeAmountInr: Int,
  val totalPaidInr: Int,
  val paymentStatus: String,
  val businessName: String = "RoamingIQ Hospitality Services Ltd",
  val businessAddress: String = "Plot 42, Beach Promenade, Panjim, Goa 403001"
)

data class SupportMessage(
  val messageId: String,
  val senderName: String,
  val text: String,
  val timestamp: String,
  val isAdmin: Boolean = false,
  val isPrivateNote: Boolean = false,
  val senderRole: String = if (isAdmin) "ADMIN" else "CUSTOMER",
  val proposalAttachment: CustomPackageProposal? = null,
  val isProposalAction: Boolean = false
)

data class SupportConversation(
  val conversationId: String,
  val userId: String,
  val packageId: String = "",
  val bookingId: String = "",
  val subject: String,
  var status: String = "OPEN", // OPEN, WAITING_FOR_ADMIN, WAITING_FOR_CUSTOMER, IN_PROGRESS, RESOLVED, CLOSED
  var unreadCountCustomer: Int = 0,
  var unreadCountAdmin: Int = 0,
  var internalAdminNote: String = "",
  val messages: MutableList<SupportMessage> = mutableListOf(),
  val customerName: String = "",
  val customerEmail: String = "",
  var messageCount: Int = messages.size
)

data class AppBranding(
  var id: String = "default_branding",
  var brandName: String = "RoamingIQ",
  var tagline: String = "Travel Smarter. Explore More.",
  var supportingTagline: String = "One App. Every Journey.",
  var mainLogoUrl: String = "",
  var darkLogoUrl: String = "",
  var lightLogoUrl: String = "",
  var splashLogoUrl: String = "",
  var splashBackgroundUrl: String = "",
  var loginLogoUrl: String = "",
  var loginBackgroundUrl: String = "",
  var contactEmail: String = "support@roamingiq.in",
  var contactPhone: String = "+91 98765 43210",
  var supportHours: String = "24/7 Priority Support",
  var primaryColorHex: String = "#F28C28", // RoamingIQ Orange
  var secondaryColorHex: String = "#153F3A", // Deep Teal
  var backgroundColorHex: String = "#172B3A", // Deep Navy
  var cardColorHex: String = "#1E3547", // Card Surface
  var headingText: String = "Welcome Back!",
  var welcomeMessage: String = "Plan • Book • Travel • Share",
  var loginButtonText: String = "Login",
  var showSignup: Boolean = true,
  var enableSplashBackground: Boolean = false,
  var splashBackgroundFitMode: String = "Cover",
  var enableLoginBackground: Boolean = false,
  var loginBackgroundFitMode: String = "Cover",
  var homeBannerFitMode: String = "Cover",
  var destinationCardFitMode: String = "Cover",
  var itineraryCoverFitMode: String = "Cover",
  var packageCardFitMode: String = "Cover",
  var profileCoverFitMode: String = "Cover",
  var published: Boolean = true,
  var brandingVersion: Int = 6,
  var updatedAt: String = "2026-11-06",
  var updatedBy: String = "admin"
)

data class SeatHold(
  val holdId: String,
  val tripId: String,
  val busId: String,
  val seatId: String,
  val userId: String,
  val expiryTimestamp: Long,
  val status: String = "ACTIVE"
)

data class HomeContentConfig(
  var heroTitle: String = "Discover India's Hidden Gems",
  var heroSubtitle: String = "Curated coastal stays, mountain hostels, and verified intercity buses",
  var heroBannerUrl: String = "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=1200",
  var ctaText: String = "Explore Packages",
  var searchPromoBannerUrl: String = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=800",
  var seasonalOfferTitle: String = "Summer Escape 2026",
  var seasonalOfferSubtitle: String = "Flat 20% OFF on Beach Villas in Goa & Gokarna with code SUMMER20",
  var announcementText: String = "Instant bus seat booking & verified hostel dorms now live across 15+ cities!"
)

data class DestinationKnowledge(
  val id: String,
  val name: String,
  val state: String,
  val country: String = "India",
  val overview: String,
  val historyCulture: String,
  val topAttractions: List<String>,
  val famousFoods: List<String>,
  val popularStayAreas: List<String>,
  val bestSeasons: String,
  val weatherNotes: String,
  val localExperiences: List<String>,
  val transportAccess: String,
  val safetyTips: List<String>,
  val sourceUrl: String,
  val licenseAttribution: String,
  val verifiedDate: String = "2026-10-28",
  val recommendedDurationDays: Int = 3,
  val expiryDate: String? = null,
  var reviewStatus: String = "VERIFIED", // VERIFIED, UNDER_REVIEW, DRAFT
  var isPublished: Boolean = true
)

data class TravelPreferences(
  val origin: String = "Pune",
  val destination: String = "Goa",
  val startDate: String = "2026-11-28",
  val durationDays: Int = 3,
  val budgetInr: Int = 7500,
  val travellersCount: Int = 2,
  val groupType: String = "Friends", // Solo, Couple, Family, Friends
  val interests: List<String> = listOf("Beach", "Nightlife", "Relaxation"),
  val accommodationType: String = "Resort", // Hostel, Hotel, Resort, Villa
  val activityIntensity: String = "Moderate", // Relaxed, Moderate, Packed
  val isTotalBudget: Boolean = false, // true if budgetInr is total group budget, false if per person
  val mandatoryAttractions: List<String> = emptyList(),
  val transportType: String = "Bus", // Bus, Train, Flight, Cab
  val roomsCount: Int? = null // Optional explicit room override
)

data class ItineraryActivity(
  val timeSlot: String,
  val title: String,
  val description: String,
  val location: String,
  val duration: String,
  val estimatedCostInr: Int,
  val category: String, // Sightseeing, Food, Adventure, Heritage, Transit, Rest
  val mapLink: String = "",
  val inventoryBookingRef: String? = null
)

data class ItineraryDayPlan(
  val dayNumber: Int,
  val dateLabel: String,
  val title: String,
  val areaCluster: String,
  val activities: List<ItineraryActivity>,
  val suggestedMeals: List<String>,
  val estimatedDayCostInr: Int
)

data class BudgetBreakdown(
  val stayCostInr: Int,
  val transportCostInr: Int,
  val activitiesCostInr: Int,
  val mealsCostInr: Int,
  val emergencyBufferInr: Int,
  val totalEstimatedCostInr: Int,
  val userBudgetInr: Int,
  val isOverBudget: Boolean,
  val budgetStatusMessage: String,
  val costSavingTips: List<String> = emptyList(),
  val lineItems: List<PackageLineItem> = emptyList(),
  val feasibility: BudgetFeasibility = if (isOverBudget) BudgetFeasibility.OVER_BUDGET else BudgetFeasibility.WITHIN_BUDGET,
  val deficitInr: Int = if (isOverBudget) maxOf(0, totalEstimatedCostInr - userBudgetInr) else 0,
  val surplusInr: Int = if (!isOverBudget) maxOf(0, userBudgetInr - totalEstimatedCostInr) else 0
)

data class TravelPlan(
  val id: String,
  val title: String,
  val destination: String,
  val origin: String,
  val durationDays: Int,
  val travellersCount: Int,
  val preferences: TravelPreferences,
  val overview: String,
  val dayPlans: List<ItineraryDayPlan>,
  val budgetBreakdown: BudgetBreakdown,
  val matchedBuses: List<BusItem> = emptyList(),
  val matchedStays: List<StayItem> = emptyList(),
  val matchedActivities: List<ActivityItem> = emptyList(),
  val matchedPackages: List<TravelPackage> = emptyList(),
  val safetyAdvice: List<String> = emptyList(),
  val mapRouteSummary: String = "",
  val mapLink: String = "",
  val sourceAttribution: String = "OpenStreetMap contributors & RoamingIQ Verified Knowledge",
  var isSaved: Boolean = false,
  val generatedAt: String = "2026-10-28",
  val providerNote: String = "Generated via RoamingIQ Hybrid Intelligence Engine (Verified Inventory + Open Knowledge)",
  val derivedPackage: TravelPackage? = null,
  val mandatoryAttractionsIncluded: List<String> = emptyList()
)

data class ResearchCitation(
  val title: String,
  val url: String,
  val sourceType: String = "official_tourism", // official_tourism, unesco_official, web, local_knowledge
  val verifiedAt: String? = null
)

data class AiChatMessage(
  val messageId: String,
  val sender: String, // "USER", "ASSISTANT", "SYSTEM"
  val text: String,
  val timestamp: String = formatCurrentChatTimestamp(),
  val suggestedPrompts: List<String> = emptyList(),
  val missingDetails: List<String> = emptyList(),
  val generatedPlan: TravelPlan? = null,
  val citations: List<ResearchCitation> = emptyList(),
  val responseMode: String = "local_knowledge_only", // gemini_grounded, local_knowledge_only, local_fallback, not_configured
  val isThinking: Boolean = false,
  val isError: Boolean = false,
  val canRetry: Boolean = false
)

data class AiEngineSettings(
  var backendUrl: String = "",
  var activeProvider: String = "HYBRID_LOCAL", // "HYBRID_LOCAL", "FASTAPI_BACKEND", "GEMINI_AI"
  var isGeminiKeyConfigured: Boolean = false,
  var isOfflineMode: Boolean = false,
  var rateLimitPerMinute: Int = 20,
  var requestCountThisSession: Int = 0,
  var promptTemplateVersion: String = "v2.4-travel-domain",
  var cachedItinerariesCount: Int = 6,
  var moderationStrictness: String = "STANDARD"
)

data class CommunityMessage(
  val messageId: String,
  val senderName: String,
  val text: String,
  val timestamp: String,
  val isMe: Boolean = false
)

data class CommunityConversation(
  val conversationId: String,
  val title: String,
  val lastMessage: String,
  val timestamp: String,
  val isGroup: Boolean = false,
  val unreadCount: Int = 0,
  val messages: MutableList<CommunityMessage> = mutableListOf()
)

data class CommunityAnnouncement(
  val announcementId: String,
  val title: String,
  val content: String,
  val author: String,
  val timestamp: String
)

data class UpiAccountConfig(
  val id: String,
  val upiId: String,
  val payeeName: String,
  val qrCodeUrl: String,
  var isActive: Boolean = true,
  var isDefault: Boolean = false,
  val paymentInstructions: String = "Tap 'Pay with Google Pay' to pay directly to RoamingIQ (roamingiq@ptyes). Payment status remains pending until verified.",
  val validityMinutes: Int = 30,
  val bankName: String = "Paytm Payments / Yes Bank UPI",
  val accountType: String = "CURRENT",
  val createdAt: String = "2026-11-01"
)

data class DirectUpiTransaction(
  val transactionId: String,
  val bookingId: String,
  val customerId: String = "user_01",
  val customerName: String = "RoamingIQ Traveler",
  val upiAccountId: String,
  val upiIdUsed: String,
  val payeeName: String,
  val amountInr: Int,
  val referenceNumber: String,
  val userSubmittedUtr: String = "",
  var status: String = "AWAITING_VERIFICATION", // AWAITING_VERIFICATION, VERIFIED, REJECTED, EXPIRED, UNMATCHED
  val createdAt: String = "2026-11-01 10:00 AM",
  var verifiedAt: String? = null,
  var verifiedBy: String? = null,
  var rejectionReason: String? = null,
  var matchedBankTransactionId: String? = null,
  var adminNotes: String? = null,
  val transactionRef: String = referenceNumber,
  val verificationStatus: String = "INITIATED", // INITIATED, PENDING_VERIFICATION, SUCCESS, FAILED, CANCELLED, MANUAL_REVIEW, EXPIRED
  val paymentApp: String = "GOOGLE_PAY",
  val paymentAppPackage: String = "com.google.android.apps.nbu.paisa.user",
  val upiTxnId: String = "",
  val gpayResponseStatus: String = "",
  val gpayApprovalRefNo: String = "",
  val failureReason: String = "",
  val reconciliationEvidence: String = "",
  val itemTitle: String = "",
  val category: String = "",
  val bookingStatus: String = "",
  val invoiceNumber: String? = null,
  val verificationAutomated: Boolean = false,
  val upiIntentUri: String = ""
)

data class PaymentAuditLogEntry(
  val id: String,
  val paymentId: String,
  val bookingId: String,
  val actorId: String,
  val actorRole: String,
  val eventType: String,
  val previousStatus: String,
  val newStatus: String,
  val detailsJson: String,
  val createdAt: Double
)

data class BankIncomingTransaction(
  val id: String,
  val utrNumber: String,
  val creditedAmountInr: Int,
  val receivingUpiId: String,
  val senderUpiId: String = "",
  val transactionTimestamp: String,
  var status: String = "UNMATCHED", // UNMATCHED, MATCHED_AND_RECONCILED, DUPLICATE_FLAGGED
  var matchedUpiTxnId: String? = null,
  var matchedBookingId: String? = null
)

data class FinancialLedgerEntry(
  val id: String,
  val bookingId: String,
  val paymentMethod: String, // "RAZORPAY" or "DIRECT_UPI"
  val amountInr: Int,
  val transactionType: String, // "CREDIT", "DEBIT", "REFUND", "COMMISSION"
  val referenceId: String,
  val description: String,
  val actorId: String,
  val timestamp: String
)

data class RazorPayConfigStatus(
  val keyId: String,
  val isConfigured: Boolean,
  val isSandbox: Boolean = true,
  val statusMessage: String
)

data class MembershipPlan(
  val id: String,
  var name: String,
  var priceInr: Int,
  var durationMonths: Int,
  var tripCredits: Int,
  var hasFullLibraryAccess: Boolean,
  var hasLifetimeLibraryEntitlement: Boolean = false,
  var prioritySupport: Boolean = false,
  var description: String,
  var features: List<String>,
  var isActive: Boolean = true,
  var badge: String = "",
  var isLifetime: Boolean = false,
  var allowsCreditAccumulation: Boolean = false
) {
  val billingCycle: String get() = if (isLifetime || durationMonths == 0) "One-Time Payment" else if (durationMonths == 1) "Monthly" else "$durationMonths Months"
}

data class CustomerMembership(
  val id: String,
  val userId: String,
  var planId: String,
  var planName: String,
  var status: String = "ACTIVE", // ACTIVE, EXPIRED, PAYMENT_PENDING, CANCELLED, LIFETIME_LIBRARY_ACCESS
  val startDate: String,
  var expiryDate: String,
  var amountPaidInr: Int,
  val paymentMethod: String, // RAZORPAY, DIRECT_UPI
  var tripCreditsAllocated: Int = 0,
  var hasLifetimeLibraryEntitlement: Boolean = false,
  val paymentReference: String,
  val createdAt: String = "2026-11-01",
  var lastCreditRefreshDate: String = "2026-11-01",
  var isLifetime: Boolean = false
)

data class ItineraryAccessEntitlement(
  val id: String,
  val userId: String,
  val itineraryId: String,
  val accessType: String, // FREE, INDIVIDUAL_PURCHASE, SUBSCRIPTION, LIFETIME_ANNUAL, ADMIN_PREVIEW
  val grantedAt: String,
  var isActive: Boolean = true,
  val notes: String = ""
)

data class ItineraryPurchase(
  val purchaseId: String,
  val userId: String,
  val itineraryId: String,
  val itineraryTitle: String,
  val amountPaidInr: Int = 99,
  val paymentMethod: String, // RAZORPAY, DIRECT_UPI
  var paymentStatus: String, // PAID, AWAITING_VERIFICATION, FAILED, REFUNDED
  val purchasedAt: String,
  val referenceNumber: String
)

data class TripCreditWallet(
  val userId: String,
  var totalCreditsGranted: Int = 0,
  var usedCredits: Int = 0,
  var lastUpdated: String = "2026-11-01"
) {
  val availableCredits: Int get() = maxOf(0, totalCreditsGranted - usedCredits)
}

data class TripCreditTransaction(
  val transactionId: String,
  val userId: String,
  val creditsChange: Int, // e.g. +3, -1, +5
  val actionType: String, // MEMBERSHIP_GRANT, CUSTOM_TRIP_DEDUCTION, ADMIN_ADJUSTMENT, TRIP_CANCELLED_REFUND
  val relatedRefId: String,
  val reason: String,
  val actorId: String,
  val timestamp: String = "Just now"
)

data class MembershipPayment(
  val paymentId: String,
  val userId: String,
  val planId: String,
  val amountInr: Int,
  val paymentMethod: String, // RAZORPAY, DIRECT_UPI
  var status: String, // SUCCESS, PENDING_VERIFICATION, FAILED, REFUNDED
  val gatewayRefId: String,
  val timestamp: String = "Just now"
)

data class MembershipInvoice(
  val invoiceNumber: String,
  val membershipId: String,
  val userId: String,
  val customerName: String,
  val planName: String,
  val dateIssued: String,
  val amountInr: Int,
  val taxInr: Int,
  val status: String, // PAID, AWAITING_VERIFICATION
  val businessName: String = "RoamingIQ Hospitality Services Ltd"
)

data class MembershipAuditLog(
  val logId: String,
  val action: String,
  val actorId: String,
  val actorRole: String,
  val details: String,
  val timestamp: String = "Just now"
)

data class ItineraryAccessResult(
  val hasAccess: Boolean,
  val reason: String, // FREE_ACCESS, PURCHASED, ACTIVE_SUBSCRIPTION, LIFETIME_LIBRARY_ACCESS, ADMIN_PREVIEW, PAYMENT_REQUIRED
  val priceInr: Int = 99,
  val message: String = ""
)

data class PackageReview(
  val reviewId: String = "",
  val packageId: String = "",
  val userId: String = "",
  val userName: String = "Traveler",
  val rating: Float = 5.0f,
  val comment: String = "",
  val timestamp: Long = System.currentTimeMillis()
)





