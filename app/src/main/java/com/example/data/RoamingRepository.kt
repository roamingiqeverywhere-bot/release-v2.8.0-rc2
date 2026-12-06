package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.util.Log
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

object RoamingRepository {
  private val scope = CoroutineScope(Dispatchers.IO)
  var backendAuthToken: String? = null

  init {
    BackendClient.authTokenProvider = { authBearerOrNull() }
    FirestoreRepository.activeEnvironmentProvider = { activeEnvironment }
  }

  private val _activeEnvironmentFlow = MutableStateFlow(AppEnvironment.resolveDefaultEnvironment())
  val activeEnvironmentFlow: StateFlow<AppEnvironment> = _activeEnvironmentFlow.asStateFlow()
  val activeEnvironment: AppEnvironment
    get() = _activeEnvironmentFlow.value

  val isDemoMode: Boolean
    get() = activeEnvironment == AppEnvironment.DEMO

  val isPreviewMode: Boolean
    get() = activeEnvironment == AppEnvironment.PREVIEW

  // Standard 44-Berth Sleeper Template (Target Capacity: EXACTLY 44)
  val templateSleeper44 = createStandardSleeperTemplate44()

  // Standard 45-Seat Seater Template (Target Capacity: EXACTLY 45)
  val templateSeater45 = createStandardSeaterTemplate45()

  val standardTemplates = mutableListOf(templateSleeper44, templateSeater45)

  private fun createStandardSleeperTemplate44(): BusTemplate {
    val seatsList = mutableListOf<SeatItem>()

    // Single Sleeper Side (Left) - 8 Rows (8 Lower + 8 Upper = 16 berths)
    for (row in 1..8) {
      seatsList.add(SeatItem(seatId = "L$row", label = "L$row", deck = "LOWER", seatType = "SLEEPER", fareInr = 1350, positionRow = row, positionCol = 1, isDoubleBerth = false, isWindow = true, section = "SINGLE"))
      seatsList.add(SeatItem(seatId = "U$row", label = "U$row", deck = "UPPER", seatType = "SLEEPER", fareInr = 1250, positionRow = row, positionCol = 1, isDoubleBerth = false, isWindow = true, section = "SINGLE"))
    }

    // Double Sleeper Side (Right) - 7 Rows (14 Lower + 14 Upper = 28 berths)
    for (row in 1..7) {
      seatsList.add(SeatItem(seatId = "L${row}A", label = "L${row}A", deck = "LOWER", seatType = "SLEEPER", fareInr = 1250, positionRow = row, positionCol = 2, isDoubleBerth = true, isWindow = false, section = "DOUBLE"))
      seatsList.add(SeatItem(seatId = "L${row}B", label = "L${row}B", deck = "LOWER", seatType = "SLEEPER", fareInr = 1250, positionRow = row, positionCol = 3, isDoubleBerth = true, isWindow = true, section = "DOUBLE"))

      seatsList.add(SeatItem(seatId = "U${row}A", label = "U${row}A", deck = "UPPER", seatType = "SLEEPER", fareInr = 1150, positionRow = row, positionCol = 2, isDoubleBerth = true, isWindow = false, section = "DOUBLE"))
      seatsList.add(SeatItem(seatId = "U${row}B", label = "U${row}B", deck = "UPPER", seatType = "SLEEPER", fareInr = 1150, positionRow = row, positionCol = 3, isDoubleBerth = true, isWindow = true, section = "DOUBLE"))
    }

    return BusTemplate(
      templateId = "TEMPLATE_SLEEPER_44",
      name = "Standard 44-Berth AC/Non-AC Sleeper",
      busCategory = "SLEEPER",
      totalCapacity = 44,
      seats = seatsList,
      isApproved = true,
      description = "8 Single Rows (16 berths) + 7 Double Rows (28 berths) = 44 unique passenger berths (22 Lower / 22 Upper)."
    )
  }

  private fun createStandardSeaterTemplate45(): BusTemplate {
    val seatsList = mutableListOf<SeatItem>()
    var count = 1

    // 2x2 Pushback Seater - Rows 1 to 10 (4 seats x 10 = 40 seats)
    for (row in 1..10) {
      val sid1 = String.format("S%02d", count++)
      val sid2 = String.format("S%02d", count++)
      val sid3 = String.format("S%02d", count++)
      val sid4 = String.format("S%02d", count++)

      seatsList.add(SeatItem(seatId = sid1, label = "${row}W", deck = "SINGLE_DECK", seatType = "SEATER", fareInr = 950, positionRow = row, positionCol = 1, isWindow = true, section = "SEATER_LEFT"))
      seatsList.add(SeatItem(seatId = sid2, label = "${row}A", deck = "SINGLE_DECK", seatType = "SEATER", fareInr = 950, positionRow = row, positionCol = 2, isWindow = false, section = "SEATER_LEFT"))
      seatsList.add(SeatItem(seatId = sid3, label = "${row}B", deck = "SINGLE_DECK", seatType = "SEATER", fareInr = 950, positionRow = row, positionCol = 3, isWindow = false, section = "SEATER_RIGHT"))
      seatsList.add(SeatItem(seatId = sid4, label = "${row}C", deck = "SINGLE_DECK", seatType = "SEATER", fareInr = 950, positionRow = row, positionCol = 4, isWindow = true, section = "SEATER_RIGHT"))
    }

    // Rear Back Row - Row 11 (5 seats across back)
    val rearLabels = listOf("11A", "11B", "11C", "11D", "11E")
    for (col in 1..5) {
      val sid = String.format("S%02d", count++)
      seatsList.add(SeatItem(seatId = sid, label = rearLabels[col - 1], deck = "SINGLE_DECK", seatType = "SEATER", fareInr = 850, positionRow = 11, positionCol = col, isWindow = (col == 1 || col == 5), section = "REAR"))
    }

    return BusTemplate(
      templateId = "TEMPLATE_SEATER_45",
      name = "Standard 45-Seat Pushback Seater",
      busCategory = "SEATER",
      totalCapacity = 45,
      seats = seatsList,
      isApproved = true,
      description = "10 Rows of 2x2 Pushback Seats (40 seats) + 1 Rear Row (5 seats) = 45 unique passenger seats."
    )
  }

  fun getBusTemplate(templateId: String): BusTemplate {
    return standardTemplates.find { it.templateId == templateId } ?: templateSleeper44
  }

  fun getSeatLayoutForBus(busId: String): List<SeatItem> {
    cleanExpiredHolds()
    val bus = buses.find { it.id == busId } ?: return templateSleeper44.seats
    val template = getBusTemplate(bus.templateId)

    val currentTime = System.currentTimeMillis()
    val activeHolds = seatHolds.filter { it.busId == busId && it.expiryTimestamp >= currentTime && it.status == "ACTIVE" }.map { it.seatId }.toSet()

    return template.seats.map { seat ->
      val customPrice = bus.customSeatPrices[seat.seatId] ?: bus.fareInr
      val computedStatus = when {
        bus.occupiedSeats.contains(seat.seatId) -> "OCCUPIED"
        bus.blockedSeats.contains(seat.seatId) -> "BLOCKED"
        activeHolds.contains(seat.seatId) -> "HELD"
        else -> "AVAILABLE"
      }
      seat.copy(fareInr = customPrice, status = computedStatus)
    }
  }

  fun canModifyBusLayout(busId: String): Pair<Boolean, String> {
    val activeBookings = bookings.filter { (it.itemId == busId || it.subItemId.isNotEmpty()) && it.status in listOf("CONFIRMED", "PENDING_CONFIRMATION", "REQUESTED") }
    if (activeBookings.isNotEmpty()) {
      return Pair(false, "Cannot modify physical layout: Bus has ${activeBookings.size} active booking(s).")
    }
    return Pair(true, "Layout can be safely modified.")
  }

  fun setSeatPrice(busId: String, seatId: String, newPrice: Int): Boolean {
    val bus = buses.find { it.id == busId } ?: return false
    bus.customSeatPrices[seatId] = maxOf(100, newPrice)
    return true
  }

  fun toggleSeatBlocked(busId: String, seatId: String): Boolean {
    val bus = buses.find { it.id == busId } ?: return false
    if (bus.occupiedSeats.contains(seatId)) return false
    if (bus.blockedSeats.contains(seatId)) {
      bus.blockedSeats.remove(seatId)
    } else {
      bus.blockedSeats.add(seatId)
    }
    return true
  }

  fun assignTemplateToBus(busId: String, templateId: String, actorRole: String = "OPERATOR", actorId: String = ""): Pair<Boolean, String> {
    val bus = buses.find { it.id == busId } ?: return Pair(false, "Bus not found")
    if (actorRole == "OPERATOR" && bus.operatorId != actorId && actorId.isNotEmpty()) {
      return Pair(false, "Unauthorized: Operator does not own this bus route")
    }

    val (canModify, msg) = canModifyBusLayout(busId)
    if (!canModify) return Pair(false, msg)

    val template = getBusTemplate(templateId)
    val updatedBus = bus.copy(
      templateId = template.templateId,
      availableSeats = template.totalCapacity - bus.occupiedSeats.size
    )
    val idx = buses.indexOf(bus)
    if (idx != -1) {
      buses[idx] = updatedBus
    }

    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "ASSIGN_BUS_TEMPLATE", actorId.ifBlank { "system" }, "2026-10-28", "Assigned template ${template.name} (Cap: ${template.totalCapacity}) to bus $busId"))
    return Pair(true, "Successfully assigned layout template ${template.name} to bus.")
  }

  var branding = AppBranding()
  private var previousBrandingSnapshot: AppBranding = AppBranding()
  private val _brandingFlow = MutableStateFlow(branding)
  val brandingFlow: StateFlow<AppBranding> = _brandingFlow.asStateFlow()

  private val remoteSyncStarted = java.util.concurrent.atomic.AtomicBoolean(false)

  var brandingDraft: AppBranding? = null

  fun initializeWithContext(ctx: android.content.Context) {
    BackendClient.init(ctx)
    if (activeEnvironment == AppEnvironment.DEMO) {
      _activeEnvironmentFlow.value = AppEnvironment.resolveDefaultEnvironment()
    }
    AuthSessionStore.init(ctx, activeEnvironment)
    FirestoreRepository.initContext(ctx)
    FcmNotificationManager.initialize(ctx)
    if (activeEnvironment.allowsPersistentAuth) {
      val stored = AuthSessionStore.loadSession()
      if (stored != null && backendAuthToken.isNullOrBlank()) {
        backendAuthToken = stored.token
      }
    } else {
      backendAuthToken = null
    }
    _isBackendAuthenticatedFlow.value =
      activeEnvironment != AppEnvironment.DEMO &&
      !backendAuthToken.isNullOrBlank() &&
      currentSessionRole != "GUEST" &&
      currentSessionUser != null
    try {
      val prefs = ctx.getSharedPreferences("roaming_branding_prefs", android.content.Context.MODE_PRIVATE)
      if (prefs.contains("published_main_logo") || prefs.contains("published_brand_name")) {
        branding.mainLogoUrl = prefs.getString("published_main_logo", branding.mainLogoUrl) ?: branding.mainLogoUrl
        branding.splashLogoUrl = prefs.getString("published_splash_logo", branding.splashLogoUrl) ?: branding.splashLogoUrl
        branding.loginLogoUrl = prefs.getString("published_login_logo", branding.loginLogoUrl) ?: branding.loginLogoUrl
        branding.brandName = prefs.getString("published_brand_name", branding.brandName) ?: branding.brandName
        branding.tagline = prefs.getString("published_tagline", branding.tagline) ?: branding.tagline
        branding.supportingTagline = prefs.getString("published_supporting_tagline", branding.supportingTagline) ?: branding.supportingTagline
        branding.splashBackgroundUrl = prefs.getString("published_splash_bg", branding.splashBackgroundUrl) ?: branding.splashBackgroundUrl
        branding.loginBackgroundUrl = prefs.getString("published_login_bg", branding.loginBackgroundUrl) ?: branding.loginBackgroundUrl
        branding.brandingVersion = prefs.getInt("published_branding_version", 1)
        branding = FirestoreRepository.normalizeBrandingForLatestTheme(branding)
        _brandingFlow.value = branding.copy()
      }
    } catch (e: Exception) {
      Log.w("RoamingRepository", "Could not load cached branding: ${e.message}")
    }
    startRemoteSyncIfNeeded()
  }

  private fun startRemoteSyncIfNeeded() {
    if (activeEnvironment == AppEnvironment.DEMO) return
    if (!remoteSyncStarted.compareAndSet(false, true)) return
    scope.launch {
      try {
        val result = fetchPublicBrandingFromBackend()
        if (result.isSuccess) {
          Log.i("RoamingRepository", "Successfully synced authoritative branding v${branding.brandingVersion} from FastAPI for ${activeEnvironment.shortBadge}.")
        } else {
          Log.i("RoamingRepository", "Using local bundled branding (backend unavailable: ${result.exceptionOrNull()?.message})")
        }
      } catch (e: Exception) {
        Log.i("RoamingRepository", "Using local bundled branding (backend offline: ${e.message})")
      }
    }
  }

  fun updateBranding(updated: AppBranding) {
    publishBranding(updated)
  }

  fun publishBranding(updated: AppBranding, context: android.content.Context? = null) {
    previousBrandingSnapshot = branding.copy()
    branding = updated.copy(published = true, updatedAt = "2026-11-06", updatedBy = currentSessionUser?.displayName ?: "admin")
    _brandingFlow.value = branding.copy()
    brandingDraft = branding.copy()
    if (activeEnvironment == AppEnvironment.DEMO) return

    context?.let { ctx ->
      try {
        val prefs = ctx.getSharedPreferences("roaming_branding_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
          .putString("published_main_logo", branding.mainLogoUrl)
          .putString("published_splash_logo", branding.splashLogoUrl)
          .putString("published_login_logo", branding.loginLogoUrl)
          .putString("published_brand_name", branding.brandName)
          .putString("published_tagline", branding.tagline)
          .putString("published_supporting_tagline", branding.supportingTagline)
          .putString("published_splash_bg", branding.splashBackgroundUrl)
          .putString("published_login_bg", branding.loginBackgroundUrl)
          .putInt("published_branding_version", branding.brandingVersion)
          .apply()
      } catch (e: Exception) {
        Log.w("RoamingRepository", "Could not persist published branding locally: ${e.message}")
      }
    }

    scope.launch {
      FirestoreRepository.saveBrandingToFirestore(branding)
      val bearer = authBearerOrNull()
      if (!bearer.isNullOrBlank()) {
        try {
          BackendClient.getApi(aiEngineSettings.backendUrl).updateAdminBranding(
            token = bearer,
            request = BackendBrandingDto(
              app_name = branding.brandName,
              tagline = branding.tagline,
              supporting_tagline = branding.supportingTagline,
              main_logo_url = branding.mainLogoUrl,
              splash_logo_url = branding.splashLogoUrl,
              login_logo_url = branding.loginLogoUrl,
              splash_background_url = branding.splashBackgroundUrl,
              login_background_url = branding.loginBackgroundUrl,
              primary_color_hex = branding.primaryColorHex,
              secondary_color_hex = branding.secondaryColorHex,
              background_color_hex = branding.backgroundColorHex,
              card_color_hex = branding.cardColorHex,
              contact_email = branding.contactEmail,
              contact_phone = branding.contactPhone,
              welcome_message = branding.welcomeMessage,
              login_button_text = branding.loginButtonText,
              branding_version = branding.brandingVersion
            )
          )
        } catch (e: Exception) {
          Log.w("RoamingRepository", "Could not sync branding to PostgreSQL backend: ${e.message}")
        }
      }
    }
  }

  fun saveBrandingDraft(draft: AppBranding, context: android.content.Context? = null) {
    brandingDraft = draft.copy(published = false, updatedAt = "2026-11-06", updatedBy = currentSessionUser?.displayName ?: "admin")
    if (activeEnvironment == AppEnvironment.DEMO) return
    context?.let { ctx ->
      try {
        val prefs = ctx.getSharedPreferences("roaming_branding_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
          .putString("draft_main_logo", draft.mainLogoUrl)
          .putString("draft_splash_logo", draft.splashLogoUrl)
          .putString("draft_login_logo", draft.loginLogoUrl)
          .putString("draft_brand_name", draft.brandName)
          .putString("draft_tagline", draft.tagline)
          .putString("draft_supporting_tagline", draft.supportingTagline)
          .putString("draft_splash_bg", draft.splashBackgroundUrl)
          .putString("draft_login_bg", draft.loginBackgroundUrl)
          .apply()
      } catch (e: Exception) {
        Log.w("RoamingRepository", "Could not save draft to SharedPreferences: ${e.message}")
      }
    }
    scope.launch {
      FirestoreRepository.saveBrandingDraftToFirestore(draft)
    }
  }

  fun loadBrandingDraft(context: android.content.Context? = null): AppBranding {
    if (brandingDraft != null) return brandingDraft!!
    context?.let { ctx ->
      try {
        val prefs = ctx.getSharedPreferences("roaming_branding_prefs", android.content.Context.MODE_PRIVATE)
        if (prefs.contains("draft_main_logo") || prefs.contains("draft_brand_name")) {
          val draft = branding.copy(
            mainLogoUrl = prefs.getString("draft_main_logo", branding.mainLogoUrl) ?: branding.mainLogoUrl,
            splashLogoUrl = prefs.getString("draft_splash_logo", branding.splashLogoUrl) ?: branding.splashLogoUrl,
            loginLogoUrl = prefs.getString("draft_login_logo", branding.loginLogoUrl) ?: branding.loginLogoUrl,
            brandName = prefs.getString("draft_brand_name", branding.brandName) ?: branding.brandName,
            tagline = prefs.getString("draft_tagline", branding.tagline) ?: branding.tagline,
            supportingTagline = prefs.getString("draft_supporting_tagline", branding.supportingTagline) ?: branding.supportingTagline,
            splashBackgroundUrl = prefs.getString("draft_splash_bg", branding.splashBackgroundUrl) ?: branding.splashBackgroundUrl,
            loginBackgroundUrl = prefs.getString("draft_login_bg", branding.loginBackgroundUrl) ?: branding.loginBackgroundUrl,
            published = false
          )
          brandingDraft = draft
          return draft
        }
      } catch (e: Exception) {
        Log.w("RoamingRepository", "Could not load draft from SharedPreferences: ${e.message}")
      }
    }
    return branding.copy()
  }

  fun restorePreviousBranding() {
    val temp = branding.copy()
    branding.brandName = previousBrandingSnapshot.brandName
    branding.tagline = previousBrandingSnapshot.tagline
    branding.supportingTagline = previousBrandingSnapshot.supportingTagline
    branding.mainLogoUrl = previousBrandingSnapshot.mainLogoUrl
    branding.splashLogoUrl = previousBrandingSnapshot.splashLogoUrl
    branding.splashBackgroundUrl = previousBrandingSnapshot.splashBackgroundUrl
    branding.loginLogoUrl = previousBrandingSnapshot.loginLogoUrl
    branding.loginBackgroundUrl = previousBrandingSnapshot.loginBackgroundUrl
    branding.primaryColorHex = previousBrandingSnapshot.primaryColorHex
    branding.secondaryColorHex = previousBrandingSnapshot.secondaryColorHex
    branding.backgroundColorHex = previousBrandingSnapshot.backgroundColorHex
    branding.cardColorHex = previousBrandingSnapshot.cardColorHex
    branding.headingText = previousBrandingSnapshot.headingText
    branding.welcomeMessage = previousBrandingSnapshot.welcomeMessage
    branding.loginButtonText = previousBrandingSnapshot.loginButtonText
    branding.showSignup = previousBrandingSnapshot.showSignup
    branding.published = true
    previousBrandingSnapshot = temp
    _brandingFlow.value = branding.copy()
    if (activeEnvironment != AppEnvironment.DEMO) {
      scope.launch {
        FirestoreRepository.saveBrandingToFirestore(branding)
      }
    }
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "RESTORE_BRANDING", "admin", "2026-10-31", "Restored previous branding version"))
  }

  fun resetBrandingToDefault() {
    val defaultBrand = AppBranding()
    publishBranding(defaultBrand)
  }

  val homeContent = HomeContentConfig()
  private val _homeContentFlow = MutableStateFlow(homeContent)
  val homeContentFlow: StateFlow<HomeContentConfig> = _homeContentFlow.asStateFlow()

  fun updateHomeContent(updated: HomeContentConfig) {
    homeContent.heroTitle = updated.heroTitle
    homeContent.heroSubtitle = updated.heroSubtitle
    homeContent.heroBannerUrl = updated.heroBannerUrl
    homeContent.ctaText = updated.ctaText
    homeContent.seasonalOfferTitle = updated.seasonalOfferTitle
    homeContent.seasonalOfferSubtitle = updated.seasonalOfferSubtitle
    _homeContentFlow.value = homeContent.copy()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UPDATE_HOME_CONTENT", "admin", "2026-10-27", "Updated homepage hero banner & promotional content"))
    if (activeEnvironment != AppEnvironment.DEMO) {
      scope.launch {
        FirestoreRepository.saveHomeContentToFirestore(homeContent)
      }
    }
  }

  val destinations = CuratedDestinations.allCuratedDestinations.toMutableList()
  private val _destinationsFlow = MutableStateFlow<List<Destination>>(destinations.toList())
  val destinationsFlow: StateFlow<List<Destination>> = _destinationsFlow.asStateFlow()

  val savedDestinationIds = mutableSetOf<String>()
  val savedPlaceIds = mutableSetOf<String>()
  val savedActivityIds = mutableSetOf<String>()
  val savedPackageIds = mutableSetOf<String>()

  fun getDestinationById(id: String): Destination? {
    return destinations.find { it.id == id }
  }

  fun updateDestination(updated: Destination) {
    val index = destinations.indexOfFirst { it.id == updated.id }
    if (index >= 0) {
      destinations[index] = updated
    } else {
      destinations.add(updated)
    }
    _destinationsFlow.value = destinations.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UPDATE_DESTINATION", "admin", "2026-10-29", "Updated guide for ${updated.name}"))
  }

  fun toggleSaveDestination(id: String): Boolean {
    val isSaved = if (savedDestinationIds.contains(id)) {
      savedDestinationIds.remove(id)
      false
    } else {
      savedDestinationIds.add(id)
      true
    }
    syncBookmarksToCloud()
    return isSaved
  }

  fun isDestinationSaved(id: String): Boolean = savedDestinationIds.contains(id)

  fun toggleSavePlace(id: String): Boolean {
    val isSaved = if (savedPlaceIds.contains(id)) {
      savedPlaceIds.remove(id)
      false
    } else {
      savedPlaceIds.add(id)
      true
    }
    syncBookmarksToCloud()
    return isSaved
  }

  fun isPlaceSaved(id: String): Boolean = savedPlaceIds.contains(id)

  fun toggleSaveActivity(id: String): Boolean {
    val isSaved = if (savedActivityIds.contains(id)) {
      savedActivityIds.remove(id)
      false
    } else {
      savedActivityIds.add(id)
      true
    }
    return isSaved
  }

  fun isActivitySaved(id: String): Boolean = savedActivityIds.contains(id)

  private fun syncBookmarksToCloud() {
    if (activeEnvironment == AppEnvironment.DEMO) return
    // Saved items are persisted authoritatively via FastAPI /api/v1/destinations/saved/toggle
    // when authenticated; no client-side Firestore write is performed.
  }

  fun loadUserBookmarks(userId: String) {
    if (activeEnvironment == AppEnvironment.DEMO) return
    if (authBearerOrNull() == null) return
    scope.launch {
      fetchSavedItemsFromBackend()
    }
  }

  fun searchDestination(query: String): Destination {
    val matched = destinations.find { it.name.equals(query.trim(), ignoreCase = true) || it.name.contains(query.trim(), ignoreCase = true) }
    if (matched != null) return matched
    return Destination(
      id = "dest_${System.currentTimeMillis()}",
      name = query.trim().replaceFirstChar { it.uppercase() },
      state = "India",
      tagline = "Explore Scenic Beauty & Local Culture",
      description = "Curated destination profile for $query with verified transport, stays, and authentic experiences.",
      bestTimeToVisit = "October to March",
      imageUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=800",
      attractions = listOf("Scenic Viewpoint", "Historic Bazaar", "Cultural Heritage Site"),
      sampleBudgetPerDay = 3200,
      category = "Nature",
      duration = "3D/2N",
      estimatedPrice = 6500
    )
  }

  val canonicalLocations = mutableListOf<LocationCity>().apply {
    addAll(PrivateBusData.canonicalLocations)
  }

  fun normalizeCityIdentifier(input: String): Pair<String, String>? {
    return PrivateBusData.normalizeCityIdentifier(input)
  }

  val privateBusRoutes = mutableListOf<PrivateBusRoute>().apply {
    addAll(PrivateBusData.initialRoutes)
  }

  fun searchCanonicalLocations(query: String): List<LocationCity> {
    val q = query.trim().lowercase()
    if (q.isBlank()) return canonicalLocations.filter { it.isActive }.take(8)
    return canonicalLocations.filter { city ->
      city.isActive && (
        city.name.lowercase().contains(q) ||
        city.state.lowercase().contains(q) ||
        city.aliases.any { it.lowercase().contains(q) }
      )
    }
  }

  fun validateRouteSelection(fromCity: String, toCity: String, date: String = ""): SearchValidationResult {
    val from = fromCity.trim()
    val to = toCity.trim()
    if (from.isBlank()) {
      return SearchValidationResult(false, "Please select an origin city.")
    }
    if (to.isBlank()) {
      return SearchValidationResult(false, "Please select a destination city.")
    }
    if (from.equals(to, ignoreCase = true)) {
      return SearchValidationResult(false, "Origin and destination cannot be the same city.")
    }
    if (date.isBlank()) {
      return SearchValidationResult(false, "Please select a valid journey date.")
    }
    return SearchValidationResult(true)
  }

  val buses = mutableListOf<BusItem>().apply {
    addAll(PrivateBusData.getInitialBusSchedules())
  }

  val stays = mutableListOf(
    StayItem(
      id = "s1",
      operatorId = "op_beachhouse",
      name = "The Beach House",
      category = "Hotel",
      location = "Calangute, Goa",
      pricePerNightInr = 2490,
      rating = 4.4f,
      reviewsCount = 1290,
      imageUrl = "https://images.unsplash.com/photo-1582719508461-905c673771fd?w=800",
      amenities = listOf("Wi-Fi", "Pool", "Breakfast", "AC", "Beachfront"),
      rooms = mutableListOf(
        RoomOption("r1", "Deluxe Room", "2 Guests", "Queen Bed", 2490, listOf("AC", "Pool View", "Free Breakfast")),
        RoomOption("r2", "Premium Sea View", "2 Guests", "King Bed + Balcony", 3490, listOf("AC", "Sea View", "Balcony", "Bathtub"))
      ),
      policies = "Free cancellation up to 24 hours before check-in. Check-in 2:00 PM, Check-out 11:00 AM.",
      sourceStatus = "LIVE"
    ),
    StayItem(
      id = "s2",
      operatorId = "op_backpackers",
      name = "Goa Backpackers Hostel",
      category = "Hostel",
      location = "Anjuna, Goa",
      pricePerNightInr = 599,
      rating = 4.3f,
      reviewsCount = 560,
      imageUrl = "https://images.unsplash.com/photo-1555854877-bab0e564b8d5?w=800",
      amenities = listOf("Wi-Fi", "Cafe", "Bonfire", "Lockers", "Common Room"),
      rooms = mutableListOf(
        RoomOption("r3", "6-Bed Mixed Dorm", "1 Guest", "Single Bunk", 599, listOf("AC", "Reading Light", "Locker")),
        RoomOption("r4", "Private Double Room", "2 Guests", "Double Bed", 1499, listOf("AC", "Private Bath", "Balcony"))
      ),
      policies = "Check-in 1:00 PM, Check-out 11:00 AM. Quiet hours from 11:00 PM.",
      sourceStatus = "LIVE"
    ),
    StayItem(
      id = "s3",
      operatorId = "op_taj",
      name = "Taj Exotica Resort & Spa",
      category = "Resort",
      location = "Benaulim, Goa",
      pricePerNightInr = 12500,
      rating = 4.9f,
      reviewsCount = 3100,
      imageUrl = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800",
      amenities = listOf("Private Beach", "Infinity Pool", "Ayurvedic Spa", "Fine Dining"),
      rooms = mutableListOf(
        RoomOption("r5", "Garden Villa Room", "2 Guests", "King Bed", 12500, listOf("Private Garden", "Luxury Bath")),
        RoomOption("r6", "Sunset Ocean View Suite", "2 Guests", "King Bed", 18500, listOf("Panoramic Ocean View", "Jacuzzi"))
      ),
      policies = "Free cancellation up to 48 hours prior to arrival.",
      sourceStatus = "LIVE"
    ),
    StayItem(
      id = "s4",
      operatorId = "op_misty",
      name = "Misty Mountain Resort",
      category = "Resort",
      location = "Lonavala, Maharashtra",
      pricePerNightInr = 3200,
      rating = 4.5f,
      reviewsCount = 890,
      imageUrl = "https://images.unsplash.com/photo-1596394516093-501ba68a0ba6?w=800",
      amenities = listOf("Valley View", "Pool", "Indoor Games", "Restaurant"),
      rooms = mutableListOf(
        RoomOption("r7", "Valley View Deluxe", "2 Guests", "Queen Bed", 3200, listOf("Misty Valley View", "Balcony"))
      ),
      policies = "Check-in 2:00 PM, Check-out 11:00 AM.",
      sourceStatus = "CURATED"
    )
  )

  val activities = mutableListOf(
    ActivityItem(
      id = "a1",
      title = "Water Sports in Goa",
      category = "Water Sports",
      location = "Calangute Beach, Goa",
      duration = "3 hrs",
      priceInr = 1499,
      rating = 4.5f,
      difficulty = "Moderate",
      imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800",
      description = "Includes Jet Ski, Parasailing, Banana Ride, Bumper Ride, and Speed Boat with certified instructors.",
      highlights = listOf("5 water sports combo", "Certified lifesavers", "Safety lifejackets included")
    ),
    ActivityItem(
      id = "a2",
      title = "Scuba Diving in Goa",
      category = "Diving",
      location = "Grande Island, Goa",
      duration = "4 hrs",
      priceInr = 3499,
      rating = 4.6f,
      difficulty = "Moderate",
      imageUrl = "https://images.unsplash.com/photo-1682687220063-4742bd7fd538?w=800",
      description = "Explore coral reefs and tropical marine life with PADI certified dive masters, boat ride & photos.",
      highlights = listOf("Professional dive master", "Full underwater gear", "Free GoPro photos & video")
    ),
    ActivityItem(
      id = "a3",
      title = "Dudhsagar Jeep Safari",
      category = "Adventure",
      location = "Mollem National Park, Goa",
      duration = "Full Day",
      priceInr = 1999,
      rating = 4.5f,
      difficulty = "Easy",
      imageUrl = "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=800",
      description = "Exciting 4x4 jungle jeep safari through streams and forest trails to the breathtaking Dudhsagar waterfalls.",
      highlights = listOf("4x4 jungle safari", "Waterfall swimming with lifejacket", "Spice plantation buffet lunch")
    )
  )


  val packageCategories = mutableListOf(
    PackageCategory("cat_adventure", "Adventure", "Thrill-seeking outdoor escapades", "https://images.unsplash.com/photo-1533105079780-92b9be482077?w=800", "Explore", 1, true, true, true),
    PackageCategory("cat_trekking", "Trekking", "Mountain trails & summit expeditions", "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=800", "Hiking", 2, true, true, true),
    PackageCategory("cat_watersports", "Water Sports", "Scuba, jet ski & parasailing", "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800", "Waves", 3, true, true, true),
    PackageCategory("cat_beaches", "Beaches", "Sun-kissed shores & beach shacks", "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800", "Beach", 4, true, true, true),
    PackageCategory("cat_heritage", "Historical & Heritage", "Ancient temples, ruins & forts", "https://images.unsplash.com/photo-1599661046289-e31898f46a41?w=800", "History", 5, true, true, true),
    PackageCategory("cat_romantic", "Romantic Getaways", "Sunset cruises & candlelight dinners", "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800", "Favorite", 6, true, true, true)
  )

  val packageInvoices = mutableListOf(
    PackageInvoice("INV-2026-001", "RIQ245678", "Akash Wanve", "Goa Getaway", "2026-10-27", 6000, 720, 280, 7000, "PAID")
  )

  val supportConversations = mutableListOf<SupportConversation>()

  @Synchronized
  fun addPackageCategory(cat: PackageCategory) {
    packageCategories.add(cat)
  }

  @Synchronized
  fun updatePackageCategory(cat: PackageCategory) {
    val idx = packageCategories.indexOfFirst { it.id == cat.id }
    if (idx != -1) packageCategories[idx] = cat
  }

  @Synchronized
  fun deletePackageCategory(catId: String) {
    packageCategories.removeIf { it.id == catId }
  }

  fun isPackageFavourited(pkgId: String): Boolean =
    savedPackageIds.contains(pkgId) || packages.find { it.id == pkgId }?.isFavourite == true

  val supportThreads: List<SupportConversation>
    get() = supportConversations

  @Synchronized
  fun deletePackage(pkgId: String) {
    packages.removeIf { it.id == pkgId }
    _packagesFlow.value = packages.toList()
  }

  @Synchronized
  fun generateInvoiceForBooking(bookingId: String, customerName: String, packageName: String, amount: Int): PackageInvoice {
    val invNum = "INV-" + System.currentTimeMillis().toString().takeLast(6)
    val tax = (amount * 0.12).toInt()
    val total = amount + tax
    val inv = PackageInvoice(invNum, bookingId, customerName, packageName, "2026-10-27", amount, tax, 100, total + 100, "PAID")
    packageInvoices.add(inv)
    return inv
  }

  @Synchronized
  fun addSupportMessage(convId: String, sender: String, text: String, isAdmin: Boolean) {
    val conv = supportConversations.find { it.conversationId == convId }
    if (conv != null) {
      val msgId = "m_" + System.currentTimeMillis()
      conv.messages.add(SupportMessage(msgId, sender, text, "Just now", isAdmin))
    }
  }

  val customTripRequests = mutableListOf<CustomTripRequest>()
  private val _customTripRequestsFlow = MutableStateFlow(customTripRequests.toList())
  val customTripRequestsFlow: StateFlow<List<CustomTripRequest>> = _customTripRequestsFlow.asStateFlow()

  @Synchronized
  fun submitCustomTripRequest(request: CustomTripRequest) {
    val currentUid = currentSessionUser?.userId ?: "user_akash"
    val currentName = currentSessionUser?.displayName ?: "Akash Wanve"
    
    customTripRequests.add(0, request)
    _customTripRequestsFlow.value = customTripRequests.toList()
    
    val booking = BookingRecord(
      bookingId = request.requestNumber,
      userId = currentUid,
      itemTitle = "${request.destination} - Custom Assisted Package",
      category = "CUSTOM_TRIP",
      amountPaidInr = request.budgetInr,
      status = "REQUESTED",
      date = request.startDate,
      referenceNumber = request.requestNumber,
      operatorId = "op_packages",
      datesSubtitle = "${request.durationDays} Days • ${request.travellersCount} Travelers",
      guestName = currentName,
      quantity = request.travellersCount
    )
    addBooking(booking)

    val conv = SupportConversation(
      conversationId = "conv_${request.requestNumber}",
      userId = currentUid,
      bookingId = request.requestNumber,
      subject = "Custom Package: ${request.destination} (${request.durationDays} Days)",
      status = "OPEN",
      messages = mutableListOf(
        SupportMessage(
          messageId = "msg_${System.currentTimeMillis()}",
          senderName = currentName,
          text = "Custom Trip Request: ${request.notes}",
          timestamp = "Just now",
          isAdmin = false
        )
      )
    )
    supportConversations.add(0, conv)
    _supportThreadsFlow.value = supportConversations.toList()
  }

  @Synchronized
  fun sendCustomPackageProposal(proposal: CustomPackageProposal, actorRole: String) {
    require(actorRole == "ADMIN" || actorRole == "CONSULTANT") { "Unauthorized: Only Admin or authorized Travel Consultants can send proposals." }
    
    val request = customTripRequests.find { it.id == proposal.requestId || it.requestNumber == proposal.requestId }
    if (request != null) {
      request.proposal = proposal
      request.status = "PROPOSAL_SENT"
      _customTripRequestsFlow.value = customTripRequests.toList()
    }

    val booking = bookings.find { it.bookingId == proposal.requestId || it.referenceNumber == proposal.requestId }
    if (booking != null) {
      booking.status = "PROPOSAL_SENT"
      booking.amountPaidInr = proposal.totalPriceInr
      booking.itemTitle = "${proposal.destination} - Custom Package Proposal"
    }
    _bookingsFlow.value = bookings.toList()

    val conv = supportConversations.find { it.bookingId == proposal.requestId || it.conversationId == "conv_${proposal.requestId}" }
    if (conv != null) {
      conv.status = "PROPOSAL_SENT"
      val msg = SupportMessage(
        messageId = "msg_prop_" + System.currentTimeMillis(),
        senderName = proposal.assignedConsultantName,
        text = "Hello! We have prepared a customized travel proposal for your trip to ${proposal.destination} (${proposal.durationDays} Days / ₹${proposal.totalPriceInr}). Please review the itinerary and inclusions below.",
        timestamp = "Just now",
        isAdmin = true,
        senderRole = "ADMIN",
        proposalAttachment = proposal
      )
      conv.messages.add(msg)
      _supportThreadsFlow.value = supportConversations.toList()
    }
  }

  @Synchronized
  fun acceptCustomPackageProposal(
    requestId: String,
    paymentMethod: String = "DIRECT_UPI",
    actorRole: String = "CUSTOMER",
    userUtr: String = "",
    @Suppress("UNUSED_PARAMETER") trustedConfirmation: Boolean = false
  ): BookingRecord {
    val request = customTripRequests.find { it.id == requestId || it.requestNumber == requestId }
      ?: throw IllegalArgumentException("Request $requestId not found")
    val proposal = request.proposal ?: throw IllegalArgumentException("No proposal found for request $requestId")
    val currentUid = currentSessionUser?.userId ?: "user_akash"
    val currentName = currentSessionUser?.displayName ?: "Akash Wanve"

    // Client initiation NEVER marks a booking CONFIRMED or PAID locally
    val targetStatus = "AWAITING_UPI_VERIFICATION"
    request.status = targetStatus

    var booking = bookings.find { it.bookingId == requestId || it.referenceNumber == requestId }
    if (booking == null) {
      booking = BookingRecord(
        bookingId = requestId,
        userId = currentUid,
        itemTitle = "${proposal.destination} - ${proposal.title}",
        category = "PACKAGE",
        amountPaidInr = proposal.totalPriceInr,
        status = targetStatus,
        date = "2026-11-28",
        referenceNumber = requestId,
        operatorId = "op_packages",
        datesSubtitle = "${proposal.durationDays} Days • ${proposal.travellersCount} Travelers",
        guestName = currentName,
        quantity = proposal.travellersCount,
        paymentMode = "Direct UPI"
      )
      addBooking(booking)
    } else {
      booking.status = targetStatus
      booking.amountPaidInr = proposal.totalPriceInr
      booking.itemTitle = "${proposal.destination} - ${proposal.title}"
      booking.paymentMode = "Direct UPI"
      _bookingsFlow.value = bookings.toList()
    }

    val defaultUpi = getActiveUpiAccount() ?: upiAccountConfigs.first()
    val upiTxn = DirectUpiTransaction(
      transactionId = "TXN-UPI-" + System.currentTimeMillis(),
      bookingId = requestId,
      customerId = currentUid,
      customerName = currentName,
      upiAccountId = defaultUpi.id,
      upiIdUsed = defaultUpi.upiId,
      payeeName = defaultUpi.payeeName,
      amountInr = proposal.totalPriceInr,
      referenceNumber = requestId,
      userSubmittedUtr = userUtr,
      status = "AWAITING_VERIFICATION"
    )
    directUpiTransactions.add(0, upiTxn)
    _directUpiTransactionsFlow.value = directUpiTransactions.toList()

    _bookingsFlow.value = bookings.toList()
    return booking
  }

  @Synchronized
  fun bookReadyMadePackage(
    packageId: String,
    travelDate: String,
    adultsCount: Int,
    childrenCount: Int,
    paymentMethod: String = "DIRECT_UPI",
    userUtr: String = "",
    @Suppress("UNUSED_PARAMETER") trustedConfirmation: Boolean = false
  ): BookingRecord {
    val pkg = packages.find { it.id == packageId } ?: throw IllegalArgumentException("Package $packageId not found")
    val currentUid = currentSessionUser?.userId ?: "user_akash"
    val currentName = currentSessionUser?.displayName ?: "Akash Wanve"
    val travellersCount = adultsCount + childrenCount
    val totalAmount = pkg.priceInr * travellersCount
    val bookingRef = "PKG-RIQ-" + System.currentTimeMillis().toString().takeLast(6)

    // Client initiation NEVER marks a booking CONFIRMED or PAID locally
    val initialStatus = "AWAITING_UPI_VERIFICATION"

    val booking = BookingRecord(
      bookingId = bookingRef,
      userId = currentUid,
      itemTitle = pkg.title,
      category = "PACKAGE",
      amountPaidInr = totalAmount,
      status = initialStatus,
      date = travelDate,
      referenceNumber = bookingRef,
      operatorId = "op_packages",
      datesSubtitle = "${pkg.durationDays} Days • $travellersCount Travelers ($travelDate)",
      guestName = currentName,
      itemId = pkg.id,
      quantity = travellersCount,
      paymentMode = "Direct UPI"
    )
    bookings.add(0, booking)

    val defaultUpi = getActiveUpiAccount() ?: upiAccountConfigs.first()
    val upiTxn = DirectUpiTransaction(
      transactionId = "TXN-UPI-" + System.currentTimeMillis(),
      bookingId = bookingRef,
      customerId = currentUid,
      customerName = currentName,
      upiAccountId = defaultUpi.id,
      upiIdUsed = defaultUpi.upiId,
      payeeName = defaultUpi.payeeName,
      amountInr = totalAmount,
      referenceNumber = bookingRef,
      userSubmittedUtr = userUtr,
      status = "AWAITING_VERIFICATION"
    )
    directUpiTransactions.add(0, upiTxn)
    _directUpiTransactionsFlow.value = directUpiTransactions.toList()

    _bookingsFlow.value = bookings.toList()
    return booking
  }

  val packages = mutableListOf(
    TravelPackage(
      id = "pkg_goa_group",
      title = "Goa Sun, Sand & Social Group Trip",
      destination = "Goa",
      durationDays = 4,
      priceInr = 7999,
      discountedPriceInr = 6499,
      category = "Group Trips",
      organizer = "RoamingIQ Expeditions",
      imageUrl = "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800",
      gallery = listOf(
        "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800",
        "https://images.unsplash.com/photo-1544644181-1484b3fdfc62?w=800",
        "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800"
      ),
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 24,
      minGroupSize = 8,
      bookedCount = 14,
      isRoamingIQOrganized = true,
      isFeatured = true,
      isTrending = true,
      isRecommended = true,
      highlights = listOf("North & South Goa beach hopping", "Dolphin cruise & watersports", "Beach club social night", "3-Star resort stay with pool"),
      itineraryDays = listOf("Day 1: Arrival, Check-in & Vagator Sunset", "Day 2: Anjuna, Watersports & Night Market", "Day 3: South Goa Heritage & Latin Quarter", "Day 4: Brunch & Farewell"),
      inclusions = listOf("3 Nights stay at premium resort", "Daily breakfast & dinner", "Guided AC coach transport", "Watersports package ticket", "Experienced trip leader"),
      exclusions = listOf("Flights/trains to Goa", "Personal expenses", "Alcoholic beverages", "Room service"),
      departures = listOf(
        PackageDeparture(id = "dep_goa_1", departureDate = "2026-11-28", availableSlots = 10, totalCapacity = 24),
        PackageDeparture(id = "dep_goa_2", departureDate = "2026-12-15", availableSlots = 24, totalCapacity = 24)
      )
    ),
    TravelPackage(
      id = "pkg_gokarna_trek",
      title = "Gokarna Coastal Trail & Cliffside Escape",
      destination = "Gokarna",
      durationDays = 3,
      priceInr = 5499,
      discountedPriceInr = 4899,
      category = "Trekking & Camping",
      organizer = "Sahyadri Nomads",
      imageUrl = "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
      gallery = listOf(
        "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800",
        "https://images.unsplash.com/photo-1476514525535-07fb3b4ae5f1?w=800"
      ),
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 18,
      minGroupSize = 6,
      bookedCount = 11,
      isRoamingIQOrganized = true,
      isFeatured = true,
      isTrending = true,
      highlights = listOf("5-Beach coastal trail", "Cliffside camping with bonfire", "Om Beach water sports", "Mahabaleshwar temple"),
      itineraryDays = listOf("Day 1: Arrival & Belekan to Half Moon Trek", "Day 2: Om Beach, Cliff Trail & Sunset Cafe", "Day 3: Kudle Beach & Town Heritage"),
      inclusions = listOf("2 Nights beach camping stay", "All meals during trek", "Certified mountain lead", "Station transfers"),
      exclusions = listOf("Travel to Gokarna", "Personal medication"),
      departures = listOf(
        PackageDeparture(id = "dep_gok_1", departureDate = "2026-12-05", availableSlots = 7, totalCapacity = 18)
      )
    ),
    TravelPackage(
      id = "pkg_lonavala_camp",
      title = "Lonavala & Rajmachi Monsoon Glamping",
      destination = "Lonavala",
      durationDays = 2,
      priceInr = 3299,
      discountedPriceInr = 2799,
      category = "Weekend Getaways",
      organizer = "Pawna Lake Campers",
      imageUrl = "https://images.unsplash.com/photo-1504280390367-361c6d9f38f4?w=800",
      includesStay = true,
      includesTransport = false,
      maxGroupSize = 30,
      minGroupSize = 2,
      bookedCount = 19,
      isRoamingIQOrganized = false,
      isFeatured = false,
      isTrending = true,
      isRecommended = true,
      highlights = listOf("Lakeside glamping tents with cots", "Live barbecue and acoustic bonfire", "Night jungle trail", "Tiger point viewpoint"),
      itineraryDays = listOf("Day 1: Check-in, Lake Kayaking & Campfire Barbecue", "Day 2: Sunrise Walk, Fort Trail & Checkout"),
      inclusions = listOf("1 Night glamping accommodation", "Unlimited barbecue, dinner, and breakfast", "Bonfire session", "Trek guide"),
      exclusions = listOf("Personal transport to campsite")
    ),
    TravelPackage(
      id = "pkg_hampi_heritage",
      title = "Hampi UNESCO Ruins & Boulder Expedition",
      destination = "Hampi",
      durationDays = 4,
      priceInr = 8499,
      discountedPriceInr = 7499,
      category = "Heritage & Cultural Trips",
      organizer = "Deccan Cultural Guild",
      imageUrl = "https://images.unsplash.com/photo-1600100397608-f010f44e1e31?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 16,
      minGroupSize = 4,
      bookedCount = 8,
      isRoamingIQOrganized = true,
      isFeatured = true,
      isRecommended = true,
      highlights = listOf("Virupaksha Temple & Vittala Stone Chariot", "Matanga Hill sunrise & sunset", "Coracle boat ride", "Hippie Island cafe culture"),
      itineraryDays = listOf("Day 1: Sacred Center & Virupaksha", "Day 2: Royal Center & Vittala Temple", "Day 3: Anegundi & Sanapur Lake", "Day 4: Matanga Sunrise & Departure"),
      inclusions = listOf("3 Nights boutique heritage stay", "Breakfast & authentic South Indian meals", "Licensed archaeological guide", "Sightseeing e-rickshaws"),
      exclusions = listOf("Monument entry tickets for foreign nationals", "Personal expenses")
    ),
    TravelPackage(
      id = "pkg_tadoba_wildlife",
      title = "Tadoba Tiger Reserve Safari Expedition",
      destination = "Tadoba",
      durationDays = 3,
      priceInr = 12999,
      discountedPriceInr = 11499,
      category = "Nature & Wildlife",
      organizer = "Vidarbha Wilderness",
      imageUrl = "https://images.unsplash.com/photo-1534567153574-2b12153a87f0?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 12,
      minGroupSize = 4,
      bookedCount = 6,
      isRoamingIQOrganized = true,
      isFeatured = true,
      highlights = listOf("3 Open Gypsy Jungle Safaris (Core + Buffer)", "Naturalist guide on all drives", "Forest resort with swimming pool"),
      itineraryDays = listOf("Day 1: Arrival & Afternoon Buffer Safari", "Day 2: Core Safari & Night Trail", "Day 3: Morning Core Drive & Departure"),
      inclusions = listOf("2 Nights jungle resort stay", "All meals (Veg/Non-veg buffet)", "3 Forest safari permits & Gypsy charges", "Guide fees"),
      exclusions = listOf("Travel to Nagpur/Chandrapur", "Camera fees")
    ),
    TravelPackage(
      id = "pkg_kolad_rafting",
      title = "Kundalika River Rafting & Flying Fox Adventure",
      destination = "Kolad",
      durationDays = 2,
      priceInr = 3999,
      discountedPriceInr = 3499,
      category = "Adventure Trips",
      organizer = "Sahyadri White Water Team",
      imageUrl = "https://images.unsplash.com/photo-1518457607834-6e8d80c183c5?w=800",
      includesStay = true,
      includesTransport = false,
      maxGroupSize = 25,
      minGroupSize = 2,
      bookedCount = 15,
      isRoamingIQOrganized = true,
      highlights = listOf("12 km Grade II & III river rafting", "Zip-line across Kundalika river", "River crossing & Burma bridge", "Lakeside tent stay"),
      itineraryDays = listOf("Day 1: Arrive, High Rope Adventures & Evening Barbecue", "Day 2: Early Morning Dam Release Rafting & Checkout"),
      inclusions = listOf("Overnight riverside stay", "Rafting with international safety gear", "All meals (Lunch, High Tea, Dinner, Breakfast)"),
      exclusions = listOf("Travel to Kolad", "Personal expenses")
    ),
    TravelPackage(
      id = "pkg_rajasthan_custom",
      title = "Rajasthan Royal Forts & Desert Dunes",
      destination = "Jaipur & Jaisalmer",
      durationDays = 5,
      priceInr = 18999,
      discountedPriceInr = 16499,
      category = "Customizable Trips",
      organizer = "Royal Rajputana Travels",
      imageUrl = "https://images.unsplash.com/photo-1477587458883-47145ed94245?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 10,
      minGroupSize = 2,
      bookedCount = 4,
      isRoamingIQOrganized = false,
      highlights = listOf("Sam Sand Dunes camel safari & tent stay", "Amer Fort & City Palace Jaipur", "Jaisalmer Golden Fort heritage trail"),
      itineraryDays = listOf("Day 1: Jaipur Pink City", "Day 2: Amer Fort & Stepwell", "Day 3: Transfer to Jaisalmer & Haveli tour", "Day 4: Desert Camp & Folk Dance", "Day 5: Departure"),
      inclusions = listOf("4-Star heritage hotel stays", "Private AC sedan transfers", "Daily breakfast & desert camp dinner"),
      exclusions = listOf("Monuments entry fee", "Flights to Jaipur")
    ),
    TravelPackage(
      id = "pkg_shirdi_spiritual",
      title = "Shirdi, Trimbakeshwar & Nashik Sacred Circuit",
      destination = "Shirdi & Nashik",
      durationDays = 3,
      priceInr = 4999,
      discountedPriceInr = 4199,
      category = "Spiritual Trips",
      organizer = "Divine Darshan Yatra",
      imageUrl = "https://images.unsplash.com/photo-1545232979-fbf6786a5127?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 20,
      minGroupSize = 2,
      bookedCount = 12,
      isRoamingIQOrganized = true,
      highlights = listOf("Shirdi Sai Baba Samadhi VIP Darshan assistance", "Trimbakeshwar Jyotirlinga Abhishek", "Panchavati sacred river walk", "Sula Vineyards visit"),
      itineraryDays = listOf("Day 1: Departure from Pune/Mumbai to Shirdi, evening Aarti", "Day 2: Morning Darshan, drive to Nashik, Panchavati temples", "Day 3: Trimbakeshwar Jyotirlinga, return journey"),
      inclusions = listOf("2 Nights AC hotel stay", "AC Tempo Traveller / Coach", "Breakfast and dinner"),
      exclusions = listOf("Special VIP Pooja tickets")
    ),
    TravelPackage(
      id = "pkg_tarkarli_beach",
      title = "Tarkarli Scuba & Konkan Coastal Magic",
      destination = "Malvan",
      durationDays = 3,
      priceInr = 6999,
      discountedPriceInr = 5999,
      category = "Beach Experiences",
      organizer = "Konkan Scuba Explorers",
      imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 16,
      minGroupSize = 2,
      bookedCount = 8,
      isRoamingIQOrganized = true,
      highlights = listOf("Clear water scuba diving at Sindhudurg fort", "Tsunami island 5 water sports", "Authentic Surmai & Malvani fish thali"),
      itineraryDays = listOf("Day 1: Arrival, Beachside Cottage & Sunset", "Day 2: Fort Scuba Dive & Water Sports Combo", "Day 3: Rock Garden, Shopping & Departure"),
      inclusions = listOf("2 Nights beachfront stay", "Scuba dive with video", "5 Water sports combo", "Breakfast & dinner"),
      exclusions = listOf("Personal shopping", "Transport to Malvan")
    ),
    TravelPackage(
      id = "pkg_bali_escape",
      title = "Bali Tropical Island Discovery & Waterfalls",
      destination = "Bali",
      durationDays = 6,
      priceInr = 34999,
      discountedPriceInr = 29999,
      category = "International Trips",
      organizer = "RoamingIQ Global",
      imageUrl = "https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=800",
      includesStay = true,
      includesTransport = true,
      maxGroupSize = 14,
      minGroupSize = 2,
      bookedCount = 9,
      isRoamingIQOrganized = true,
      isFeatured = true,
      isRecommended = true,
      highlights = listOf("Ubud jungle swing & Tegallalang terraces", "Nusa Penida Kelingking cliff tour", "Tanah Lot sunset temple", "Uluwatu Kecak fire dance"),
      itineraryDays = listOf("Day 1: Arrival & Ubud Villa Check-in", "Day 2: Ubud Jungle Swing & Tegenungan Waterfall", "Day 3: Nusa Penida Island Speedboat Tour", "Day 4: Seminyak & Tanah Lot", "Day 5: Uluwatu Cliff Temple & Kecak Dance", "Day 6: Souvenirs & Airport Transfer"),
      inclusions = listOf("5 Nights 4-Star boutique villa stay", "Daily breakfast", "Private AC car & English driver", "Nusa Penida fast boat & tour"),
      exclusions = listOf("International flights", "Indonesia Visa on Arrival ($35)", "Lunch & Dinners")
    )
  )

  private val _packagesFlow = MutableStateFlow(packages.toList())
  val packagesFlow: StateFlow<List<TravelPackage>> = _packagesFlow.asStateFlow()

  private val _activitiesFlow = MutableStateFlow(activities.toList())
  val activitiesFlow: StateFlow<List<ActivityItem>> = _activitiesFlow.asStateFlow()

  fun addPackage(pkg: TravelPackage) {
    packages.add(0, pkg)
    _packagesFlow.value = packages.toList()
  }

  fun updatePackage(pkg: TravelPackage) {
    val idx = packages.indexOfFirst { it.id == pkg.id }
    if (idx != -1) {
      packages[idx] = pkg
      _packagesFlow.value = packages.toList()
    }
  }

  fun duplicatePackage(pkgId: String): TravelPackage? {
    val src = packages.find { it.id == pkgId } ?: return null
    val copy = src.copy(
      id = "pkg_${System.currentTimeMillis()}",
      title = "${src.title} (Copy)",
      status = "DRAFT"
    )
    packages.add(0, copy)
    _packagesFlow.value = packages.toList()
    return copy
  }

  fun archivePackage(pkgId: String) {
    val idx = packages.indexOfFirst { it.id == pkgId }
    if (idx != -1) {
      packages[idx] = packages[idx].copy(status = "ARCHIVED")
      _packagesFlow.value = packages.toList()
    }
  }

  fun togglePackageFavourite(pkgId: String): Boolean {
    val idx = packages.indexOfFirst { it.id == pkgId }
    val nextSaved = !isPackageFavourited(pkgId)
    if (nextSaved) savedPackageIds.add(pkgId) else savedPackageIds.remove(pkgId)
    if (idx != -1) {
      packages[idx] = packages[idx].copy(isFavourite = nextSaved)
      _packagesFlow.value = packages.toList()
    }
    return nextSaved
  }

  fun addActivity(act: ActivityItem) {
    activities.add(0, act)
    _activitiesFlow.value = activities.toList()
  }

  fun updateActivity(act: ActivityItem) {
    val idx = activities.indexOfFirst { it.id == act.id }
    if (idx != -1) {
      activities[idx] = act
      _activitiesFlow.value = activities.toList()
    }
  }

  fun deleteActivity(actId: String) {
    activities.removeAll { it.id == actId }
    _activitiesFlow.value = activities.toList()
  }

  val bookings = mutableListOf(
    BookingRecord(
      bookingId = "RIQ245678",
      userId = "user_akash",
      itemTitle = "Goa - Hotel Booking",
      category = "STAY",
      amountPaidInr = 4996,
      status = "Confirmed",
      date = "2026-11-28",
      referenceNumber = "REF-HTL-245",
      operatorId = "op_beachhouse",
      datesSubtitle = "28-30 Nov · 2 Guests",
      guestName = "Akash Wanve"
    ),
    BookingRecord(
      bookingId = "RIQ245621",
      userId = "user_akash",
      itemTitle = "Pune -> Goa (Bus)",
      category = "BUS",
      amountPaidInr = 1250,
      status = "Upcoming",
      date = "2026-11-27",
      referenceNumber = "REF-BUS-901",
      operatorId = "op_vrl",
      datesSubtitle = "27 Nov · 1 Seat",
      guestName = "Akash Wanve"
    ),
    BookingRecord(
      bookingId = "RIQ345600",
      userId = "user_akash",
      itemTitle = "Konkan Package",
      category = "PACKAGE",
      amountPaidInr = 31960,
      status = "Awaiting Confirmation",
      date = "2026-12-05",
      referenceNumber = "REF-PKG-442",
      operatorId = "op_konkan",
      datesSubtitle = "5-8 Dec · 4 Travelers",
      guestName = "Akash Wanve"
    )
  )

  val operators = mutableListOf(
    OperatorProfile("op_beachhouse", "The Beach House Resort", "Accommodation", contactEmail = "partner@beachhousegoa.in", status = "APPROVED"),
    OperatorProfile("op_vrl", "VRL Travels Pune", "Bus Operator", contactEmail = "dispatch@vrltravels.in", status = "APPROVED"),
    OperatorProfile("op_backpackers", "Goa Backpackers Hostel", "Hostel Partner", contactEmail = "stay@goabackpackers.in", status = "APPROVED"),
    OperatorProfile("op_new_bus", "Goa Travel Bus Service", "Bus Operator", contactEmail = "admin@goatours.in", status = "SUBMITTED"),
    OperatorProfile("op_new_hostel", "Sea Breeze Hostel", "Accommodation", contactEmail = "contact@seabreeze.in", status = "SUBMITTED"),
    OperatorProfile("op_new_resort", "Mountain Stay Resort", "Resort", contactEmail = "host@mountainstay.in", status = "SUBMITTED")
  )

  val settlements = mutableListOf(
    SettlementRecord("SET-001", "Nov 15 - Nov 20, 2026", 156000, 15600, 140400, "Paid", "2026-11-20"),
    SettlementRecord("SET-002", "Nov 01 - Nov 10, 2026", 110000, 11500, 98500, "Pending", "2026-11-10"),
    SettlementRecord("SET-003", "Oct 20 - Oct 31, 2026", 85000, 9800, 75200, "Paid", "2026-10-31")
  )

  val auditLogs = mutableListOf(
    AuditLogEntry("log_1", "OPERATOR_APPROVED", "admin_user", "2026-10-26 10:00", "Approved operator The Beach House Resort"),
    AuditLogEntry("log_2", "LISTING_MODERATED", "admin_user", "2026-10-26 11:30", "Verified bus inventory item VRL Travels Pune"),
    AuditLogEntry("log_3", "SETTLEMENT_RECONCILED", "admin_user", "2026-10-26 14:15", "Settlement SET-001 reconciled against bank statement")
  )

  private val _bookingsFlow = MutableStateFlow(bookings.toList())
  val bookingsFlow: StateFlow<List<BookingRecord>> = _bookingsFlow.asStateFlow()

  fun addBooking(booking: BookingRecord) {
    val activeUid = currentSessionUser?.userId
    val finalBooking = if (!activeUid.isNullOrBlank() && (booking.userId.isBlank() || booking.userId == "user_01")) {
      booking.copy(userId = activeUid)
    } else {
      booking
    }

    val existingIdx = bookings.indexOfFirst { it.bookingId == finalBooking.bookingId || it.referenceNumber == finalBooking.bookingId }
    if (existingIdx >= 0) {
      bookings[existingIdx] = finalBooking
    } else {
      bookings.add(0, finalBooking)
    }
    _bookingsFlow.value = bookings.toList()
  }

  fun updateBookingStatus(bookingId: String, newStatus: String) {
    val b = bookings.find { it.bookingId == bookingId }
    if (b != null) {
      val idx = bookings.indexOf(b)
      bookings[idx] = b.copy(status = newStatus)
      _bookingsFlow.value = bookings.toList()
    }
  }

  private val _operatorsFlow = MutableStateFlow(operators.toList())
  val operatorsFlow: StateFlow<List<OperatorProfile>> = _operatorsFlow.asStateFlow()

  fun updateOperatorStatus(operatorId: String, newStatus: String) {
    val op = operators.find { it.operatorId == operatorId }
    if (op != null) {
      val idx = operators.indexOf(op)
      operators[idx] = op.copy(status = newStatus)
      _operatorsFlow.value = operators.toList()
      auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "OPERATOR_STATUS_CHANGED", "admin_user", "2026-10-27", "Changed operator $operatorId to $newStatus"))
    }
  }

  val posts = mutableListOf(
    SocialPost(
      id = "post_1",
      authorName = "Rohan Sharma",
      authorHandle = "@rohan_travels",
      authorAvatar = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200",
      destinationTag = "Goa",
      caption = "Sunset at Chapora Fort! Nothing beats the evening breeze and coastal view in North Goa.",
      imageUrl = "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800",
      likesCount = 42,
      commentsCount = 8,
      timestamp = "2 hours ago"
    ),
    SocialPost(
      id = "post_2",
      authorName = "Ananya Sen",
      authorHandle = "@ananya_explores",
      authorAvatar = "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=200",
      destinationTag = "Gokarna",
      caption = "Cliff walk across Om Beach and Half Moon Beach. The trek is truly magical!",
      imageUrl = "https://images.unsplash.com/photo-1582972236019-ea4af57592fb?w=800",
      likesCount = 89,
      commentsCount = 14,
      timestamp = "Yesterday"
    )
  )

  private val _postsFlow = MutableStateFlow(posts.toList())
  val postsFlow: StateFlow<List<SocialPost>> = _postsFlow.asStateFlow()

  private val _followingUsers = MutableStateFlow<Set<String>>(setOf("@akash_travels", "@kavya_backpacker"))
  val followingUsersFlow: StateFlow<Set<String>> = _followingUsers.asStateFlow()

  val reportedPosts = mutableListOf<Pair<String, String>>()
  val blockedUserHandles = mutableSetOf<String>()

  fun addPost(post: SocialPost) {
    posts.add(0, post)
    _postsFlow.value = posts.toList()
  }

  fun togglePostLike(postId: String) {
    val idx = posts.indexOfFirst { it.id == postId }
    if (idx != -1) {
      val p = posts[idx]
      val newIsLiked = !p.isLiked
      val newLikes = if (newIsLiked) p.likesCount + 1 else maxOf(0, p.likesCount - 1)
      posts[idx] = p.copy(isLiked = newIsLiked, likesCount = newLikes)
      _postsFlow.value = posts.toList()
    }
  }

  fun addPostComment(postId: String, text: String, authorName: String = "You", authorAvatar: String = "") {
    val idx = posts.indexOfFirst { it.id == postId }
    if (idx != -1) {
      val p = posts[idx]
      val hasConfirmedBooking = bookings.any { it.status.equals("CONFIRMED", ignoreCase = true) || it.status.equals("PAID", ignoreCase = true) }
      val newComment = PostCommentItem(
        id = "comm_${System.currentTimeMillis()}",
        authorName = authorName,
        authorAvatar = authorAvatar,
        commentText = text,
        timestamp = "Just now",
        isVerifiedTraveller = hasConfirmedBooking
      )
      val updatedComments = p.commentsList + newComment
      posts[idx] = p.copy(commentsCount = updatedComments.size, commentsList = updatedComments)
      _postsFlow.value = posts.toList()
    }
  }

  fun reportPost(postId: String, reason: String) {
    reportedPosts.add(Pair(postId, reason))
  }

  fun blockUser(userHandle: String) {
    blockedUserHandles.add(userHandle)
    // Filter out blocked user's posts
    val filtered = posts.filter { it.authorHandle !in blockedUserHandles }
    _postsFlow.value = filtered
  }

  fun toggleFollowUser(userHandle: String) {
    val current = _followingUsers.value.toMutableSet()
    if (current.contains(userHandle)) {
      current.remove(userHandle)
    } else {
      current.add(userHandle)
    }
    _followingUsers.value = current
  }

  val conversations = mutableListOf(
    CommunityConversation(
      conversationId = "conv_1",
      title = "Goa Trip Buddies (Group)",
      lastMessage = "Let's meet at Vagator beach at 5 PM!",
      timestamp = "10:30 AM",
      isGroup = true,
      unreadCount = 2,
      messages = mutableListOf(
        CommunityMessage("m1", "Rohan Sharma", "Hey everyone! Excited for Goa.", "10:00 AM", false),
        CommunityMessage("m2", "You", "Can't wait! Booking water sports today.", "10:15 AM", true),
        CommunityMessage("m3", "Ananya Sen", "Let's meet at Vagator beach at 5 PM!", "10:30 AM", false)
      )
    ),
    CommunityConversation(
      conversationId = "conv_2",
      title = "Ananya Sen",
      lastMessage = "Did you check out the Gokarna cliff trek?",
      timestamp = "Yesterday",
      isGroup = false,
      unreadCount = 0,
      messages = mutableListOf(
        CommunityMessage("m21", "Ananya Sen", "Did you check out the Gokarna cliff trek?", "Yesterday", false)
      )
    )
  )

  private val _conversationsFlow = MutableStateFlow(conversations.toList())
  val conversationsFlow: StateFlow<List<CommunityConversation>> = _conversationsFlow.asStateFlow()

  val announcements = mutableListOf(
    CommunityAnnouncement(
      announcementId = "ann_1",
      title = "RoamingIQ 2.1 Release & Verified Operator Program",
      content = "We have launched our verified operator program across Goa, Gokarna, and Kerala. All verified bookings now include instant refund guarantees.",
      author = "RoamingIQ Admin Central",
      timestamp = "Today"
    )
  )

  private val _announcementsFlow = MutableStateFlow(announcements.toList())
  val announcementsFlow: StateFlow<List<CommunityAnnouncement>> = _announcementsFlow.asStateFlow()

  fun sendCommunityMessage(convId: String, text: String) {
    val conv = conversations.find { it.conversationId == convId }
    if (conv != null) {
      conv.messages.add(CommunityMessage("m_${System.currentTimeMillis()}", "You", text, "Just now", true))
      val idx = conversations.indexOf(conv)
      if (idx != -1) {
        conversations[idx] = conv.copy(lastMessage = text, timestamp = "Just now")
      }
      _conversationsFlow.value = conversations.toList()
    }
  }

  fun publishAnnouncement(title: String, content: String) {
    announcements.add(0, CommunityAnnouncement("ann_${System.currentTimeMillis()}", title, content, "RoamingIQ Admin Central", "Just now"))
    _announcementsFlow.value = announcements.toList()
  }

  @Synchronized
  fun bookStayRoom(stayId: String, roomId: String, quantity: Int, booking: BookingRecord): Boolean {
    val stay = stays.find { it.id == stayId } ?: return false
    val room = stay.rooms.find { it.id == roomId } ?: return false
    if (room.availableCount < quantity) {
      return false // Prevents overbooking!
    }
    room.availableCount -= quantity
    bookings.add(0, booking)
    _bookingsFlow.value = bookings.toList()
    bookingEvents.add(
      BookingEvent(
        eventId = "ev_${System.currentTimeMillis()}_${(100..999).random()}",
        bookingId = booking.bookingId,
        fromStatus = "NEW",
        toStatus = booking.status,
        actorId = booking.userId,
        actorRole = "CUSTOMER",
        timestamp = "2026-11-28",
        note = "Stay room booked: ${room.name} ($quantity units)"
      )
    )
    return true
  }

  @Synchronized
  fun bookBusSeat(busId: String, seat: String, booking: BookingRecord): Boolean {
    val bus = buses.find { it.id == busId } ?: return false
    if (bus.occupiedSeats.contains(seat) || bus.availableSeats <= 0) {
      return false // Prevents duplicate seat booking!
    }
    bus.occupiedSeats.add(seat)
    bus.availableSeats -= 1
    bookings.add(0, booking)
    _bookingsFlow.value = bookings.toList()
    return true
  }

  @Synchronized
  fun cancelBooking(bookingId: String): Boolean {
    val b = bookings.find { it.bookingId == bookingId } ?: return false
    if (b.status == "CANCELLED") return false

    // Safely release inventory back
    if (b.category.equals("Stays", ignoreCase = true) || b.category.equals("STAY", ignoreCase = true)) {
      val stay = stays.find { it.id == b.itemId }
      val room = stay?.rooms?.find { it.id == b.subItemId }
      if (room != null) {
        room.availableCount += b.quantity
      }
    } else if (b.category.equals("Buses", ignoreCase = true) || b.category.equals("BUS", ignoreCase = true)) {
      val bus = buses.find { it.id == b.itemId }
      if (bus != null) {
        bus.occupiedSeats.remove(b.subItemId)
        bus.availableSeats += 1
      }
    }

    val prev = b.status
    b.status = "CANCELLED"
    _bookingsFlow.value = bookings.toList()
    bookingEvents.add(
      BookingEvent(
        eventId = "ev_${System.currentTimeMillis()}_${(100..999).random()}",
        bookingId = bookingId,
        fromStatus = prev,
        toStatus = "CANCELLED",
        actorId = b.userId,
        actorRole = "CUSTOMER",
        timestamp = "2026-11-28",
        note = "Booking cancelled and inventory released"
      )
    )
    return true
  }

  @Synchronized
  fun approveListing(stayId: String): Boolean {
    val stay = stays.find { it.id == stayId } ?: return false
    stay.isApproved = true
    return true
  }

  @Synchronized
  fun rejectListing(stayId: String): Boolean {
    val stay = stays.find { it.id == stayId } ?: return false
    stay.isApproved = false
    return true
  }

  fun validateCoupon(code: String, subtotal: Int): CouponResult {
    val cleanCode = code.trim().uppercase()
    return when (cleanCode) {
      "ROAMING500" -> {
        if (subtotal >= 2000) {
          CouponResult(isValid = true, discountAmount = 500, message = "✓ ₹500 discount applied!")
        } else {
          CouponResult(isValid = false, discountAmount = 0, message = "ROAMING500 requires minimum booking of ₹2,000")
        }
      }
      "EXPLORE10" -> {
        val discount = (subtotal * 0.10).toInt().coerceAtMost(1500)
        CouponResult(isValid = true, discountAmount = discount, message = "✓ 10% discount (₹$discount) applied!")
      }
      "STAYEASE" -> {
        if (subtotal >= 3000) {
          CouponResult(isValid = true, discountAmount = 750, message = "✓ ₹750 StayEase promo discount applied!")
        } else {
          CouponResult(isValid = false, discountAmount = 0, message = "STAYEASE requires minimum booking of ₹3,000")
        }
      }
      "SUMMER20" -> {
        val discount = (subtotal * 0.20).toInt().coerceAtMost(2000)
        CouponResult(isValid = true, discountAmount = discount, message = "✓ 20% discount (₹$discount) applied!")
      }
      "" -> CouponResult(isValid = false, discountAmount = 0, message = "Please enter a coupon code")
      else -> CouponResult(isValid = false, discountAmount = 0, message = "Invalid coupon code '$cleanCode'. Try ROAMING500 or EXPLORE10")
    }
  }

  const val RAZORPAY_KEY_ID = ""
  val GOOGLE_MAPS_API_KEY: String
    get() = com.example.BuildConfig.GOOGLE_MAPS_API_KEY

  fun verifyPaymentGateway(mode: String, amount: Int): PaymentVerificationResult {
    if (amount <= 0) {
      return PaymentVerificationResult(
        isVerified = false,
        transactionId = "",
        gatewayStatus = "FAILED",
        message = "Invalid transaction amount"
      )
    }
    return PaymentVerificationResult(
      isVerified = false,
      transactionId = "",
      gatewayStatus = "UNVERIFIED_REQUIRES_SERVER_CONFIRMATION",
      message = "Client-side instant confirmation is disabled ($mode). Use Google Pay Direct UPI (roamingiq@ptyes) + server verification."
    )
  }

  val platformSettings = PlatformSettings()
  private val _paymentProviderConfigFlow = MutableStateFlow(platformSettings.paymentProviders)
  val paymentProviderConfigFlow: StateFlow<PaymentProviderConfig> = _paymentProviderConfigFlow.asStateFlow()

  fun updatePaymentProviderConfig(newConfig: PaymentProviderConfig) {
    platformSettings.paymentProviders = newConfig
    _paymentProviderConfigFlow.value = newConfig
  }

  val bookingEvents = mutableListOf<BookingEvent>()

  fun registerOperator(operator: OperatorProfile): OperatorProfile {
    val existing = operators.find { it.operatorId == operator.operatorId }
    if (existing != null) {
      val idx = operators.indexOf(existing)
      operators[idx] = operator
    } else {
      operators.add(operator)
    }
    _operatorsFlow.value = operators.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "OPERATOR_REGISTERED", operator.operatorId, "2026-11-28", "Registered operator ${operator.businessName}"))
    return operator
  }

  @Synchronized
  fun approveOperator(operatorId: String, adminNote: String = "Approved by admin", reviewer: String = "admin_01"): Boolean {
    val op = operators.find { it.operatorId == operatorId } ?: return false
    op.status = "APPROVED"
    op.adminReviewNote = adminNote
    op.reviewedBy = reviewer
    op.reviewedAt = "2026-11-28"
    _operatorsFlow.value = operators.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "APPROVE_OPERATOR", reviewer, "2026-11-28", "Approved operator $operatorId: $adminNote"))
    return true
  }

  @Synchronized
  fun rejectOperator(operatorId: String, adminNote: String = "Rejected by admin", reviewer: String = "admin_01"): Boolean {
    val op = operators.find { it.operatorId == operatorId } ?: return false
    op.status = "REJECTED"
    op.adminReviewNote = adminNote
    op.reviewedBy = reviewer
    op.reviewedAt = "2026-11-28"
    _operatorsFlow.value = operators.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "REJECT_OPERATOR", reviewer, "2026-11-28", "Rejected operator $operatorId: $adminNote"))
    return true
  }

  @Synchronized
  fun suspendOperator(operatorId: String, adminNote: String = "Suspended by admin", reviewer: String = "admin_01"): Boolean {
    val op = operators.find { it.operatorId == operatorId } ?: return false
    op.status = "SUSPENDED"
    op.adminReviewNote = adminNote
    op.reviewedBy = reviewer
    op.reviewedAt = "2026-11-28"
    // When operator is suspended, their published properties cannot be public
    stays.filter { it.assignedOperatorId == operatorId || it.operatorId == operatorId }.forEach {
      it.publicationStatus = "SUSPENDED"
    }
    _operatorsFlow.value = operators.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "SUSPEND_OPERATOR", reviewer, "2026-11-28", "Suspended operator $operatorId: $adminNote"))
    return true
  }

  @Synchronized
  fun reactivateOperator(operatorId: String, adminNote: String = "Reactivated by admin", reviewer: String = "admin_01"): Boolean {
    val op = operators.find { it.operatorId == operatorId } ?: return false
    op.status = "APPROVED"
    op.adminReviewNote = adminNote
    op.reviewedBy = reviewer
    op.reviewedAt = "2026-11-28"
    stays.filter { (it.assignedOperatorId == operatorId || it.operatorId == operatorId) && it.isApproved }.forEach {
      it.publicationStatus = "PUBLISHED"
    }
    _operatorsFlow.value = operators.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "REACTIVATE_OPERATOR", reviewer, "2026-11-28", "Reactivated operator $operatorId: $adminNote"))
    return true
  }

  @Synchronized
  fun createProperty(stay: StayItem, actorRole: String, actorOperatorId: String?): Boolean {
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") {
        return false // Suspended or unapproved operators cannot publish listings!
      }
      stay.isApproved = false
      stay.publicationStatus = "PENDING_APPROVAL"
      stay.assignedOperatorId = actorOperatorId ?: stay.operatorId
    } else if (actorRole == "ADMIN") {
      stay.isApproved = true
      stay.publicationStatus = "PUBLISHED"
    }
    stays.add(stay)
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "CREATE_PROPERTY", actorOperatorId ?: "admin", "2026-11-28", "Created property ${stay.name} (${stay.id})"))
    return true
  }

  @Synchronized
  fun updateProperty(propertyId: String, updatedStay: StayItem, actorRole: String, actorOperatorId: String?): Boolean {
    val index = stays.indexOfFirst { it.id == propertyId }
    if (index == -1) return false
    val existing = stays[index]

    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (existing.assignedOperatorId != actorOperatorId && existing.operatorId != actorOperatorId) {
        return false // Operator can only modify their own property!
      }
    }

    stays[index] = updatedStay
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UPDATE_PROPERTY", actorOperatorId ?: "admin", "2026-11-28", "Updated property ${updatedStay.name}"))
    return true
  }

  @Synchronized
  fun publishListing(stayId: String): Boolean {
    val stay = stays.find { it.id == stayId } ?: return false
    stay.isApproved = true
    stay.publicationStatus = "PUBLISHED"
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "PUBLISH_LISTING", "admin", "2026-11-28", "Published listing $stayId"))
    return true
  }

  @Synchronized
  fun unpublishListing(stayId: String): Boolean {
    val stay = stays.find { it.id == stayId } ?: return false
    stay.publicationStatus = "DRAFT"
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UNPUBLISH_LISTING", "admin", "2026-11-28", "Unpublished listing $stayId"))
    return true
  }

  @Synchronized
  fun suspendListing(stayId: String, reason: String = "Suspended by admin"): Boolean {
    val stay = stays.find { it.id == stayId } ?: return false
    stay.publicationStatus = "SUSPENDED"
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "SUSPEND_LISTING", "admin", "2026-11-28", "Suspended listing $stayId: $reason"))
    return true
  }

  @Synchronized
  fun addRoomType(propertyId: String, room: RoomOption, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    stay.rooms.add(room)
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "ADD_ROOM_TYPE", actorOperatorId ?: "admin", "2026-11-28", "Added room ${room.name} to $propertyId"))
    return true
  }

  @Synchronized
  fun updateRoomType(propertyId: String, room: RoomOption, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    val idx = stay.rooms.indexOfFirst { it.id == room.id }
    if (idx != -1) {
      stay.rooms[idx] = room
      return true
    }
    return false
  }

  @Synchronized
  fun deleteRoomType(propertyId: String, roomId: String, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    return stay.rooms.removeIf { it.id == roomId }
  }

  @Synchronized
  fun addPropertyPhotos(propertyId: String, newPhotos: List<String>, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    val current = stay.images.toMutableList()
    current.addAll(newPhotos)
    val updated = stay.copy(images = current.distinct())
    val idx = stays.indexOf(stay)
    stays[idx] = updated
    return true
  }

  @Synchronized
  fun setCoverPhoto(propertyId: String, photoUrl: String, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    val updated = stay.copy(imageUrl = photoUrl)
    val idx = stays.indexOf(stay)
    if (idx != -1) stays[idx] = updated
    return true
  }

  @Synchronized
  fun addPropertyService(propertyId: String, service: PropertyService, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    stay.services.add(service)
    return true
  }

  @Synchronized
  fun deletePropertyService(propertyId: String, serviceId: String, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    return stay.services.removeIf { it.id == serviceId }
  }

  @Synchronized
  fun deletePropertyPhoto(propertyId: String, photoUrl: String, actorRole: String, actorOperatorId: String?): Boolean {
    val stay = stays.find { it.id == propertyId } ?: return false
    if (actorRole == "OPERATOR") {
      val op = operators.find { it.operatorId == actorOperatorId }
      if (op == null || op.status != "APPROVED") return false
      if (stay.assignedOperatorId != actorOperatorId && stay.operatorId != actorOperatorId) return false
    }
    val current = stay.images.toMutableList()
    current.remove(photoUrl)
    val updated = stay.copy(images = current)
    val idx = stays.indexOf(stay)
    stays[idx] = updated
    return true
  }

  fun searchPublishedAccommodations(
    destination: String,
    category: String = "All",
    maxPrice: Int = 100000
  ): List<StayItem> {
    return stays.filter { stay ->
      val operator = operators.find { it.operatorId == stay.assignedOperatorId || it.operatorId == stay.operatorId }
      val isOperatorActive = operator == null || operator.status == "APPROVED"
      stay.isApproved &&
      stay.publicationStatus == "PUBLISHED" &&
      isOperatorActive &&
      (category.equals("All", ignoreCase = true) || stay.category.equals(category, ignoreCase = true)) &&
      (stay.location.contains(destination, ignoreCase = true) ||
       stay.city.contains(destination, ignoreCase = true) ||
       stay.name.contains(destination, ignoreCase = true) ||
       destination.isBlank()) &&
      stay.pricePerNightInr <= maxPrice
    }
  }

  fun searchBuses(
    fromCity: String,
    toCity: String,
    date: String = ""
  ): List<BusItem> {
    val normFrom = normalizeCityIdentifier(fromCity) ?: return emptyList()
    val normTo = normalizeCityIdentifier(toCity) ?: return emptyList()

    return buses.filter { bus ->
      bus.isActive &&
      normalizeCityIdentifier(bus.origin)?.first == normFrom.first &&
      normalizeCityIdentifier(bus.destination)?.first == normTo.first
    }
  }

  fun toggleBusScheduleActive(busId: String, isActive: Boolean): Boolean {
    val b = buses.find { it.id == busId } ?: return false
    val index = buses.indexOf(b)
    if (index >= 0) {
      buses[index] = b.copy(isActive = isActive)
      return true
    }
    return false
  }

  fun toggleBusRouteActive(routeId: String, isActive: Boolean): Boolean {
    val r = privateBusRoutes.find { it.id == routeId } ?: return false
    r.isActive = isActive
    buses.forEachIndexed { idx, bus ->
      if (bus.routeId == routeId) {
        buses[idx] = bus.copy(isActive = isActive)
      }
    }
    return true
  }

  fun updateBusVerificationStatus(busId: String, status: String): Boolean {
    val b = buses.find { it.id == busId } ?: return false
    val index = buses.indexOf(b)
    if (index >= 0) {
      buses[index] = b.copy(verificationStatus = status, sourceStatus = status)
      return true
    }
    return false
  }

  fun getRouteWiseOperatorCounts(): Map<String, Int> {
    return privateBusRoutes.associate { route ->
      val count = buses.count { it.routeId == route.id && it.isActive }
      "${route.originName} → ${route.destinationName}" to count
    }
  }

  fun addOrUpdateBusSchedule(bus: BusItem) {
    val index = buses.indexOfFirst { it.id == bus.id }
    if (index >= 0) {
      buses[index] = bus
    } else {
      buses.add(bus)
    }
  }

  fun deleteBusSchedule(busId: String): Boolean {
    return buses.removeIf { it.id == busId }
  }

  @Synchronized
  fun updateBookingWorkflowStatus(
    bookingId: String,
    newStatus: String,
    actorId: String = "system",
    actorRole: String = "SYSTEM",
    note: String = ""
  ): Boolean {
    val b = bookings.find { it.bookingId == bookingId } ?: return false
    val current = b.status.uppercase()
    val target = newStatus.uppercase()

    if (current == "COMPLETED" || current == "CANCELLED") {
      return false
    }

    if (actorRole == "OPERATOR" && b.operatorId != actorId) {
      return false
    }

    if (actorRole == "CUSTOMER" && (b.userId != actorId || target != "CANCELLED")) {
      return false
    }

    if (actorRole == "OPERATOR" && target == "CONFIRMED" && current == "PAYMENT_FAILED") {
      return false
    }

    val allowed = when (current) {
      "REQUEST_SUBMITTED" -> listOf("AWAITING_CONFIRMATION", "CONFIRMED", "REJECTED", "CANCELLED")
      "AWAITING_CONFIRMATION" -> listOf("CONFIRMED", "REJECTED", "CANCELLED")
      "CONFIRMED" -> listOf("CHECKED_IN", "CANCELLED", "COMPLETED")
      "CHECKED_IN" -> listOf("COMPLETED", "CANCELLED")
      "UPCOMING" -> listOf("CONFIRMED", "CANCELLED", "CHECKED_IN")
      else -> listOf("CONFIRMED", "CANCELLED", "REJECTED", "COMPLETED")
    }

    if (actorRole != "ADMIN" && !allowed.contains(target)) {
      return false
    }

    if (target == "CANCELLED" && current != "CANCELLED") {
      cancelBooking(bookingId)
    }

    b.status = target
    bookingEvents.add(
      BookingEvent(
        eventId = "evt_${System.currentTimeMillis()}",
        bookingId = bookingId,
        fromStatus = current,
        toStatus = target,
        actorId = actorId,
        actorRole = actorRole,
        timestamp = "2026-11-28 10:00",
        note = note
      )
    )
    _bookingsFlow.value = bookings.toList()
    return true
  }

  val seatHolds = mutableListOf<SeatHold>()

  @Synchronized
  fun holdBusSeat(busId: String, seatId: String, userId: String, holdDurationMinutes: Int = 7): Pair<Boolean, String> {
    val currentTime = System.currentTimeMillis()
    seatHolds.removeIf { it.seatId == seatId && it.busId == busId && it.expiryTimestamp < currentTime }

    val bus = buses.find { it.id == busId } ?: return Pair(false, "Bus not found")
    if (bus.occupiedSeats.contains(seatId)) {
      return Pair(false, "Seat $seatId is already booked")
    }

    val existingActiveHold = seatHolds.find {
      it.busId == busId && it.seatId == seatId && it.expiryTimestamp >= currentTime && it.status == "ACTIVE"
    }
    if (existingActiveHold != null) {
      return Pair(false, "Seat $seatId is currently held by another passenger")
    }

    val holdId = "HOLD_${System.currentTimeMillis()}_${(100..999).random()}"
    val expiry = currentTime + (holdDurationMinutes * 60 * 1000)
    seatHolds.add(SeatHold(holdId, bus.id, busId, seatId, userId, expiry, "ACTIVE"))
    return Pair(true, holdId)
  }

  @Synchronized
  fun releaseSeatHold(holdId: String): Boolean {
    val hold = seatHolds.find { it.holdId == holdId } ?: return false
    val idx = seatHolds.indexOf(hold)
    seatHolds[idx] = hold.copy(status = "RELEASED")
    return true
  }

  @Synchronized
  fun cleanExpiredHolds(): Int {
    val currentTime = System.currentTimeMillis()
    val expired = seatHolds.filter { it.expiryTimestamp < currentTime && it.status == "ACTIVE" }
    expired.forEach { hold ->
      val idx = seatHolds.indexOf(hold)
      if (idx != -1) {
        seatHolds[idx] = hold.copy(status = "EXPIRED")
      }
    }
    return expired.size
  }

  fun exportBookingsToCsv(operatorFilterId: String? = null): String {
    val sb = StringBuilder()
    sb.append("BookingID,Category,ItemTitle,GuestName,AmountInr,Status,Date,OperatorID,ReferenceNumber\n")
    val records = if (operatorFilterId != null) {
      bookings.filter { it.operatorId == operatorFilterId }
    } else {
      bookings
    }
    for (b in records) {
      sb.append("${b.bookingId},${b.category},\"${b.itemTitle}\",\"${b.guestName}\",${b.amountPaidInr},${b.status},${b.date},${b.operatorId},${b.referenceNumber}\n")
    }
    return sb.toString()
  }

  fun exportBusesToCsv(operatorFilterId: String? = null): String {
    val sb = StringBuilder()
    sb.append("BusID,OperatorName,BusType,Origin,Destination,DepartureTime,ArrivalTime,FareInr,AvailableSeats\n")
    val records = if (operatorFilterId != null) {
      buses.filter { it.operatorId == operatorFilterId }
    } else {
      buses
    }
    for (b in records) {
      sb.append("${b.id},\"${b.operatorName}\",\"${b.busType}\",${b.origin},${b.destination},${b.departureTime},${b.arrivalTime},${b.fareInr},${b.availableSeats}\n")
    }
    return sb.toString()
  }

  // --- AI Travel Assistant & Destination Knowledge Base ---

  val aiEngineSettings = AiEngineSettings()
  private val _aiSettingsFlow = MutableStateFlow(aiEngineSettings)
  val aiSettingsFlow: StateFlow<AiEngineSettings> = _aiSettingsFlow.asStateFlow()

  fun hasPersistedSession(): Boolean {
    if (!activeEnvironment.allowsPersistentAuth || activeEnvironment == AppEnvironment.DEMO) return false
    return AuthSessionStore.loadSession() != null
  }

  fun updateAiEngineSettings(newSettings: AiEngineSettings) {
    val validation = BackendClient.validateBackendUrl(
      raw = newSettings.backendUrl,
      env = activeEnvironment,
      allowBlank = true
    )
    if (validation.isValid) {
      aiEngineSettings.backendUrl = validation.normalizedUrl
      if (validation.normalizedUrl.isNotBlank()) {
        BackendClient.setRuntimeGatewayUrl(validation.normalizedUrl, activeEnvironment)
      }
    }
    aiEngineSettings.activeProvider = newSettings.activeProvider
    aiEngineSettings.isGeminiKeyConfigured = newSettings.isGeminiKeyConfigured
    aiEngineSettings.isOfflineMode = newSettings.isOfflineMode
    aiEngineSettings.rateLimitPerMinute = newSettings.rateLimitPerMinute
    aiEngineSettings.promptTemplateVersion = newSettings.promptTemplateVersion
    aiEngineSettings.moderationStrictness = newSettings.moderationStrictness
    _aiSettingsFlow.value = aiEngineSettings.copy()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UPDATE_AI_SETTINGS", "admin", "2026-10-28", "Updated AI engine configuration (Provider: ${aiEngineSettings.activeProvider})"))
  }

  fun incrementAiUsage(): Boolean {
    if (aiEngineSettings.requestCountThisSession >= aiEngineSettings.rateLimitPerMinute * 5) {
      return false // Rate limit exceeded!
    }
    aiEngineSettings.requestCountThisSession += 1
    _aiSettingsFlow.value = aiEngineSettings.copy()
    return true
  }

  fun resetAiUsage() {
    aiEngineSettings.requestCountThisSession = 0
    _aiSettingsFlow.value = aiEngineSettings.copy()
  }

  val destinationKnowledgeBase = mutableListOf(
    DestinationKnowledge(
      id = "dk_beed",
      name = "Beed",
      state = "Maharashtra",
      overview = "A historic district in Marathwada known for ancient temple architecture, scenic waterfalls, and rich Maratha heritage.",
      historyCulture = "Ancient administrative center with heritage monuments including Hemadpanti architecture and historic temples.",
      topAttractions = listOf("Kankaleshwar Temple", "Kapildhar Waterfall", "Beed Fort", "Dashrath Tekdi", "Kholeshwar Temple"),
      famousFoods = listOf("Marathwada Poha", "Jowar Bhakri with Pitla", "Puran Poli", "Spicy Misal"),
      popularStayAreas = listOf("City Center (Station Road)", "Temple Proximity Stays"),
      bestSeasons = "October to March (Pleasant winter). Monsoon (July-September) for Kapildhar Waterfall.",
      weatherNotes = "Semi-arid climate with pleasant winters and vibrant monsoons.",
      localExperiences = listOf("Exploring the star-shaped Kankaleshwar Temple architecture", "Nature photography at Kapildhar Waterfall", "Heritage walk at Beed Fort"),
      transportAccess = "Well-connected by MSRTC buses and private cabs from Chhatrapati Sambhajinagar, Pune, and Mumbai.",
      safetyTips = listOf("Check water flow conditions before visiting Kapildhar Waterfall during peak monsoon."),
      sourceUrl = "https://en.wikipedia.org/wiki/Beed",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    ),
    DestinationKnowledge(
      id = "dk_goa",
      name = "Goa",
      state = "Goa",
      overview = "A coastal jewel celebrated for its Arabian Sea coastline, vibrant beach shacks, Portuguese colonial heritage, and bustling night markets.",
      historyCulture = "Colonized by the Portuguese for over 450 years until 1961, Goa blends Latin architecture with traditional Konkani traditions, evident in whitewashed churches and spice plantations.",
      topAttractions = listOf("Calangute Beach", "Baga Beach", "Fort Aguada", "Dudhsagar Waterfalls", "Chapora Fort", "Basilica of Bom Jesus", "Palolem Beach"),
      famousFoods = listOf("Goan Fish Curry Thali", "Pork Vindaloo", "Bebinca", "Poi Bread with Chorizo", "Prawn Balchão", "Feni Cocktail"),
      popularStayAreas = listOf("Anjuna (Backpackers/Cafes)", "Calangute & Baga (Nightlife/Central)", "Vagator (Boutique/Sunsets)", "Candolim (Family Resorts)", "Palolem & Agonda (South Serenity)"),
      bestSeasons = "November to February (Pleasant winter, 20°C - 30°C). June to September brings lush monsoon beauty with waterfalls.",
      weatherNotes = "Tropical maritime climate. Summer (March-May) can be humid (up to 35°C). Monsoon brings heavy rains.",
      localExperiences = listOf("Sunset boat cruise on Mandovi River", "Sea kayaking in backwaters", "Scuba diving at Grande Island", "Heritage walk through Fontainhas Latin Quarter", "Wednesday Flea Market at Anjuna"),
      transportAccess = "Direct buses from Pune, Mumbai, Bengaluru. Dabolim (GOI) and Mopa (GOX) airports. Madgaon (MAO) and Thivim (THVM) railway junctions.",
      safetyTips = listOf("Only swim in designated zones guarded by Drishti lifesavers; beware of rip tides.", "Rent two-wheelers only from licensed yellow-black board operators.", "Carry helmet and valid driving license at all times.", "Avoid leaving drinks unattended at beach shacks."),
      sourceUrl = "https://en.wikipedia.org/wiki/Goa",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    ),
    DestinationKnowledge(
      id = "dk_gokarna",
      name = "Gokarna",
      state = "Karnataka",
      overview = "A sacred Hindu pilgrimage town turned tranquil coastal sanctuary, acclaimed for pristine cliff-flanked beaches and laid-back hostel culture.",
      historyCulture = "Regarded as one of the seven Muktistalas of Karnataka, centered around the 4th-century Mahabaleshwar Temple enshrining the sacred Atmalinga.",
      topAttractions = listOf("Om Beach", "Kudle Beach", "Mahabaleshwar Temple", "Half Moon Beach", "Paradise Beach", "Mirjan Fort"),
      famousFoods = listOf("Neer Dosa with Chutney", "Gokarna Seafood Platter", "Nutella Banana Pancakes at Kudle", "Tender Coconut Halwa"),
      popularStayAreas = listOf("Kudle Beach (Beach Shacks)", "Om Beach (Hillside Hostels)", "Gokarna Town (Budget Guesthouses)", "Belekan (Cliff Cottages)"),
      bestSeasons = "October to March. Cool evening breezes and calm seas ideal for cliff trekking.",
      weatherNotes = "Warm tropical climate. Heavy monsoon rainfall between June and August restricts water sports.",
      localExperiences = listOf("5-Beach Cliff Trek (Kudle to Paradise)", "Sunset watching from Namaste Cafe at Om Beach", "Temple darshan at Mahabaleshwar", "Night stargazing on secluded beaches"),
      transportAccess = "Overnight buses from Bengaluru, Pune, Goa. Gokarna Road (GOK) railway station on Konkan Railway.",
      safetyTips = listOf("Rocky trails between Half Moon and Paradise beaches require sturdy footwear.", "Check tide timings before trekking along coastal cliffs.", "Respect dress codes near temple premises."),
      sourceUrl = "https://en.wikipedia.org/wiki/Gokarna,_India",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    ),
    DestinationKnowledge(
      id = "dk_hampi",
      name = "Hampi",
      state = "Karnataka",
      overview = "A UNESCO World Heritage marvel featuring captivating 14th-century boulder-strewn ruins of the monumental Vijayanagara Empire.",
      historyCulture = "The capital of Vijayanagara, once one of the wealthiest cities in the world during the 15th-16th centuries before sack and destruction in 1565.",
      topAttractions = listOf("Virupaksha Temple", "Vijaya Vittala Temple & Stone Chariot", "Lotus Mahal & Elephant Stables", "Matanga Hill", "Hemakuta Hill", "Coracle ride on Tungabhadra"),
      famousFoods = listOf("Authentic South Indian Banana Leaf Thali", "Mango Lassi & Falafel at Hampi Bazaar", "Bisi Bele Bath", "Tender Coconut Water"),
      popularStayAreas = listOf("Hampi Bazaar (Heritage Stays)", "Kamalapur (Hotels near Ruins)", "Sanapur / Hippie Island (Riverside Cottages & Hostels)"),
      bestSeasons = "October to February. Pleasant winter with cool mornings for temple exploration.",
      weatherNotes = "Arid semi-desert conditions. Summers (March-May) frequently exceed 40°C.",
      localExperiences = listOf("Sunrise from Matanga Hill overlooking the entire ruin landscape", "Coracle ferry ride on the Tungabhadra River", "Musical pillar acoustics demonstration at Vittala Temple", "Bouldering with international climbers"),
      transportAccess = "Buses from Bengaluru, Hyderabad, Goa. Nearest railway hub is Hospet Junction (HPT, 12 km).",
      safetyTips = listOf("Carry minimum 2 liters of water and wear sun hats during midday temple walks.", "Hire only government-certified ASI guides wearing official badges.", "Coracle rides must include mandatory lifejackets."),
      sourceUrl = "https://en.wikipedia.org/wiki/Hampi",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    ),
    DestinationKnowledge(
      id = "dk_manali",
      name = "Manali",
      state = "Himachal Pradesh",
      overview = "A Himalayan resort town nestled in the Beas River Valley, serving as India's premier gateway to snow-capped peaks, paragliding, and high-altitude passes.",
      historyCulture = "Named after ancient sage Manu who rebuilt human society following the great flood. Traditional Himachali wooden pagoda temples dot the valley.",
      topAttractions = listOf("Solang Valley", "Rohtang Pass", "Atal Tunnel & Sissu", "Hadimba Temple", "Old Manali Cafes", "Jogini Waterfalls"),
      famousFoods = listOf("Himachali Siddu with Ghee", "Fresh Beas River Trout", "Thukpa & Tibetan Momos", "Kullu Apple Crumble"),
      popularStayAreas = listOf("Old Manali (Backpacker Hostels & Cafes)", "Aleo / Log Huts (Luxury Riverside Resorts)", "Vashisht (Hot Springs & Budget Stays)", "Mall Road (Central Convenience)"),
      bestSeasons = "October to June. December to February for fresh snow; May to June for pleasant summer escape (15°C - 25°C).",
      weatherNotes = "Sub-zero temperatures in winter. Landslide precautions necessary during peak July-August monsoons.",
      localExperiences = listOf("Tandem paragliding at Solang Valley", "Winter snowboarding and skiing", "Hike to Jogini Waterfall through apple orchards", "Cafe hopping with live acoustic music in Old Manali"),
      transportAccess = "Volvo and AC buses from Delhi and Chandigarh. Nearest airport is Bhuntar (KUU, 50 km).",
      safetyTips = listOf("Obtain official NGT permits before booking transport to Rohtang Pass.", "Allow 24 hours acclimatization before engaging in strenuous high-altitude treks.", "Book snow gear only from authorized government-regulated stalls."),
      sourceUrl = "https://en.wikipedia.org/wiki/Manali,_Himachal_Pradesh",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    ),
    DestinationKnowledge(
      id = "dk_kashmir",
      name = "Kashmir",
      state = "Jammu & Kashmir",
      overview = "World-renowned as 'Paradise on Earth', offering serene shikara rides on Dal Lake, snow-clad alpine meadows, and Mughal floral gardens.",
      historyCulture = "A historic cultural crossroads blending Sufi mysticism, Shaivism, and Persian craftsmanship visible in walnut wood carving and Pashmina shawls.",
      topAttractions = listOf("Dal Lake Shikara & Houseboats", "Gulmarg Gondola", "Pahalgam Betaab Valley", "Sonamarg Thajiwas Glacier", "Nishat & Shalimar Mughal Gardens"),
      famousFoods = listOf("Kashmiri Wazwan (Rogan Josh, Gustaba, Rista)", "Kahwa Tea with Saffron & Almonds", "Modur Pulao", "Nadru Yakhni (Lotus Stem)"),
      popularStayAreas = listOf("Dal Lake & Nigeen Lake (Heritage Houseboats)", "Boulevard Road (Central Srinagar Hotels)", "Gulmarg (Alpine Ski Resorts)", "Pahalgam (Pine Valley Resorts)"),
      bestSeasons = "March to October for lush blooming valleys and houseboats. December to February for skiing and winter snow.",
      weatherNotes = "Winter temperatures drop to -5°C. Summer is pleasantly cool (18°C - 28°C).",
      localExperiences = listOf("Early morning floating vegetable market by shikara", "Riding the Phase 2 Gulmarg Gondola at 13,780 ft", "Pony ride along the Lidder River in Pahalgam", "Purchasing certified GI-tagged saffron from Pampore farms"),
      transportAccess = "Srinagar International Airport (SXR). Vande Bharat / Express trains to Jammu Tawi and Udhampur.",
      safetyTips = listOf("Keep official photo IDs handy when traveling through valley checkpoints.", "Book prepaid shikaras and taxis through registered tourism kiosks to ensure fair rates.", "Dress warmly in layers when ascending to Gulmarg Phase 2."),
      sourceUrl = "https://en.wikipedia.org/wiki/Kashmir_Valley",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    ),
    DestinationKnowledge(
      id = "dk_udaipur",
      name = "Udaipur",
      state = "Rajasthan",
      overview = "The celebrated 'City of Lakes' and Venice of the East, surrounded by the Aravalli Hills and adorned with marble palaces and lakeside havelis.",
      historyCulture = "Founded in 1559 by Maharana Udai Singh II as the historic capital of the Mewar Kingdom, renowned for royal chivalry and Rajput architecture.",
      topAttractions = listOf("City Palace Udaipur", "Lake Pichola & Jag Mandir", "Fateh Sagar Lake", "Saheliyon-ki-Bari", "Bagore Ki Haveli Folk Dance", "Sajjangarh Monsoon Palace"),
      famousFoods = listOf("Dal Baati Churma", "Gatte ki Sabzi", "Laal Maas (Spicy Mutton Curry)", "Kachori with spicy tamarind chutney"),
      popularStayAreas = listOf("Old City / Lal Ghat (Lakeside Havelis)", "Fateh Sagar (Scenic Luxury Hotels)", "Ambamata (Quiet Boutiques)", "Kodiyat (Eco Resorts)"),
      bestSeasons = "September to March. Pleasant royal winter weather ideal for sightseeing and sunset boat rides.",
      weatherNotes = "Summers (April-June) are hot and arid (35°C - 42°C). Monsoon revitalizes lake water levels.",
      localExperiences = listOf("Sunset boat cruise on Lake Pichola with views of Lake Palace", "Dharohar evening folk dance at Bagore Ki Haveli", "Heritage walk through narrow Old City artisan alleys", "Sunset panoramic vista from Monsoon Palace"),
      transportAccess = "Maharana Pratap Airport (UDR). Well-connected train and bus networks from Mumbai, Delhi, Jaipur, Ahmedabad.",
      safetyTips = listOf("Book City Palace museum tickets in advance during peak Diwali/New Year weeks.", "Verify boat fare tariffs at official municipal jetties.", "Carry light cotton clothing and stay hydrated during daytime walking tours."),
      sourceUrl = "https://en.wikipedia.org/wiki/Udaipur",
      licenseAttribution = "Creative Commons Attribution-ShareAlike 4.0 International (CC-BY-SA 4.0)",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    )
  )

  private val _destKnowledgeFlow = MutableStateFlow(destinationKnowledgeBase.toList())
  val destKnowledgeFlow: StateFlow<List<DestinationKnowledge>> = _destKnowledgeFlow.asStateFlow()

  fun searchDestinationKnowledge(query: String): DestinationKnowledge {
    val clean = query.trim().lowercase()
    val match = destinationKnowledgeBase.find { it.name.lowercase().contains(clean) || clean.contains(it.name.lowercase()) }
    if (match != null) return match

    return DestinationKnowledge(
      id = "dk_${System.currentTimeMillis()}",
      name = query.trim().replaceFirstChar { it.uppercase() },
      state = "India",
      overview = "Curated destination profile for $query with verified transport links, certified stays, and regional highlights.",
      historyCulture = "Rich local culture with community heritage, traditional culinary specialties, and hospitable homestays.",
      topAttractions = listOf("Central Heritage Landmark", "Scenic Sunset Point", "Local Artisan Market", "Nature Viewpoint"),
      famousFoods = listOf("Regional Thali Special", "Street Food Delicacy", "Fresh Local Produce"),
      popularStayAreas = listOf("City Center (Convenient Transit)", "Riverside / Hillside (Scenic Homestays)"),
      bestSeasons = "October to March (Ideal touring season)",
      weatherNotes = "Moderate daytime climate with pleasant evenings.",
      localExperiences = listOf("Guided town heritage walk", "Tasting traditional regional dishes", "Photography at sunset ridge"),
      transportAccess = "Accessible via connected state highways, intercity bus routes, and regional rail lines.",
      safetyTips = listOf("Verify road conditions before traveling during monsoon.", "Book operator-verified accommodations.", "Carry sufficient cash for rural artisan transactions."),
      sourceUrl = "https://en.wikipedia.org/wiki/Tourism_in_India",
      licenseAttribution = "Open Data & Verified RoamingIQ Knowledge Base",
      verifiedDate = "2026-10-28",
      reviewStatus = "VERIFIED",
      isPublished = true
    )
  }

  fun updateDestinationKnowledgeItem(item: DestinationKnowledge) {
    val idx = destinationKnowledgeBase.indexOfFirst { it.id == item.id }
    if (idx != -1) {
      destinationKnowledgeBase[idx] = item
    } else {
      destinationKnowledgeBase.add(item)
    }
    _destKnowledgeFlow.value = destinationKnowledgeBase.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UPDATE_DESTINATION_KNOWLEDGE", "admin", "2026-10-28", "Updated knowledge base for ${item.name}"))
  }

  val savedItineraries = mutableListOf<TravelPlan>()
  private val _savedItinerariesFlow = MutableStateFlow(savedItineraries.toList())
  val savedItinerariesFlow: StateFlow<List<TravelPlan>> = _savedItinerariesFlow.asStateFlow()

  @Synchronized
  fun saveItinerary(plan: TravelPlan): TravelPlan {
    val saved = plan.copy(isSaved = true)
    val existingIdx = savedItineraries.indexOfFirst { it.id == plan.id }
    if (existingIdx != -1) {
      savedItineraries[existingIdx] = saved
    } else {
      savedItineraries.add(0, saved)
    }
    _savedItinerariesFlow.value = savedItineraries.toList()
    return saved
  }

  @Synchronized
  fun deleteItinerary(planId: String): Boolean {
    val removed = savedItineraries.removeIf { it.id == planId }
    if (removed) {
      _savedItinerariesFlow.value = savedItineraries.toList()
    }
    return removed
  }

  fun getItineraryById(planId: String): TravelPlan? {
    return savedItineraries.find { it.id == planId }
  }

  fun findMatchingBusesForPlanner(origin: String, destination: String, maxFare: Int = 10000): List<BusItem> {
    val origClean = origin.trim().lowercase()
    val destClean = destination.trim().lowercase()
    val matched = buses.filter { bus ->
      (bus.origin.lowercase().contains(origClean) || origClean.contains(bus.origin.lowercase()) || origClean.isEmpty()) &&
      (bus.destination.lowercase().contains(destClean) || destClean.contains(bus.destination.lowercase())) &&
      bus.fareInr <= maxFare
    }
    return if (matched.isNotEmpty()) matched else buses.take(2)
  }

  fun findMatchingStaysForPlanner(destination: String, accommodationType: String = "", maxPricePerNight: Int = 50000): List<StayItem> {
    val destClean = destination.trim().lowercase()
    val typeClean = accommodationType.trim().lowercase()

    val matched = stays.filter { stay ->
      stay.isApproved &&
      stay.publicationStatus == "PUBLISHED" &&
      (stay.location.lowercase().contains(destClean) || stay.city.lowercase().contains(destClean) || stay.name.lowercase().contains(destClean) || destClean.isEmpty()) &&
      (typeClean.isEmpty() || typeClean == "all" || stay.category.lowercase().contains(typeClean)) &&
      stay.pricePerNightInr <= maxPricePerNight
    }
    return if (matched.isNotEmpty()) matched else stays.take(2)
  }

  fun findMatchingActivitiesForPlanner(destination: String, interests: List<String> = emptyList()): List<ActivityItem> {
    val destClean = destination.trim().lowercase()
    val matched = activities.filter { act ->
      (act.location.lowercase().contains(destClean) || destClean.isEmpty()) &&
      (interests.isEmpty() || interests.any { act.category.lowercase().contains(it.lowercase()) || act.title.lowercase().contains(it.lowercase()) })
    }
    return if (matched.isNotEmpty()) matched else activities.take(2)
  }

  fun findMatchingPackagesForPlanner(destination: String, maxPrice: Int = 50000): List<TravelPackage> {
    val destClean = destination.trim().lowercase()
    val matched = packages.filter { pkg ->
      (pkg.destination.lowercase().contains(destClean) || destClean.isEmpty()) &&
      pkg.priceInr <= maxPrice
    }
    return if (matched.isNotEmpty()) matched else packages.take(2)
  }

  // Dynamic User Profile & Statistics Management
  data class UserProfileData(
    val userId: String,
    var displayName: String,
    var username: String,
    var bio: String,
    var photoUrl: String,
    var email: String,
    var followersCount: Int = 0,
    var followingCount: Int = 0,
    var createdGroupsCount: Int = 0,
    var travelStyle: String = "Solo & Explorer",
    var homeCity: String = "Pune, Maharashtra",
    var preferredSeason: String = "Monsoon & Winter",
    var totalKmExplored: Int = 2450,
    var visitedDestinations: List<String> = listOf("Mahabaleshwar", "Alibaug", "Lonavala", "Ganpatipule", "Goa"),
    var isVerified: Boolean = true
  )

  data class UserStats(
    val tripsTaken: Int,
    val upcomingTrips: Int,
    val activeBookings: Int,
    val pendingRequests: Int,
    val savedItineraries: Int,
    val savedTotalInr: Int,
    val communityPosts: Int,
    val followers: Int,
    val following: Int,
    val createdGroups: Int
  )

  private val userProfilesMap = mutableMapOf<String, UserProfileData>()

  private val _devDiagnosticsEnabledFlow = MutableStateFlow(false)
  val devDiagnosticsEnabledFlow: StateFlow<Boolean> = _devDiagnosticsEnabledFlow.asStateFlow()

  fun setDevDiagnosticsEnabled(enabled: Boolean) {
    _devDiagnosticsEnabledFlow.value = enabled
  }

  fun toggleDevDiagnostics(): Boolean {
    val next = !_devDiagnosticsEnabledFlow.value
    _devDiagnosticsEnabledFlow.value = next
    return next
  }

  fun getUserProfile(userId: String, email: String, authName: String?): UserProfileData {
    return userProfilesMap.getOrPut(userId) {
      val fallbackName = if (!authName.isNullOrBlank() && !authName.contains("@")) authName else {
        val nameFromEmail = email.substringBefore("@")
        if (nameFromEmail.isNotBlank()) nameFromEmail.replaceFirstChar { it.uppercase() } else "Traveler"
      }
      UserProfileData(
        userId = userId,
        displayName = fallbackName,
        username = "@" + email.substringBefore("@").lowercase(),
        bio = "Exploring Incredible India with RoamingIQ ${AppVersionInfo.shortVersion}",
        photoUrl = "",
        email = email,
        travelStyle = "Solo & Explorer",
        homeCity = "Pune, Maharashtra",
        preferredSeason = "Monsoon & Winter",
        totalKmExplored = 2450,
        visitedDestinations = listOf("Mahabaleshwar", "Alibaug", "Lonavala", "Ganpatipule", "Goa"),
        isVerified = true
      )
    }
  }

  fun updateUserProfile(
    userId: String,
    displayName: String,
    username: String,
    bio: String,
    travelStyle: String = "Solo & Explorer",
    homeCity: String = "Pune, Maharashtra",
    preferredSeason: String = "Monsoon & Winter"
  ) {
    val profile = userProfilesMap[userId]
    if (profile != null) {
      profile.displayName = displayName.ifBlank { "Traveler" }
      profile.username = username
      profile.bio = bio
      profile.travelStyle = travelStyle
      profile.homeCity = homeCity
      profile.preferredSeason = preferredSeason
      val bearer = authBearerOrNull()
      if (activeEnvironment != AppEnvironment.DEMO && bearer != null) {
        scope.launch(Dispatchers.IO) {
          try {
            val safeAvatar = profile.photoUrl.takeIf { it.startsWith("https://") }
            BackendClient.getApi(aiEngineSettings.backendUrl).updateMyProfile(
              token = bearer,
              request = BackendUpdateProfileRequest(
                full_name = profile.displayName,
                bio = profile.bio,
                avatar_url = safeAvatar
              )
            )
          } catch (e: Exception) {
            Log.w("RoamingRepository", "FastAPI profile sync failed: ${BackendClient.parseApiError(e)}")
          }
        }
      }
    }
  }

  fun addVisitedDestination(userId: String, destination: String) {
    val profile = userProfilesMap[userId]
    if (profile != null && destination.isNotBlank()) {
      val trimmed = destination.trim()
      if (!profile.visitedDestinations.contains(trimmed)) {
        profile.visitedDestinations = profile.visitedDestinations + trimmed
        profile.totalKmExplored += 320
      }
    }
  }

  fun clearUserProfile(userId: String) {
    userProfilesMap.remove(userId)
  }

  private fun isTerminalBookingStatus(status: String): Boolean {
    val upper = status.trim().uppercase()
    return upper in setOf("CANCELLED", "CANCELED", "REJECTED", "REFUNDED", "EXPIRED", "FAILED")
  }

  private fun isPendingBookingStatus(status: String): Boolean {
    val upper = status.trim().uppercase()
    return upper.contains("PENDING") ||
      upper.contains("AWAITING") ||
      upper == "REQUESTED"
  }

  private fun isCompletedOrConfirmedStatus(status: String): Boolean {
    val upper = status.trim().uppercase()
    return upper in setOf("CONFIRMED", "PAID", "COMPLETED", "ACCEPTED", "UPCOMING")
  }

  /**
   * Single source of truth for active bookings used by BOTH Profile stats and My Trips (Step 1.6).
   * Counts all user bookings excluding cancelled/rejected/refunded/expired states.
   */
  fun getActiveBookingsForUser(userId: String?): List<BookingRecord> {
    return getBookingsForUser(userId).filter { !isTerminalBookingStatus(it.status) }
  }

  fun getUserStats(userId: String): UserStats {
    val userBookings = getBookingsForUser(userId)
    val activeUserBookings = userBookings.filter { !isTerminalBookingStatus(it.status) }
    val tripsTaken = userBookings.count { isCompletedOrConfirmedStatus(it.status) }
    val upcomingTrips = activeUserBookings.count { !it.status.equals("Completed", true) }
    val activeBookings = activeUserBookings.size
    val pendingRequests = activeUserBookings.count { isPendingBookingStatus(it.status) }
    val savedItitCount = savedItineraries.size
    val savedTotal = activeUserBookings.sumOf { (it.amountPaidInr * 0.1).toInt() }
    val profile = userProfilesMap[userId]
    val userPosts = posts.count { post ->
      post.authorId.equals(userId, ignoreCase = true) ||
        (!profile?.displayName.isNullOrBlank() && post.authorName.equals(profile?.displayName, ignoreCase = true))
    }
    return UserStats(
      tripsTaken = tripsTaken,
      upcomingTrips = upcomingTrips,
      activeBookings = activeBookings,
      pendingRequests = pendingRequests,
      savedItineraries = savedItitCount,
      savedTotalInr = savedTotal,
      communityPosts = userPosts,
      followers = profile?.followersCount ?: 0,
      following = profile?.followingCount ?: 0,
      createdGroups = profile?.createdGroupsCount ?: 0
    )
  }

  fun validateServerAuthorization(actorRole: String, actorId: String, action: String, targetResourceId: String?): Boolean {
    if (activeEnvironment == AppEnvironment.DEMO) return false
    val roleUpper = actorRole.uppercase()
    if (roleUpper == "DEMO_EXPLORER") return false
    when (roleUpper) {
      "ADMIN", "SUPERADMIN" -> {
        return activeEnvironment.allowsStaffPortals
      }
      "OPERATOR" -> {
        if (!activeEnvironment.allowsStaffPortals) return false
        val op = operators.find { it.operatorId == actorId }
        if (op == null || op.status != "APPROVED") {
          return false
        }
        if (action.equals("ADMIN_DASHBOARD", true) || action.equals("APPROVE_OPERATOR", true) || action.equals("GLOBAL_CMS", true)) {
          return false
        }
        if (targetResourceId != null && (action.equals("MANAGE_PROPERTY", true) || action.equals("UPDATE_PROPERTY", true))) {
          val stay = stays.find { it.id == targetResourceId }
          val bus = buses.find { it.id == targetResourceId }
          if (stay != null && stay.operatorId != actorId && stay.assignedOperatorId != actorId) return false
          if (bus != null && bus.operatorId != actorId) return false
        }
        return true
      }
      "CUSTOMER", "TRAVELER" -> {
        if (action.equals("ADMIN_DASHBOARD", true) || action.equals("MANAGE_USERS", true) || action.equals("APPROVE_OPERATOR", true) || action.equals("GLOBAL_CMS", true) || action.equals("CREATE_PROPERTY", true) || action.equals("MANAGE_PROPERTY", true)) {
          return false
        }
        return true
      }
      else -> return false
    }
  }

  var currentSessionUser: UserProfileData? = null
  var currentSessionRole: String = "GUEST" // CUSTOMER, OPERATOR, ADMIN, GUEST
  var currentOperatorId: String? = null

  private val _isBackendAuthenticatedFlow = MutableStateFlow(false)
  val isBackendAuthenticatedFlow: StateFlow<Boolean> = _isBackendAuthenticatedFlow.asStateFlow()

  private val _sessionExpiredEvents = MutableStateFlow(0L)
  val sessionExpiredEvents: StateFlow<Long> = _sessionExpiredEvents.asStateFlow()

  private fun authBearerOrNull(): String? {
    val raw = backendAuthToken?.takeIf { it.isNotBlank() } ?: AuthSessionStore.getToken()
    if (raw.isNullOrBlank()) return null
    return if (raw.startsWith("Bearer ", ignoreCase = true)) raw else "Bearer $raw"
  }

  private fun handleAuthHttpFailure(
    t: Throwable,
    expireOnForbidden: Boolean = false,
    parsedMessage: String? = null
  ) {
    val code = BackendClient.extractHttpErrorCode(t)
    val isBankSignatureError = code == 401 && parsedMessage?.contains("signature", ignoreCase = true) == true
    if ((code == 401 && !isBankSignatureError) || (expireOnForbidden && code == 403)) {
      logout()
      _sessionExpiredEvents.value = System.currentTimeMillis()
    }
  }

  private fun applyAuthenticatedSession(
    token: String,
    userId: String,
    email: String,
    fullName: String,
    role: String,
    operatorId: String?
  ) {
    val cleanRole = role.uppercase().ifBlank { "CUSTOMER" }
    backendAuthToken = token
    currentSessionRole = cleanRole
    currentOperatorId = if (cleanRole == "OPERATOR") operatorId else null
    currentSessionUser = when (cleanRole) {
      "ADMIN", "SUPERADMIN" -> UserProfileData(
        userId = userId,
        displayName = fullName.ifBlank { "RoamingIQ Administrator" },
        username = "@admin_central",
        bio = "Platform Operations & Governance",
        photoUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200",
        email = email
      )
      "OPERATOR" -> UserProfileData(
        userId = operatorId ?: userId,
        displayName = fullName.ifBlank { "Verified Partner" },
        username = "@${operatorId ?: userId}",
        bio = "Partner on RoamingIQ",
        photoUrl = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=200",
        email = email
      )
      else -> getUserProfile(userId, email, fullName.ifBlank { null }).apply {
        if (fullName.isNotBlank()) displayName = fullName
      }
    }
    if (activeEnvironment.allowsPersistentAuth) {
      AuthSessionStore.saveSession(
        StoredAuthSession(
          token = token,
          userId = userId,
          email = email,
          fullName = fullName,
          role = cleanRole,
          operatorId = currentOperatorId,
          environmentId = activeEnvironment.id
        )
      )
    }
    _isBackendAuthenticatedFlow.value =
      activeEnvironment != AppEnvironment.DEMO && token.isNotBlank() && cleanRole != "GUEST"
    if (_isBackendAuthenticatedFlow.value) {
      FcmNotificationManager.syncCurrentTokenInBackground()
    }
  }

  @Deprecated("Use activeEnvironment == AppEnvironment.DEMO or isDemoMode")
  val isPreviewDemoMode: Boolean
    get() = activeEnvironment == AppEnvironment.DEMO

  @Synchronized
  fun switchEnvironment(target: AppEnvironment, clearSession: Boolean = true) {
    val changed = activeEnvironment != target
    _activeEnvironmentFlow.value = target
    AuthSessionStore.setActiveEnvironment(target)

    if (clearSession || changed) {
      backendAuthToken = null
      currentSessionUser = null
      currentSessionRole = "GUEST"
      currentOperatorId = null
      _isBackendAuthenticatedFlow.value = false
      _adminUsersFlow.value = emptyList()
      remoteSyncStarted.set(false)
    }

    if (target == AppEnvironment.DEMO) {
      // Scrub any real customer records / payment records from in-memory Demo view
      _isBackendAuthenticatedFlow.value = false
      bookings.removeAll { !it.bookingId.startsWith("DEMO-") }
      directUpiTransactions.clear()
      _directUpiTransactionsFlow.value = emptyList()
      financialLedger.clear()
      _financialLedgerFlow.value = emptyList()
    } else {
      // Leaving DEMO: remove simulated demo bookings and restore persisted environment session if available
      bookings.removeAll { it.bookingId.startsWith("DEMO-") }
      if (!clearSession && target.allowsPersistentAuth) {
        val stored = AuthSessionStore.loadSession()
        if (stored != null) {
          backendAuthToken = stored.token
          currentSessionRole = stored.role
          currentOperatorId = stored.operatorId
          _isBackendAuthenticatedFlow.value = stored.token.isNotBlank() && stored.role != "GUEST"
        }
      }
    }
    _bookingsFlow.value = bookings.toList()
  }

  /**
   * Public Exploration Mode (DEMO):
   * - Transient, non-persisted session (`DEMO_EXPLORER`, never saved to disk)
   * - Simulated bookings only (no RIQ506713 legacy customer leak, no real payment processing, no DB writes)
   */
  @Synchronized
  fun enterDemoMode() {
    switchEnvironment(AppEnvironment.DEMO, clearSession = true)
    _isBackendAuthenticatedFlow.value = false
    currentSessionRole = "DEMO_EXPLORER"
    currentOperatorId = null
    currentSessionUser = UserProfileData(
      userId = "demo_explorer",
      displayName = "Demo Traveler",
      username = "@demo_explorer",
      bio = "Exploring RoamingIQ Demo",
      photoUrl = "",
      email = "demo@roamingiq.example"
    )
    if (bookings.none { it.bookingId.startsWith("DEMO-") }) {
      bookings.add(
        BookingRecord(
          bookingId = "DEMO-BK-501",
          userId = "demo_explorer",
          itemTitle = "Konkan Coastal Heritage Escape (Sample)",
          category = "PACKAGE",
          amountPaidInr = 12500,
          status = "SIMULATED",
          date = "2026-12-15 - 2026-12-18",
          referenceNumber = "DEMO-REF-501",
          operatorId = "op_demo",
          datesSubtitle = "15 Dec - 18 Dec • Simulated Demo",
          guestName = "Demo Traveler",
          paymentMode = "SIMULATED_NO_PAYMENT",
          adminNotes = "Simulated booking created inside Demo Mode. No real payment or database record exists."
        )
      )
      _bookingsFlow.value = bookings.toList()
    }
    Log.i("RoamingRepository", "Entered isolated DEMO environment (transient explorer, simulated data only).")
  }

  fun enterPreviewDemoMode() {
    enterDemoMode()
  }

  fun enterPreviewMode() {
    switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
    startRemoteSyncIfNeeded()
    Log.i("RoamingRepository", "Entered isolated PREVIEW environment.")
  }

  @androidx.annotation.VisibleForTesting
  internal fun setAuthenticatedTestSession(
    userId: String,
    email: String,
    fullName: String,
    role: String = "CUSTOMER",
    operatorId: String? = null,
    token: String = "test_backend_jwt"
  ) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
    }
    applyAuthenticatedSession(token, userId, email, fullName, role, operatorId)
  }

  private suspend fun ensureGatewayHealthChecked() {
    val env = activeEnvironment
    if (env == AppEnvironment.DEMO) return
    if (!BackendClient.isRemoteGatewayHealthy(env)) {
      try {
        BackendClient.verifyBackendConnectivity(
          customUrl = aiEngineSettings.backendUrl.takeIf { it.isNotBlank() },
          env = env
        )
      } catch (_: Exception) {
      }
    }
  }

  suspend fun loginCustomerBackend(email: String, password: String): Pair<Boolean, String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val cleanEmail = email.trim().lowercase()
      if (cleanEmail.isBlank() || password.isBlank()) {
        return@withContext Pair(false, "Please enter both email and password.")
      }
      return@withContext try {
        // DIR-01: RoamingIQ FastAPI + PostgreSQL is the sole account authentication authority.
        // Never invoke Firebase Auth before FastAPI login and never fail because Firebase is configured or unavailable.
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl)
          .loginCustomer(BackendLoginRequest(email = cleanEmail, password = password))
        val uid = resp.user_id?.takeIf { it.isNotBlank() }
        val tok = resp.token.takeIf { it.isNotBlank() }
        if (uid == null || tok == null) {
          Pair(false, "Authentication server returned an incomplete session.")
        } else {
          val display = resp.full_name?.takeIf { it.isNotBlank() } ?: cleanEmail.substringBefore("@")
          applyAuthenticatedSession(
            token = tok,
            userId = uid,
            email = resp.email.ifBlank { cleanEmail },
            fullName = display,
            role = resp.role.ifBlank { "CUSTOMER" },
            operatorId = resp.operator_id
          )
          ensureGatewayHealthChecked()
          Pair(true, "Welcome back, $display!")
        }
      } catch (e: Exception) {
        Pair(false, BackendClient.parseApiError(e))
      }
    }

  suspend fun registerCustomerBackend(
    email: String,
    password: String,
    fullName: String,
    phone: String = ""
  ): Pair<Boolean, String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val cleanEmail = email.trim().lowercase()
    val cleanName = fullName.trim()
    if (cleanEmail.isBlank() || password.isBlank() || cleanName.isBlank()) {
      return@withContext Pair(false, "Please fill in all required registration fields.")
    }
    return@withContext try {
      // DIR-01: RoamingIQ FastAPI + PostgreSQL is the sole account registration authority.
      // Never invoke Firebase Auth before FastAPI registration and never fail because Firebase is configured or unavailable.
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).registerCustomer(
        BackendRegisterRequest(
          email = cleanEmail,
          password = password,
          full_name = cleanName,
          phone = phone.trim()
        )
      )
      val uid = resp.user_id?.takeIf { it.isNotBlank() }
      val tok = resp.token.takeIf { it.isNotBlank() }
      if (uid == null || tok == null) {
        Pair(false, "Registration server did not issue a valid session token.")
      } else {
        applyAuthenticatedSession(
          token = tok,
          userId = uid,
          email = resp.email.ifBlank { cleanEmail },
          fullName = resp.full_name?.ifBlank { cleanName } ?: cleanName,
          role = "CUSTOMER",
          operatorId = null
        )
        ensureGatewayHealthChecked()
        Pair(true, "Account created successfully. Welcome, $cleanName!")
      }
    } catch (e: Exception) {
      Pair(false, BackendClient.parseApiError(e))
    }
  }

  suspend fun exchangeFirebaseTokenBackend(
    idToken: String,
    fullName: String? = null,
    phone: String? = null
  ): Pair<Boolean, String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (idToken.isBlank()) {
      return@withContext Pair(false, "Firebase ID token is required.")
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).exchangeFirebaseToken(
        BackendFirebaseExchangeRequest(
          id_token = idToken.trim(),
          full_name = fullName?.trim(),
          phone = phone?.trim()
        )
      )
      val uid = resp.user_id?.takeIf { it.isNotBlank() }
      val tok = resp.token.takeIf { it.isNotBlank() }
      if (uid == null || tok == null) {
        Pair(false, "Authentication server returned an incomplete session.")
      } else {
        val display = resp.full_name?.takeIf { it.isNotBlank() } ?: "Traveler"
        applyAuthenticatedSession(
          token = tok,
          userId = uid,
          email = resp.email,
          fullName = display,
          role = resp.role.ifBlank { "CUSTOMER" },
          operatorId = resp.operator_id
        )
        ensureGatewayHealthChecked()
        Pair(true, "Welcome back, $display!")
      }
    } catch (e: Exception) {
      Pair(false, BackendClient.parseApiError(e))
    }
  }

  suspend fun loginAdminBackend(email: String, password: String): Pair<Boolean, String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val cleanEmail = email.trim().lowercase()
      if (cleanEmail.isBlank() || password.isBlank()) {
        return@withContext Pair(false, "Please enter administrator email and password.")
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl)
          .loginAdmin(BackendLoginRequest(email = cleanEmail, password = password))
        val uid = resp.user_id?.takeIf { it.isNotBlank() }
        val tok = resp.token.takeIf { it.isNotBlank() }
        val normalizedRole = resp.role.trim().uppercase()
        val isAdminRole = normalizedRole == "ADMIN" || normalizedRole == "SUPERADMIN"
        if (uid == null || tok == null || !isAdminRole) {
          Pair(false, "Administrator privileges could not be verified.")
        } else {
          applyAuthenticatedSession(
            token = tok,
            userId = uid,
            email = resp.email.ifBlank { cleanEmail },
            fullName = resp.full_name?.ifBlank { "Central Administrator" } ?: "Central Administrator",
            role = normalizedRole,
            operatorId = null
          )
          ensureGatewayHealthChecked()
          Pair(true, "Authorized Administrator Session")
        }
      } catch (e: Exception) {
        Pair(false, BackendClient.parseApiError(e))
      }
    }

  suspend fun loginOperatorBackend(email: String, password: String): Triple<Boolean, String, String?> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val cleanEmail = email.trim().lowercase()
      if (cleanEmail.isBlank() || password.isBlank()) {
        return@withContext Triple(false, "Please enter registered operator email and password.", null)
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl)
          .loginOperator(BackendLoginRequest(email = cleanEmail, password = password))
        val opId = resp.operator_id?.takeIf { it.isNotBlank() }
        val tok = resp.token.takeIf { it.isNotBlank() }
        val isOperatorRole = resp.role.isBlank() || resp.role.equals("OPERATOR", ignoreCase = true)
        if (opId == null || tok == null || !isOperatorRole) {
          Triple(false, "Operator credentials were not verified.", null)
        } else {
          val bizName = resp.business_name?.takeIf { it.isNotBlank() }
            ?: resp.full_name?.takeIf { it.isNotBlank() }
            ?: opId
          val resolvedEmail = resp.email.ifBlank { cleanEmail }
          synchronized(this@RoamingRepository) {
            val existingOp = operators.find { it.operatorId == opId }
            if (existingOp != null) {
              existingOp.status = "APPROVED"
            } else {
              operators.add(
                OperatorProfile(
                  operatorId = opId,
                  businessName = bizName,
                  category = resp.category?.ifBlank { "Travel Operator" } ?: "Travel Operator",
                  contactName = bizName,
                  contactEmail = resolvedEmail,
                  status = "APPROVED"
                )
              )
            }
            _operatorsFlow.value = operators.toList()
          }
          applyAuthenticatedSession(
            token = tok,
            userId = opId,
            email = resolvedEmail,
            fullName = bizName,
            role = "OPERATOR",
            operatorId = opId
          )
          ensureGatewayHealthChecked()
          Triple(true, "Welcome $bizName", opId)
        }
      } catch (e: Exception) {
        Triple(false, BackendClient.parseApiError(e), null)
      }
    }

  suspend fun restoreSessionBackend(): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("No persisted session token"))
    return@withContext try {
      val meResp = BackendClient.getApi(aiEngineSettings.backendUrl).getMe(bearer)
      val user = meResp.user
      if (user == null || user.user_id.isBlank()) {
        logout()
        return@withContext Result.failure(IllegalStateException("Invalid user profile returned by /auth/me"))
      }
      val rawToken = bearer.removePrefix("Bearer ").trim()
      val effectiveRole = user.role.uppercase().ifBlank { "CUSTOMER" }
      if (effectiveRole == "OPERATOR" && user.operator_id.isNullOrBlank()) {
        logout()
        return@withContext Result.failure(IllegalStateException("Operator session missing operator_id"))
      }
      applyAuthenticatedSession(
        token = rawToken,
        userId = user.user_id,
        email = user.email,
        fullName = user.full_name,
        role = effectiveRole,
        operatorId = user.operator_id
      )
      if (!BackendClient.isRemoteGatewayHealthy(activeEnvironment)) {
        try {
          BackendClient.verifyBackendConnectivity(
            customUrl = aiEngineSettings.backendUrl.takeIf { it.isNotBlank() },
            env = activeEnvironment
          )
        } catch (_: Exception) {
        }
      }
      Result.success(effectiveRole)
    } catch (e: Exception) {
      val code = BackendClient.extractHttpErrorCode(e)
      if (code == 401 || code == 403) {
        logout()
      }
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  fun logout() {
    val prevBearer = authBearerOrNull()
    val prevUserId = currentSessionUser?.userId?.takeIf { it.isNotBlank() }
    if (!prevBearer.isNullOrBlank() && !prevUserId.isNullOrBlank() && activeEnvironment != AppEnvironment.DEMO) {
      FcmNotificationManager.unregisterOnLogoutInBackground(prevBearer, prevUserId)
    } else {
      FcmNotificationManager.clearCachedRegistration()
    }
    backendAuthToken = null
    currentSessionUser = null
    currentSessionRole = "GUEST"
    currentOperatorId = null
    _isBackendAuthenticatedFlow.value = false
    bookings.removeAll { it.bookingId.startsWith("DEMO-") }
    _bookingsFlow.value = bookings.toList()
    AuthSessionStore.clear()
    if (activeEnvironment == AppEnvironment.DEMO) {
      val fallbackEnv = AppEnvironment.resolveDefaultEnvironment()
      _activeEnvironmentFlow.value = fallbackEnv
      AuthSessionStore.setActiveEnvironment(fallbackEnv)
    }
  }

  fun getBookingsForUser(userId: String?): List<BookingRecord> {
    val activeUser = currentSessionUser
    val targetUid = userId?.takeIf { it.isNotBlank() } ?: activeUser?.userId ?: return emptyList()

    return bookings.filter { record ->
      record.userId.equals(targetUid, ignoreCase = true) ||
        (activeUser != null && activeUser.userId.equals(targetUid, ignoreCase = true) &&
          activeUser.email.isNotBlank() && record.userId.equals(activeUser.email, ignoreCase = true))
    }.distinctBy { it.bookingId }
  }

  fun getBookingsForOperator(operatorId: String?): List<BookingRecord> {
    if (operatorId.isNullOrBlank()) return emptyList()
    return bookings.filter { it.operatorId == operatorId }
  }

  private fun mapBackendPackage(dto: BackendPackageItem): TravelPackage {
    val mappedDepartures = dto.departures.mapIndexed { idx, d ->
      PackageDeparture(
        id = "${dto.id}_dep_$idx",
        departureDate = d.departure_date,
        availableSlots = d.available_slots,
        totalCapacity = d.total_capacity,
        status = d.status,
        priceInr = if (dto.discounted_price_inr > 0) dto.discounted_price_inr else dto.price_inr
      )
    }
    val galleryList = dto.gallery.ifEmpty { listOfNotNull(dto.cover_image_url.takeIf { it.isNotBlank() }) }
    return TravelPackage(
      id = dto.id,
      title = dto.title,
      destination = dto.destination,
      durationDays = dto.duration_days,
      priceInr = dto.price_inr,
      category = dto.category,
      organizer = "RoamingIQ Expeditions",
      imageUrl = dto.cover_image_url.ifBlank { galleryList.firstOrNull() ?: "" },
      maxGroupSize = dto.max_group_size,
      bookedCount = dto.booked_count,
      itineraryDays = emptyList(),
      inclusions = dto.inclusions,
      exclusions = dto.exclusions,
      startDate = mappedDepartures.firstOrNull()?.departureDate ?: "2026-11-28",
      description = dto.description,
      discountedPriceInr = if (dto.discounted_price_inr > 0) dto.discounted_price_inr else dto.price_inr,
      originalPriceInr = dto.price_inr,
      gallery = galleryList,
      galleryUrls = galleryList,
      highlights = dto.highlights,
      terms = dto.terms,
      cancellationPolicy = dto.cancellation_policy,
      minGroupSize = dto.min_group_size,
      isFeatured = dto.is_featured,
      isTrending = dto.is_trending,
      isRecommended = dto.is_recommended,
      status = dto.status,
      bookingDeadlineDays = dto.booking_deadline_days,
      departures = mappedDepartures
    )
  }

  private fun mapBackendBooking(dto: BackendBookingRecord): BookingRecord {
    return BookingRecord(
      bookingId = dto.id,
      userId = dto.user_id,
      itemTitle = dto.item_title,
      category = dto.category,
      amountPaidInr = dto.amount_paid_inr,
      status = dto.status,
      date = dto.date,
      referenceNumber = dto.reference_number,
      operatorId = dto.operator_id,
      datesSubtitle = "${dto.date} • ${dto.passenger_count ?: 1} Guest(s)",
      guestName = dto.guest_name,
      itemId = dto.item_id,
      subItemId = dto.sub_item_id ?: "",
      quantity = dto.passenger_count ?: 1,
      paymentMode = dto.payment_mode ?: "UNPAID"
    )
  }

  suspend fun fetchPackagesFromBackend(
    category: String? = null,
    search: String? = null
  ): Result<List<TravelPackage>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listPackages(
        category = category?.takeIf { it != "All" && it.isNotBlank() },
        search = search?.takeIf { it.isNotBlank() }
      )
      val mapped = resp.packages.map { dto ->
        val base = mapBackendPackage(dto)
        if (savedPackageIds.contains(base.id)) base.copy(isFavourite = true) else base
      }
      synchronized(this@RoamingRepository) {
        val isUnfiltered = (category.isNullOrBlank() || category.equals("All", true)) && search.isNullOrBlank()
        if (isUnfiltered) {
          packages.clear()
          packages.addAll(mapped)
        } else if (mapped.isNotEmpty()) {
          mapped.forEach { pkg ->
            val idx = packages.indexOfFirst { it.id == pkg.id }
            if (idx >= 0) packages[idx] = pkg else packages.add(0, pkg)
          }
        }
        _packagesFlow.value = packages.toList()
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchPackageDetailFromBackend(packageId: String): Result<TravelPackage> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val dto = BackendClient.getApi(aiEngineSettings.backendUrl).getPackageDetail(packageId)
        val raw = mapBackendPackage(dto)
        val mapped = if (savedPackageIds.contains(raw.id)) raw.copy(isFavourite = true) else raw
        synchronized(this@RoamingRepository) {
          val idx = packages.indexOfFirst { it.id == mapped.id }
          if (idx >= 0) packages[idx] = mapped else packages.add(0, mapped)
          _packagesFlow.value = packages.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun createPackageBookingWithBackend(
    packageId: String,
    itemTitle: String,
    operatorId: String,
    travelDate: String,
    passengerCount: Int,
    guestName: String,
    guestPhone: String,
    amountInr: Int,
    notes: String = "",
    paymentMode: String = "UNPAID"
  ): Result<BookingRecord> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      val simId = "DEMO-BK-${System.currentTimeMillis() % 1000000}"
      val simRecord = BookingRecord(
        bookingId = simId,
        userId = currentSessionUser?.userId ?: "demo_explorer",
        itemTitle = "$itemTitle (Simulated)",
        category = "PACKAGE",
        amountPaidInr = amountInr,
        status = "SIMULATED",
        date = travelDate,
        referenceNumber = "DEMO-REF-${simId.takeLast(4)}",
        operatorId = "op_demo",
        datesSubtitle = "$travelDate • ${passengerCount.coerceAtLeast(1)} Guest(s) • Demo",
        guestName = guestName.trim().ifBlank { "Demo Traveler" },
        itemId = packageId,
        subItemId = "",
        quantity = passengerCount.coerceAtLeast(1),
        paymentMode = "SIMULATED_NO_PAYMENT",
        adminNotes = "Simulated Demo booking. No backend request, payment, or Firestore write occurred."
      )
      synchronized(this@RoamingRepository) {
        addBooking(simRecord)
      }
      return@withContext Result.success(simRecord)
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to create a booking."))
    val activeUid = currentSessionUser?.userId ?: AuthSessionStore.loadSession()?.userId
      ?: return@withContext Result.failure(IllegalStateException("Authenticated user session missing."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createBooking(
        token = bearer,
        request = CreateBookingRequest(
          item_id = packageId,
          item_title = itemTitle,
          category = "PACKAGE",
          amount_paid_inr = amountInr,
          operator_id = operatorId.ifBlank { "op_packages" },
          date = travelDate,
          guest_name = guestName.trim(),
          sub_item_id = "",
          payment_mode = paymentMode,
          passenger_count = passengerCount.coerceAtLeast(1),
          passenger_phone = guestPhone.trim(),
          notes = notes.trim()
        )
      )
      val record = BookingRecord(
        bookingId = resp.booking_id,
        userId = activeUid,
        itemTitle = itemTitle,
        category = "PACKAGE",
        amountPaidInr = amountInr,
        status = resp.booking_status.ifBlank { "REQUESTED" },
        date = travelDate,
        referenceNumber = resp.reference_number.ifBlank { resp.booking_id },
        operatorId = operatorId.ifBlank { "op_packages" },
        datesSubtitle = "$travelDate • $passengerCount Guest(s)",
        guestName = guestName.trim(),
        itemId = packageId,
        subItemId = "",
        quantity = passengerCount.coerceAtLeast(1),
        paymentMode = paymentMode
      )
      synchronized(this@RoamingRepository) {
        addBooking(record)
      }
      Result.success(record)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  @Synchronized
  fun mergeBackendAndLegacyBookings(
    backendBookings: List<BookingRecord>,
    legacyBookings: List<BookingRecord>
  ): List<BookingRecord> {
    val result = mutableListOf<BookingRecord>()
    val seenIds = mutableSetOf<String>()
    val seenRefs = mutableSetOf<String>()

    backendBookings.forEach { rec ->
      result.add(rec)
      if (rec.bookingId.isNotBlank()) seenIds.add(rec.bookingId.uppercase())
      if (rec.referenceNumber.isNotBlank()) seenRefs.add(rec.referenceNumber.uppercase())
    }

    legacyBookings.forEach { legacy ->
      val idKey = legacy.bookingId.trim().uppercase()
      val refKey = legacy.referenceNumber.trim().uppercase()
      val isDuplicate = (idKey.isNotBlank() && seenIds.contains(idKey)) ||
        (refKey.isNotBlank() && seenRefs.contains(refKey))
      if (!isDuplicate) {
        val safeStatus = FirestoreRepository.sanitizeLegacyBookingStatus(legacy.status)
        val safeLegacy = legacy.copy(
          status = safeStatus,
          paymentMode = legacy.paymentMode.ifBlank { "LEGACY_FIRESTORE_READ_ONLY" },
          adminNotes = legacy.adminNotes.ifBlank {
            "Recovered read-only from legacy Firestore database (ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40). Unverified payment state."
          }
        )
        result.add(safeLegacy)
        if (idKey.isNotBlank()) seenIds.add(idKey)
        if (refKey.isNotBlank()) seenRefs.add(refKey)
      }
    }
    return result
  }

  suspend fun fetchBookingsFromBackend(category: String? = null): Result<List<BookingRecord>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to load bookings."))
      return@withContext try {
        val list = BackendClient.getApi(aiEngineSettings.backendUrl)
          .listBookings(bearer, category?.takeIf { it != "All" && it.isNotBlank() })
        val backendMapped = list.map { mapBackendBooking(it) }
        val legacyList = try {
          FirestoreRepository.fetchLegacyBookingsReadOnly()
        } catch (_: Exception) {
          emptyList()
        }
        val filteredLegacy = if (category.isNullOrBlank() || category.equals("All", ignoreCase = true)) {
          legacyList
        } else {
          legacyList.filter { it.category.equals(category, ignoreCase = true) }
        }
        val merged = mergeBackendAndLegacyBookings(backendMapped, filteredLegacy)
        synchronized(this@RoamingRepository) {
          val activeUid = currentSessionUser?.userId
          if (category == null && !activeUid.isNullOrBlank()) {
            bookings.removeAll { it.userId.equals(activeUid, ignoreCase = true) }
          }
          merged.forEach { rec ->
            val idx = bookings.indexOfFirst {
              it.bookingId.equals(rec.bookingId, ignoreCase = true) ||
                (rec.referenceNumber.isNotBlank() && it.referenceNumber.equals(rec.referenceNumber, ignoreCase = true))
            }
            if (idx >= 0) bookings[idx] = rec else bookings.add(rec)
          }
          _bookingsFlow.value = bookings.toList()
        }
        Result.success(merged)
      } catch (e: Exception) {
        val code = BackendClient.extractHttpErrorCode(e)
        handleAuthHttpFailure(e, expireOnForbidden = false)
        if (code == 401 || code == 403) {
          Result.failure(Exception(BackendClient.parseApiError(e), e))
        } else {
          val legacyList = try { FirestoreRepository.fetchLegacyBookingsReadOnly() } catch (_: Exception) { emptyList() }
          val combined = (legacyList + bookings).distinctBy { it.bookingId }
          if (combined.isNotEmpty()) {
            Result.success(combined)
          } else {
            Result.failure(Exception(BackendClient.parseApiError(e), e))
          }
        }
      }
    }

  suspend fun fetchBookingDetailFromBackend(bookingId: String): Result<BookingRecord> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
      return@withContext try {
        val dto = BackendClient.getApi(aiEngineSettings.backendUrl).getBookingDetail(bearer, bookingId)
        val mapped = mapBackendBooking(dto)
        synchronized(this@RoamingRepository) {
          val idx = bookings.indexOfFirst { it.bookingId == mapped.bookingId }
          if (idx >= 0) bookings[idx] = mapped else bookings.add(0, mapped)
          _bookingsFlow.value = bookings.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun cancelBookingWithBackend(
    bookingId: String,
    reason: String = "Cancelled by traveler"
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).updateBookingStatus(
        token = bearer,
        bookingId = bookingId,
        request = UpdateBookingStatusRequest(status = "CANCELLED", reason = reason)
      )
      synchronized(this@RoamingRepository) {
        cancelBooking(bookingId)
      }
      Result.success(true)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchBookingInvoiceFromBackend(bookingId: String): Result<PackageInvoice> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to fetch invoice."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getBookingInvoice(bearer, bookingId)
        val invDto = resp.invoice
          ?: return@withContext Result.failure(IllegalStateException("Invoice not yet issued for booking $bookingId."))
        val mapped = PackageInvoice(
          invoiceNumber = invDto.invoice_number,
          bookingId = invDto.booking_id,
          customerName = invDto.customer_name,
          packageName = invDto.item_title,
          dateIssued = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date((invDto.issued_at * 1000.0).toLong().takeIf { it > 0L } ?: System.currentTimeMillis())),
          basePriceInr = invDto.base_amount_inr,
          taxAmountInr = invDto.tax_amount_inr,
          feeAmountInr = invDto.fee_amount_inr,
          totalPaidInr = invDto.total_amount_inr,
          paymentStatus = invDto.payment_status
        )
        synchronized(this@RoamingRepository) {
          val idx = packageInvoices.indexOfFirst { it.bookingId == mapped.bookingId }
          if (idx >= 0) packageInvoices[idx] = mapped else packageInvoices.add(0, mapped)
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  // =========================================================================
  // DIRECT UPI & PAYMENT RECONCILIATION BACKEND ARCHITECTURE
  // =========================================================================

  val upiAccountConfigs = mutableListOf(
    UpiAccountConfig(
      id = "upi_01",
      upiId = "roamingiq@ptyes",
      payeeName = "RoamingIQ",
      qrCodeUrl = "",
      isActive = true,
      isDefault = true,
      paymentInstructions = "Tap 'Pay with Google Pay' to pay directly to RoamingIQ (roamingiq@ptyes). Status remains Pending Verification until confirmed.",
      validityMinutes = 30,
      bankName = "Paytm Payments / Yes Bank UPI",
      accountType = "CURRENT"
    )
  )
  private val _upiAccountConfigsFlow = kotlinx.coroutines.flow.MutableStateFlow(upiAccountConfigs.toList())
  val upiAccountConfigsFlow: kotlinx.coroutines.flow.StateFlow<List<UpiAccountConfig>> = _upiAccountConfigsFlow

  val directUpiTransactions = mutableListOf(
    DirectUpiTransaction(
      transactionId = "UPI-TXN-982101",
      bookingId = "RIQ-HTL-774921",
      customerId = "user_01",
      customerName = "Akash Wanve",
      upiAccountId = "upi_01",
      upiIdUsed = "roamingiq@ptyes",
      payeeName = "RoamingIQ",
      amountInr = 12500,
      referenceNumber = "RIQ-HTL-774921",
      userSubmittedUtr = "430219842105",
      status = "AWAITING_VERIFICATION",
      createdAt = "2026-11-01 09:30 AM",
      transactionRef = "RIQHTL774921A",
      verificationStatus = "PENDING_VERIFICATION",
      paymentApp = "GOOGLE_PAY",
      paymentAppPackage = "com.google.android.apps.nbu.paisa.user",
      upiTxnId = "430219842105",
      gpayResponseStatus = "SUBMITTED",
      itemTitle = "Ocean Crest Beach Resort",
      category = "STAY",
      bookingStatus = "AWAITING_UPI_VERIFICATION"
    ),
    DirectUpiTransaction(
      transactionId = "UPI-TXN-982100",
      bookingId = "RIQ-BUS-883012",
      customerId = "user_02",
      customerName = "Priya Sharma",
      upiAccountId = "upi_01",
      upiIdUsed = "roamingiq@ptyes",
      payeeName = "RoamingIQ",
      amountInr = 1450,
      referenceNumber = "RIQ-BUS-883012",
      userSubmittedUtr = "430219842099",
      status = "VERIFIED",
      createdAt = "2026-10-31 04:15 PM",
      verifiedAt = "2026-10-31 04:20 PM",
      verifiedBy = "admin_01",
      matchedBankTransactionId = "UTR430219842099",
      transactionRef = "RIQBUS883012A",
      verificationStatus = "SUCCESS",
      paymentApp = "GOOGLE_PAY",
      paymentAppPackage = "com.google.android.apps.nbu.paisa.user",
      upiTxnId = "430219842099",
      gpayResponseStatus = "SUCCESS",
      itemTitle = "Mumbai to Goa Express Sleeper",
      category = "BUS",
      bookingStatus = "CONFIRMED"
    )
  )
  private val _directUpiTransactionsFlow = kotlinx.coroutines.flow.MutableStateFlow(directUpiTransactions.toList())
  val directUpiTransactionsFlow: kotlinx.coroutines.flow.StateFlow<List<DirectUpiTransaction>> = _directUpiTransactionsFlow

  private val _legacyRazorpayOrdersFlow = kotlinx.coroutines.flow.MutableStateFlow<List<BackendLegacyRazorpayOrderDto>>(emptyList())
  val legacyRazorpayOrdersFlow: kotlinx.coroutines.flow.StateFlow<List<BackendLegacyRazorpayOrderDto>> = _legacyRazorpayOrdersFlow

  private val _selectedPaymentAuditLogsFlow = kotlinx.coroutines.flow.MutableStateFlow<List<PaymentAuditLogEntry>>(emptyList())
  val selectedPaymentAuditLogsFlow: kotlinx.coroutines.flow.StateFlow<List<PaymentAuditLogEntry>> = _selectedPaymentAuditLogsFlow

  val bankIncomingTransactions = mutableListOf(
    BankIncomingTransaction(
      id = "BANK-FEED-101",
      utrNumber = "430219842099",
      creditedAmountInr = 1450,
      receivingUpiId = "roamingiq@ptyes",
      senderUpiId = "priya@okicici",
      transactionTimestamp = "2026-10-31 04:18 PM",
      status = "MATCHED_AND_RECONCILED",
      matchedUpiTxnId = "UPI-TXN-982100",
      matchedBookingId = "RIQ-BUS-883012"
    ),
    BankIncomingTransaction(
      id = "BANK-FEED-102",
      utrNumber = "430219842105",
      creditedAmountInr = 12500,
      receivingUpiId = "roamingiq@ptyes",
      senderUpiId = "akash@okaxis",
      transactionTimestamp = "2026-11-01 09:32 AM",
      status = "UNMATCHED",
      matchedUpiTxnId = null,
      matchedBookingId = null
    )
  )
  private val _bankIncomingTransactionsFlow = kotlinx.coroutines.flow.MutableStateFlow(bankIncomingTransactions.toList())
  val bankIncomingTransactionsFlow: kotlinx.coroutines.flow.StateFlow<List<BankIncomingTransaction>> = _bankIncomingTransactionsFlow

  val financialLedger = mutableListOf<FinancialLedgerEntry>()
  private val _financialLedgerFlow = kotlinx.coroutines.flow.MutableStateFlow(financialLedger.toList())
  val financialLedgerFlow: kotlinx.coroutines.flow.StateFlow<List<FinancialLedgerEntry>> = _financialLedgerFlow

  fun getRazorPayConfigStatus(): RazorPayConfigStatus {
    return RazorPayConfigStatus(
      keyId = "",
      isConfigured = false,
      isSandbox = false,
      statusMessage = "Google Pay Direct UPI Only (roamingiq@ptyes) — Client Gateway Disabled"
    )
  }

  fun getActiveUpiAccount(): UpiAccountConfig? {
    return upiAccountConfigs.find { it.isActive && it.isDefault }
      ?: upiAccountConfigs.find { it.isActive }
  }

  @Synchronized
  fun addUpiAccount(config: UpiAccountConfig, actorRole: String): Pair<Boolean, String> {
    if (actorRole != "ADMIN") {
      return Pair(false, "Unauthorized: Only Platform Admin can manage payment settings.")
    }
    if (config.isDefault) {
      upiAccountConfigs.forEach { it.isDefault = false }
    }
    upiAccountConfigs.add(config)
    _upiAccountConfigsFlow.value = upiAccountConfigs.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "ADD_UPI_ACCOUNT", "admin_01", "2026-11-01", "Added UPI account ${config.upiId}"))
    return Pair(true, "UPI Account '${config.upiId}' added successfully.")
  }

  @Synchronized
  fun updateUpiAccount(config: UpiAccountConfig, actorRole: String): Pair<Boolean, String> {
    if (actorRole != "ADMIN") {
      return Pair(false, "Unauthorized: Only Platform Admin can manage payment settings.")
    }
    val existing = upiAccountConfigs.find { it.id == config.id }
      ?: return Pair(false, "UPI Account not found.")
    val idx = upiAccountConfigs.indexOf(existing)
    if (config.isDefault) {
      upiAccountConfigs.forEach { it.isDefault = false }
    }
    upiAccountConfigs[idx] = config
    _upiAccountConfigsFlow.value = upiAccountConfigs.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "UPDATE_UPI_ACCOUNT", "admin_01", "2026-11-01", "Updated UPI account ${config.upiId}"))
    return Pair(true, "UPI Account '${config.upiId}' updated successfully.")
  }

  @Synchronized
  fun setDefaultUpiAccount(accountId: String, actorRole: String): Pair<Boolean, String> {
    if (actorRole != "ADMIN") {
      return Pair(false, "Unauthorized: Only Platform Admin can manage payment settings.")
    }
    val target = upiAccountConfigs.find { it.id == accountId }
      ?: return Pair(false, "UPI Account not found.")
    upiAccountConfigs.forEach { it.isDefault = (it.id == accountId) }
    target.isActive = true
    _upiAccountConfigsFlow.value = upiAccountConfigs.toList()
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "SET_DEFAULT_UPI", "admin_01", "2026-11-01", "Set default UPI account ${target.upiId}"))
    return Pair(true, "Default UPI set to '${target.upiId}'.")
  }

  @Synchronized
  fun initiateDirectUpiPayment(
    booking: BookingRecord,
    upiAccountId: String,
    userUtrNote: String = ""
  ): DirectUpiTransaction {
    if (activeEnvironment == AppEnvironment.DEMO) {
      throw IllegalStateException("Demo Mode: Real payments and Direct UPI transactions are disabled.")
    }
    val account = upiAccountConfigs.find { it.id == upiAccountId } ?: getActiveUpiAccount()
      ?: UpiAccountConfig("upi_01", "roamingiq@ptyes", "RoamingIQ", "", bankName = "Paytm Payments / Yes Bank UPI")

    val txnId = "UPI-TXN-${System.currentTimeMillis().toString().takeLast(6)}"
    booking.status = "AWAITING_UPI_VERIFICATION"
    booking.adminNotes = "Direct UPI payment initiated via ${account.upiId}. Awaiting authoritative backend bank reconciliation."

    val directTxn = DirectUpiTransaction(
      transactionId = txnId,
      bookingId = booking.bookingId,
      customerId = booking.userId,
      customerName = booking.guestName,
      upiAccountId = account.id,
      upiIdUsed = account.upiId,
      payeeName = account.payeeName,
      amountInr = booking.amountPaidInr,
      referenceNumber = booking.referenceNumber,
      userSubmittedUtr = userUtrNote,
      status = "AWAITING_VERIFICATION",
      createdAt = "2026-11-01 ${System.currentTimeMillis().toString().takeLast(4)}"
    )

    directUpiTransactions.add(0, directTxn)
    _directUpiTransactionsFlow.value = directUpiTransactions.toList()
    addBooking(booking)

    auditLogs.add(0, AuditLogEntry(
      logId = "log_${System.currentTimeMillis()}",
      action = "INITIATE_DIRECT_UPI_PAYMENT",
      actorId = booking.userId,
      timestamp = "2026-11-01",
      details = "Initiated Direct UPI payment $txnId for booking ${booking.bookingId} (₹${booking.amountPaidInr})"
    ))

    return directTxn
  }

  suspend fun initiateDirectUpiWithBackend(
    booking: BookingRecord,
    itemTitleOverride: String? = null,
    categoryOverride: String? = null,
    planId: String? = null
  ): Result<DirectUpiTransaction> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Real payments and Direct UPI transactions are disabled."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to initiate Direct UPI payment."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).initiateDirectUpi(
        token = bearer,
        request = BackendDirectUpiInitiateRequest(
          booking_id = booking.bookingId,
          amount_inr = booking.amountPaidInr,
          item_title = itemTitleOverride ?: booking.itemTitle,
          category = categoryOverride ?: booking.category,
          reference_number = booking.referenceNumber,
          plan_id = planId
        )
      )
      val directTxn = synchronized(this@RoamingRepository) {
        booking.status = "AWAITING_UPI_VERIFICATION"
        booking.adminNotes = "Direct UPI initiated (${resp.transaction_id}). Awaiting authoritative bank reconciliation."
        val account = getActiveUpiAccount()
        val txn = DirectUpiTransaction(
          transactionId = resp.transaction_id,
          bookingId = resp.booking_id.ifBlank { booking.bookingId },
          customerId = booking.userId,
          customerName = booking.guestName,
          upiAccountId = account?.id ?: "upi_01",
          upiIdUsed = resp.upi_id.ifBlank { account?.upiId ?: "roamingiq@ptyes" },
          payeeName = resp.payee_name.ifBlank { account?.payeeName ?: "RoamingIQ" },
          amountInr = if (resp.amount_inr > 0) resp.amount_inr else booking.amountPaidInr,
          referenceNumber = resp.reference_number.ifBlank { booking.referenceNumber },
          userSubmittedUtr = "",
          status = "AWAITING_VERIFICATION",
          createdAt = "2026-11-01"
        )
        directUpiTransactions.removeAll { it.transactionId == txn.transactionId }
        directUpiTransactions.add(0, txn)
        _directUpiTransactionsFlow.value = directUpiTransactions.toList()
        addBooking(booking)
        txn
      }
      Result.success(directTxn)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun submitDirectUpiUtrWithBackend(
    transactionId: String,
    utrNumber: String,
    notes: String = ""
  ): Result<DirectUpiTransaction> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Real UTR submission is disabled."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to submit UTR reference."))
    val cleanUtr = utrNumber.trim().uppercase()
    if (!Regex("^[A-Z0-9]{10,24}$").matches(cleanUtr)) {
      return@withContext Result.failure(IllegalArgumentException("Enter a valid 10–24 character alphanumeric UPI UTR / Bank Reference number."))
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).submitDirectUpiUtr(
        token = bearer,
        transactionId = transactionId,
        request = BackendDirectUpiUtrSubmitRequest(utr_number = cleanUtr, notes = notes.trim())
      )
      val updatedTxn = synchronized(this@RoamingRepository) {
        val idx = directUpiTransactions.indexOfFirst { it.transactionId == transactionId || it.bookingId == resp.booking_id }
        val updated = if (idx >= 0) {
          directUpiTransactions[idx].copy(
            userSubmittedUtr = resp.utr_number.ifBlank { cleanUtr },
            status = "AWAITING_VERIFICATION",
            adminNotes = "Customer UTR ${resp.utr_number.ifBlank { cleanUtr }} submitted. Awaiting authoritative bank reconciliation."
          ).also { directUpiTransactions[idx] = it }
        } else {
          DirectUpiTransaction(
            transactionId = resp.transaction_id.ifBlank { transactionId },
            bookingId = resp.booking_id,
            customerId = currentSessionUser?.userId ?: "",
            customerName = currentSessionUser?.displayName ?: "Traveler",
            upiAccountId = "upi_01",
            upiIdUsed = getActiveUpiAccount()?.upiId ?: "roamingiq@ptyes",
            payeeName = getActiveUpiAccount()?.payeeName ?: "RoamingIQ",
            amountInr = bookings.find { it.bookingId == resp.booking_id }?.amountPaidInr ?: 0,
            referenceNumber = resp.utr_number.ifBlank { cleanUtr },
            userSubmittedUtr = resp.utr_number.ifBlank { cleanUtr },
            status = "AWAITING_VERIFICATION"
          ).also { directUpiTransactions.add(0, it) }
        }
        bookings.find { it.bookingId == resp.booking_id }?.let { bk ->
          bk.status = resp.booking_status.ifBlank { "AWAITING_UPI_VERIFICATION" }
          bk.adminNotes = "UTR ${resp.utr_number.ifBlank { cleanUtr }} submitted; awaiting bank reconciliation."
        }
        _directUpiTransactionsFlow.value = directUpiTransactions.toList()
        _bookingsFlow.value = bookings.toList()
        updated
      }
      Result.success(updatedTxn)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun pollDirectUpiStatusWithBackend(
    transactionId: String
  ): Result<BackendDirectUpiStatusResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to check payment status."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getDirectUpiStatus(bearer, transactionId)
      val serverTxnStatus = resp.transaction_status.uppercase()
      val serverBookingStatus = resp.booking_status.uppercase()
      val isSettled = serverTxnStatus in listOf("VERIFIED", "PAID") || serverBookingStatus in listOf("PAID", "CONFIRMED")
      val uiTxnStatus = when (serverTxnStatus) {
        "VERIFIED", "PAID" -> "VERIFIED"
        "REJECTED" -> "REJECTED"
        else -> "AWAITING_VERIFICATION"
      }
      synchronized(this@RoamingRepository) {
        val idx = directUpiTransactions.indexOfFirst { it.transactionId == transactionId || it.bookingId == resp.booking_id }
        if (idx >= 0) {
          val cur = directUpiTransactions[idx]
          directUpiTransactions[idx] = cur.copy(
            status = uiTxnStatus,
            userSubmittedUtr = resp.utr_number.ifBlank { cur.userSubmittedUtr },
            verifiedBy = resp.verified_by.takeIf { it.isNotBlank() } ?: cur.verifiedBy
          )
          _directUpiTransactionsFlow.value = directUpiTransactions.toList()
        }
        bookings.find { it.bookingId == resp.booking_id }?.let { bk ->
          bk.status = resp.booking_status.ifBlank { bk.status }
          if (resp.utr_number.isNotBlank() && isSettled && bk.category.equals("ITINERARY", ignoreCase = true) && bk.itemId.isNotBlank()) {
            val uid = bk.userId.ifBlank { currentSessionUser?.userId ?: "" }
            if (itineraryAccessEntitlements.none { it.userId == uid && it.itineraryId == bk.itemId && it.accessType == "INDIVIDUAL_PURCHASE" }) {
              itineraryAccessEntitlements.add(
                ItineraryAccessEntitlement(
                  id = "ENT-ITIN-${bk.bookingId}",
                  userId = uid,
                  itineraryId = bk.itemId,
                  accessType = "INDIVIDUAL_PURCHASE",
                  grantedAt = "2026-11-01",
                  notes = "Verified by bank reconciliation (${resp.utr_number})"
                )
              )
              _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
            }
          }
          _bookingsFlow.value = bookings.toList()
        }
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  private fun mapVerificationToLegacyUiStatus(verificationStatus: String): String {
    return when (verificationStatus.trim().uppercase()) {
      "SUCCESS", "VERIFIED", "PAID" -> "VERIFIED"
      "FAILED", "CANCELLED", "REJECTED" -> "REJECTED"
      "EXPIRED" -> "EXPIRED"
      else -> "AWAITING_VERIFICATION"
    }
  }

  private fun mapGooglePayPaymentDtoToModel(
    dto: BackendGooglePayPaymentDto,
    existing: DirectUpiTransaction? = null
  ): DirectUpiTransaction {
    val paymentId = dto.payment_id.ifBlank { dto.transaction_id }.ifBlank { existing?.transactionId.orEmpty() }
    val verifStatus = dto.verification_status.ifBlank { existing?.verificationStatus ?: "PENDING_VERIFICATION" }.uppercase()
    return DirectUpiTransaction(
      transactionId = paymentId,
      bookingId = dto.booking_id.ifBlank { existing?.bookingId.orEmpty() },
      customerId = dto.user_id.ifBlank { existing?.customerId ?: currentSessionUser?.userId.orEmpty() },
      customerName = dto.customer_name.ifBlank { existing?.customerName ?: currentSessionUser?.displayName ?: "Traveler" },
      upiAccountId = existing?.upiAccountId ?: "upi_01",
      upiIdUsed = dto.merchant_vpa.ifBlank { dto.upi_id }.ifBlank { existing?.upiIdUsed ?: GooglePayDirectUpiManager.MERCHANT_VPA },
      payeeName = dto.payee_name.ifBlank { existing?.payeeName ?: GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME },
      amountInr = if (dto.amount_inr > 0) dto.amount_inr else (existing?.amountInr ?: 0),
      referenceNumber = dto.reference_number.ifBlank { dto.transaction_ref }.ifBlank { existing?.referenceNumber.orEmpty() },
      userSubmittedUtr = dto.utr_number.ifBlank { dto.upi_txn_id }.ifBlank { existing?.userSubmittedUtr.orEmpty() },
      status = mapVerificationToLegacyUiStatus(verifStatus),
      createdAt = existing?.createdAt ?: "2026-11-25",
      verifiedAt = if (dto.verified_at != null) "2026-11-25" else existing?.verifiedAt,
      verifiedBy = dto.verified_by.ifBlank { existing?.verifiedBy.orEmpty() }.takeIf { it.isNotBlank() },
      rejectionReason = dto.failure_reason.takeIf { it.isNotBlank() } ?: existing?.rejectionReason,
      matchedBankTransactionId = existing?.matchedBankTransactionId,
      adminNotes = dto.admin_notes.takeIf { it.isNotBlank() } ?: existing?.adminNotes,
      transactionRef = dto.transaction_ref.ifBlank { existing?.transactionRef.orEmpty() },
      verificationStatus = verifStatus,
      paymentApp = dto.payment_app.ifBlank { GooglePayDirectUpiManager.GOOGLE_PAY_APP_CODE },
      paymentAppPackage = dto.payment_app_package.ifBlank { GooglePayDirectUpiManager.GOOGLE_PAY_PACKAGE },
      upiTxnId = dto.upi_txn_id.ifBlank { dto.utr_number }.ifBlank { existing?.upiTxnId.orEmpty() },
      gpayResponseStatus = dto.gpay_response_status.ifBlank { existing?.gpayResponseStatus.orEmpty() },
      gpayApprovalRefNo = dto.gpay_approval_ref_no.ifBlank { existing?.gpayApprovalRefNo.orEmpty() },
      failureReason = dto.failure_reason.ifBlank { existing?.failureReason.orEmpty() },
      reconciliationEvidence = dto.reconciliation_evidence.ifBlank { existing?.reconciliationEvidence.orEmpty() },
      itemTitle = dto.item_title ?: existing?.itemTitle.orEmpty(),
      category = dto.category ?: existing?.category.orEmpty(),
      bookingStatus = dto.booking_status ?: existing?.bookingStatus.orEmpty(),
      invoiceNumber = dto.invoice_number ?: existing?.invoiceNumber,
      verificationAutomated = dto.verification_automated,
      upiIntentUri = existing?.upiIntentUri.orEmpty()
    )
  }

  private fun upsertDirectUpiTransactionLocked(txn: DirectUpiTransaction) {
    directUpiTransactions.removeAll { it.transactionId == txn.transactionId }
    directUpiTransactions.add(0, txn)
    _directUpiTransactionsFlow.value = directUpiTransactions.toList()
  }

  /**
   * Initiates a Google Pay–Only Direct UPI payment via POST /api/payments/upi/initiate.
   * Server returns an authoritative `transaction_ref`, exact `amount_inr`, and `upi_intent_uri`
   * targeting `roamingiq@ptyes` (`RoamingIQ`, `INR`).
   */
  suspend fun initiateGooglePayUpiWithBackend(
    booking: BookingRecord,
    itemTitleOverride: String? = null,
    categoryOverride: String? = null,
    planId: String? = null,
    forceNewAttempt: Boolean = false
  ): Result<DirectUpiTransaction> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Real Google Pay UPI payments are disabled."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to initiate Google Pay payment."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).initiateGooglePayUpi(
        token = bearer,
        request = BackendGooglePayUpiInitiateRequest(
          booking_id = booking.bookingId,
          amount_inr = booking.amountPaidInr,
          item_title = itemTitleOverride ?: booking.itemTitle,
          category = categoryOverride ?: booking.category,
          plan_id = planId,
          force_new_attempt = forceNewAttempt
        )
      )
      val txn = synchronized(this@RoamingRepository) {
        val paymentId = resp.payment_id.ifBlank { resp.transaction_id }
        val serverStatus = resp.verification_status.ifBlank { resp.status }.ifBlank { "INITIATED" }.uppercase()
        val serverBookingStatus = resp.booking_status.ifBlank { "PAYMENT_PENDING" }.uppercase()
        booking.status = serverBookingStatus
        booking.paymentMode = "GOOGLE_PAY_DIRECT_UPI"
        booking.adminNotes = resp.message.ifBlank { "Google Pay Direct UPI initiated ($paymentId)." }

        val mapped = DirectUpiTransaction(
          transactionId = paymentId,
          bookingId = resp.booking_id.ifBlank { booking.bookingId },
          customerId = booking.userId,
          customerName = booking.guestName,
          upiAccountId = "upi_01",
          upiIdUsed = resp.merchant_vpa.ifBlank { GooglePayDirectUpiManager.MERCHANT_VPA },
          payeeName = resp.payee_name.ifBlank { GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME },
          amountInr = if (resp.amount_inr > 0) resp.amount_inr else booking.amountPaidInr,
          referenceNumber = resp.reference_number.ifBlank { resp.transaction_ref },
          userSubmittedUtr = "",
          status = mapVerificationToLegacyUiStatus(serverStatus),
          createdAt = "2026-11-25",
          adminNotes = resp.message,
          transactionRef = resp.transaction_ref,
          verificationStatus = serverStatus,
          paymentApp = resp.payment_app.ifBlank { GooglePayDirectUpiManager.GOOGLE_PAY_APP_CODE },
          paymentAppPackage = resp.payment_app_package.ifBlank { GooglePayDirectUpiManager.GOOGLE_PAY_PACKAGE },
          itemTitle = itemTitleOverride ?: booking.itemTitle,
          category = categoryOverride ?: booking.category,
          bookingStatus = serverBookingStatus,
          verificationAutomated = resp.verification_automated,
          upiIntentUri = resp.upi_intent_uri
        )
        upsertDirectUpiTransactionLocked(mapped)
        addBooking(booking)
        mapped
      }
      Result.success(txn)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Sends normalized Google Pay ActivityResult telemetry to POST /api/payments/upi/response.
   * Server NEVER confirms a booking as PAID from client callback alone; `SUCCESS`/`SUBMITTED`
   * transitions to `PENDING_VERIFICATION` until verified server-side.
   */
  suspend fun submitGooglePayUpiResponseWithBackend(
    paymentId: String,
    transactionRef: String,
    parsed: ParsedGooglePayResponse
  ): Result<DirectUpiTransaction> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Google Pay response submission is disabled."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to record Google Pay response."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).submitGooglePayUpiResponse(
        token = bearer,
        request = BackendGooglePayUpiResponseRequest(
          payment_id = paymentId,
          transaction_ref = transactionRef,
          status = parsed.status,
          upi_txn_id = parsed.txnId,
          approval_ref_no = parsed.approvalRefNo,
          response_code = parsed.responseCode,
          amount = parsed.amount.takeIf { it.isNotBlank() },
          raw_response = parsed.sanitizedSummary,
          failure_reason = parsed.failureReason
        )
      )
      val updated = synchronized(this@RoamingRepository) {
        val existing = directUpiTransactions.find { it.transactionId == paymentId || it.transactionRef == transactionRef }
        val mapped = mapGooglePayPaymentDtoToModel(resp, existing)
        upsertDirectUpiTransactionLocked(mapped)
        bookings.find { it.bookingId == mapped.bookingId }?.let { bk ->
          if (!mapped.bookingStatus.isNullOrBlank()) {
            bk.status = mapped.bookingStatus
          }
          bk.paymentMode = "GOOGLE_PAY_DIRECT_UPI"
          bk.adminNotes = resp.message.ifBlank { "Google Pay status: ${mapped.verificationStatus}" }
          _bookingsFlow.value = bookings.toList()
        }
        mapped
      }
      Result.success(updated)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Fetches authoritative server payment status via GET /api/payments/{payment_id}/status.
   * Only unlocks itinerary/booking settlement locally if server explicitly returns
   * verification_status == "SUCCESS" and booking_status in ("PAID", "CONFIRMED").
   */
  suspend fun fetchGooglePayPaymentStatusWithBackend(
    paymentId: String
  ): Result<DirectUpiTransaction> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to check payment status."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getGooglePayPaymentStatus(bearer, paymentId)
      val updated = synchronized(this@RoamingRepository) {
        val existing = directUpiTransactions.find { it.transactionId == paymentId || it.bookingId == resp.booking_id }
        val mapped = mapGooglePayPaymentDtoToModel(resp, existing)
        upsertDirectUpiTransactionLocked(mapped)
        val bkStatus = mapped.bookingStatus.uppercase()
        val isSettled = mapped.verificationStatus == "SUCCESS" && bkStatus in setOf("PAID", "CONFIRMED")
        bookings.find { it.bookingId == mapped.bookingId }?.let { bk ->
          if (bkStatus.isNotBlank()) bk.status = bkStatus
          if (isSettled && bk.category.equals("ITINERARY", ignoreCase = true) && bk.itemId.isNotBlank()) {
            val uid = bk.userId.ifBlank { currentSessionUser?.userId.orEmpty() }
            if (itineraryAccessEntitlements.none { it.userId == uid && it.itineraryId == bk.itemId && it.accessType == "INDIVIDUAL_PURCHASE" }) {
              itineraryAccessEntitlements.add(
                ItineraryAccessEntitlement(
                  id = "ENT-ITIN-${bk.bookingId}",
                  userId = uid,
                  itineraryId = bk.itemId,
                  accessType = "INDIVIDUAL_PURCHASE",
                  grantedAt = "2026-11-25",
                  notes = "Verified server-side via Google Pay Direct UPI (${mapped.upiTxnId.ifBlank { mapped.transactionId }})"
                )
              )
              _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
            }
          }
          _bookingsFlow.value = bookings.toList()
        }
        mapped
      }
      Result.success(updated)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Fetches authoritative server booking payment status via GET /api/bookings/{booking_id}/payment-status.
   */
  suspend fun fetchBookingPaymentStatusWithBackend(
    bookingId: String
  ): Result<BackendBookingPaymentStatusResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to check booking payment status."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getBookingPaymentStatus(bearer, bookingId)
      synchronized(this@RoamingRepository) {
        resp.latest_payment?.let { dto ->
          val existing = directUpiTransactions.find { it.transactionId == dto.payment_id || it.bookingId == bookingId }
          val mapped = mapGooglePayPaymentDtoToModel(dto, existing)
          upsertDirectUpiTransactionLocked(mapped)
        }
        bookings.find { it.bookingId == bookingId }?.let { bk ->
          if (resp.booking_status.isNotBlank()) bk.status = resp.booking_status
          _bookingsFlow.value = bookings.toList()
        }
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Loads Admin reconciliation queue (Google Pay Direct UPI + historical Razorpay orders) via GET /api/admin/payments/upi.
   */
  suspend fun fetchAdminGooglePayQueueWithBackend(
    verificationStatusFilter: String? = null,
    includeLegacy: Boolean = true
  ): Result<BackendAdminGooglePayListResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (currentSessionRole !in listOf("ADMIN", "SUPERADMIN")) {
      return@withContext Result.failure(IllegalStateException("Unauthorized: Admin access required."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adminListGooglePayUpiPayments(
        token = bearer,
        verificationStatus = verificationStatusFilter?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) },
        includeLegacy = includeLegacy
      )
      val mapped = resp.transactions.map { dto ->
        val existing = directUpiTransactions.find { it.transactionId == dto.payment_id || it.transactionId == dto.transaction_id }
        mapGooglePayPaymentDtoToModel(dto, existing)
      }
      synchronized(this@RoamingRepository) {
        directUpiTransactions.clear()
        directUpiTransactions.addAll(mapped)
        _directUpiTransactionsFlow.value = directUpiTransactions.toList()
        _legacyRazorpayOrdersFlow.value = resp.legacy_razorpay_orders
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Reconciles a Google Pay Direct UPI payment on the server via POST /api/admin/payments/{payment_id}/reconcile.
   * Requires non-empty verification_evidence when action == "APPROVE" and updates booking/invoice/ledger
   * strictly from the authoritative backend response.
   */
  suspend fun reconcileAdminGooglePayWithBackend(
    paymentId: String,
    action: String,
    verificationEvidence: String,
    utrNumber: String? = null,
    creditedAmountInr: Int? = null,
    merchantVpa: String = GooglePayDirectUpiManager.MERCHANT_VPA,
    notes: String = ""
  ): Result<BackendAdminGooglePayReconcileResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO || !activeEnvironment.allowsStaffPortals) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Admin reconciliation is disabled."))
    }
    if (currentSessionRole !in listOf("ADMIN", "SUPERADMIN")) {
      return@withContext Result.failure(IllegalStateException("Unauthorized: Admin role required."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication token required."))
    val cleanEvidence = verificationEvidence.trim()
    if (action.trim().uppercase() == "APPROVE" && cleanEvidence.length < 6) {
      return@withContext Result.failure(IllegalArgumentException("Verification evidence (minimum 6 characters: bank reference / statement note) is required to confirm payment."))
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adminReconcileGooglePayPayment(
        token = bearer,
        paymentId = paymentId,
        request = BackendAdminGooglePayReconcileRequest(
          action = action.trim().uppercase(),
          verification_evidence = cleanEvidence.ifBlank { notes.trim().ifBlank { action.trim().uppercase() } },
          utr_number = utrNumber?.trim()?.takeIf { it.isNotBlank() },
          credited_amount_inr = creditedAmountInr,
          merchant_vpa = merchantVpa,
          notes = notes.trim()
        )
      )
      synchronized(this@RoamingRepository) {
        val cleanVerif = resp.verification_status.ifBlank { action.uppercase() }.uppercase()
        val idx = directUpiTransactions.indexOfFirst { it.transactionId == paymentId || it.transactionId == resp.transaction_id }
        if (idx >= 0) {
          val cur = directUpiTransactions[idx]
          directUpiTransactions[idx] = cur.copy(
            status = mapVerificationToLegacyUiStatus(cleanVerif),
            verificationStatus = cleanVerif,
            userSubmittedUtr = resp.utr_number.ifBlank { resp.upi_txn_id }.ifBlank { cur.userSubmittedUtr },
            upiTxnId = resp.upi_txn_id.ifBlank { cur.upiTxnId },
            reconciliationEvidence = resp.reconciliation_evidence.ifBlank { cleanEvidence },
            verifiedBy = resp.verified_by.takeIf { it.isNotBlank() } ?: cur.verifiedBy,
            verifiedAt = if (cleanVerif == "SUCCESS") "2026-11-25" else cur.verifiedAt,
            bookingStatus = resp.booking_status ?: cur.bookingStatus,
            adminNotes = notes.ifBlank { resp.message },
            invoiceNumber = resp.invoice?.invoice_number ?: cur.invoiceNumber
          )
          _directUpiTransactionsFlow.value = directUpiTransactions.toList()
        }
        val bStatus = resp.booking_status?.uppercase().orEmpty()
        bookings.find { it.bookingId == resp.booking_id }?.let { bk ->
          if (bStatus.isNotBlank()) bk.status = bStatus
          bk.adminNotes = resp.message.ifBlank { bk.adminNotes }
          _bookingsFlow.value = bookings.toList()
        }
        if (cleanVerif == "SUCCESS") {
          synchronizeBackendReconciliationResponse(
            BackendDirectUpiReconcileResponse(
              status = "VERIFIED",
              transaction_id = resp.transaction_id.ifBlank { resp.payment_id },
              booking_id = resp.booking_id,
              utr_number = resp.utr_number.ifBlank { resp.upi_txn_id }.ifBlank { resp.reconciliation_evidence },
              confirmed_by = resp.verified_by.ifBlank { "ADMIN_RECONCILED" },
              message = resp.message,
              booking = resp.booking,
              invoice = resp.invoice,
              ledger_entry = resp.ledger_entry,
              membership_entitlement = resp.membership_entitlement
            ),
            adminNotes = notes.ifBlank { cleanEvidence }
          )
        }
      }
      Result.success(resp)
    } catch (e: Exception) {
      val errMsg = BackendClient.parseApiError(e)
      handleAuthHttpFailure(e, expireOnForbidden = false, parsedMessage = errMsg)
      Result.failure(Exception(errMsg, e))
    }
  }

  /**
   * Fetches payment audit history for a specific payment via GET /api/admin/payments/{payment_id}/audit-history.
   */
  suspend fun fetchAdminPaymentAuditHistoryWithBackend(
    paymentId: String
  ): Result<List<PaymentAuditLogEntry>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (currentSessionRole !in listOf("ADMIN", "SUPERADMIN")) {
      return@withContext Result.failure(IllegalStateException("Unauthorized: Admin access required."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adminGetPaymentAuditHistory(bearer, paymentId)
      val mapped = resp.audit_logs.map { dto ->
        PaymentAuditLogEntry(
          id = dto.id,
          paymentId = dto.payment_id,
          bookingId = dto.booking_id,
          actorId = dto.actor_id,
          actorRole = dto.actor_role,
          eventType = dto.event_type,
          previousStatus = dto.previous_status,
          newStatus = dto.new_status,
          detailsJson = dto.details_json,
          createdAt = dto.created_at
        )
      }
      _selectedPaymentAuditLogsFlow.value = mapped
      Result.success(mapped)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  private val _activeUpiConfigFlow = MutableStateFlow(BackendActiveUpiConfigResponse())
  val activeUpiConfigFlow: StateFlow<BackendActiveUpiConfigResponse> = _activeUpiConfigFlow.asStateFlow()

  @VisibleForTesting
  internal fun setActiveUpiConfigForTesting(config: BackendActiveUpiConfigResponse) {
    _activeUpiConfigFlow.value = config
  }

  private val _adminObserverObservationsFlow = MutableStateFlow(BackendAdminObserverObservationsResponse())
  val adminObserverObservationsFlow: StateFlow<BackendAdminObserverObservationsResponse> = _adminObserverObservationsFlow.asStateFlow()

  /**
   * Retrieves the active receiving UPI configuration (`roamingiq@dbs`, `AKASH NANDKUMAR WANVE`, `DBS Bank`)
   * from the backend (`GET /api/payments/upi/config`) and syncs `GooglePayDirectUpiManager`.
   */
  suspend fun fetchActiveUpiConfigWithBackend(): Result<BackendActiveUpiConfigResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getActiveUpiConfig()
        GooglePayDirectUpiManager.updateMerchantConfig(
          vpa = resp.upi_id.ifBlank { resp.merchant_vpa },
          payeeName = resp.payee_name,
          bankName = resp.bank_name
        )
        MerchantUpiObserverService.setObserverEnabled(resp.observer_enabled)
        if (resp.whitelisted_bank_packages.isNotEmpty()) {
          MerchantUpiObserverService.updateWhitelistedPackages(resp.whitelisted_bank_packages)
        }
        val enabledApps = resp.supported_apps.associateBy { it.code.uppercase() }
        updatePaymentProviderConfig(
          PaymentProviderConfig(
            googlePayEnabled = enabledApps["GPAY"]?.enabled ?: true,
            phonePeEnabled = enabledApps["PHONEPE"]?.enabled ?: true,
            paytmEnabled = enabledApps["PAYTM"]?.enabled ?: true,
            bhimEnabled = enabledApps["BHIM"]?.enabled ?: true,
            qrUpiEnabled = enabledApps["QR_UPI"]?.enabled ?: true,
            razorpayEnabled = platformSettings.paymentProviders.razorpayEnabled
          )
        )
        _activeUpiConfigFlow.value = resp
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  /**
   * Persists admin-updated UPI ID, payee display name, bank name, and safety flags to the backend
   * (`POST /api/admin/payments/upi/config`) and mirrors to Firestore `platform_settings/upi_config`.
   */
  suspend fun updateAdminUpiConfigWithBackend(
    upiId: String,
    payeeName: String,
    bankName: String = "DBS Bank",
    accountMode: String = "MERCHANT",
    livePaymentsEnabled: Boolean = false,
    observerEnabled: Boolean = false,
    supportedApps: List<BackendSupportedUpiAppDto>? = null
  ): Result<BackendActiveUpiConfigResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val cleanVpa = upiId.trim().lowercase()
    val cleanPayee = payeeName.trim()
    val cleanBank = bankName.trim().ifBlank { "DBS Bank" }
    GooglePayDirectUpiManager.updateMerchantConfig(cleanVpa, cleanPayee, cleanBank)
    MerchantUpiObserverService.setObserverEnabled(observerEnabled)

    val bearer = authBearerOrNull()
    if (bearer == null) {
      val localResp = _activeUpiConfigFlow.value.copy(
        upi_id = cleanVpa,
        merchant_vpa = cleanVpa,
        payee_name = cleanPayee,
        bank_name = cleanBank,
        account_mode = accountMode,
        live_payments_enabled = livePaymentsEnabled,
        observer_enabled = observerEnabled,
        automatic_payment_approval = false,
        message = "UPI settings updated locally ($cleanVpa / $cleanPayee). Sign in as Admin to sync to Cloud Run."
      )
      _activeUpiConfigFlow.value = localResp
      return@withContext Result.success(localResp)
    }

    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adminUpdateUpiConfig(
        token = bearer,
        request = BackendAdminUpiConfigUpdateRequest(
          upi_id = cleanVpa,
          payee_name = cleanPayee,
          bank_name = cleanBank,
          account_mode = accountMode,
          live_payments_enabled = livePaymentsEnabled,
          observer_enabled = observerEnabled,
          automatic_payment_approval = false,
          supported_apps = supportedApps
        )
      )
      GooglePayDirectUpiManager.updateMerchantConfig(resp.upi_id, resp.payee_name, resp.bank_name)
      _activeUpiConfigFlow.value = resp
      try {
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
          .collection("platform_settings")
          .document("upi_config")
          .set(
            mapOf(
              "upi_id" to resp.upi_id,
              "payee_name" to resp.payee_name,
              "bank_name" to resp.bank_name,
              "account_mode" to resp.account_mode,
              "live_payments_enabled" to resp.live_payments_enabled,
              "observer_enabled" to resp.observer_enabled,
              "automatic_payment_approval" to false,
              "updated_at" to System.currentTimeMillis()
            )
          )
      } catch (_: Exception) {
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Sends a filtered merchant credit notification observation from `MerchantUpiObserverService`
   * to `POST /api/payments/observer/ingest` for candidate order matching.
   */
  suspend fun ingestMerchantCreditObservationWithBackend(
    parsed: ParsedMerchantCreditNotification,
    deviceId: String = "OBS-AND-MERCHANT"
  ): Result<BackendObserverCreditIngestResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required for observer ingestion."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).ingestObserverCreditNotification(
        token = bearer,
        request = BackendObserverCreditIngestRequest(
          device_id = deviceId,
          bank_package = parsed.bankPackage,
          notification_title = parsed.title,
          notification_text = parsed.sanitizedText,
          amount_inr = parsed.amountInr,
          utr_number = parsed.utrNumber,
          observed_at = parsed.observedAtEpochSec
        )
      )
      fetchAdminObserverObservationsWithBackend()
      Result.success(resp)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun registerObserverDeviceWithBackend(
    deviceId: String,
    deviceName: String,
    permissionGranted: Boolean
  ): Result<BackendObserverDeviceRegisterResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).registerObserverDevice(
        token = bearer,
        request = BackendObserverDeviceRegisterRequest(
          device_id = deviceId,
          device_name = deviceName,
          notification_listener_granted = permissionGranted
        )
      )
      fetchAdminObserverObservationsWithBackend()
      Result.success(resp)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchAdminObserverObservationsWithBackend(): Result<BackendAdminObserverObservationsResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adminListObserverObservations(bearer)
        _adminObserverObservationsFlow.value = resp
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  private val razorpayInFlightLock = Any()
  private val inFlightRazorpayOrderBookings = mutableSetOf<String>()
  private val inFlightRazorpayVerifyKeys = mutableSetOf<String>()

  suspend fun fetchRazorpayCredentialsStatus(): Result<BackendRazorpayCredentialsStatusResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      if (activeEnvironment == AppEnvironment.DEMO) {
        return@withContext Result.success(
          BackendRazorpayCredentialsStatusResponse(
            gateway = "Razorpay",
            merchant_configured = false,
            mode = "DEMO_DISABLED",
            notice = "Demo Mode: Real payment processing is disabled."
          )
        )
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getRazorpayCredentialsStatus()
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  /**
   * Creates an authoritative Razorpay payment order via POST /api/v1/payments/create-order.
   * NEVER sends or calculates the payment amount on the Android client — amount_inr,
   * amount_paise, currency, order_id, and key_id are strictly derived by the backend.
   */
  suspend fun createRazorpayOrderWithBackend(
    bookingId: String
  ): Result<BackendRazorpayCreateOrderResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(
        IllegalStateException("Demo Mode: Real Razorpay payment orders are disabled.")
      )
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(
        IllegalStateException("Authentication required to create a Razorpay payment order.")
      )
    val cleanBookingId = bookingId.trim()
    if (cleanBookingId.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("booking_id is required."))
    }

    val localBooking = synchronized(this@RoamingRepository) {
      bookings.find { it.bookingId == cleanBookingId }
    }
    if (localBooking != null) {
      val localStatus = localBooking.status.trim().uppercase()
      if (localStatus in setOf("PAID", "CONFIRMED", "CANCELLED", "REFUNDED", "REFUND_PENDING", "REJECTED", "AWAITING_UPI_VERIFICATION")) {
        return@withContext Result.failure(
          IllegalStateException("Booking '$cleanBookingId' cannot accept a Razorpay payment order in state '$localStatus'.")
        )
      }
    }

    synchronized(razorpayInFlightLock) {
      if (!inFlightRazorpayOrderBookings.add(cleanBookingId)) {
        return@withContext Result.failure(
          IllegalStateException("A Razorpay order request is already in flight for booking '$cleanBookingId'.")
        )
      }
    }

    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createRazorpayOrder(
        token = bearer,
        request = BackendRazorpayCreateOrderRequest(
          booking_id = cleanBookingId,
          currency = "INR"
        )
      )
      val orderId = resp.order_id.trim()
      val currency = resp.currency.trim().uppercase()
      val serverBookingId = resp.booking_id.trim()

      if (orderId.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Backend returned an empty Razorpay order ID."))
      }
      if (serverBookingId.isNotBlank() && serverBookingId != cleanBookingId) {
        return@withContext Result.failure(
          IllegalStateException("Backend order booking mismatch: expected '$cleanBookingId', got '$serverBookingId'.")
        )
      }
      if (currency != "INR") {
        return@withContext Result.failure(
          IllegalStateException("Unsupported currency returned by server: '$currency' (expected INR).")
        )
      }
      if (resp.amount_inr <= 0 || resp.amount_paise <= 0 || resp.amount_paise != resp.amount_inr * 100) {
        return@withContext Result.failure(
          IllegalStateException("Invalid authoritative amount returned by backend (amount_inr=${resp.amount_inr}, amount_paise=${resp.amount_paise}).")
        )
      }

      // Sync authoritative server booking amount into local cache without altering PAID state
      synchronized(this@RoamingRepository) {
        bookings.find { it.bookingId == cleanBookingId }?.let { bk ->
          if (bk.amountPaidInr != resp.amount_inr) {
            bk.amountPaidInr = resp.amount_inr
            _bookingsFlow.value = bookings.toList()
          }
        }
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    } finally {
      synchronized(razorpayInFlightLock) {
        inFlightRazorpayOrderBookings.remove(cleanBookingId)
      }
    }
  }

  /**
   * Sends Razorpay SDK payment identifiers + HMAC signature to authoritative backend
   * POST /api/v1/payments/verify. Local booking state is updated to PAID ONLY when
   * backend verification succeeds and confirms PAID/CONFIRMED status.
   */
  suspend fun verifyRazorpayPaymentWithBackend(
    bookingId: String,
    orderId: String,
    paymentId: String,
    signature: String
  ): Result<BackendRazorpayVerifyResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(
        IllegalStateException("Demo Mode: Real Razorpay payment verification is disabled.")
      )
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(
        IllegalStateException("Authentication required to verify Razorpay payment.")
      )
    val cleanBookingId = bookingId.trim()
    val cleanOrderId = orderId.trim()
    val cleanPaymentId = paymentId.trim()
    val cleanSignature = signature.trim()

    if (cleanBookingId.isBlank() || cleanOrderId.isBlank() || cleanPaymentId.isBlank() || cleanSignature.isBlank()) {
      return@withContext Result.failure(
        IllegalArgumentException("booking_id, razorpay_order_id, razorpay_payment_id, and razorpay_signature are all required.")
      )
    }

    val dedupeKey = "$cleanBookingId|$cleanOrderId|$cleanPaymentId"
    synchronized(razorpayInFlightLock) {
      if (!inFlightRazorpayVerifyKeys.add(dedupeKey)) {
        return@withContext Result.failure(
          IllegalStateException("Payment verification for '$cleanPaymentId' is already in progress.")
        )
      }
    }

    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).verifyRazorpayPayment(
        token = bearer,
        request = BackendRazorpayVerifyRequest(
          booking_id = cleanBookingId,
          razorpay_order_id = cleanOrderId,
          razorpay_payment_id = cleanPaymentId,
          razorpay_signature = cleanSignature
        )
      )

      val serverStatus = resp.booking_status.trim().uppercase()
      if (!resp.status.equals("success", ignoreCase = true) || serverStatus !in setOf("PAID", "CONFIRMED")) {
        return@withContext Result.failure(
          IllegalStateException("Server did not confirm payment settlement (status=${resp.status}, booking_status=${resp.booking_status}).")
        )
      }
      if (resp.booking_id.isNotBlank() && resp.booking_id.trim() != cleanBookingId) {
        return@withContext Result.failure(
          IllegalStateException("Verification booking ID mismatch.")
        )
      }

      synchronized(this@RoamingRepository) {
        val bkIdx = bookings.indexOfFirst { it.bookingId == cleanBookingId }
        if (bkIdx >= 0) {
          val bk = bookings[bkIdx]
          val updated = bk.copy(
            status = serverStatus,
            paymentMode = "RAZORPAY",
            referenceNumber = resp.payment_id.ifBlank { cleanPaymentId },
            adminNotes = "Verified via Razorpay (${resp.order_id.ifBlank { cleanOrderId }})"
          )
          bookings[bkIdx] = updated
          if (updated.category.equals("ITINERARY", ignoreCase = true) && updated.itemId.isNotBlank()) {
            val uid = updated.userId.ifBlank { currentSessionUser?.userId ?: "" }
            if (itineraryAccessEntitlements.none { it.userId == uid && it.itineraryId == updated.itemId && it.accessType == "INDIVIDUAL_PURCHASE" }) {
              itineraryAccessEntitlements.add(
                ItineraryAccessEntitlement(
                  id = "ENT-ITIN-${updated.bookingId}",
                  userId = uid,
                  itineraryId = updated.itemId,
                  accessType = "INDIVIDUAL_PURCHASE",
                  grantedAt = "2026-11-22",
                  notes = "Verified via Razorpay (${resp.payment_id.ifBlank { cleanPaymentId }})"
                )
              )
              _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
            }
          }
          _bookingsFlow.value = bookings.toList()
        }
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    } finally {
      synchronized(razorpayInFlightLock) {
        inFlightRazorpayVerifyKeys.remove(dedupeKey)
      }
    }
  }

  suspend fun fetchDirectUpiQueueFromBackend(): Result<Pair<Boolean, List<DirectUpiTransaction>>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to fetch Direct UPI transactions."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listDirectUpiTransactions(bearer)
        val mapped = resp.transactions.map { dto ->
          val uiStatus = when (dto.status.uppercase()) {
            "VERIFIED", "PAID" -> "VERIFIED"
            "REJECTED" -> "REJECTED"
            else -> "AWAITING_VERIFICATION"
          }
          DirectUpiTransaction(
            transactionId = dto.id,
            bookingId = dto.booking_id,
            customerId = dto.user_id,
            customerName = dto.customer_name,
            upiAccountId = "upi_01",
            upiIdUsed = dto.upi_id,
            payeeName = dto.payee_name,
            amountInr = dto.amount_inr,
            referenceNumber = dto.reference_number,
            userSubmittedUtr = dto.utr_number ?: "",
            status = uiStatus,
            createdAt = dto.created_at.toString(),
            verifiedBy = dto.verified_by,
            adminNotes = dto.admin_notes
          )
        }
        synchronized(this@RoamingRepository) {
          directUpiTransactions.clear()
          directUpiTransactions.addAll(mapped)
          _directUpiTransactionsFlow.value = directUpiTransactions.toList()
        }
        Result.success(Pair(resp.reconciliation_configured, mapped))
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchFinancialLedgerFromBackend(): Result<List<FinancialLedgerEntry>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required to fetch financial ledger."))
      if (currentSessionRole !in listOf("ADMIN", "SUPERADMIN")) {
        return@withContext Result.failure(IllegalStateException("Unauthorized: Admin permission required."))
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getFinancialLedger(bearer)
        val mapped = resp.entries.map { dto ->
          FinancialLedgerEntry(
            id = dto.id,
            bookingId = dto.booking_id,
            paymentMethod = dto.payment_method,
            amountInr = dto.amount_inr,
            transactionType = dto.transaction_type,
            referenceId = dto.reference_id,
            description = "Reconciled via ${dto.confirmed_by} (initiated by ${dto.initiated_by})",
            actorId = dto.confirmed_by,
            timestamp = dto.created_at.toString()
          )
        }
        synchronized(this@RoamingRepository) {
          financialLedger.clear()
          financialLedger.addAll(mapped)
          _financialLedgerFlow.value = financialLedger.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  /**
   * Direct UPI confirmation is NEVER performed by client or in-memory actions.
   * Only authoritative backend bank reconciliation (/api/v1/payments/direct-upi/reconcile) may mark payments PAID.
   */
  @Synchronized
  fun verifyDirectUpiPayment(
    transactionId: String,
    utrNumber: String,
    adminNotes: String = "",
    actorRole: String = "ADMIN"
  ): Pair<Boolean, String> {
    if (actorRole != "ADMIN") {
      return Pair(false, "Unauthorized: Operators or Customers cannot verify customer payments.")
    }
    return Pair(
      false,
      "BLOCKED: Client-side payment confirmation is disabled. Direct UPI payments can only be confirmed via authoritative backend bank reconciliation."
    )
  }

  /**
   * Calls the authenticated backend endpoint POST /api/v1/payments/direct-upi/reconcile.
   * Requires an authenticated ADMIN/SUPERADMIN session AND cryptographic bank payment evidence on the server.
   * Only when the backend returns HTTP 200 (VERIFIED or ALREADY_VERIFIED) are confirmed booking, invoice,
   * subscription, and financial ledger states synchronized locally.
   */
  suspend fun reconcileDirectUpiWithBackend(
    transactionId: String,
    utrNumber: String,
    creditedAmountInr: Int,
    bankSignature: String? = null,
    bankSource: String = "ADMIN_RECONCILIATION_PORTAL",
    notes: String = "",
    merchantUpiId: String = "roamingiq@ptyes"
  ): Result<BackendDirectUpiReconcileResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO || !activeEnvironment.allowsStaffPortals) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Payment reconciliation is disabled."))
    }
    if (currentSessionRole !in listOf("ADMIN", "SUPERADMIN")) {
      return@withContext Result.failure(IllegalStateException("Unauthorized: Admin role required for payment reconciliation."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication token required for payment reconciliation."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).reconcileDirectUpi(
        token = bearer,
        bankSignature = bankSignature,
        request = BackendDirectUpiReconcileRequest(
          transaction_id = transactionId,
          utr_number = utrNumber.trim(),
          credited_amount_inr = creditedAmountInr,
          merchant_upi_id = merchantUpiId,
          bank_source = bankSource,
          notes = notes
        )
      )
      if (resp.status != "VERIFIED") {
        return@withContext Result.failure(IllegalStateException("Backend refused payment reconciliation: ${resp.status}"))
      }
      synchronizeBackendReconciliationResponse(resp, notes)
      Result.success(resp)
    } catch (e: Exception) {
      val errMsg = BackendClient.parseApiError(e)
      handleAuthHttpFailure(e, expireOnForbidden = false, parsedMessage = errMsg)
      Result.failure(Exception(errMsg, e))
    }
  }

  @Synchronized
  private fun synchronizeBackendReconciliationResponse(
    resp: BackendDirectUpiReconcileResponse,
    adminNotes: String
  ) {
    val cleanUtr = resp.utr_number.trim()
    val cleanConfirmer = resp.confirmed_by.ifBlank { "BANK_RECONCILIATION_WEBHOOK" }

    val txnIdx = directUpiTransactions.indexOfFirst {
      it.transactionId == resp.transaction_id || it.bookingId == resp.booking_id
    }
    val txn = if (txnIdx != -1) {
      val existing = directUpiTransactions[txnIdx]
      existing.status = "VERIFIED"
      existing.verifiedAt = "2026-11-01"
      existing.verifiedBy = cleanConfirmer
      existing.adminNotes = adminNotes
      val updatedTxn = existing.copy(
        status = "VERIFIED",
        userSubmittedUtr = cleanUtr,
        verifiedAt = "2026-11-01",
        verifiedBy = cleanConfirmer,
        adminNotes = adminNotes
      )
      directUpiTransactions[txnIdx] = updatedTxn
      _directUpiTransactionsFlow.value = directUpiTransactions.toList()
      updatedTxn
    } else null

    val bookingId = resp.booking_id.ifBlank { txn?.bookingId ?: "" }
    val booking = bookings.find { it.bookingId == bookingId }
    if (booking != null) {
      booking.status = "CONFIRMED"
      booking.adminNotes = "Bank reconciled via $cleanConfirmer (UTR: $cleanUtr)."
      if ((booking.category.equals("PACKAGE", ignoreCase = true) || booking.category.equals("CUSTOM_TRIP", ignoreCase = true)) &&
        packageInvoices.none { it.bookingId == booking.bookingId }
      ) {
        val pkgIdx = packages.indexOfFirst { it.id == booking.itemId }
        if (pkgIdx != -1) {
          val p = packages[pkgIdx]
          packages[pkgIdx] = p.copy(bookedCount = p.bookedCount + 1)
        }
        val invDto = resp.invoice
        packageInvoices.add(
          0,
          PackageInvoice(
            invoiceNumber = invDto?.invoice_number?.takeIf { it.isNotBlank() } ?: "RIQ-INV-${booking.bookingId}",
            bookingId = booking.bookingId,
            customerName = invDto?.customer_name?.takeIf { it.isNotBlank() } ?: booking.guestName,
            packageName = invDto?.item_title?.takeIf { it.isNotBlank() } ?: booking.itemTitle,
            dateIssued = "2026-11-01",
            basePriceInr = invDto?.base_amount_inr?.takeIf { it > 0 } ?: (booking.amountPaidInr * 0.82).toInt(),
            taxAmountInr = invDto?.tax_amount_inr?.takeIf { it > 0 } ?: (booking.amountPaidInr * 0.18).toInt(),
            feeAmountInr = invDto?.fee_amount_inr ?: 0,
            totalPaidInr = invDto?.total_amount_inr?.takeIf { it > 0 } ?: booking.amountPaidInr,
            paymentStatus = "PAID"
          )
        )
      }
      customTripRequests.find { it.id == booking.bookingId || it.requestNumber == booking.bookingId }?.let {
        it.status = "CONFIRMED"
      }
      _bookingsFlow.value = bookings.toList()
    } else if (resp.invoice != null && packageInvoices.none { it.bookingId == resp.invoice.booking_id }) {
      val invDto = resp.invoice
      packageInvoices.add(
        0,
        PackageInvoice(
          invoiceNumber = invDto.invoice_number.ifBlank { "RIQ-INV-${invDto.booking_id}" },
          bookingId = invDto.booking_id,
          customerName = invDto.customer_name,
          packageName = invDto.item_title,
          dateIssued = "2026-11-01",
          basePriceInr = invDto.base_amount_inr,
          taxAmountInr = invDto.tax_amount_inr,
          feeAmountInr = invDto.fee_amount_inr,
          totalPaidInr = invDto.total_amount_inr,
          paymentStatus = invDto.payment_status.ifBlank { "PAID" }
        )
      )
    }

    val mem = customerMemberships.find { it.id == bookingId || it.paymentReference == bookingId }
    if (mem != null && mem.status != "ACTIVE") {
      mem.status = "ACTIVE"
      membershipPayments.find { it.gatewayRefId == "UPI_${mem.id}" || it.paymentId == "PAY-${mem.id}" }?.let {
        it.status = "SUCCESS"
      }
      _membershipPaymentsFlow.value = membershipPayments.toList()
      val plan = membershipPlans.find { it.id == mem.planId }
      if (plan != null && plan.tripCredits > 0) {
        grantTripCredits(mem.userId, plan.tripCredits, "MEMBERSHIP_GRANT", mem.id, "Allocated ${plan.tripCredits} credits from ${plan.name}")
      }
      if (plan?.hasLifetimeLibraryEntitlement == true || plan?.isLifetime == true || mem.isLifetime) {
        mem.expiryDate = "Permanent"
        mem.isLifetime = true
        if (itineraryAccessEntitlements.none { it.userId == mem.userId && it.accessType == "LIFETIME_ANNUAL" }) {
          itineraryAccessEntitlements.add(
            ItineraryAccessEntitlement(
              id = resp.membership_entitlement?.id?.takeIf { it.isNotBlank() } ?: "ENT-LIFE-${mem.id}",
              userId = mem.userId,
              itineraryId = "ALL_LIFETIME",
              accessType = "LIFETIME_ANNUAL",
              grantedAt = "2026-11-01",
              notes = "Permanent entitlement granted via Lifetime Membership"
            )
          )
          _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
        }
      }
      if (membershipInvoices.none { it.membershipId == mem.id }) {
        membershipInvoices.add(
          0,
          MembershipInvoice(
            invoiceNumber = resp.invoice?.invoice_number?.takeIf { it.isNotBlank() } ?: "RIQ-INV-${mem.id}",
            membershipId = mem.id,
            userId = mem.userId,
            customerName = txn?.customerName ?: "Traveler",
            planName = mem.planName,
            dateIssued = "2026-11-01",
            amountInr = mem.amountPaidInr,
            taxInr = (mem.amountPaidInr * 0.18).toInt(),
            status = "PAID"
          )
        )
        _membershipInvoicesFlow.value = membershipInvoices.toList()
      }
      _customerMembershipsFlow.value = customerMemberships.toList()
    }

    val itinPurch = itineraryPurchases.find { it.purchaseId == bookingId || it.referenceNumber == bookingId }
    if (itinPurch != null && itinPurch.paymentStatus != "PAID") {
      itinPurch.paymentStatus = "PAID"
      if (itineraryAccessEntitlements.none { it.userId == itinPurch.userId && it.itineraryId == itinPurch.itineraryId && it.accessType == "INDIVIDUAL_PURCHASE" }) {
        itineraryAccessEntitlements.add(
          ItineraryAccessEntitlement(
            id = resp.membership_entitlement?.id?.takeIf { it.isNotBlank() } ?: "ENT-ITIN-${itinPurch.purchaseId}",
            userId = itinPurch.userId,
            itineraryId = itinPurch.itineraryId,
            accessType = "INDIVIDUAL_PURCHASE",
            grantedAt = "2026-11-01",
            notes = "Permanent single itinerary purchase"
          )
        )
        _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
      }
      _itineraryPurchasesFlow.value = itineraryPurchases.toList()
    }

    val ldgDto = resp.ledger_entry
    val ledgerId = ldgDto?.id?.takeIf { it.isNotBlank() } ?: "ldg_${resp.transaction_id}"
    if (financialLedger.none { it.id == ledgerId || (it.bookingId == bookingId && it.referenceId == cleanUtr) }) {
      financialLedger.add(
        0,
        FinancialLedgerEntry(
          id = ledgerId,
          bookingId = ldgDto?.booking_id?.takeIf { it.isNotBlank() } ?: bookingId,
          paymentMethod = ldgDto?.payment_method?.takeIf { it.isNotBlank() } ?: "DIRECT_UPI",
          amountInr = ldgDto?.amount_inr?.takeIf { it > 0 } ?: (txn?.amountInr ?: booking?.amountPaidInr ?: 0),
          transactionType = ldgDto?.transaction_type?.takeIf { it.isNotBlank() } ?: "CREDIT",
          referenceId = ldgDto?.reference_id?.takeIf { it.isNotBlank() } ?: cleanUtr,
          description = "Direct UPI reconciled via $cleanConfirmer for $bookingId",
          actorId = cleanConfirmer,
          timestamp = "2026-11-01"
        )
      )
      _financialLedgerFlow.value = financialLedger.toList()
    }
  }

  @Synchronized
  fun rejectDirectUpiPayment(
    transactionId: String,
    reason: String = "Bank credit not received",
    actorRole: String = "ADMIN"
  ): Pair<Boolean, String> {
    if (actorRole != "ADMIN") {
      return Pair(false, "Unauthorized: Operators or Customers cannot reject customer payments.")
    }

    val txn = directUpiTransactions.find { it.transactionId == transactionId || it.bookingId == transactionId }
      ?: return Pair(false, "Direct UPI transaction '$transactionId' not found.")

    txn.status = "REJECTED"
    txn.rejectionReason = reason

    val booking = bookings.find { it.bookingId == txn.bookingId }
    if (booking != null) {
      booking.status = "REJECTED"
      booking.adminNotes = "Direct UPI payment rejected by Admin: $reason"
      _bookingsFlow.value = bookings.toList()
    }

    _directUpiTransactionsFlow.value = directUpiTransactions.toList()

    auditLogs.add(0, AuditLogEntry(
      logId = "log_${System.currentTimeMillis()}",
      action = "REJECT_DIRECT_UPI_PAYMENT",
      actorId = "admin_01",
      timestamp = "2026-11-01",
      details = "Rejected Direct UPI payment ${txn.transactionId} for booking ${txn.bookingId}: $reason"
    ))

    return Pair(true, "Payment rejected for booking ${txn.bookingId}.")
  }

  // ==========================================
  // MEMBERSHIP, ITINERARY MONETIZATION & TRIP CREDITS
  // ==========================================

  val freeItineraryDestinationIds = mutableSetOf<String>().apply {
    // Admin permanently selects the first 50 curated destinations as free access
    addAll(destinations.take(50).map { it.id })
  }

  val membershipPlans = mutableListOf(
    MembershipPlan(
      id = "plan_monthly",
      name = "Monthly Membership",
      priceInr = 2499,
      durationMonths = 1,
      tripCredits = 0,
      hasFullLibraryAccess = true,
      hasLifetimeLibraryEntitlement = false,
      prioritySupport = false,
      description = "Full access to entire curated itinerary library for 1 month.",
      features = listOf(
        "Full curated itinerary library access",
        "Interactive day-by-day maps & offline guides",
        "Standard chat assistance",
        "Special community event invitations"
      ),
      badge = "Monthly",
      isLifetime = false
    ),
    MembershipPlan(
      id = "plan_six_month",
      name = "Six-Month Membership",
      priceInr = 14999,
      durationMonths = 6,
      tripCredits = 3,
      hasFullLibraryAccess = true,
      hasLifetimeLibraryEntitlement = false,
      prioritySupport = true,
      description = "6 Months full access to all itineraries with 3 complimentary customized trip-planning credits.",
      features = listOf(
        "Full access to 100% of itinerary library for 6 months",
        "3 Complimentary customized trip-planning credits (allocated once)",
        "Priority 24/7 travel consultant support",
        "Itemized custom package proposals"
      ),
      badge = "Semi-Annual • 3 Credits",
      isLifetime = false
    ),
    MembershipPlan(
      id = "plan_lifetime",
      name = "Lifetime Membership",
      priceInr = 24999,
      durationMonths = 0,
      tripCredits = 5,
      hasFullLibraryAccess = true,
      hasLifetimeLibraryEntitlement = true,
      prioritySupport = true,
      description = "One-time payment for permanent lifetime access to all published itineraries and 5 complimentary customized trip-planning credits refreshed every year.",
      features = listOf(
        "Permanent lifetime access to all published itineraries (never expires)",
        "Customized trip-planning benefits",
        "5 Complimentary customized trip-planning credits every year",
        "Dedicated senior travel consultant & VIP planning assistance"
      ),
      badge = "Lifetime Access • 5 Annual Credits",
      isLifetime = true
    )
  )
  private val _membershipPlansFlow = MutableStateFlow(membershipPlans.toList())
  val membershipPlansFlow: StateFlow<List<MembershipPlan>> = _membershipPlansFlow.asStateFlow()

  val customerMemberships = mutableListOf<CustomerMembership>()
  private val _customerMembershipsFlow = MutableStateFlow(customerMemberships.toList())
  val customerMembershipsFlow: StateFlow<List<CustomerMembership>> = _customerMembershipsFlow.asStateFlow()

  val itineraryAccessEntitlements = mutableListOf<ItineraryAccessEntitlement>()
  private val _itineraryAccessEntitlementsFlow = MutableStateFlow(itineraryAccessEntitlements.toList())
  val itineraryAccessEntitlementsFlow: StateFlow<List<ItineraryAccessEntitlement>> = _itineraryAccessEntitlementsFlow.asStateFlow()

  val itineraryPurchases = mutableListOf<ItineraryPurchase>()
  private val _itineraryPurchasesFlow = MutableStateFlow(itineraryPurchases.toList())
  val itineraryPurchasesFlow: StateFlow<List<ItineraryPurchase>> = _itineraryPurchasesFlow.asStateFlow()

  val tripCreditWallets = mutableMapOf<String, TripCreditWallet>()
  val tripCreditTransactions = mutableListOf<TripCreditTransaction>()
  private val _tripCreditTransactionsFlow = MutableStateFlow(tripCreditTransactions.toList())
  val tripCreditTransactionsFlow: StateFlow<List<TripCreditTransaction>> = _tripCreditTransactionsFlow.asStateFlow()

  val membershipPayments = mutableListOf<MembershipPayment>()
  private val _membershipPaymentsFlow = MutableStateFlow(membershipPayments.toList())
  val membershipPaymentsFlow: StateFlow<List<MembershipPayment>> = _membershipPaymentsFlow.asStateFlow()

  val membershipInvoices = mutableListOf<MembershipInvoice>()
  private val _membershipInvoicesFlow = MutableStateFlow(membershipInvoices.toList())
  val membershipInvoicesFlow: StateFlow<List<MembershipInvoice>> = _membershipInvoicesFlow.asStateFlow()

  val membershipAuditLogs = mutableListOf<MembershipAuditLog>()
  private val _membershipAuditLogsFlow = MutableStateFlow(membershipAuditLogs.toList())
  val membershipAuditLogsFlow: StateFlow<List<MembershipAuditLog>> = _membershipAuditLogsFlow.asStateFlow()

  @Synchronized
  fun getTripCreditWallet(userId: String = "user_akash"): TripCreditWallet {
    return tripCreditWallets.getOrPut(userId) { TripCreditWallet(userId = userId) }
  }

  @Synchronized
  fun checkItineraryAccess(destinationId: String, userId: String = "user_akash"): ItineraryAccessResult {
    // 1. First 50 Admin-selected Free Itineraries (permanently free to all)
    if (destinationId in freeItineraryDestinationIds) {
      return ItineraryAccessResult(hasAccess = true, reason = "FREE_ACCESS", priceInr = 0, message = "Free Itinerary Access")
    }

    val dest = getDestinationById(destinationId)
    if (dest?.accessType == "FREE") {
      return ItineraryAccessResult(hasAccess = true, reason = "FREE_ACCESS", priceInr = 0, message = "Free Itinerary Access")
    }

    // 2. Individual Purchases (Permanent Access)
    val hasIndividualPurchase = itineraryPurchases.any { it.userId == userId && it.itineraryId == destinationId && it.paymentStatus == "PAID" }
    val hasPurchasedEntitlement = itineraryAccessEntitlements.any { it.userId == userId && it.itineraryId == destinationId && it.accessType == "INDIVIDUAL_PURCHASE" && it.isActive }
    if (hasIndividualPurchase || hasPurchasedEntitlement) {
      return ItineraryAccessResult(hasAccess = true, reason = "PURCHASED", priceInr = 99, message = "Individually Purchased (Permanent Access)")
    }

    // 3. Lifetime Library Access Entitlement from Lifetime Membership (Permanent)
    val hasLifetimeLibrary = itineraryAccessEntitlements.any { it.userId == userId && (it.accessType == "LIFETIME_ANNUAL" || it.accessType == "LIFETIME") && it.isActive } ||
      customerMemberships.any { it.userId == userId && (it.hasLifetimeLibraryEntitlement || it.isLifetime) }
    if (hasLifetimeLibrary) {
      return ItineraryAccessResult(hasAccess = true, reason = "LIFETIME_LIBRARY_ACCESS", priceInr = 0, message = "Permanent Lifetime Itinerary Library Access (Lifetime Membership)")
    }

    // 4. Active Subscription Access
    val activeMembership = customerMemberships.find { it.userId == userId && it.status == "ACTIVE" }
    if (activeMembership != null) {
      val plan = membershipPlans.find { it.id == activeMembership.planId }
      if (plan?.hasFullLibraryAccess == true) {
        return ItineraryAccessResult(hasAccess = true, reason = "ACTIVE_SUBSCRIPTION", priceInr = 0, message = "Included in Active Membership: ${plan.name}")
      }
    }

    // 5. Admin Preview Mode
    if (currentSessionRole in setOf("ADMIN", "SUPERADMIN")) {
      return ItineraryAccessResult(hasAccess = true, reason = "ADMIN_PREVIEW", priceInr = 99, message = "Admin Preview Access")
    }

    // 6. Access Denied: Payment or Membership Required
    val price = dest?.individualPriceInr ?: 99
    return ItineraryAccessResult(
      hasAccess = false,
      reason = "PAYMENT_REQUIRED",
      priceInr = price,
      message = "This itinerary requires an individual purchase (₹$price) or an active RoamingIQ Membership."
    )
  }

  @Synchronized
  fun purchaseIndividualItinerary(
    destinationId: String,
    paymentMethod: String = "DIRECT_UPI",
    userId: String = "user_akash",
    userUtr: String = "",
    @Suppress("UNUSED_PARAMETER") trustedConfirmation: Boolean = false
  ): ItineraryPurchase {
    val dest = getDestinationById(destinationId) ?: throw IllegalArgumentException("Destination $destinationId not found")

    // Prevent purchase if already permanently free
    if (destinationId in freeItineraryDestinationIds || dest.accessType == "FREE") {
      throw IllegalStateException("Itinerary for ${dest.name} is permanently free. No purchase required.")
    }

    // Prevent duplicate purchases and duplicate charges
    val existingPaid = itineraryPurchases.find { it.userId == userId && it.itineraryId == destinationId && it.paymentStatus == "PAID" }
    if (existingPaid != null) {
      return existingPaid
    }
    val existingPending = itineraryPurchases.find { it.userId == userId && it.itineraryId == destinationId && it.paymentStatus == "AWAITING_VERIFICATION" }
    if (existingPending != null) {
      return existingPending
    }

    // Prevent purchase if customer already has permanent lifetime access
    val hasLifetime = itineraryAccessEntitlements.any { it.userId == userId && (it.accessType == "LIFETIME_ANNUAL" || it.accessType == "LIFETIME") && it.isActive } ||
      customerMemberships.any { it.userId == userId && (it.hasLifetimeLibraryEntitlement || it.isLifetime) && it.status == "ACTIVE" }
    if (hasLifetime) {
      throw IllegalStateException("User already has permanent lifetime library access to all itineraries.")
    }

    val purchaseId = "ITIN-PURCH-${System.currentTimeMillis().toString().takeLast(6)}-${(100..999).random()}"

    // Client initiation NEVER marks a purchase PAID or grants entitlements locally
    val purchase = ItineraryPurchase(
      purchaseId = purchaseId,
      userId = userId,
      itineraryId = destinationId,
      itineraryTitle = "${dest.name} Curated Itinerary",
      amountPaidInr = dest.individualPriceInr,
      paymentMethod = "DIRECT_UPI",
      paymentStatus = "AWAITING_VERIFICATION",
      purchasedAt = "2026-11-01",
      referenceNumber = purchaseId
    )
    itineraryPurchases.add(0, purchase)
    _itineraryPurchasesFlow.value = itineraryPurchases.toList()

    val defaultUpi = getActiveUpiAccount() ?: upiAccountConfigs.first()
    val upiTxn = DirectUpiTransaction(
      transactionId = "TXN-UPI-${System.currentTimeMillis()}-${(100..999).random()}",
      bookingId = purchaseId,
      customerId = userId,
      customerName = currentSessionUser?.displayName ?: "Akash Wanve",
      upiAccountId = defaultUpi.id,
      upiIdUsed = defaultUpi.upiId,
      payeeName = defaultUpi.payeeName,
      amountInr = dest.individualPriceInr,
      referenceNumber = purchaseId,
      userSubmittedUtr = userUtr,
      status = "AWAITING_VERIFICATION"
    )
    directUpiTransactions.add(0, upiTxn)
    _directUpiTransactionsFlow.value = directUpiTransactions.toList()

    return purchase
  }

  @Synchronized
  fun purchaseMembership(
    planId: String,
    paymentMethod: String = "DIRECT_UPI",
    userId: String = "user_akash",
    userUtr: String = "",
    @Suppress("UNUSED_PARAMETER") trustedConfirmation: Boolean = false
  ): CustomerMembership {
    val plan = membershipPlans.find { it.id == planId && it.isActive }
      ?: throw IllegalArgumentException("Membership Plan $planId not found or inactive")

    val memId = "MEM-RIQ-${System.currentTimeMillis().toString().takeLast(6)}-${(100..999).random()}"
    val startDate = "2026-11-01"
    val isLifetimePlan = plan.isLifetime || plan.hasLifetimeLibraryEntitlement || plan.id == "plan_lifetime"
    val expiryDate = if (isLifetimePlan) {
      "Permanent"
    } else when (plan.durationMonths) {
      1 -> "2026-12-01"
      6 -> "2027-05-01"
      else -> "2027-11-01"
    }

    // Client initiation NEVER activates a membership, grants credits, or writes ledger entries locally
    val membership = CustomerMembership(
      id = memId,
      userId = userId,
      planId = plan.id,
      planName = plan.name,
      status = "PAYMENT_PENDING",
      startDate = startDate,
      expiryDate = expiryDate,
      amountPaidInr = plan.priceInr,
      paymentMethod = "DIRECT_UPI",
      tripCreditsAllocated = plan.tripCredits,
      hasLifetimeLibraryEntitlement = plan.hasLifetimeLibraryEntitlement,
      paymentReference = memId,
      isLifetime = isLifetimePlan
    )
    customerMemberships.add(0, membership)
    _customerMembershipsFlow.value = customerMemberships.toList()

    val payment = MembershipPayment(
      paymentId = "PAY-${memId}",
      userId = userId,
      planId = plan.id,
      amountInr = plan.priceInr,
      paymentMethod = "DIRECT_UPI",
      status = "PENDING_VERIFICATION",
      gatewayRefId = "UPI_${memId}"
    )
    membershipPayments.add(0, payment)
    _membershipPaymentsFlow.value = membershipPayments.toList()

    val defaultUpi = getActiveUpiAccount() ?: upiAccountConfigs.first()
    val upiTxn = DirectUpiTransaction(
      transactionId = "TXN-UPI-${System.currentTimeMillis()}-${(100..999).random()}",
      bookingId = memId,
      customerId = userId,
      customerName = currentSessionUser?.displayName ?: "Akash Wanve",
      upiAccountId = defaultUpi.id,
      upiIdUsed = defaultUpi.upiId,
      payeeName = defaultUpi.payeeName,
      amountInr = plan.priceInr,
      referenceNumber = memId,
      userSubmittedUtr = userUtr,
      status = "AWAITING_VERIFICATION"
    )
    directUpiTransactions.add(0, upiTxn)
    _directUpiTransactionsFlow.value = directUpiTransactions.toList()

    return membership
  }

  @Synchronized
  fun grantTripCredits(
    userId: String,
    credits: Int,
    actionType: String,
    refId: String,
    reason: String,
    actorId: String = "SYSTEM"
  ) {
    // Prevent duplicate allocation for the exact same reference ID and action
    val isAlreadyGranted = tripCreditTransactions.any { it.userId == userId && it.relatedRefId == refId && it.actionType == actionType }
    if (isAlreadyGranted) return

    val wallet = getTripCreditWallet(userId)
    wallet.totalCreditsGranted += credits
    wallet.lastUpdated = "2026-11-01"

    tripCreditTransactions.add(0, TripCreditTransaction(
      transactionId = "TXN-CR-${System.currentTimeMillis()}",
      userId = userId,
      creditsChange = credits,
      actionType = actionType,
      relatedRefId = refId,
      reason = reason,
      actorId = actorId
    ))
    _tripCreditTransactionsFlow.value = tripCreditTransactions.toList()
  }

  @Synchronized
  fun useTripCreditForCustomRequest(userId: String, requestNumber: String): Boolean {
    val wallet = getTripCreditWallet(userId)
    if (wallet.availableCredits < 1) return false

    // Check if already applied to this specific request (idempotency)
    val alreadyUsed = tripCreditTransactions.any { it.userId == userId && it.relatedRefId == requestNumber && it.actionType == "CUSTOM_TRIP_DEDUCTION" }
    if (alreadyUsed) return true

    wallet.usedCredits += 1
    wallet.lastUpdated = "2026-11-01"

    tripCreditTransactions.add(0, TripCreditTransaction(
      transactionId = "TXN-CR-USE-${System.currentTimeMillis()}",
      userId = userId,
      creditsChange = -1,
      actionType = "CUSTOM_TRIP_DEDUCTION",
      relatedRefId = requestNumber,
      reason = "1 Trip Credit deducted for Custom Package Request #$requestNumber",
      actorId = userId
    ))
    _tripCreditTransactionsFlow.value = tripCreditTransactions.toList()
    return true
  }

  @Synchronized
  fun refundTripCredit(userId: String, requestNumber: String, reason: String): Boolean {
    val wallet = getTripCreditWallet(userId)
    val hadDeduction = tripCreditTransactions.any { it.userId == userId && it.relatedRefId == requestNumber && it.actionType == "CUSTOM_TRIP_DEDUCTION" }
    val alreadyRefunded = tripCreditTransactions.any { it.userId == userId && it.relatedRefId == requestNumber && it.actionType == "TRIP_CANCELLED_REFUND" }
    if (hadDeduction && !alreadyRefunded) {
      wallet.usedCredits = maxOf(0, wallet.usedCredits - 1)
      wallet.lastUpdated = "2026-11-01"

      tripCreditTransactions.add(0, TripCreditTransaction(
        transactionId = "TXN-CR-REF-${System.currentTimeMillis()}",
        userId = userId,
        creditsChange = 1,
        actionType = "TRIP_CANCELLED_REFUND",
        relatedRefId = requestNumber,
        reason = reason,
        actorId = "SYSTEM"
      ))
      _tripCreditTransactionsFlow.value = tripCreditTransactions.toList()
      return true
    }
    return false
  }

  @Synchronized
  fun adjustTripCredits(
    userId: String,
    adjustment: Int,
    reason: String,
    actorRole: String,
    actorId: String = "admin_01"
  ): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can adjust customer trip credits." }
    require(reason.isNotBlank()) { "Audit reason is required for credit adjustments." }

    val wallet = getTripCreditWallet(userId)
    val projectedBalance = wallet.availableCredits + adjustment
    require(projectedBalance >= 0) { "Cannot deduct credits: resulting balance would be negative." }

    if (adjustment > 0) {
      wallet.totalCreditsGranted += adjustment
    } else {
      wallet.usedCredits += (-adjustment)
    }
    wallet.lastUpdated = "2026-11-01"

    tripCreditTransactions.add(0, TripCreditTransaction(
      transactionId = "TXN-CR-ADJ-${System.currentTimeMillis()}",
      userId = userId,
      creditsChange = adjustment,
      actionType = "ADMIN_ADJUSTMENT",
      relatedRefId = "ADJ-${System.currentTimeMillis()}",
      reason = reason,
      actorId = actorId
    ))
    _tripCreditTransactionsFlow.value = tripCreditTransactions.toList()

    membershipAuditLogs.add(0, MembershipAuditLog(
      logId = "log_adj_${System.currentTimeMillis()}",
      action = "ADJUST_TRIP_CREDITS",
      actorId = actorId,
      actorRole = actorRole,
      details = "Adjusted $adjustment credits for $userId. Reason: $reason"
    ))
    _membershipAuditLogsFlow.value = membershipAuditLogs.toList()
    return true
  }

  @Synchronized
  fun selectFreeItinerary(destId: String, actorRole: String): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can select free itineraries." }
    require(freeItineraryDestinationIds.size < 50 || freeItineraryDestinationIds.contains(destId)) {
      "Free itinerary selection limit reached: Maximum 50 free itineraries allowed."
    }
    val dest = getDestinationById(destId) ?: return false
    freeItineraryDestinationIds.add(destId)
    dest.accessType = "FREE"
    return true
  }

  @Synchronized
  fun unselectFreeItinerary(destId: String, actorRole: String): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can modify free itineraries." }
    val dest = getDestinationById(destId) ?: return false
    freeItineraryDestinationIds.remove(destId)
    dest.accessType = "INDIVIDUAL_PURCHASE"
    return true
  }

  @Synchronized
  fun replaceFreeItinerary(oldDestId: String, newDestId: String, actorRole: String): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can replace free itineraries." }
    unselectFreeItinerary(oldDestId, actorRole)
    return selectFreeItinerary(newDestId, actorRole)
  }

  @Synchronized
  fun setItineraryAccessType(destId: String, accessType: String, priceInr: Int = 99, actorRole: String): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can configure itinerary access types." }
    val dest = getDestinationById(destId) ?: return false
    dest.accessType = accessType
    dest.individualPriceInr = priceInr
    if (accessType == "FREE") {
      freeItineraryDestinationIds.add(destId)
    } else {
      freeItineraryDestinationIds.remove(destId)
    }
    return true
  }

  @Synchronized
  fun updateMembershipPlan(
    planId: String,
    priceInr: Int,
    durationMonths: Int,
    tripCredits: Int,
    hasFullLibrary: Boolean,
    hasLifetime: Boolean,
    prioritySupport: Boolean,
    actorRole: String
  ): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can update membership plan specifications." }
    val plan = membershipPlans.find { it.id == planId } ?: return false
    plan.priceInr = priceInr
    plan.durationMonths = durationMonths
    plan.tripCredits = tripCredits
    plan.hasFullLibraryAccess = hasFullLibrary
    plan.hasLifetimeLibraryEntitlement = hasLifetime
    plan.prioritySupport = prioritySupport
    _membershipPlansFlow.value = membershipPlans.toList()

    membershipAuditLogs.add(0, MembershipAuditLog(
      logId = "log_plan_${System.currentTimeMillis()}",
      action = "UPDATE_MEMBERSHIP_PLAN",
      actorId = "admin_01",
      actorRole = actorRole,
      details = "Updated plan ${plan.name} price to ₹$priceInr, credits to $tripCredits"
    ))
    _membershipAuditLogsFlow.value = membershipAuditLogs.toList()
    return true
  }

  @Synchronized
  fun cancelMembership(membershipId: String, reason: String, actorRole: String): Boolean {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can cancel customer memberships." }
    val mem = customerMemberships.find { it.id == membershipId } ?: return false
    mem.status = "CANCELLED"
    _customerMembershipsFlow.value = customerMemberships.toList()

    membershipAuditLogs.add(0, MembershipAuditLog(
      logId = "log_cancel_${System.currentTimeMillis()}",
      action = "CANCEL_MEMBERSHIP",
      actorId = "admin_01",
      actorRole = actorRole,
      details = "Cancelled membership $membershipId. Reason: $reason"
    ))
    _membershipAuditLogsFlow.value = membershipAuditLogs.toList()
    return true
  }

  @Synchronized
  fun grantPromotionalMembership(
    userId: String,
    planId: String,
    actorRole: String,
    reason: String
  ): CustomerMembership {
    require(actorRole == "ADMIN") { "Unauthorized: Only Admin can grant promotional memberships." }
    val plan = membershipPlans.find { it.id == planId } ?: throw IllegalArgumentException("Plan $planId not found")

    val memId = "PROMO-MEM-${System.currentTimeMillis().toString().takeLast(6)}"
    val startDate = "2026-11-01"
    val isLifetimePlan = plan.isLifetime || plan.hasLifetimeLibraryEntitlement || plan.id == "plan_lifetime"
    val expiryDate = if (isLifetimePlan) "Permanent" else "2027-05-01"

    val membership = CustomerMembership(
      id = memId,
      userId = userId,
      planId = plan.id,
      planName = "${plan.name} (Promotional)",
      status = "ACTIVE",
      startDate = startDate,
      expiryDate = expiryDate,
      amountPaidInr = 0,
      paymentMethod = "ADMIN_PROMO",
      tripCreditsAllocated = plan.tripCredits,
      hasLifetimeLibraryEntitlement = plan.hasLifetimeLibraryEntitlement,
      paymentReference = memId,
      isLifetime = isLifetimePlan
    )
    customerMemberships.add(0, membership)
    _customerMembershipsFlow.value = customerMemberships.toList()

    if (plan.tripCredits > 0) {
      grantTripCredits(userId, plan.tripCredits, "PROMOTIONAL_GRANT", memId, "Promotional grant from Admin: $reason", "admin_01")
    }

    if (plan.hasLifetimeLibraryEntitlement || isLifetimePlan) {
      itineraryAccessEntitlements.add(0, ItineraryAccessEntitlement(
        id = "ENT-LIFE-${System.currentTimeMillis()}",
        userId = userId,
        itineraryId = "ALL_LIFETIME",
        accessType = "LIFETIME_ANNUAL",
        grantedAt = startDate,
        notes = "Permanent entitlement granted via Promotional Lifetime Membership"
      ))
      _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
    }

    membershipAuditLogs.add(0, MembershipAuditLog(
      logId = "log_promo_${System.currentTimeMillis()}",
      action = "GRANT_PROMOTIONAL_MEMBERSHIP",
      actorId = "admin_01",
      actorRole = actorRole,
      details = "Granted promotional ${plan.name} to $userId. Reason: $reason"
    ))
    _membershipAuditLogsFlow.value = membershipAuditLogs.toList()
    return membership
  }

  @Synchronized
  fun refreshLifetimeAnnualCredits(userId: String, forceRefresh: Boolean = false): Boolean {
    val lifetimeMem = customerMemberships.find { it.userId == userId && (it.isLifetime || it.hasLifetimeLibraryEntitlement) && it.status == "ACTIVE" }
      ?: return false
    val plan = membershipPlans.find { it.id == lifetimeMem.planId }
    val creditAllowance = plan?.tripCredits ?: 5
    val allowAccumulation = plan?.allowsCreditAccumulation ?: false

    // Idempotency: Prevent duplicate credit refresh in the same anniversary period
    val alreadyRefreshedInPeriod = !forceRefresh && tripCreditTransactions.any {
      it.userId == userId && it.relatedRefId == lifetimeMem.id && it.actionType == "ANNUAL_CREDIT_REFRESH" && it.timestamp == "2026-11-01"
    }
    if (alreadyRefreshedInPeriod) {
      return false
    }

    val wallet = getTripCreditWallet(userId)
    if (!allowAccumulation) {
      // Annual refresh without accumulating unused credits: reset available credits to the annual allowance
      wallet.totalCreditsGranted = wallet.usedCredits + creditAllowance
    } else {
      wallet.totalCreditsGranted += creditAllowance
    }
    wallet.lastUpdated = "2026-11-01"
    lifetimeMem.lastCreditRefreshDate = "2026-11-01"

    tripCreditTransactions.add(0, TripCreditTransaction(
      transactionId = "TXN-CR-ANNUAL-${System.currentTimeMillis()}",
      userId = userId,
      creditsChange = creditAllowance,
      actionType = "ANNUAL_CREDIT_REFRESH",
      relatedRefId = lifetimeMem.id,
      reason = "Annual anniversary refresh: $creditAllowance complimentary trip-planning credits allocated for Lifetime Membership",
      actorId = "SYSTEM",
      timestamp = "2026-11-01"
    ))
    _tripCreditTransactionsFlow.value = tripCreditTransactions.toList()
    return true
  }

  fun getInvoicesForUser(userId: String): List<MembershipInvoice> {
    return membershipInvoices.filter { it.userId == userId }
  }

  fun getTripCreditTransactionsForUser(userId: String): List<TripCreditTransaction> {
    return tripCreditTransactions.filter { it.userId == userId }
  }

  @Synchronized
  fun migrateLegacyMemberships() {
    customerMemberships.forEach { mem ->
      when (mem.planId) {
        "plan_six_month_starter", "plan_starter_6m" -> {
          mem.planId = "plan_six_month"
          mem.planName = "Six-Month Membership (Migrated)"
          if (mem.tripCreditsAllocated < 3) mem.tripCreditsAllocated = 3
        }
        "plan_six_month_premium" -> {
          mem.planId = "plan_six_month"
          mem.planName = "Six-Month Membership"
          if (mem.tripCreditsAllocated < 3) mem.tripCreditsAllocated = 3
        }
        "plan_annual" -> {
          mem.planId = "plan_lifetime"
          mem.planName = "Lifetime Membership"
          mem.hasLifetimeLibraryEntitlement = true
          mem.isLifetime = true
          mem.expiryDate = "Permanent"
          if (mem.tripCreditsAllocated < 5) mem.tripCreditsAllocated = 5
        }
      }
    }
    _customerMembershipsFlow.value = customerMemberships.toList()
  }

  // =========================================================================
  // AUTHORITATIVE BACKEND INTEGRATION EXTENSIONS (PHASE 2-6)
  // =========================================================================

  private val _directConversationsFlow = MutableStateFlow<List<DirectConversationItem>>(emptyList())
  val directConversationsFlow: StateFlow<List<DirectConversationItem>> = _directConversationsFlow.asStateFlow()

  // =========================================================================
  // TRAVELER COMMUNITY, WALLETS, REWARDS & CONNECTION REQUESTS
  // =========================================================================

  private val _userWalletsMap = mutableMapOf<String, RoamingWalletInfo>()
  private val _walletTransactionsMap = mutableMapOf<String, MutableList<WalletTransaction>>()
  private val _walletsFlow = MutableStateFlow<Map<String, RoamingWalletInfo>>(emptyMap())
  val walletsFlow: StateFlow<Map<String, RoamingWalletInfo>> = _walletsFlow.asStateFlow()

  private val _discoverableTravelersFlow = MutableStateFlow<List<DiscoverableTraveler>>(emptyList())
  val discoverableTravelersFlow: StateFlow<List<DiscoverableTraveler>> = _discoverableTravelersFlow.asStateFlow()

  private val _chatConnectionRequestsFlow = MutableStateFlow<List<ChatConnectionRequest>>(emptyList())
  val chatConnectionRequestsFlow: StateFlow<List<ChatConnectionRequest>> = _chatConnectionRequestsFlow.asStateFlow()

  init {
    initDefaultCommunityTravelersAndWallets()
  }

  fun initDefaultCommunityTravelersAndWallets() {
    val defaultTravelers = listOf(
      DiscoverableTraveler(
        userId = "user_riya_sharma",
        name = "Riya Sharma",
        username = "@riya_wanderlust",
        avatar = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=400",
        bio = "Landscape photographer & Western Ghats enthusiast 📸",
        travelStyle = "Solo & Scenic Stays",
        homeCity = "Mumbai, Maharashtra",
        recentDestination = "Mahabaleshwar",
        isVerified = true,
        tripsCount = 6,
        followersCount = 340
      ),
      DiscoverableTraveler(
        userId = "user_rohan_deshmukh",
        name = "Rohan Deshmukh",
        username = "@rohan_treks",
        avatar = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=400",
        bio = "Sahyadri fort lover, weekend trekker & camper ⛰️",
        travelStyle = "Trekking & Camping",
        homeCity = "Pune, Maharashtra",
        recentDestination = "Devkund Waterfall",
        isVerified = true,
        tripsCount = 9,
        followersCount = 520
      ),
      DiscoverableTraveler(
        userId = "user_tanvi_patil",
        name = "Tanvi Patil",
        username = "@tanvi_coastal",
        avatar = "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=400",
        bio = "Beach lover, heritage fort lover & Konkan foodie 🌊",
        travelStyle = "Heritage & Beach",
        homeCity = "Kolhapur, Maharashtra",
        recentDestination = "Alibaug",
        isVerified = true,
        tripsCount = 5,
        followersCount = 290
      ),
      DiscoverableTraveler(
        userId = "user_sid_travels",
        name = "Siddharth Mehta",
        username = "@sid_backpacker",
        avatar = "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=400",
        bio = "Road trips, bike journeys & budget expeditions 🏍️",
        travelStyle = "Backpacker & Biker",
        homeCity = "Thane, Maharashtra",
        recentDestination = "Lonavala & Pawna",
        isVerified = true,
        tripsCount = 7,
        followersCount = 410
      ),
      DiscoverableTraveler(
        userId = "user_sneha_k",
        name = "Sneha Kulkarni",
        username = "@sneha_explorer",
        avatar = "https://images.unsplash.com/photo-1544005313-94ddf0286df2?w=400",
        bio = "Monsoon trails, cultural temples & vineyard routes 🌿",
        travelStyle = "Culture & Nature",
        homeCity = "Nashik, Maharashtra",
        recentDestination = "Bhandardara",
        isVerified = true,
        tripsCount = 4,
        followersCount = 185
      ),
      DiscoverableTraveler(
        userId = "user_kabir_nomad",
        name = "Kabir Verma",
        username = "@kabir_nomad",
        avatar = "https://images.unsplash.com/photo-1519085360753-af0119f7cbe7?w=400",
        bio = "Remote tech roamer exploring coastal coffee stays 💻",
        travelStyle = "Workation & Luxury",
        homeCity = "Goa",
        recentDestination = "North Goa",
        isVerified = true,
        tripsCount = 8,
        followersCount = 630
      )
    )
    _discoverableTravelersFlow.value = defaultTravelers

    val defaultRequests = listOf(
      ChatConnectionRequest(
        requestId = "req_rohan_1",
        senderId = "user_rohan_deshmukh",
        senderName = "Rohan Deshmukh",
        senderAvatar = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=400",
        receiverId = "user_akash",
        receiverName = "Akash Wanve",
        receiverAvatar = "",
        message = "Saw you're planning the Devkund Trek package. Want to team up and share travel tips?",
        status = "PENDING",
        timestamp = "2 hrs ago"
      ),
      ChatConnectionRequest(
        requestId = "req_tanvi_1",
        senderId = "user_tanvi_patil",
        senderName = "Tanvi Patil",
        senderAvatar = "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=400",
        receiverId = "user_akash",
        receiverName = "Akash Wanve",
        receiverAvatar = "",
        message = "Loved your travel review for the Alibaug beach camp! Are you visiting Ganpatipule soon?",
        status = "PENDING",
        timestamp = "1 day ago"
      ),
      ChatConnectionRequest(
        requestId = "req_out_kabir",
        senderId = "user_akash",
        senderName = "Akash Wanve",
        senderAvatar = "",
        receiverId = "user_kabir_nomad",
        receiverName = "Kabir Verma",
        receiverAvatar = "https://images.unsplash.com/photo-1519085360753-af0119f7cbe7?w=400",
        message = "Hey Kabir, saw your Goa workation itinerary! Wondering about Wi-Fi speeds in Palolem.",
        status = "PENDING",
        timestamp = "Yesterday"
      )
    )
    _chatConnectionRequestsFlow.value = defaultRequests

    val initialWallet = RoamingWalletInfo(
      userId = "user_akash",
      balanceInr = 2850.0,
      rewardCoins = 1450,
      linkedUpiId = "akash@okhdfcbank",
      memberTier = "Gold Nomad",
      totalKmExplored = 2450,
      visitedPlaces = listOf("Mahabaleshwar", "Alibaug", "Lonavala", "Ganpatipule", "Goa"),
      completedTrips = 5
    )
    _userWalletsMap["user_akash"] = initialWallet
    _walletsFlow.value = mapOf("user_akash" to initialWallet)

    val defaultTxns = mutableListOf(
      WalletTransaction(
        id = "txn_101",
        title = "Booking Cashback - Mahabaleshwar Weekend",
        amountInr = 350.0,
        isCredit = true,
        date = "28 Nov 2026",
        description = "5% Instant RoamingIQ Cashback credited to wallet",
        type = "CASHBACK"
      ),
      WalletTransaction(
        id = "txn_102",
        title = "UPI Top-up (Google Pay)",
        amountInr = 1500.0,
        isCredit = true,
        date = "26 Nov 2026",
        description = "Recharge via UPI ID akash@okhdfcbank",
        type = "RECHARGE"
      ),
      WalletTransaction(
        id = "txn_103",
        title = "Pawna Lake Camping Discount",
        amountInr = 500.0,
        isCredit = false,
        date = "24 Nov 2026",
        description = "Applied toward custom itinerary booking",
        type = "BOOKING_PAYMENT"
      ),
      WalletTransaction(
        id = "txn_104",
        title = "Referral Bonus - Riya Sharma",
        amountInr = 250.0,
        isCredit = true,
        date = "20 Nov 2026",
        description = "Friend joined RoamingIQ using your invite link",
        type = "BONUS"
      ),
      WalletTransaction(
        id = "txn_105",
        title = "Roamer Welcome Gift",
        amountInr = 1250.0,
        isCredit = true,
        date = "15 Nov 2026",
        description = "Sign-up travel credit voucher",
        type = "VOUCHER"
      )
    )
    _walletTransactionsMap["user_akash"] = defaultTxns

    val initialConvs = listOf(
      DirectConversationItem(
        id = "conv_riya_sharma",
        otherUserId = "user_riya_sharma",
        otherUserName = "Riya Sharma",
        otherUserAvatar = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=400",
        lastMessageText = "The sunset viewpoint at Mahabaleshwar was stunning! Are you planning to visit?",
        lastMessageTime = "10:30 AM",
        unreadCount = 1
      ),
      DirectConversationItem(
        id = "conv_rohan_deshmukh",
        otherUserId = "user_rohan_deshmukh",
        otherUserName = "Rohan Deshmukh",
        otherUserAvatar = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=400",
        lastMessageText = "Hey! Let's split a cab for the Devkund waterfall trek this Saturday.",
        lastMessageTime = "Yesterday",
        unreadCount = 0
      ),
      DirectConversationItem(
        id = "conv_tanvi_patil",
        otherUserId = "user_tanvi_patil",
        otherUserName = "Tanvi Patil",
        otherUserAvatar = "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=400",
        lastMessageText = "Thanks for the stay recommendation in Alibaug! Booked through RoamingIQ.",
        lastMessageTime = "27 Nov",
        unreadCount = 0
      )
    )
    _directConversationsFlow.value = initialConvs
  }

  fun getUserWallet(userId: String): RoamingWalletInfo {
    return _userWalletsMap.getOrPut(userId) {
      val w = RoamingWalletInfo(
        userId = userId,
        balanceInr = 1500.0,
        rewardCoins = 750,
        linkedUpiId = "$userId@upi",
        memberTier = "Silver Explorer",
        totalKmExplored = 1200,
        visitedPlaces = listOf("Lonavala", "Pune"),
        completedTrips = 2
      )
      _walletsFlow.value = _userWalletsMap.toMap()
      w
    }
  }

  fun getUserWalletTransactions(userId: String): List<WalletTransaction> {
    return _walletTransactionsMap[userId] ?: _walletTransactionsMap["user_akash"] ?: emptyList()
  }

  fun addMoneyToWallet(userId: String, amountInr: Double, upiId: String, method: String = "UPI"): Result<Double> {
    if (amountInr <= 0.0) {
      return Result.failure(IllegalArgumentException("Please enter a valid top-up amount greater than ₹0."))
    }
    val wallet = getUserWallet(userId)
    wallet.balanceInr += amountInr
    if (upiId.isNotBlank()) {
      wallet.linkedUpiId = upiId
    }
    val txn = WalletTransaction(
      title = "UPI Top-up ($method)",
      amountInr = amountInr,
      isCredit = true,
      description = "Wallet credited via $upiId ($method payment)",
      type = "RECHARGE"
    )
    val list = _walletTransactionsMap.getOrPut(userId) { mutableListOf() }
    list.add(0, txn)
    _walletsFlow.value = _userWalletsMap.toMap()

    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "WALLET_RECHARGE", userId, "2026-11-29", "Added ₹$amountInr via UPI ($upiId)"))
    scope.launch(Dispatchers.IO) {
      try {
        FirestoreRepository.logAdminAction("WALLET_RECHARGE", "Added ₹$amountInr to $userId via $upiId")
      } catch (_: Exception) {}
    }
    return Result.success(wallet.balanceInr)
  }

  fun redeemRewardCoins(userId: String, coins: Int): Result<Pair<Int, Double>> {
    if (coins < 100) {
      return Result.failure(IllegalArgumentException("Minimum 100 RoamingCoins required for redemption."))
    }
    val wallet = getUserWallet(userId)
    if (wallet.rewardCoins < coins) {
      return Result.failure(IllegalArgumentException("Insufficient RoamingCoins. Available: ${wallet.rewardCoins} coins."))
    }
    val actualCoinsRedeemed = (coins / 100) * 100
    val cashCreditInr = (actualCoinsRedeemed / 100) * 50.0

    wallet.rewardCoins -= actualCoinsRedeemed
    wallet.balanceInr += cashCreditInr

    val txn = WalletTransaction(
      title = "RoamingCoins Reward Redemption",
      amountInr = cashCreditInr,
      isCredit = true,
      description = "Redeemed $actualCoinsRedeemed RoamingCoins for cash credit",
      type = "REWARD_REDEMPTION"
    )
    val list = _walletTransactionsMap.getOrPut(userId) { mutableListOf() }
    list.add(0, txn)
    _walletsFlow.value = _userWalletsMap.toMap()

    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "REWARD_COINS_REDEEMED", userId, "2026-11-29", "Redeemed $actualCoinsRedeemed coins for ₹$cashCreditInr"))
    scope.launch(Dispatchers.IO) {
      try {
        FirestoreRepository.logAdminAction("REWARD_COINS_REDEEMED", "User $userId redeemed $actualCoinsRedeemed coins for ₹$cashCreditInr")
      } catch (_: Exception) {}
    }
    return Result.success(Pair(wallet.rewardCoins, wallet.balanceInr))
  }

  fun updateLinkedUpiId(userId: String, upiId: String): Boolean {
    if (upiId.isBlank()) return false
    val wallet = getUserWallet(userId)
    wallet.linkedUpiId = upiId.trim()
    _walletsFlow.value = _userWalletsMap.toMap()
    return true
  }

  fun getUserBadges(userId: String): List<TravelerBadge> {
    return listOf(
      TravelerBadge(
        id = "badge_1",
        title = "Sahyadri Scout",
        description = "Completed 3 mountain treks across the Western Ghats",
        iconEmoji = "🏔️",
        isUnlocked = true,
        rewardCoins = 200
      ),
      TravelerBadge(
        id = "badge_2",
        title = "Coastline Wanderer",
        description = "Explored Konkan and Goa coastal beach trails",
        iconEmoji = "🌊",
        isUnlocked = true,
        rewardCoins = 250
      ),
      TravelerBadge(
        id = "badge_3",
        title = "Smart Saver",
        description = "Saved over ₹3,000 using RoamingIQ package deals",
        iconEmoji = "💰",
        isUnlocked = true,
        rewardCoins = 300
      ),
      TravelerBadge(
        id = "badge_4",
        title = "Community Pioneer",
        description = "Shared verified travel reviews and helped 50+ roamers",
        iconEmoji = "⭐",
        isUnlocked = true,
        rewardCoins = 400
      ),
      TravelerBadge(
        id = "badge_5",
        title = "Globe Trotter",
        description = "Explored 5 distinct destination hubs across India",
        iconEmoji = "✈️",
        isUnlocked = true,
        rewardCoins = 500
      )
    )
  }

  fun getDiscoverableTravelers(): List<DiscoverableTraveler> = _discoverableTravelersFlow.value

  fun sendChatConnectionRequest(
    receiverId: String,
    receiverName: String,
    receiverAvatar: String,
    message: String
  ): Result<ChatConnectionRequest> {
    val uid = currentSessionUser?.userId ?: "user_akash"
    val uName = currentSessionUser?.displayName ?: "Akash Wanve"
    val userProfile = getUserProfile(uid, currentSessionUser?.email ?: "user@roamingiq.in", uName)

    val req = ChatConnectionRequest(
      requestId = "req_${System.currentTimeMillis()}",
      senderId = uid,
      senderName = uName,
      senderAvatar = userProfile.photoUrl,
      receiverId = receiverId,
      receiverName = receiverName,
      receiverAvatar = receiverAvatar,
      message = message.ifBlank { "Hey $receiverName, let's connect and share travel itineraries!" },
      status = "PENDING",
      timestamp = "Just now"
    )
    val list = _chatConnectionRequestsFlow.value.toMutableList()
    list.add(0, req)
    _chatConnectionRequestsFlow.value = list
    return Result.success(req)
  }

  fun acceptChatConnectionRequest(requestId: String): Result<DirectConversationItem> {
    val list = _chatConnectionRequestsFlow.value.toMutableList()
    val idx = list.indexOfFirst { it.requestId == requestId }
    if (idx < 0) return Result.failure(IllegalArgumentException("Request not found."))
    val req = list[idx]
    req.status = "ACCEPTED"
    list[idx] = req
    _chatConnectionRequestsFlow.value = list

    val convId = "conv_${minOf(req.senderId, req.receiverId)}_${maxOf(req.senderId, req.receiverId)}"
    val convs = _directConversationsFlow.value.toMutableList()
    var targetConv = convs.find { it.id == convId || it.otherUserId == req.senderId }
    if (targetConv == null) {
      targetConv = DirectConversationItem(
        id = convId,
        otherUserId = req.senderId,
        otherUserName = req.senderName,
        otherUserAvatar = req.senderAvatar,
        lastMessageText = "Connection accepted! Let's explore together 🎒",
        lastMessageTime = "Just now",
        unreadCount = 0
      )
      convs.add(0, targetConv)
      _directConversationsFlow.value = convs
    }
    return Result.success(targetConv)
  }

  fun declineChatConnectionRequest(requestId: String): Result<Boolean> {
    val list = _chatConnectionRequestsFlow.value.toMutableList()
    val idx = list.indexOfFirst { it.requestId == requestId }
    if (idx >= 0) {
      val req = list[idx]
      req.status = "DECLINED"
      list[idx] = req
      _chatConnectionRequestsFlow.value = list
      return Result.success(true)
    }
    return Result.failure(IllegalArgumentException("Request not found."))
  }

  fun adminGrantWalletCredits(userId: String, amountInr: Double, reason: String): Boolean {
    val wallet = getUserWallet(userId)
    wallet.balanceInr += amountInr
    val txn = WalletTransaction(
      title = "Admin Wallet Grant",
      amountInr = amountInr,
      isCredit = true,
      description = reason.ifBlank { "Discretionary credit adjustment by administrator" },
      type = "ADMIN_GRANT"
    )
    val list = _walletTransactionsMap.getOrPut(userId) { mutableListOf() }
    list.add(0, txn)
    _walletsFlow.value = _userWalletsMap.toMap()

    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "ADMIN_WALLET_GRANT", currentSessionUser?.userId ?: "admin", "2026-11-29", "Granted ₹$amountInr to $userId. Reason: $reason"))
    scope.launch(Dispatchers.IO) {
      try {
        FirestoreRepository.logAdminAction("ADMIN_WALLET_GRANT", "Granted ₹$amountInr to $userId. Reason: $reason")
      } catch (_: Exception) {}
    }
    return true
  }

  fun adminGrantRewardCoins(userId: String, coins: Int, reason: String): Boolean {
    val wallet = getUserWallet(userId)
    wallet.rewardCoins += coins
    _walletsFlow.value = _userWalletsMap.toMap()

    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "ADMIN_REWARD_COINS_GRANT", currentSessionUser?.userId ?: "admin", "2026-11-29", "Granted $coins RoamingCoins to $userId. Reason: $reason"))
    scope.launch(Dispatchers.IO) {
      try {
        FirestoreRepository.logAdminAction("ADMIN_REWARD_COINS_GRANT", "Granted $coins RoamingCoins to $userId. Reason: $reason")
      } catch (_: Exception) {}
    }
    return true
  }

  fun adminToggleUserVerification(userId: String): Boolean {
    val profile = userProfilesMap[userId]
    val newStatus = if (profile != null) {
      profile.isVerified = !profile.isVerified
      profile.isVerified
    } else true
    val travelers = _discoverableTravelersFlow.value.toMutableList()
    val tIdx = travelers.indexOfFirst { it.userId == userId }
    if (tIdx >= 0) {
      val old = travelers[tIdx]
      travelers[tIdx] = old.copy(isVerified = !old.isVerified)
      _discoverableTravelersFlow.value = travelers
    }
    auditLogs.add(0, AuditLogEntry("log_${System.currentTimeMillis()}", "ADMIN_TOGGLE_VERIFICATION", currentSessionUser?.userId ?: "admin", "2026-11-29", "Toggled verification for $userId to $newStatus"))
    scope.launch(Dispatchers.IO) {
      try {
        FirestoreRepository.logAdminAction("ADMIN_TOGGLE_VERIFICATION", "Toggled verification for $userId to $newStatus")
      } catch (_: Exception) {}
    }
    return newStatus
  }

  private val _supportThreadsFlow = MutableStateFlow(supportConversations.toList())
  val supportThreadsFlow: StateFlow<List<SupportConversation>> = _supportThreadsFlow.asStateFlow()

  private val _operatorSettlementsFlow = MutableStateFlow<BackendOperatorSettlementsDto?>(null)
  val operatorSettlementsFlow: StateFlow<BackendOperatorSettlementsDto?> = _operatorSettlementsFlow.asStateFlow()

  private val _adminUsersFlow = MutableStateFlow<List<BackendAdminUserDto>>(emptyList())
  val adminUsersFlow: StateFlow<List<BackendAdminUserDto>> = _adminUsersFlow.asStateFlow()

  private fun formatEpochTime(epochSec: Double): String {
    if (epochSec <= 0.0) return "Just now"
    return try {
      val sdf = java.text.SimpleDateFormat("dd MMM, h:mm a", java.util.Locale.US)
      sdf.format(java.util.Date((epochSec * 1000.0).toLong()))
    } catch (_: Exception) {
      "Recent"
    }
  }

  suspend fun registerOperatorBackend(
    businessName: String,
    category: String,
    contactName: String,
    contactEmail: String,
    password: String
  ): Triple<Boolean, String, String?> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val cleanEmail = contactEmail.trim().lowercase()
    if (businessName.isBlank() || cleanEmail.isBlank() || password.isBlank() || contactName.isBlank()) {
      return@withContext Triple(false, "All operator registration fields are required.", null)
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).registerOperator(
        BackendOperatorRegisterRequest(
          business_name = businessName.trim(),
          category = category.trim().ifBlank { "Travel Operator" },
          contact_name = contactName.trim(),
          contact_email = cleanEmail,
          password = password
        )
      )
      val opId = resp.operator_id?.takeIf { it.isNotBlank() }
      val tok = resp.token.takeIf { it.isNotBlank() }
      val statusUpper = resp.status.trim().uppercase().ifBlank { "SUBMITTED" }
      if (opId != null) {
        synchronized(this@RoamingRepository) {
          registerOperator(
            OperatorProfile(
              operatorId = opId,
              businessName = businessName.trim(),
              category = category.trim().ifBlank { "Travel Operator" },
              contactName = contactName.trim(),
              contactEmail = cleanEmail,
              status = statusUpper
            )
          )
        }
      }
      if (opId != null && tok != null && statusUpper == "APPROVED") {
        applyAuthenticatedSession(
          token = tok,
          userId = opId,
          email = cleanEmail,
          fullName = businessName.trim(),
          role = "OPERATOR",
          operatorId = opId
        )
      }
      Triple(true, "Partner application submitted (${opId ?: "PENDING"}). Awaiting Admin approval.", opId)
    } catch (e: Exception) {
      Triple(false, BackendClient.parseApiError(e), null)
    }
  }

  suspend fun requestPasswordResetDetailed(email: String): Result<BackendPasswordResetResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val clean = email.trim().lowercase()
      if (clean.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Please enter your registered email address."))
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl)
          .resetPassword(BackendPasswordResetRequest(email = clean))
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun requestPasswordResetBackend(email: String): Pair<Boolean, String> =
    requestPasswordResetDetailed(email).fold(
      onSuccess = { resp ->
        val text = resp.delivery_notice.ifBlank {
          resp.message.ifBlank { "Password reset request processed." }
        }
        Pair(resp.email_dispatched, text)
      },
      onFailure = { err -> Pair(false, err.message ?: "Failed to request password reset.") }
    )

  suspend fun confirmPasswordResetBackend(token: String, newPassword: String): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val cleanToken = token.trim()
      if (cleanToken.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Please enter your password reset token."))
      }
      if (newPassword.length < 6) {
        return@withContext Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl)
          .confirmPasswordReset(BackendPasswordResetConfirmRequest(token = cleanToken, new_password = newPassword))
        Result.success(resp.message.ifBlank { "Password updated successfully." })
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun createBookingWithBackend(
    itemId: String,
    itemTitle: String,
    category: String,
    operatorId: String,
    travelDate: String,
    quantity: Int,
    subItemId: String = "",
    guestName: String,
    guestPhone: String = "",
    amountInr: Int,
    notes: String = "",
    paymentMode: String = "DIRECT_UPI",
    datesSubtitleOverride: String? = null
  ): Result<BookingRecord> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      val simId = "DEMO-BK-${System.currentTimeMillis() % 1000000}"
      val simRecord = BookingRecord(
        bookingId = simId,
        userId = currentSessionUser?.userId ?: "demo_explorer",
        itemTitle = "$itemTitle (Simulated)",
        category = category.uppercase(),
        amountPaidInr = amountInr,
        status = "SIMULATED",
        date = travelDate,
        referenceNumber = "DEMO-REF-${simId.takeLast(4)}",
        operatorId = "op_demo",
        datesSubtitle = datesSubtitleOverride ?: "$travelDate • ${quantity.coerceAtLeast(1)} Guest(s) • Demo",
        guestName = guestName.trim().ifBlank { "Demo Traveler" },
        itemId = itemId,
        subItemId = subItemId,
        quantity = quantity.coerceAtLeast(1),
        paymentMode = "SIMULATED_NO_PAYMENT",
        adminNotes = "Simulated Demo booking. No backend request, payment, or Firestore write occurred."
      )
      synchronized(this@RoamingRepository) {
        addBooking(simRecord)
      }
      return@withContext Result.success(simRecord)
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to create a booking."))
    val activeUid = currentSessionUser?.userId ?: AuthSessionStore.loadSession()?.userId
      ?: return@withContext Result.failure(IllegalStateException("Authenticated user session missing."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createBooking(
        token = bearer,
        request = CreateBookingRequest(
          item_id = itemId,
          item_title = itemTitle,
          category = category.uppercase(),
          amount_paid_inr = amountInr,
          operator_id = operatorId.ifBlank { "op_roamingiq" },
          date = travelDate,
          guest_name = guestName.trim(),
          sub_item_id = subItemId,
          payment_mode = paymentMode,
          passenger_count = quantity.coerceAtLeast(1),
          passenger_phone = guestPhone.trim(),
          notes = notes.trim()
        )
      )
      val record = BookingRecord(
        bookingId = resp.booking_id,
        userId = activeUid,
        itemTitle = itemTitle,
        category = category.uppercase(),
        amountPaidInr = amountInr,
        status = resp.booking_status.ifBlank { "REQUESTED" },
        date = travelDate,
        referenceNumber = resp.reference_number.ifBlank { resp.booking_id },
        operatorId = operatorId.ifBlank { "op_roamingiq" },
        datesSubtitle = datesSubtitleOverride ?: "$travelDate • ${quantity.coerceAtLeast(1)} Guest(s)",
        guestName = guestName.trim(),
        itemId = itemId,
        subItemId = subItemId,
        quantity = quantity.coerceAtLeast(1),
        paymentMode = paymentMode
      )
      synchronized(this@RoamingRepository) {
        addBooking(record)
      }
      Result.success(record)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  private fun mapBackendActivity(dto: BackendActivityDto): ActivityItem {
    val discount = dto.discounted_price_inr ?: (dto.price_inr * 0.85).toInt()
    val gallery = dto.gallery.ifEmpty { listOfNotNull(dto.image_url.takeIf { it.isNotBlank() }) }
    return ActivityItem(
      id = dto.id,
      title = dto.title,
      category = dto.category,
      location = dto.location.ifBlank { dto.destination },
      duration = dto.duration,
      priceInr = dto.price_inr,
      rating = (dto.rating ?: 4.6).toFloat(),
      difficulty = dto.difficulty ?: "Moderate",
      imageUrl = dto.image_url,
      description = dto.description,
      highlights = dto.highlights,
      discountedPriceInr = discount,
      originalPriceInr = dto.price_inr,
      destination = dto.destination.ifBlank { dto.location },
      gallery = gallery,
      galleryUrls = gallery,
      inclusions = dto.inclusions,
      isGroupBooking = dto.is_group_booking,
      isStandalone = dto.is_standalone,
      linkedPackageId = dto.linked_package_id,
      availabilityType = dto.availability_type,
      availableSlots = dto.available_slots,
      schedules = dto.schedules,
      status = dto.status
    )
  }

  suspend fun fetchActivitiesFromBackend(
    category: String? = null,
    destination: String? = null,
    search: String? = null
  ): Result<List<ActivityItem>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listActivities(
        category = category?.takeIf { it != "All" && it.isNotBlank() },
        destination = destination?.takeIf { it.isNotBlank() },
        search = search?.takeIf { it.isNotBlank() }
      )
      val mapped = resp.activities.map { mapBackendActivity(it) }
      synchronized(this@RoamingRepository) {
        val isUnfiltered = (category.isNullOrBlank() || category.equals("All", true)) && destination.isNullOrBlank() && search.isNullOrBlank()
        if (isUnfiltered) {
          activities.clear()
          activities.addAll(mapped)
        } else if (mapped.isNotEmpty()) {
          mapped.forEach { act ->
            val idx = activities.indexOfFirst { it.id == act.id }
            if (idx >= 0) activities[idx] = act else activities.add(0, act)
          }
        }
        _activitiesFlow.value = activities.toList()
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun createOrUpdateActivityWithBackend(
    activity: ActivityItem,
    isEdit: Boolean
  ): Result<ActivityItem> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    val req = BackendActivityCreateRequest(
      title = activity.title,
      category = activity.category,
      location = activity.location,
      destination = activity.destination,
      duration = activity.duration,
      price_inr = activity.priceInr,
      discounted_price_inr = activity.discountedPriceInr,
      rating = activity.rating.toDouble(),
      difficulty = activity.difficulty,
      image_url = activity.imageUrl,
      gallery = activity.galleryUrls,
      description = activity.description,
      highlights = activity.highlights,
      inclusions = activity.inclusions,
      is_group_booking = activity.isGroupBooking,
      is_standalone = activity.isStandalone,
      linked_package_id = activity.linkedPackageId,
      availability_type = activity.availabilityType,
      available_slots = activity.availableSlots,
      schedules = activity.availableSchedules,
      status = activity.status
    )
    return@withContext try {
      val saved = if (isEdit) {
        BackendClient.getApi(aiEngineSettings.backendUrl).updateActivity(bearer, activity.id, req)
        activity
      } else {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createActivity(bearer, req)
        activity.copy(id = resp.activity_id.ifBlank { activity.id })
      }
      synchronized(this@RoamingRepository) {
        if (isEdit) updateActivity(saved) else addActivity(saved)
      }
      Result.success(saved)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun deleteActivityWithBackend(activityId: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).deleteActivity(bearer, activityId)
        synchronized(this@RoamingRepository) {
          deleteActivity(activityId)
        }
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun createOrUpdatePackageWithBackend(
    pkg: TravelPackage,
    isEdit: Boolean
  ): Result<TravelPackage> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    val req = BackendPackageCreateRequest(
      title = pkg.title,
      destination = pkg.destination,
      category = pkg.category,
      description = pkg.description,
      highlights = pkg.highlights,
      cover_image_url = pkg.imageUrl,
      gallery = pkg.galleryUrls,
      price_inr = pkg.originalPriceInr.takeIf { it > 0 } ?: pkg.priceInr,
      discounted_price_inr = pkg.discountedPriceInr,
      duration_days = pkg.durationDays,
      duration_nights = maxOf(0, pkg.durationDays - 1),
      inclusions = pkg.inclusions,
      exclusions = pkg.exclusions,
      terms = pkg.terms,
      cancellation_policy = pkg.cancellationPolicy,
      min_group_size = pkg.minGroupSize,
      max_group_size = pkg.maxGroupSize,
      is_featured = pkg.isFeatured,
      is_trending = pkg.isTrending,
      is_recommended = pkg.isRecommended,
      status = pkg.status,
      booking_deadline_days = pkg.bookingDeadlineDays,
      departure_dates = pkg.departures.map { it.departureDate }
    )
    return@withContext try {
      val saved = if (isEdit) {
        BackendClient.getApi(aiEngineSettings.backendUrl).updatePackage(bearer, pkg.id, req)
        pkg
      } else {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createPackage(bearer, req)
        pkg.copy(id = resp.package_id?.takeIf { it.isNotBlank() } ?: pkg.id)
      }
      synchronized(this@RoamingRepository) {
        if (isEdit) updatePackage(saved) else addPackage(saved)
      }
      Result.success(saved)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun duplicatePackageWithBackend(pkgId: String): Result<TravelPackage> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).duplicatePackage(bearer, pkgId)
        val src = packages.find { it.id == pkgId }
        val copy = (src ?: TravelPackage(
          id = resp.new_package_id ?: "pkg_${System.currentTimeMillis()}",
          title = resp.title ?: "Package Copy",
          destination = "Goa",
          durationDays = 3,
          priceInr = 5999,
          category = "Explore",
          organizer = "RoamingIQ Expeditions",
          imageUrl = ""
        )).copy(
          id = resp.new_package_id ?: "pkg_${System.currentTimeMillis()}",
          title = resp.title ?: "${src?.title ?: "Package"} (Copy)",
          status = "DRAFT"
        )
        synchronized(this@RoamingRepository) {
          packages.removeAll { it.id == copy.id }
          packages.add(0, copy)
          _packagesFlow.value = packages.toList()
        }
        Result.success(copy)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun archivePackageWithBackend(pkgId: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).deletePackage(bearer, pkgId)
        synchronized(this@RoamingRepository) {
          archivePackage(pkgId)
        }
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun submitCustomTripRequestWithBackend(request: CustomTripRequest): Result<CustomTripRequest> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      if (activeEnvironment == AppEnvironment.DEMO) {
        return@withContext Result.failure(IllegalStateException("Demo Mode: Trip request submission requires a Preview or Production account."))
      }
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to submit a custom trip request."))
      val currentUid = currentSessionUser?.userId ?: AuthSessionStore.loadSession()?.userId
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createTripRequest(
          token = bearer,
          request = BackendTripRequestCreate(
            owner_id = currentUid,
            origin = request.startingCity.ifBlank { "Pune" },
            destination = request.destination.ifBlank { "Goa" },
            start_date = request.startDate.takeIf { it.isNotBlank() },
            duration_days = request.durationDays.coerceAtLeast(1),
            travellers = request.travellersCount.coerceAtLeast(1),
            budget_inr = request.budgetInr.toDouble(),
            preferences = (request.travelPreferences + request.activitiesInterests).distinct(),
            notes = request.notes
          )
        )
        val saved = request.copy(
          id = resp.id.ifBlank { request.id },
          requestNumber = resp.id.ifBlank { request.requestNumber },
          status = "REQUESTED"
        )
        synchronized(this@RoamingRepository) {
          submitCustomTripRequest(saved)
        }
        Result.success(saved)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchMembershipPlansFromBackend(): Result<List<MembershipPlan>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listMembershipPlans()
        synchronized(this@RoamingRepository) {
          resp.plans.forEach { dto ->
            val existing = membershipPlans.find { it.id == dto.plan_id }
            if (existing != null) {
              existing.name = dto.title.ifBlank { existing.name }
              existing.priceInr = dto.price_inr
              existing.durationMonths = if (dto.duration_days >= 3650) 0 else maxOf(1, dto.duration_days / 30)
              existing.tripCredits = dto.credits
              existing.description = dto.description.ifBlank { existing.description }
              existing.isLifetime = dto.duration_days >= 3650 || dto.plan_id == "plan_lifetime"
              existing.hasLifetimeLibraryEntitlement = existing.isLifetime
            }
          }
          _membershipPlansFlow.value = membershipPlans.toList()
        }
        Result.success(membershipPlans.toList())
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchMyMembershipsFromBackend(): Result<BackendMyMembershipsResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getMyMemberships(bearer)
        synchronized(this@RoamingRepository) {
          val uid = resp.user_id.ifBlank { currentSessionUser?.userId ?: "user_akash" }
          resp.active_entitlements.forEach { ent ->
            val plan = membershipPlans.find { it.id == ent.plan_id }
            val existing = customerMemberships.find { it.id == ent.booking_id || it.paymentReference == ent.booking_id }
            val isLife = ent.plan_id == "plan_lifetime" || plan?.isLifetime == true
            if (existing == null) {
              customerMemberships.add(
                0,
                CustomerMembership(
                  id = ent.booking_id.ifBlank { ent.id },
                  userId = uid,
                  planId = ent.plan_id,
                  planName = plan?.name ?: ent.plan_id,
                  status = ent.status.ifBlank { "ACTIVE" },
                  startDate = formatEpochTime(ent.granted_at),
                  expiryDate = if (isLife) "Permanent" else "Active",
                  amountPaidInr = plan?.priceInr ?: 0,
                  paymentMethod = "DIRECT_UPI",
                  tripCreditsAllocated = plan?.tripCredits ?: 0,
                  hasLifetimeLibraryEntitlement = isLife,
                  paymentReference = ent.booking_id,
                  isLifetime = isLife
                )
              )
            } else {
              existing.status = ent.status.ifBlank { "ACTIVE" }
              existing.hasLifetimeLibraryEntitlement = isLife
              existing.isLifetime = isLife
            }
            if (isLife && itineraryAccessEntitlements.none { it.userId == uid && it.accessType == "LIFETIME_ANNUAL" }) {
              itineraryAccessEntitlements.add(
                ItineraryAccessEntitlement(
                  id = ent.id,
                  userId = uid,
                  itineraryId = "ALL_LIFETIME",
                  accessType = "LIFETIME_ANNUAL",
                  grantedAt = formatEpochTime(ent.granted_at),
                  notes = "Active entitlement from backend"
                )
              )
            }
          }
          resp.membership_orders.forEach { order ->
            val isPending = order.booking_status.uppercase() !in listOf("PAID", "CONFIRMED")
            if (isPending && customerMemberships.none { it.id == order.booking_id }) {
              val plan = membershipPlans.find { it.id == order.plan_id }
              customerMemberships.add(
                CustomerMembership(
                  id = order.booking_id,
                  userId = uid,
                  planId = order.plan_id,
                  planName = order.item_title.ifBlank { plan?.name ?: order.plan_id },
                  status = "PAYMENT_PENDING",
                  startDate = formatEpochTime(order.created_at),
                  expiryDate = "Pending Verification",
                  amountPaidInr = order.amount_paid_inr,
                  paymentMethod = "DIRECT_UPI",
                  tripCreditsAllocated = plan?.tripCredits ?: 0,
                  hasLifetimeLibraryEntitlement = plan?.isLifetime == true,
                  paymentReference = order.booking_id,
                  isLifetime = plan?.isLifetime == true
                )
              )
            }
          }
          _customerMembershipsFlow.value = customerMemberships.toList()
          _itineraryAccessEntitlementsFlow.value = itineraryAccessEntitlements.toList()
        }
        Result.success(resp)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchCommunityPostsFromBackend(
    destination: String? = null,
    hashtag: String? = null,
    search: String? = null
  ): Result<List<SocialPost>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val uid = currentSessionUser?.userId
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listCommunityPosts(
        destination = destination?.takeIf { it.isNotBlank() && it != "All" },
        hashtag = hashtag?.takeIf { it.isNotBlank() },
        search = search?.takeIf { it.isNotBlank() },
        currentUserId = uid
      )
      val mapped = resp.posts.map { dto ->
        val img = dto.media_urls.firstOrNull() ?: ""
        SocialPost(
          id = dto.id,
          authorName = dto.author_name,
          authorHandle = dto.author_handle,
          authorAvatar = dto.author_avatar,
          destinationTag = dto.destination_tag ?: "India",
          caption = dto.caption,
          imageUrl = img,
          likesCount = dto.likes_count,
          commentsCount = dto.comments_count,
          timestamp = formatEpochTime(dto.created_at),
          isVerifiedTraveller = dto.is_verified_traveller,
          postType = dto.post_type,
          mediaUrls = dto.media_urls,
          packageTagId = dto.package_tag_id ?: "",
          packageTagTitle = dto.package_tag_title ?: "",
          hashtags = dto.hashtags,
          isLiked = dto.is_liked,
          isSaved = dto.is_saved,
          authorId = dto.user_id
        )
      }
      synchronized(this@RoamingRepository) {
        posts.clear()
        posts.addAll(mapped)
        _postsFlow.value = posts.toList()
      }
      Result.success(mapped)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun createCommunityPostWithBackend(
    caption: String,
    mediaUrls: List<String>,
    postType: String = "TEXT",
    destinationTag: String? = null,
    packageTagId: String? = null,
    packageTagTitle: String? = null,
    hashtags: List<String> = emptyList()
  ): Result<SocialPost> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Publishing community posts is disabled."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to publish a post."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createCommunityPost(
        token = bearer,
        request = BackendPostCreateRequest(
          caption = caption.trim(),
          media_urls = mediaUrls,
          post_type = postType,
          destination_tag = destinationTag?.takeIf { it.isNotBlank() },
          package_tag_id = packageTagId?.takeIf { it.isNotBlank() },
          package_tag_title = packageTagTitle?.takeIf { it.isNotBlank() },
          hashtags = hashtags
        )
      )
      val user = currentSessionUser
      val created = SocialPost(
        id = resp.post_id.ifBlank { "post_${System.currentTimeMillis()}" },
        authorName = user?.displayName ?: "Traveler",
        authorHandle = user?.username ?: "@traveler",
        authorAvatar = user?.photoUrl ?: "",
        destinationTag = destinationTag ?: "India",
        caption = caption.trim(),
        imageUrl = mediaUrls.firstOrNull() ?: "",
        likesCount = 0,
        commentsCount = 0,
        timestamp = "Just now",
        isVerifiedTraveller = resp.is_verified_traveller,
        postType = postType,
        mediaUrls = mediaUrls,
        packageTagId = packageTagId ?: "",
        packageTagTitle = packageTagTitle ?: "",
        hashtags = hashtags,
        authorId = user?.userId ?: ""
      )
      synchronized(this@RoamingRepository) {
        posts.add(0, created)
        _postsFlow.value = posts.toList()
      }
      Result.success(created)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun togglePostLikeWithBackend(postId: String): Result<BackendToggleLikeResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to like posts."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).toggleCommunityLike(bearer, postId)
        synchronized(this@RoamingRepository) {
          val idx = posts.indexOfFirst { it.id == postId }
          if (idx >= 0) {
            posts[idx] = posts[idx].copy(isLiked = resp.liked, likesCount = resp.likes_count)
            _postsFlow.value = posts.toList()
          }
        }
        Result.success(resp)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchPostCommentsFromBackend(postId: String): Result<List<PostCommentItem>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listCommunityComments(postId)
        val mapped = resp.comments.map { c ->
          PostCommentItem(
            id = c.id,
            authorName = c.author_name,
            authorAvatar = "",
            commentText = c.comment_text,
            timestamp = formatEpochTime(c.created_at),
            isVerifiedTraveller = false
          )
        }
        synchronized(this@RoamingRepository) {
          val idx = posts.indexOfFirst { it.id == postId }
          if (idx >= 0) {
            posts[idx] = posts[idx].copy(commentsList = mapped, commentsCount = mapped.size)
            _postsFlow.value = posts.toList()
          }
        }
        Result.success(mapped)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun addPostCommentWithBackend(postId: String, text: String): Result<PostCommentItem> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to comment."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).addCommunityComment(
          token = bearer,
          postId = postId,
          request = BackendCommentCreateRequest(comment_text = text.trim())
        )
        val dto = resp.comment
        val item = PostCommentItem(
          id = dto?.id ?: "comm_${System.currentTimeMillis()}",
          authorName = dto?.author_name ?: (currentSessionUser?.displayName ?: "You"),
          authorAvatar = currentSessionUser?.photoUrl ?: "",
          commentText = dto?.comment_text ?: text.trim(),
          timestamp = "Just now"
        )
        synchronized(this@RoamingRepository) {
          val idx = posts.indexOfFirst { it.id == postId }
          if (idx >= 0) {
            val updated = posts[idx].commentsList + item
            posts[idx] = posts[idx].copy(commentsList = updated, commentsCount = updated.size)
            _postsFlow.value = posts.toList()
          }
        }
        Result.success(item)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun toggleFollowUserWithBackend(targetUserId: String, handleOrName: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to follow travelers."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).toggleFollowUser(bearer, targetUserId)
        synchronized(this@RoamingRepository) {
          val next = _followingUsers.value.toMutableSet()
          if (resp.following) next.add(handleOrName) else next.remove(handleOrName)
          _followingUsers.value = next
        }
        Result.success(resp.following)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun reportPostWithBackend(
    postId: String,
    reason: String,
    targetType: String = "POST"
  ): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to submit a report."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).reportCommunityContent(
          token = bearer,
          request = BackendReportRequest(target_type = targetType, target_id = postId, reason = reason)
        )
        synchronized(this@RoamingRepository) {
          reportPost(postId, reason)
        }
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun blockUserWithBackend(blockedUserId: String, userHandle: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to block a user."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).blockCommunityUser(
          token = bearer,
          request = BackendBlockRequest(blocked_user_id = blockedUserId)
        )
        synchronized(this@RoamingRepository) {
          blockUser(userHandle)
        }
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun searchChatUsersFromBackend(query: String = ""): Result<List<BackendChatUserDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to search travelers."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).searchChatUsers(bearer, query)
        Result.success(resp.users)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchConversationsFromBackend(): Result<List<DirectConversationItem>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val existing = _directConversationsFlow.value
      val bearer = authBearerOrNull()
      if (activeEnvironment == AppEnvironment.DEMO || bearer == null) {
        if (existing.isNotEmpty()) {
          return@withContext Result.success(existing)
        }
        initDefaultCommunityTravelersAndWallets()
        return@withContext Result.success(_directConversationsFlow.value)
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listConversations(bearer)
        val mapped = resp.conversations.map { dto ->
          DirectConversationItem(
            id = dto.id,
            otherUserId = dto.other_user_id,
            otherUserName = dto.other_user_name,
            otherUserAvatar = dto.other_user_avatar,
            lastMessageText = dto.last_message,
            lastMessageTime = formatEpochTime(dto.last_time),
            unreadCount = dto.unread_count
          )
        }
        if (mapped.isNotEmpty()) {
          _directConversationsFlow.value = mapped
          Result.success(mapped)
        } else if (existing.isNotEmpty()) {
          Result.success(existing)
        } else {
          initDefaultCommunityTravelersAndWallets()
          Result.success(_directConversationsFlow.value)
        }
      } catch (e: Exception) {
        if (existing.isNotEmpty()) {
          Result.success(existing)
        } else {
          initDefaultCommunityTravelersAndWallets()
          Result.success(_directConversationsFlow.value)
        }
      }
    }

  suspend fun fetchConversationMessagesFromBackend(conversationId: String): Result<List<DirectChatMessage>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val uid = currentSessionUser?.userId ?: "user_akash"
      val firestoreMsgs = try {
        FirestoreRepository.fetchChatMessagesFromFirestore(conversationId)
      } catch (_: Exception) { emptyList() }

      val bearer = authBearerOrNull()
      if (activeEnvironment == AppEnvironment.DEMO || bearer == null) {
        if (firestoreMsgs.isNotEmpty()) {
          return@withContext Result.success(firestoreMsgs)
        }
        return@withContext Result.success(getSeedMessagesForConversation(conversationId, uid))
      }
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getConversationMessages(bearer, conversationId)
        val mapped = resp.messages.map { m ->
          DirectChatMessage(
            id = m.id,
            senderId = m.sender_id,
            senderName = m.sender_name,
            receiverId = m.receiver_id,
            messageText = m.message_text,
            mediaUrl = m.media_url ?: "",
            timestamp = formatEpochTime(m.timestamp),
            isDelivered = m.is_delivered,
            isRead = m.is_read,
            isOutgoing = uid.isNotBlank() && m.sender_id == uid
          )
        }
        val combined = if (firestoreMsgs.isNotEmpty()) {
          (mapped + firestoreMsgs).distinctBy { it.id }
        } else mapped
        Result.success(if (combined.isNotEmpty()) combined else getSeedMessagesForConversation(conversationId, uid))
      } catch (e: Exception) {
        if (firestoreMsgs.isNotEmpty()) {
          Result.success(firestoreMsgs)
        } else {
          Result.success(getSeedMessagesForConversation(conversationId, uid))
        }
      }
    }

  private fun getSeedMessagesForConversation(convId: String, currentUid: String): List<DirectChatMessage> {
    return when {
      convId.contains("riya") -> listOf(
        DirectChatMessage(
          id = "msg_riya_1",
          senderId = "user_riya_sharma",
          senderName = "Riya Sharma",
          receiverId = currentUid,
          messageText = "Hi there! I saw you are planning a trip to Mahabaleshwar soon 🍓",
          timestamp = "10:20 AM",
          isDelivered = true,
          isRead = true,
          isOutgoing = false
        ),
        DirectChatMessage(
          id = "msg_riya_2",
          senderId = currentUid,
          senderName = "You",
          receiverId = "user_riya_sharma",
          messageText = "Yes! Exploring strawberry farms and Arthur's Seat viewpoint. Any stay tips?",
          timestamp = "10:25 AM",
          isDelivered = true,
          isRead = true,
          isOutgoing = true
        ),
        DirectChatMessage(
          id = "msg_riya_3",
          senderId = "user_riya_sharma",
          senderName = "Riya Sharma",
          receiverId = currentUid,
          messageText = "The sunset viewpoint at Mahabaleshwar was stunning! Are you planning to visit?",
          timestamp = "10:30 AM",
          isDelivered = true,
          isRead = false,
          isOutgoing = false
        )
      )
      convId.contains("rohan") -> listOf(
        DirectChatMessage(
          id = "msg_rohan_1",
          senderId = "user_rohan_deshmukh",
          senderName = "Rohan Deshmukh",
          receiverId = currentUid,
          messageText = "Hey! Let's split a cab for the Devkund waterfall trek this Saturday.",
          timestamp = "Yesterday",
          isDelivered = true,
          isRead = true,
          isOutgoing = false
        )
      )
      convId.contains("tanvi") -> listOf(
        DirectChatMessage(
          id = "msg_tanvi_1",
          senderId = "user_tanvi_patil",
          senderName = "Tanvi Patil",
          receiverId = currentUid,
          messageText = "Thanks for the stay recommendation in Alibaug! Booked through RoamingIQ.",
          timestamp = "27 Nov",
          isDelivered = true,
          isRead = true,
          isOutgoing = false
        )
      )
      else -> listOf(
        DirectChatMessage(
          id = "msg_seed_${System.currentTimeMillis()}",
          senderId = "user_roamer",
          senderName = "Fellow Explorer",
          receiverId = currentUid,
          messageText = "Connection request accepted! Happy to share travel tips and itineraries.",
          timestamp = "Just now",
          isDelivered = true,
          isRead = true,
          isOutgoing = false
        )
      )
    }
  }

  suspend fun sendDirectChatMessageWithBackend(
    receiverId: String,
    messageText: String,
    mediaUrl: String? = null
  ): Result<Pair<String, DirectChatMessage>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val uid = currentSessionUser?.userId ?: "user_akash"
    val uName = currentSessionUser?.displayName ?: "Akash Wanve"
    val msgId = "msg_${System.currentTimeMillis()}"
    val conversationId = if (receiverId.startsWith("conv_")) receiverId else "conv_${minOf(uid, receiverId)}_${maxOf(uid, receiverId)}"

    val localMsg = DirectChatMessage(
      id = msgId,
      senderId = uid,
      senderName = uName,
      receiverId = receiverId,
      messageText = messageText.trim(),
      mediaUrl = mediaUrl ?: "",
      timestamp = "Just now",
      isDelivered = true,
      isRead = false,
      isOutgoing = true
    )

    try {
      FirestoreRepository.sendChatMessageToFirestore(conversationId, localMsg)
    } catch (_: Exception) {}

    val currentList = _directConversationsFlow.value.toMutableList()
    val existingIdx = currentList.indexOfFirst { it.otherUserId == receiverId || it.id == conversationId }
    if (existingIdx >= 0) {
      val old = currentList[existingIdx]
      currentList[existingIdx] = old.copy(lastMessageText = localMsg.messageText, lastMessageTime = "Just now")
    } else {
      val targetTraveler = _discoverableTravelersFlow.value.find { it.userId == receiverId }
      currentList.add(0, DirectConversationItem(
        id = conversationId,
        otherUserId = receiverId,
        otherUserName = targetTraveler?.name ?: "Fellow Traveler",
        otherUserAvatar = targetTraveler?.avatar ?: "",
        lastMessageText = localMsg.messageText,
        lastMessageTime = "Just now",
        unreadCount = 0
      ))
    }
    _directConversationsFlow.value = currentList

    val bearer = authBearerOrNull()
    if (activeEnvironment == AppEnvironment.DEMO || bearer == null) {
      return@withContext Result.success(Pair(conversationId, localMsg))
    }

    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).sendChatMessage(
        token = bearer,
        request = BackendSendMessageRequest(
          receiver_id = receiverId,
          message_text = messageText.trim(),
          media_url = mediaUrl?.takeIf { it.isNotBlank() }
        )
      )
      val m = resp.message
      val msg = DirectChatMessage(
        id = m?.id ?: msgId,
        senderId = m?.sender_id ?: uid,
        senderName = m?.sender_name ?: uName,
        receiverId = receiverId,
        messageText = m?.message_text ?: messageText.trim(),
        mediaUrl = m?.media_url ?: "",
        timestamp = "Just now",
        isDelivered = true,
        isRead = false,
        isOutgoing = true
      )
      Result.success(Pair(resp.conversation_id, msg))
    } catch (e: Exception) {
      Result.success(Pair(conversationId, localMsg))
    }
  }

  suspend fun fetchGroupTripCommunityFromBackend(packageId: String): Result<GroupTripCommunity> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to access group trip community."))
      val uid = currentSessionUser?.userId ?: ""
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getGroupTripCommunity(bearer, packageId)
        val mapped = GroupTripCommunity(
          packageId = resp.package_id.ifBlank { packageId },
          tripTitle = resp.trip_title.ifBlank { "Group Trip" },
          destination = resp.destination,
          departureDate = resp.departure_date,
          maxCapacity = resp.max_capacity,
          confirmedCount = resp.confirmed_count,
          isAuthorizedMember = resp.is_authorized_member,
          members = resp.members.map { m ->
            GroupTripMemberItem(
              userId = m.user_id,
              userName = m.full_name,
              role = "Confirmed Traveler"
            )
          },
          announcements = resp.announcements.map { a ->
            GroupTripAnnouncementItem(
              id = a.id,
              title = a.title,
              body = a.body,
              timestamp = formatEpochTime(a.created_at),
              isPinned = true
            )
          },
          messages = resp.messages.map { msg ->
            GroupTripMessageItem(
              id = msg.id,
              senderId = msg.sender_id,
              senderName = msg.sender_name,
              messageText = msg.message_text,
              mediaUrl = msg.media_url ?: "",
              timestamp = formatEpochTime(msg.created_at),
              isMe = uid.isNotBlank() && msg.sender_id == uid
            )
          }
        )
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun postGroupTripMessageWithBackend(
    packageId: String,
    messageText: String,
    mediaUrl: String? = null
  ): Result<GroupTripMessageItem> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to post in group chat."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).postGroupTripMessage(
        token = bearer,
        packageId = packageId,
        request = BackendGroupTripPostRequest(message_text = messageText.trim(), media_url = mediaUrl)
      )
      val msg = resp.message
      val mapped = GroupTripMessageItem(
        id = msg?.id ?: "gmsg_${System.currentTimeMillis()}",
        senderId = msg?.sender_id ?: (currentSessionUser?.userId ?: ""),
        senderName = msg?.sender_name ?: (currentSessionUser?.displayName ?: "You"),
        messageText = msg?.message_text ?: messageText.trim(),
        mediaUrl = msg?.media_url ?: "",
        timestamp = "Just now",
        isMe = true
      )
      Result.success(mapped)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchSupportThreadsFromBackend(statusFilter: String? = null): Result<List<SupportConversation>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to view support threads."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listSupportThreads(bearer, statusFilter)
        val mapped = resp.threads.map { dto ->
          val existing = synchronized(this@RoamingRepository) {
            supportConversations.find { it.conversationId == dto.id }
          }
          val resolvedName = dto.user_name.ifBlank { dto.customer_name }
          val existingMsgs = existing?.messages?.toMutableList() ?: mutableListOf()
          SupportConversation(
            conversationId = dto.id,
            userId = dto.user_id,
            packageId = existing?.packageId.orEmpty(),
            bookingId = existing?.bookingId.orEmpty(),
            subject = dto.subject,
            status = dto.status,
            messages = existingMsgs,
            customerName = resolvedName,
            customerEmail = dto.user_email,
            messageCount = maxOf(dto.messages_count, existingMsgs.size)
          )
        }
        synchronized(this@RoamingRepository) {
          supportConversations.clear()
          supportConversations.addAll(mapped)
          _supportThreadsFlow.value = supportConversations.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchSupportThreadDetailFromBackend(threadId: String): Result<SupportConversation> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getSupportThreadDetail(bearer, threadId)
        val th = resp.thread
          ?: return@withContext Result.failure(IllegalStateException("Support thread not found."))
        val mappedMsgs = resp.messages.map { m ->
          val isAdminSide = m.sender_role.uppercase() in listOf("ADMIN", "SUPERADMIN")
          SupportMessage(
            messageId = m.id,
            senderName = m.sender_name,
            text = m.message_text,
            timestamp = formatEpochTime(m.created_at),
            isAdmin = isAdminSide,
            isPrivateNote = m.is_internal_note,
            senderRole = m.sender_role
          )
        }.toMutableList()
        val existing = synchronized(this@RoamingRepository) {
          supportConversations.find { it.conversationId == th.id }
        }
        val conv = SupportConversation(
          conversationId = th.id,
          userId = th.user_id,
          packageId = existing?.packageId.orEmpty(),
          bookingId = existing?.bookingId.orEmpty(),
          subject = th.subject,
          status = th.status,
          messages = mappedMsgs,
          customerName = th.user_name.ifBlank { th.customer_name }.ifBlank { existing?.customerName.orEmpty() },
          customerEmail = th.user_email.ifBlank { existing?.customerEmail.orEmpty() },
          messageCount = mappedMsgs.size
        )
        synchronized(this@RoamingRepository) {
          val idx = supportConversations.indexOfFirst { it.conversationId == conv.conversationId }
          if (idx >= 0) supportConversations[idx] = conv else supportConversations.add(0, conv)
          _supportThreadsFlow.value = supportConversations.toList()
        }
        Result.success(conv)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun createSupportThreadWithBackend(
    subject: String,
    message: String,
    category: String = "GENERAL",
    bookingId: String? = null,
    targetUserId: String? = null
  ): Result<SupportConversation> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to open a support ticket."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createSupportThread(
        token = bearer,
        request = BackendSupportThreadCreateRequest(
          subject = subject.trim(),
          message = message.trim(),
          category = category,
          target_user_id = targetUserId?.takeIf { it.isNotBlank() }
        )
      )
      val isAdminRole = currentSessionRole.uppercase() in listOf("ADMIN", "SUPERADMIN")
      val initialMsg = SupportMessage(
        messageId = "msg_${System.currentTimeMillis()}",
        senderName = currentSessionUser?.displayName ?: if (isAdminRole) "RoamingIQ Support" else "You",
        text = message.trim(),
        timestamp = "Just now",
        isAdmin = isAdminRole,
        senderRole = currentSessionRole
      )
      val conv = SupportConversation(
        conversationId = resp.thread_id,
        userId = targetUserId?.takeIf { it.isNotBlank() } ?: (currentSessionUser?.userId ?: ""),
        bookingId = bookingId.orEmpty(),
        subject = subject.trim(),
        status = "OPEN",
        messages = mutableListOf(initialMsg),
        customerName = if (targetUserId.isNullOrBlank()) (currentSessionUser?.displayName ?: "") else "",
        customerEmail = if (targetUserId.isNullOrBlank()) (currentSessionUser?.email ?: "") else "",
        messageCount = 1
      )
      synchronized(this@RoamingRepository) {
        supportConversations.removeAll { it.conversationId == conv.conversationId }
        supportConversations.add(0, conv)
        _supportThreadsFlow.value = supportConversations.toList()
      }
      Result.success(conv)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun replySupportThreadWithBackend(
    threadId: String,
    messageText: String,
    isInternalNote: Boolean = false,
    newStatus: String? = null
  ): Result<SupportMessage> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to send support reply."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).replySupportThread(
        token = bearer,
        threadId = threadId,
        request = BackendSupportReplyRequest(
          message_text = messageText.trim(),
          is_internal_note = isInternalNote,
          new_status = newStatus
        )
      )
      val isAdminRole = currentSessionRole.uppercase() in listOf("ADMIN", "SUPERADMIN")
      val msg = SupportMessage(
        messageId = resp.message_id.ifBlank { "msg_${System.currentTimeMillis()}" },
        senderName = currentSessionUser?.displayName ?: if (isAdminRole) "RoamingIQ Admin" else "You",
        text = messageText.trim(),
        timestamp = "Just now",
        isAdmin = isAdminRole,
        isPrivateNote = isInternalNote,
        senderRole = currentSessionRole
      )
      synchronized(this@RoamingRepository) {
        val conv = supportConversations.find { it.conversationId == threadId }
        if (conv != null) {
          if (conv.messages.none { it.messageId == msg.messageId }) {
            conv.messages.add(msg)
          }
          conv.messageCount = conv.messages.size
          if (resp.updated_status.isNotBlank()) conv.status = resp.updated_status
          _supportThreadsFlow.value = supportConversations.toList()
        }
      }
      Result.success(msg)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun updateSupportThreadStatusWithBackend(
    threadId: String,
    status: String
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).updateSupportThreadStatus(
        token = bearer,
        threadId = threadId,
        request = BackendSupportStatusUpdateRequest(status = status)
      )
      synchronized(this@RoamingRepository) {
        supportConversations.find { it.conversationId == threadId }?.status = status
        _supportThreadsFlow.value = supportConversations.toList()
      }
      Result.success(true)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchOperatorBookingsFromBackend(): Result<List<BookingRecord>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Operator authentication required."))
      return@withContext try {
        val list = BackendClient.getApi(aiEngineSettings.backendUrl).getOperatorBookings(bearer)
        val mapped = list.map { mapBackendBooking(it) }
        synchronized(this@RoamingRepository) {
          val opId = currentOperatorId
          if (!opId.isNullOrBlank()) {
            bookings.removeAll { it.operatorId == opId }
          }
          mapped.forEach { rec ->
            val idx = bookings.indexOfFirst { it.bookingId == rec.bookingId }
            if (idx >= 0) bookings[idx] = rec else bookings.add(rec)
          }
          _bookingsFlow.value = bookings.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun performOperatorBookingActionWithBackend(
    bookingId: String,
    action: String,
    reason: String = ""
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Operator authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).performOperatorBookingAction(
        token = bearer,
        bookingId = bookingId,
        request = BackendOperatorBookingActionRequest(action = action.uppercase(), reason = reason)
      )
      val nextStatus = resp.new_status.ifBlank { if (action.equals("ACCEPT", true)) "ACCEPTED" else "REJECTED" }
      synchronized(this@RoamingRepository) {
        val b = bookings.find { it.bookingId == bookingId }
        if (b != null) {
          b.status = nextStatus
          _bookingsFlow.value = bookings.toList()
        }
      }
      Result.success(nextStatus)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchOperatorSettlementsFromBackend(): Result<BackendOperatorSettlementsDto> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Operator authentication required."))
      return@withContext try {
        val dto = BackendClient.getApi(aiEngineSettings.backendUrl).getOperatorSettlements(bearer)
        _operatorSettlementsFlow.value = dto
        Result.success(dto)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchAdminBookingsFromBackend(): Result<List<BookingRecord>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val list = BackendClient.getApi(aiEngineSettings.backendUrl).listAdminBookings(bearer)
        val mapped = list.map { mapBackendBooking(it) }
        synchronized(this@RoamingRepository) {
          bookings.clear()
          bookings.addAll(mapped)
          _bookingsFlow.value = bookings.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchAdminOperatorsFromBackend(): Result<List<OperatorProfile>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val list = BackendClient.getApi(aiEngineSettings.backendUrl).listAdminOperators(bearer)
        val mapped = list.map { dto ->
          OperatorProfile(
            operatorId = dto.id,
            businessName = dto.business_name,
            category = dto.category,
            contactName = dto.contact_name,
            contactEmail = dto.contact_email,
            status = dto.status
          )
        }
        synchronized(this@RoamingRepository) {
          operators.clear()
          operators.addAll(mapped)
          _operatorsFlow.value = operators.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun updateOperatorStatusWithBackend(
    operatorId: String,
    targetStatus: String,
    reason: String = ""
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateAdminOperatorStatus(
        token = bearer,
        operatorId = operatorId,
        request = BackendAdminStatusUpdateRequest(status = targetStatus.uppercase(), reason = reason)
      )
      val next = resp.new_status?.takeIf { it.isNotBlank() } ?: targetStatus.uppercase()
      synchronized(this@RoamingRepository) {
        when (next) {
          "APPROVED" -> approveOperator(operatorId, reason)
          "SUSPENDED" -> suspendOperator(operatorId, reason)
          "REJECTED" -> rejectOperator(operatorId, reason)
          else -> updateOperatorStatus(operatorId, next)
        }
      }
      Result.success(next)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchAdminUsersFromBackend(): Result<List<BackendAdminUserDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val users = BackendClient.getApi(aiEngineSettings.backendUrl).listAdminUsers(bearer)
        _adminUsersFlow.value = users
        Result.success(users)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun updateBookingStatusWithBackend(
    bookingId: String,
    newStatus: String,
    reason: String = ""
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateBookingStatus(
        token = bearer,
        bookingId = bookingId,
        request = UpdateBookingStatusRequest(status = newStatus.uppercase(), reason = reason)
      )
      val applied = resp.new_status.ifBlank { newStatus.uppercase() }
      synchronized(this@RoamingRepository) {
        val b = bookings.find { it.bookingId == bookingId }
        if (b != null) {
          b.status = applied
          if (reason.isNotBlank()) b.adminNotes = reason
          _bookingsFlow.value = bookings.toList()
        }
      }
      Result.success(applied)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun uploadMediaViaBackend(
    fileName: String,
    bytes: ByteArray,
    mimeType: String = "image/jpeg",
    folder: String = "destinations",
    listingId: String? = null
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to upload media."))
    val role = currentSessionRole.trim().uppercase()
    if (role !in setOf("SUPERADMIN", "ADMIN", "OPERATOR")) {
      return@withContext Result.failure(IllegalStateException("Media uploads are disabled for customer accounts."))
    }
    if (role == "OPERATOR" && listingId.isNullOrBlank()) {
      return@withContext Result.failure(IllegalStateException("Operator uploads require an assigned property listing ID."))
    }
    return@withContext try {
      val reqFile = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
      val part = MultipartBody.Part.createFormData("file", fileName, reqFile)
      val folderPart = folder.toRequestBody("text/plain".toMediaTypeOrNull())
      val listingPart = listingId?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody("text/plain".toMediaTypeOrNull())
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).uploadMedia(bearer, part, folderPart, listingPart)
      val resolvedUrl = resp.secure_url.ifBlank { resp.url }
      if (resolvedUrl.isBlank()) {
        Result.failure(IllegalStateException("Server returned empty media URL."))
      } else {
        Result.success(resolvedUrl)
      }
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }



  suspend fun updateUserProfileWithBackend(
    fullName: String?,
    phone: String? = null,
    bio: String? = null,
    avatarUrl: String? = null
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Profile modifications are not saved."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to update profile."))
    if (!avatarUrl.isNullOrBlank()) {
      val lower = avatarUrl.trim().lowercase()
      if (lower.startsWith("data:") || lower.startsWith("content://") || lower.startsWith("file://")) {
        return@withContext Result.failure(IllegalArgumentException("Local URIs and Base64 strings are not allowed. Upload avatar via /api/v1/media/upload first."))
      }
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateMyProfile(
        token = bearer,
        request = BackendUpdateProfileRequest(
          full_name = fullName?.trim(),
          phone = phone?.trim(),
          bio = bio?.trim(),
          avatar_url = avatarUrl?.trim()
        )
      )
      synchronized(this@RoamingRepository) {
        currentSessionUser?.let { u ->
          if (!fullName.isNullOrBlank()) u.displayName = fullName.trim()
          if (bio != null) u.bio = bio.trim()
          if (!avatarUrl.isNullOrBlank()) u.photoUrl = avatarUrl.trim()
        }
      }
      Result.success(resp.status == "UPDATED" || resp.user != null)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  data class DestinationsCatalogPage(
    val destinations: List<Destination>,
    val page: Int,
    val limit: Int,
    val total: Int,
    val hasMore: Boolean
  )

  private fun mapBackendDestinationDto(dto: BackendDestinationDto): Destination {
    val existing = destinations.find {
      it.id.equals(dto.id, ignoreCase = true) || it.name.equals(dto.name, ignoreCase = true)
    }
    val resolvedCover = dto.image_url?.takeIf { it.isNotBlank() }
      ?: dto.cover_image_url?.takeIf { it.isNotBlank() }
      ?: dto.hero_image_url?.takeIf { it.isNotBlank() }
    val resolvedBestSeasons = dto.best_season.ifBlank { dto.best_seasons.ifBlank { dto.best_time_to_visit } }
    val resolvedCategory = dto.category.ifBlank { dto.categories.firstOrNull().orEmpty() }
    val resolvedTagline = dto.tagline.ifBlank { dto.short_description }
    val resolvedDesc = dto.description.ifBlank { dto.overview.ifBlank { dto.short_description } }
    val resolvedDailyCost = when {
      dto.avg_cost_per_day_inr > 0 -> dto.avg_cost_per_day_inr
      dto.budget_per_day_inr > 0 -> dto.budget_per_day_inr.toInt()
      else -> existing?.sampleBudgetPerDay ?: 2500
    }
    val resolvedLat = dto.lat ?: dto.latitude ?: existing?.latitude
    val resolvedLng = dto.lng ?: dto.longitude ?: existing?.longitude

    return existing?.copy(
      id = dto.id.ifBlank { existing.id },
      name = dto.name.ifBlank { existing.name },
      state = dto.state.ifBlank { existing.state },
      tagline = resolvedTagline.ifBlank { existing.tagline },
      description = resolvedDesc.ifBlank { existing.description },
      bestTimeToVisit = resolvedBestSeasons.ifBlank { existing.bestTimeToVisit },
      imageUrl = resolvedCover ?: existing.imageUrl,
      sampleBudgetPerDay = resolvedDailyCost,
      estimatedPrice = resolvedDailyCost * 3,
      category = resolvedCategory.ifBlank { existing.category },
      rating = if (dto.rating > 0) dto.rating.toFloat() else existing.rating,
      latitude = resolvedLat,
      longitude = resolvedLng
    ) ?: Destination(
      id = dto.id,
      name = dto.name,
      state = dto.state.ifBlank { "India" },
      tagline = resolvedTagline.ifBlank { "Explore Scenic Beauty & Local Culture" },
      description = resolvedDesc,
      bestTimeToVisit = resolvedBestSeasons.ifBlank { "Oct - Mar" },
      imageUrl = resolvedCover.orEmpty(),
      attractions = dto.top_attractions.ifEmpty { dto.highlights.ifEmpty { dto.popular_for } },
      sampleBudgetPerDay = resolvedDailyCost,
      estimatedPrice = resolvedDailyCost * 3,
      category = resolvedCategory.ifBlank { "Explore" },
      rating = if (dto.rating > 0) dto.rating.toFloat() else 4.6f,
      latitude = resolvedLat,
      longitude = resolvedLng
    )
  }

  suspend fun fetchDestinationsFromBackend(
    category: String? = null,
    search: String? = null
  ): Result<List<Destination>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val dtos = BackendClient.getApi(aiEngineSettings.backendUrl).listDestinations(category, search)
      val mapped = dtos.map { mapBackendDestinationDto(it) }
      synchronized(this@RoamingRepository) {
        val isUnfiltered = category.isNullOrBlank() && search.isNullOrBlank()
        if (isUnfiltered) {
          destinations.clear()
          destinations.addAll(mapped)
        } else {
          mapped.forEach { d ->
            val idx = destinations.indexOfFirst { it.id == d.id || it.name.equals(d.name, ignoreCase = true) }
            if (idx >= 0) destinations[idx] = d else destinations.add(d)
          }
        }
        _destinationsFlow.value = destinations.toList()
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Step 4: Server-side search, category filter & pagination for Explore catalog.
   */
  suspend fun fetchDestinationsCatalogFromBackend(
    category: String? = null,
    search: String? = null,
    page: Int = 1,
    limit: Int = 20
  ): Result<DestinationsCatalogPage> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listDestinationsCatalog(
        category = category?.takeIf { it.isNotBlank() && !it.equals("All", ignoreCase = true) },
        search = search?.takeIf { it.isNotBlank() },
        page = page,
        limit = limit
      )
      val mapped = resp.destinations.map { mapBackendDestinationDto(it) }
      synchronized(this@RoamingRepository) {
        mapped.forEach { d ->
          val idx = destinations.indexOfFirst { it.id == d.id || it.name.equals(d.name, ignoreCase = true) }
          if (idx >= 0) destinations[idx] = d else destinations.add(d)
        }
        _destinationsFlow.value = destinations.toList()
      }
      Result.success(
        DestinationsCatalogPage(
          destinations = mapped,
          page = resp.page,
          limit = resp.limit,
          total = resp.total,
          hasMore = resp.has_more
        )
      )
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun upsertDestinationWithBackend(dest: Destination): Result<Destination> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required to save destination."))
      return@withContext try {
        val payload = mapOf<String, Any?>(
          "id" to dest.id,
          "name" to dest.name,
          "state" to dest.state,
          "category" to dest.category,
          "tagline" to dest.tagline,
          "description" to dest.description,
          "overview" to dest.description,
          "best_seasons" to dest.bestTimeToVisit,
          "best_time_to_visit" to dest.bestTimeToVisit,
          "ideal_duration_days" to 3,
          "budget_per_day_inr" to dest.sampleBudgetPerDay.toDouble(),
          "rating" to dest.rating.toDouble(),
          "hero_image_url" to dest.imageUrl,
          "cover_image_url" to dest.imageUrl,
          "latitude" to dest.latitude,
          "longitude" to dest.longitude,
          "top_attractions" to dest.attractions,
          "popular_for" to dest.attractions
        )
        BackendClient.getApi(aiEngineSettings.backendUrl).upsertDestination(bearer, payload)
        synchronized(this@RoamingRepository) {
          updateDestination(dest)
        }
        Result.success(dest)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchSavedItemsFromBackend(): Result<List<BackendSavedItemDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to load saved items."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getMySavedItems(bearer)
        synchronized(this@RoamingRepository) {
          val destIds = resp.saved_destination_ids.ifEmpty {
            resp.items.filter { it.item_type.equals("DESTINATION", true) }.map { it.item_id }
          }
          val placeIds = resp.saved_place_ids.ifEmpty {
            resp.items.filter { it.item_type.equals("PLACE", true) }.map { it.item_id }
          }
          val actIds = resp.saved_activity_ids.ifEmpty {
            resp.items.filter { it.item_type.equals("ACTIVITY", true) }.map { it.item_id }
          }
          val pkgIds = resp.items.filter { it.item_type.equals("PACKAGE", true) }.map { it.item_id }
          savedDestinationIds.clear()
          savedDestinationIds.addAll(destIds)
          savedPlaceIds.clear()
          savedPlaceIds.addAll(placeIds)
          savedActivityIds.clear()
          savedActivityIds.addAll(actIds)
          savedPackageIds.clear()
          savedPackageIds.addAll(pkgIds)
          for (i in packages.indices) {
            val pkg = packages[i]
            val fav = pkg.id in savedPackageIds
            if (pkg.isFavourite != fav) packages[i] = pkg.copy(isFavourite = fav)
          }
          _packagesFlow.value = packages.toList()
        }
        Result.success(resp.items)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun toggleSavedItemWithBackend(
    itemId: String,
    itemType: String = "DESTINATION",
    title: String = "",
    subtitle: String = "",
    imageUrl: String = "",
    priceLabel: String = ""
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
    if (bearer == null) {
      if (activeEnvironment != AppEnvironment.DEMO) {
        return@withContext Result.failure(IllegalStateException("Please sign in to save items to your account."))
      }
      val localSaved = when (itemType.uppercase()) {
        "PLACE" -> toggleSavePlace(itemId)
        "ACTIVITY" -> toggleSaveActivity(itemId)
        "PACKAGE" -> togglePackageFavourite(itemId)
        else -> toggleSaveDestination(itemId)
      }
      return@withContext Result.success(localSaved)
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).toggleSavedItem(
        token = bearer,
        request = BackendSavedItemToggleRequest(
          item_id = itemId,
          item_type = itemType.uppercase(),
          title = title,
          subtitle = subtitle,
          image_url = imageUrl,
          price_label = priceLabel
        )
      )
      synchronized(this@RoamingRepository) {
        when (itemType.uppercase()) {
          "PLACE" -> if (resp.saved) savedPlaceIds.add(itemId) else savedPlaceIds.remove(itemId)
          "ACTIVITY" -> if (resp.saved) savedActivityIds.add(itemId) else savedActivityIds.remove(itemId)
          "PACKAGE" -> {
            if (resp.saved) savedPackageIds.add(itemId) else savedPackageIds.remove(itemId)
            val idx = packages.indexOfFirst { it.id == itemId }
            if (idx >= 0) {
              packages[idx] = packages[idx].copy(isFavourite = resp.saved)
              _packagesFlow.value = packages.toList()
            }
          }
          else -> if (resp.saved) savedDestinationIds.add(itemId) else savedDestinationIds.remove(itemId)
        }
      }
      Result.success(resp.saved)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchStaysFromBackend(
    destination: String? = null,
    category: String? = null,
    search: String? = null
  ): Result<List<StayItem>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listStays(
        destination = destination?.takeIf { it.isNotBlank() && !it.equals("All", true) },
        category = category?.takeIf { it.isNotBlank() && !it.equals("All", true) },
        search = search?.takeIf { it.isNotBlank() }
      )
      val mapped = resp.stays.map { dto ->
        val existing = stays.find { it.id == dto.id }
        val mappedRooms: MutableList<RoomOption> = dto.rooms.mapIndexed { idx, r ->
          RoomOption(
            id = (r["id"] as? String)?.takeIf { it.isNotBlank() } ?: "room_${dto.id}_$idx",
            name = (r["name"] as? String)?.takeIf { it.isNotBlank() } ?: "Deluxe Room",
            guests = (r["guests"] as? String)?.takeIf { it.isNotBlank() } ?: "2 Guests",
            bedType = (r["bedType"] as? String)?.takeIf { it.isNotBlank() } ?: "Queen Bed",
            pricePerNightInr = (r["pricePerNightInr"] as? Number)?.toInt() ?: dto.price_per_night_inr,
            features = (r["features"] as? List<*>)?.mapNotNull { it?.toString() } ?: dto.amenities.take(3),
            availableCount = (r["availableCount"] as? Number)?.toInt() ?: 4,
            roomTypeCategory = (r["roomTypeCategory"] as? String)?.takeIf { it.isNotBlank() } ?: "ROOM"
          )
        }.toMutableList()
        val finalRooms: MutableList<RoomOption> = if (mappedRooms.isNotEmpty()) {
          mappedRooms
        } else {
          existing?.rooms ?: mutableListOf(
            RoomOption("r_${dto.id}", "Standard Room", "2 Guests", "Queen Bed", dto.price_per_night_inr, listOf("AC", "Wi-Fi"))
          )
        }
        val coverImg = dto.image_url.ifBlank {
          existing?.imageUrl ?: "https://images.unsplash.com/photo-1582719508461-905c673771fd?w=800"
        }
        val mappedImages = dto.gallery.ifEmpty {
          existing?.images ?: listOf(coverImg)
        }
        StayItem(
          id = dto.id,
          operatorId = dto.operator_id.ifBlank { existing?.operatorId ?: "op_stays" },
          name = dto.name,
          category = dto.category.ifBlank { "Hotel" },
          location = dto.location.ifBlank { dto.destination },
          pricePerNightInr = dto.price_per_night_inr,
          rating = dto.rating.toFloat(),
          reviewsCount = dto.reviews_count,
          imageUrl = coverImg,
          images = mappedImages,
          amenities = dto.amenities.ifEmpty { existing?.amenities ?: listOf("Wi-Fi", "AC") },
          rooms = finalRooms,
          policies = dto.policies.ifBlank { existing?.policies ?: "Free cancellation up to 24 hours before check-in." },
          sourceStatus = dto.status.ifBlank { "LIVE" },
          description = dto.description.ifBlank { existing?.description ?: "" },
          city = dto.destination.ifBlank { "Goa" },
          assignedOperatorId = dto.operator_id.ifBlank { existing?.assignedOperatorId ?: "op_stays" }
        )
      }
      synchronized(this@RoamingRepository) {
        if (destination == null && category == null && search == null) {
          stays.clear()
          stays.addAll(mapped)
        } else {
          mapped.forEach { item ->
            val idx = stays.indexOfFirst { it.id == item.id }
            if (idx >= 0) stays[idx] = item else stays.add(item)
          }
        }
      }
      Result.success(if (mapped.isNotEmpty()) mapped else stays.toList())
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun upsertStayWithBackend(stay: StayItem): Result<StayItem> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to save property."))
      return@withContext try {
        val roomsPayload = stay.rooms.map { r ->
          mapOf<String, Any?>(
            "id" to r.id,
            "name" to r.name,
            "guests" to r.guests,
            "bedType" to r.bedType,
            "pricePerNightInr" to r.pricePerNightInr,
            "features" to r.features,
            "availableCount" to r.availableCount,
            "roomTypeCategory" to r.roomTypeCategory
          )
        }
        val req = BackendStayUpsertRequest(
          id = stay.id,
          operator_id = stay.operatorId,
          name = stay.name,
          category = stay.category,
          location = stay.location,
          destination = stay.city.ifBlank { stay.location.substringAfterLast(",").trim().ifBlank { "Goa" } },
          price_per_night_inr = stay.pricePerNightInr,
          rating = stay.rating.toDouble(),
          reviews_count = stay.reviewsCount,
          image_url = stay.imageUrl,
          gallery = stay.images,
          amenities = stay.amenities,
          rooms = roomsPayload,
          policies = stay.policies,
          description = stay.description,
          available_rooms = stay.rooms.sumOf { it.availableCount }.coerceAtLeast(1),
          status = stay.publicationStatus.ifBlank { "PUBLISHED" }
        )
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).upsertStay(bearer, req)
        val savedId = resp.stay?.id?.takeIf { it.isNotBlank() } ?: stay.id
        val saved = stay.copy(id = savedId)
        synchronized(this@RoamingRepository) {
          val idx = stays.indexOfFirst { it.id == saved.id }
          if (idx >= 0) stays[idx] = saved else stays.add(0, saved)
        }
        Result.success(saved)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun deleteStayWithBackend(stayId: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to delete property."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).deleteStay(bearer, stayId)
        synchronized(this@RoamingRepository) {
          stays.removeAll { it.id == stayId }
        }
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun searchBusesFromBackend(
    origin: String,
    destination: String,
    date: String? = null
  ): Result<List<BusItem>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).searchBuses(
        origin = origin.trim(),
        destination = destination.trim(),
        date = date?.takeIf { it.isNotBlank() }
      )
      val mapped = resp.schedules.map { dto ->
        val scheduleId = dto.id.ifBlank { dto.schedule_id }
        val existing = buses.find { it.id == scheduleId }
        val resolvedFare = if (dto.fare_inr > 0) dto.fare_inr else dto.price_inr.toInt()
        BusItem(
          id = scheduleId,
          operatorId = dto.operator_id.ifBlank { existing?.operatorId ?: "op_bus" },
          operatorName = dto.operator_name.ifBlank { existing?.operatorName ?: "RoamingIQ Bus Partner" },
          busType = dto.bus_type.ifBlank { "AC Sleeper (2+1)" },
          origin = dto.origin_city.ifBlank { dto.origin.ifBlank { origin } },
          destination = dto.destination_city.ifBlank { dto.destination.ifBlank { destination } },
          departureTime = dto.departure_time.ifBlank { "09:00 PM" },
          arrivalTime = dto.arrival_time.ifBlank { "06:30 AM" },
          duration = dto.duration_label.ifBlank { dto.duration.ifBlank { "9h 30m" } },
          fareInr = resolvedFare.coerceAtLeast(100),
          rating = dto.rating.toFloat(),
          availableSeats = dto.available_seats.coerceAtLeast(1),
          amenities = dto.amenities.ifEmpty { listOf("AC", "Charging", "Water") },
          boardingPoints = dto.boarding_points.ifEmpty { listOf("Main Bus Stand") },
          droppingPoints = dto.dropping_points.ifEmpty { listOf("Central Bus Stand") },
          isActive = dto.is_enabled && dto.is_active
        )
      }
      synchronized(this@RoamingRepository) {
        mapped.forEach { b ->
          val idx = buses.indexOfFirst { it.id == b.id }
          if (idx >= 0) buses[idx] = b else buses.add(b)
        }
      }
      Result.success(mapped)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchBusSchedulesFromBackend(operatorId: String? = null): Result<List<BusItem>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listBusSchedules(operatorId = operatorId)
        val rawItems = resp.buses.ifEmpty { resp.schedules }
        val mapped = rawItems.map { dto ->
          val scheduleId = dto.id.ifBlank { dto.schedule_id }
          val resolvedFare = if (dto.price_inr > 0.0) dto.price_inr.toInt() else dto.fare_inr
          BusItem(
            id = scheduleId,
            operatorId = dto.operator_id.ifBlank { "op_bus" },
            operatorName = dto.operator_name.ifBlank { "RoamingIQ Bus Partner" },
            busType = dto.bus_type.ifBlank { "AC Sleeper (2+1)" },
            origin = dto.origin.ifBlank { dto.origin_city.ifBlank { "Pune" } },
            destination = dto.destination.ifBlank { dto.destination_city.ifBlank { "Destination" } },
            departureTime = dto.departure_time.ifBlank { "09:00 PM" },
            arrivalTime = dto.arrival_time.ifBlank { "06:30 AM" },
            duration = dto.duration.ifBlank { dto.duration_label.ifBlank { "9h 30m" } },
            fareInr = resolvedFare.coerceAtLeast(100),
            rating = dto.rating.toFloat(),
            availableSeats = dto.available_seats,
            amenities = dto.amenities.ifEmpty { listOf("AC", "Charging") },
            boardingPoints = dto.boarding_points.ifEmpty { listOf("Main Bus Stand") },
            droppingPoints = dto.dropping_points.ifEmpty { listOf("City Center") },
            isActive = dto.is_enabled && dto.is_active
          )
        }
        synchronized(this@RoamingRepository) {
          if (operatorId.isNullOrBlank()) {
            buses.clear()
            buses.addAll(mapped)
          } else {
            mapped.forEach { b ->
              val idx = buses.indexOfFirst { it.id == b.id }
              if (idx >= 0) buses[idx] = b else buses.add(b)
            }
          }
        }
        Result.success(mapped)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun upsertBusScheduleWithBackend(bus: BusItem): Result<BusItem> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to save bus schedule."))
      return@withContext try {
        val req = BackendBusScheduleUpsertRequest(
          id = bus.id,
          route_id = bus.routeId,
          operator_id = bus.operatorId,
          operator_name = bus.operatorName,
          origin = bus.origin,
          destination = bus.destination,
          origin_city = bus.origin,
          destination_city = bus.destination,
          bus_type = bus.busType,
          departure_time = bus.departureTime,
          arrival_time = bus.arrivalTime,
          duration = bus.duration,
          duration_label = bus.duration,
          price_inr = bus.fareInr,
          fare_inr = bus.fareInr,
          total_seats = getBusTemplate(bus.templateId).totalCapacity,
          available_seats = bus.availableSeats,
          rating = bus.rating.toDouble(),
          amenities = bus.amenities,
          boarding_points = bus.boardingPoints,
          dropping_points = bus.droppingPoints,
          is_active = bus.isActive,
          is_enabled = bus.isActive
        )
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).upsertBusSchedule(bearer, req)
        val scheduleMap = resp["schedule"] as? Map<*, *>
        val returnedId = (scheduleMap?.get("id") ?: scheduleMap?.get("schedule_id"))?.toString()?.takeIf { it.isNotBlank() } ?: bus.id
        val saved = bus.copy(id = returnedId)
        synchronized(this@RoamingRepository) {
          val idx = buses.indexOfFirst { it.id == saved.id }
          if (idx >= 0) buses[idx] = saved else buses.add(0, saved)
        }
        Result.success(saved)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun askTravelAssistantWithBackend(
    message: String,
    destination: String? = null,
    budgetInr: Double? = null,
    durationDays: Int? = null
  ): Result<BackendResearchChatResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).researchChat(
        token = authBearerOrNull(),
        request = BackendResearchChatRequest(
          message = message.trim(),
          destination = destination?.takeIf { it.isNotBlank() },
          budget_inr = budgetInr,
          duration_days = durationDays
        )
      )
      Result.success(resp)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun generateTripPlanWithBackend(
    origin: String,
    destination: String,
    durationDays: Int,
    travellers: Int,
    budgetInr: Double,
    travelStyle: String = "Balanced",
    interests: List<String> = emptyList()
  ): Result<BackendTripPlanResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).planTrip(
        token = authBearerOrNull(),
        request = BackendTripPlanRequest(
          origin = origin.ifBlank { "Pune" },
          destination = destination.ifBlank { "Goa" },
          duration_days = durationDays.coerceIn(1, 30),
          travellers = travellers.coerceIn(1, 20),
          budget_inr = budgetInr.coerceAtLeast(1000.0),
          travel_style = travelStyle,
          interests = interests
        )
      )
      Result.success(resp)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchSavedItinerariesFromBackend(): Result<List<BackendSavedItineraryDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to load saved itineraries."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listSavedItineraries(bearer)
        Result.success(resp.itineraries)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  /**
   * Step 3: Real server-side AI itinerary generation via POST /api/v1/ai/itinerary.
   * Maps structured morning/afternoon/evening day cards into TravelPlan with matched local inventory.
   */
  suspend fun generateAiItineraryFromBackend(
    prefs: TravelPreferences
  ): Result<Pair<TravelPlan, String?>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to generate your personalized trip plan."))
    return@withContext try {
      val perPersonBudget = if (prefs.isTotalBudget) {
        (prefs.budgetInr / prefs.travellersCount.coerceAtLeast(1)).coerceAtLeast(500)
      } else {
        prefs.budgetInr.coerceAtLeast(500)
      }
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).generateAiItinerary(
        token = bearer,
        request = BackendAiItineraryRequest(
          destination = prefs.destination.trim(),
          origin = prefs.origin.trim().ifBlank { "Pune" },
          days = prefs.durationDays.coerceIn(1, 14),
          travelers = prefs.travellersCount.coerceIn(1, 20),
          budget_per_person_inr = perPersonBudget,
          mood = prefs.groupType.ifBlank { "Balanced" },
          interests = prefs.interests
        )
      )
      val payload = resp.itinerary
        ?: return@withContext Result.failure(IllegalStateException("Unable to build itinerary right now. Please try again."))

      val mappedDays = payload.days.map { dayDto ->
        val dayActivities = mutableListOf<ItineraryActivity>()
        dayDto.morning.forEach { slot ->
          dayActivities += ItineraryActivity(
            timeSlot = slot.time.ifBlank { "Morning" },
            title = slot.title,
            description = slot.description,
            location = slot.location.ifBlank { payload.destination },
            duration = "Morning",
            estimatedCostInr = slot.estimated_cost_inr.coerceAtLeast(0),
            category = "Morning"
          )
        }
        dayDto.afternoon.forEach { slot ->
          dayActivities += ItineraryActivity(
            timeSlot = slot.time.ifBlank { "Afternoon" },
            title = slot.title,
            description = slot.description,
            location = slot.location.ifBlank { payload.destination },
            duration = "Afternoon",
            estimatedCostInr = slot.estimated_cost_inr.coerceAtLeast(0),
            category = "Afternoon"
          )
        }
        dayDto.evening.forEach { slot ->
          dayActivities += ItineraryActivity(
            timeSlot = slot.time.ifBlank { "Evening" },
            title = slot.title,
            description = slot.description,
            location = slot.location.ifBlank { payload.destination },
            duration = "Evening",
            estimatedCostInr = slot.estimated_cost_inr.coerceAtLeast(0),
            category = "Evening"
          )
        }
        ItineraryDayPlan(
          dayNumber = dayDto.day,
          dateLabel = "Day ${dayDto.day}",
          title = dayDto.title.ifBlank { "Day ${dayDto.day} in ${payload.destination}" },
          areaCluster = dayDto.area_focus.ifBlank { payload.destination },
          activities = dayActivities,
          suggestedMeals = dayDto.meals,
          estimatedDayCostInr = dayDto.estimated_cost_inr.coerceAtLeast(0)
        )
      }

      val bs = payload.budget_summary
      val totalBudgetTarget = if (prefs.isTotalBudget) prefs.budgetInr else prefs.budgetInr * prefs.travellersCount.coerceAtLeast(1)
      val totalEst = (if (bs.total_inr > 0) bs.total_inr else payload.estimated_cost_inr).coerceAtLeast(0)
      val isOver = !bs.within_budget || totalEst > totalBudgetTarget
      val breakdown = BudgetBreakdown(
        stayCostInr = bs.stay_inr.coerceAtLeast(0),
        transportCostInr = bs.transport_inr.coerceAtLeast(0),
        activitiesCostInr = bs.activities_inr.coerceAtLeast(0),
        mealsCostInr = bs.food_inr.coerceAtLeast(0),
        emergencyBufferInr = (totalEst * 0.05).toInt(),
        totalEstimatedCostInr = totalEst,
        userBudgetInr = totalBudgetTarget,
        isOverBudget = isOver,
        budgetStatusMessage = bs.notes.ifBlank {
          if (isOver) "Estimated total ₹$totalEst is slightly above ₹$totalBudgetTarget."
          else "Fits your ₹$totalBudgetTarget budget comfortably."
        },
        costSavingTips = payload.travel_tips
      )

      val plan = TravelPlan(
        id = "ai_${System.currentTimeMillis()}",
        title = payload.title.ifBlank { "${prefs.durationDays}-Day ${payload.destination} Itinerary" },
        destination = payload.destination.ifBlank { prefs.destination },
        origin = payload.origin.ifBlank { prefs.origin },
        durationDays = mappedDays.size.coerceAtLeast(1),
        travellersCount = prefs.travellersCount,
        preferences = prefs,
        overview = payload.overview,
        dayPlans = mappedDays,
        budgetBreakdown = breakdown,
        matchedBuses = findMatchingBusesForPlanner(prefs.origin, prefs.destination),
        matchedStays = findMatchingStaysForPlanner(prefs.destination, prefs.accommodationType),
        matchedActivities = findMatchingActivitiesForPlanner(prefs.destination, prefs.interests),
        matchedPackages = findMatchingPackagesForPlanner(prefs.destination),
        safetyAdvice = payload.travel_tips,
        sourceAttribution = if (resp.source == "ai") "RoamingIQ AI Travel Planner" else "RoamingIQ Smart Planner",
        providerNote = resp.notice ?: if (resp.cached) "Instant cached AI itinerary" else "Crafted by RoamingIQ AI"
      )
      Result.success(plan to resp.notice)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Step 3: Conversational AI Concierge via POST /api/v1/ai/chat.
   */
  suspend fun sendAiChatMessageFromBackend(
    message: String,
    destination: String? = null,
    history: List<Pair<String, String>> = emptyList()
  ): Result<BackendAiChatResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to chat with RoamingIQ Concierge."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).sendAiChat(
        token = bearer,
        request = BackendAiChatRequest(
          message = message.trim(),
          destination = destination?.takeIf { it.isNotBlank() },
          history = history.takeLast(12).map { (role, content) ->
            BackendAiChatHistoryItem(role = role, content = content)
          }
        )
      )
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Step 3: Fetch persisted saved trips from GET /api/v1/ai/saved-trips and mirror into savedItinerariesFlow.
   */
  suspend fun fetchSavedTripsFromBackend(): Result<List<TravelPlan>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.success(savedItineraries.toList())
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listSavedTrips(bearer)
      val mapped = resp.trips.map { dto ->
        val params = dto.params
        val itin = dto.itinerary
        val daysCount = ((params["days"] as? Number)?.toInt() ?: (itin["days"] as? List<*>)?.size ?: 3).coerceAtLeast(1)
        val travelersCount = ((params["travelers"] as? Number)?.toInt() ?: 2).coerceAtLeast(1)
        val budgetInr = ((params["budget_per_person_inr"] as? Number)?.toInt() ?: 7500).coerceAtLeast(500)
        val originStr = (params["origin"] as? String).orEmpty().ifBlank { "Pune" }
        val estCost = ((itin["estimated_cost_inr"] as? Number)?.toInt() ?: (budgetInr * travelersCount)).coerceAtLeast(0)
        val overview = (itin["overview"] as? String).orEmpty()
        val rawTips = (itin["travel_tips"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()

        val rawDays = (itin["days"] as? List<*>)?.mapIndexedNotNull { idx, entry ->
          val map = entry as? Map<*, *> ?: return@mapIndexedNotNull null
          val dayNum = (map["day"] as? Number)?.toInt() ?: (idx + 1)
          val acts = mutableListOf<ItineraryActivity>()
          listOf("morning" to "Morning", "afternoon" to "Afternoon", "evening" to "Evening").forEach { (slotKey, slotLabel) ->
            (map[slotKey] as? List<*>)?.forEach { rawAct ->
              val am = rawAct as? Map<*, *> ?: return@forEach
              acts += ItineraryActivity(
                timeSlot = (am["time"] as? String).orEmpty().ifBlank { slotLabel },
                title = (am["title"] as? String).orEmpty().ifBlank { "Activity" },
                description = (am["description"] as? String).orEmpty(),
                location = (am["location"] as? String).orEmpty().ifBlank { dto.destination },
                duration = slotLabel,
                estimatedCostInr = ((am["estimated_cost_inr"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                category = slotLabel
              )
            }
          }
          ItineraryDayPlan(
            dayNumber = dayNum,
            dateLabel = "Day $dayNum",
            title = (map["title"] as? String).orEmpty().ifBlank { "Day $dayNum in ${dto.destination}" },
            areaCluster = (map["area_focus"] as? String).orEmpty().ifBlank { dto.destination },
            activities = acts,
            suggestedMeals = (map["meals"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
            estimatedDayCostInr = ((map["estimated_cost_inr"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
          )
        } ?: emptyList()

        TravelPlan(
          id = dto.id,
          title = dto.title.ifBlank { "$daysCount-Day ${dto.destination} Trip" },
          destination = dto.destination,
          origin = originStr,
          durationDays = daysCount,
          travellersCount = travelersCount,
          preferences = TravelPreferences(
            origin = originStr,
            destination = dto.destination,
            durationDays = daysCount,
            budgetInr = budgetInr,
            travellersCount = travelersCount
          ),
          overview = overview,
          dayPlans = rawDays,
          budgetBreakdown = BudgetBreakdown(
            stayCostInr = (estCost * 0.4).toInt(),
            transportCostInr = (estCost * 0.25).toInt(),
            activitiesCostInr = (estCost * 0.15).toInt(),
            mealsCostInr = (estCost * 0.2).toInt(),
            emergencyBufferInr = 0,
            totalEstimatedCostInr = estCost,
            userBudgetInr = budgetInr * travelersCount,
            isOverBudget = estCost > budgetInr * travelersCount,
            budgetStatusMessage = "Saved trip plan"
          ),
          safetyAdvice = rawTips,
          isSaved = true
        )
      }
      synchronized(this@RoamingRepository) {
        mapped.forEach { serverPlan ->
          val idx = savedItineraries.indexOfFirst { it.id == serverPlan.id }
          if (idx >= 0) savedItineraries[idx] = serverPlan else savedItineraries.add(serverPlan)
        }
        _savedItinerariesFlow.value = savedItineraries.toList()
      }
      Result.success(savedItineraries.toList())
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Step 3: Persist a generated TravelPlan to POST /api/v1/ai/saved-trips (and update local flow).
   */
  suspend fun saveTripToBackend(plan: TravelPlan): Result<TravelPlan> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val savedLocal = saveItinerary(plan)
    val bearer = authBearerOrNull() ?: return@withContext Result.success(savedLocal)
    return@withContext try {
      val daysPayload = plan.dayPlans.map { dp ->
        val morning = dp.activities.filter { it.category.equals("Morning", true) || it.timeSlot.contains("AM", true) }
        val evening = dp.activities.filter { it.category.equals("Evening", true) }
        val afternoon = dp.activities.filter { it !in morning && it !in evening }
        mapOf(
          "day" to dp.dayNumber,
          "title" to dp.title,
          "area_focus" to dp.areaCluster,
          "estimated_cost_inr" to dp.estimatedDayCostInr,
          "morning" to morning.map { a -> mapOf("time" to a.timeSlot, "title" to a.title, "description" to a.description, "location" to a.location, "estimated_cost_inr" to a.estimatedCostInr) },
          "afternoon" to afternoon.map { a -> mapOf("time" to a.timeSlot, "title" to a.title, "description" to a.description, "location" to a.location, "estimated_cost_inr" to a.estimatedCostInr) },
          "evening" to evening.map { a -> mapOf("time" to a.timeSlot, "title" to a.title, "description" to a.description, "location" to a.location, "estimated_cost_inr" to a.estimatedCostInr) },
          "meals" to dp.suggestedMeals
        )
      }
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).saveTrip(
        token = bearer,
        request = BackendSaveTripRequest(
          id = savedLocal.id,
          title = savedLocal.title,
          destination = savedLocal.destination,
          params = mapOf(
            "origin" to savedLocal.origin,
            "days" to savedLocal.durationDays,
            "travelers" to savedLocal.travellersCount,
            "budget_per_person_inr" to savedLocal.preferences.budgetInr,
            "mood" to savedLocal.preferences.groupType
          ),
          itinerary = mapOf(
            "title" to savedLocal.title,
            "destination" to savedLocal.destination,
            "overview" to savedLocal.overview,
            "estimated_cost_inr" to savedLocal.budgetBreakdown.totalEstimatedCostInr,
            "days" to daysPayload,
            "travel_tips" to savedLocal.safetyAdvice
          )
        )
      )
      val finalId = resp.trip?.id?.takeIf { it.isNotBlank() } ?: savedLocal.id
      val finalPlan = savedLocal.copy(id = finalId, isSaved = true)
      saveItinerary(finalPlan)
      Result.success(finalPlan)
    } catch (e: Exception) {
      Result.success(savedLocal)
    }
  }

  suspend fun deleteSavedTripFromBackend(tripId: String): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    deleteItinerary(tripId)
    val bearer = authBearerOrNull() ?: return@withContext Result.success(true)
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).deleteSavedTrip(bearer, tripId)
      Result.success(true)
    } catch (e: Exception) {
      Result.success(true)
    }
  }

  suspend fun saveItineraryWithBackend(
    id: String? = null,
    title: String,
    origin: String,
    destination: String,
    durationDays: Int,
    travellers: Int,
    budgetInr: Double,
    summary: String = "",
    days: List<Map<String, Any?>> = emptyList(),
    tips: List<String> = emptyList()
  ): Result<BackendSavedItineraryDto> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to save itinerary."))
    return@withContext try {
      val reqId = id ?: "itin_${System.currentTimeMillis()}"
      BackendClient.getApi(aiEngineSettings.backendUrl).saveItinerary(
        token = bearer,
        request = BackendSaveItineraryRequest(
          id = reqId,
          title = title,
          origin = origin,
          destination = destination,
          duration_days = durationDays,
          travellers_count = travellers,
          budget_inr = budgetInr.toInt(),
          plan_json = summary
        )
      )
      val dto = BackendSavedItineraryDto(
        id = reqId,
        title = title,
        origin = origin,
        destination = destination,
        duration_days = durationDays,
        travellers_count = travellers,
        budget_inr = budgetInr.toInt(),
        plan_json = summary
      )
      Result.success(dto)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun deleteSavedItineraryWithBackend(itineraryId: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to delete itinerary."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).deleteSavedItinerary(bearer, itineraryId)
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchNotificationsFromBackend(): Result<List<BackendNotificationItemDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to load notifications."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getMyNotifications(bearer)
        Result.success(resp.notifications)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun markNotificationReadWithBackend(notificationId: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).markNotificationRead(bearer, notificationId)
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun markAllNotificationsReadWithBackend(): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).markAllNotificationsRead(bearer)
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun clearNotificationsWithBackend(): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).clearMyNotifications(bearer)
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchTravellerProfileFromBackend(userId: String): Result<BackendCommunityUserProfileResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val viewerId = currentSessionUser?.userId
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getUserCommunityProfile(userId, viewerId)
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchAdminDashboardReportsFromBackend(): Result<BackendAdminReportsResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getAdminReports(bearer)
        Result.success(resp)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchAdminMembershipStatsFromBackend(): Result<BackendAdminMembershipStatsResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getAdminMembershipStats(bearer)
        synchronized(this@RoamingRepository) {
          resp.plans.forEach { dto ->
            val existing = membershipPlans.find { it.id == dto.plan_id }
            if (existing != null) {
              existing.name = dto.title.ifBlank { existing.name }
              existing.priceInr = dto.price_inr
              existing.tripCredits = dto.credits
              existing.description = dto.description.ifBlank { existing.description }
            }
          }
          _membershipPlansFlow.value = membershipPlans.toList()
          if (resp.free_itinerary_ids.isNotEmpty()) {
            freeItineraryDestinationIds.clear()
            freeItineraryDestinationIds.addAll(resp.free_itinerary_ids)
            destinations.forEach { d ->
              d.accessType = if (d.id in freeItineraryDestinationIds) "FREE" else "INDIVIDUAL_PURCHASE"
            }
          }
          resp.subscribers.forEach { sub ->
            val uid = (sub["user_id"] as? String).orEmpty()
            val pid = (sub["plan_id"] as? String).orEmpty()
            val st = (sub["status"] as? String).orEmpty().ifBlank { "ACTIVE" }
            if (uid.isNotBlank() && pid.isNotBlank()) {
              val existingMem = customerMemberships.find { it.userId == uid && it.planId == pid }
              if (existingMem != null) {
                existingMem.status = st
              } else {
                val plan = membershipPlans.find { it.id == pid }
                customerMemberships.add(
                  0,
                  CustomerMembership(
                    id = "SUB-${uid.takeLast(6)}-$pid",
                    userId = uid,
                    planId = pid,
                    planName = plan?.name ?: pid,
                    status = st,
                    startDate = formatEpochTime((sub["created_at"] as? Number)?.toDouble() ?: 0.0),
                    expiryDate = if (plan?.isLifetime == true) "Permanent" else "Active",
                    amountPaidInr = plan?.priceInr ?: 0,
                    paymentMethod = "DIRECT_UPI",
                    tripCreditsAllocated = plan?.tripCredits ?: 0,
                    hasLifetimeLibraryEntitlement = plan?.isLifetime == true,
                    paymentReference = pid,
                    isLifetime = plan?.isLifetime == true
                  )
                )
              }
            }
          }
          _customerMembershipsFlow.value = customerMemberships.toList()

          resp.credit_wallets.forEach { w ->
            val uid = (w["user_id"] as? String).orEmpty()
            if (uid.isNotBlank()) {
              val granted = (w["total_credits_granted"] as? Number)?.toInt() ?: 0
              val used = (w["used_credits"] as? Number)?.toInt() ?: 0
              tripCreditWallets[uid] = TripCreditWallet(userId = uid, totalCreditsGranted = granted, usedCredits = used)
            }
          }

          if (resp.audit_logs.isNotEmpty()) {
            membershipAuditLogs.clear()
            membershipAuditLogs.addAll(
              resp.audit_logs.map { log ->
                MembershipAuditLog(
                  logId = log.id,
                  action = log.action,
                  actorId = log.actor_id,
                  actorRole = "ADMIN",
                  details = log.details,
                  timestamp = formatEpochTime(log.timestamp)
                )
              }
            )
            _membershipAuditLogsFlow.value = membershipAuditLogs.toList()
          }
        }
        Result.success(resp)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun updateMembershipPlanWithBackend(
    planId: String,
    title: String,
    priceInr: Int,
    durationDays: Int,
    credits: Int,
    description: String
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).updateAdminMembershipPlan(
        token = bearer,
        planId = planId,
        request = BackendAdminMembershipPlanUpdateRequest(
          title = title,
          price_inr = priceInr,
          duration_days = durationDays,
          credits = credits,
          description = description
        )
      )
      synchronized(this@RoamingRepository) {
        membershipPlans.find { it.id == planId }?.let {
          it.name = title
          it.priceInr = priceInr
          it.tripCredits = credits
          it.description = description
        }
        _membershipPlansFlow.value = membershipPlans.toList()
      }
      Result.success(true)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun updateFreeItinerariesWithBackend(destinationIds: List<String>): Result<Int> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateFreeItineraries(
          bearer,
          BackendFreeItinerariesRequest(destination_ids = destinationIds)
        )
        synchronized(this@RoamingRepository) {
          freeItineraryDestinationIds.clear()
          freeItineraryDestinationIds.addAll(destinationIds)
          destinations.forEach { d ->
            d.accessType = if (d.id in freeItineraryDestinationIds) "FREE" else "INDIVIDUAL_PURCHASE"
          }
        }
        val count = (resp["count"] as? Number)?.toInt() ?: destinationIds.size
        Result.success(count)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun grantPromotionalMembershipWithBackend(
    userId: String,
    planId: String,
    reason: String = "Promotional grant"
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).grantAdminMembership(
        bearer,
        BackendAdminGrantMembershipRequest(user_id = userId, plan_id = planId, reason = reason)
      )
      synchronized(this@RoamingRepository) {
        grantPromotionalMembership(userId, planId, "ADMIN", reason)
      }
      Result.success(true)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun cancelMembershipWithBackend(
    userId: String,
    reason: String = "Admin manual cancellation"
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).cancelAdminMembership(
        bearer,
        userId,
        BackendAdminCancelMembershipRequest(reason = reason)
      )
      synchronized(this@RoamingRepository) {
        customerMemberships.filter { it.userId == userId }.forEach { it.status = "CANCELLED" }
        _customerMembershipsFlow.value = customerMemberships.toList()
      }
      Result.success(true)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun adjustTripCreditsWithBackend(
    userId: String,
    adjustment: Int,
    reason: String
  ): Result<BackendAdminCreditAdjustResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adjustAdminCredits(
        bearer,
        BackendAdminCreditAdjustRequest(user_id = userId, adjustment = adjustment, reason = reason)
      )
      synchronized(this@RoamingRepository) {
        tripCreditWallets[userId] = TripCreditWallet(
          userId = userId,
          totalCreditsGranted = resp.total_credits_granted,
          usedCredits = resp.used_credits
        )
      }
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchTripRequestsFromBackend(): Result<List<CustomTripRequest>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to fetch trip requests."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listTripRequests(bearer)
        val mapped = resp.requests.map { dto ->
          val propMap = dto.proposal
          val prop = if (propMap != null) {
            CustomPackageProposal(
              proposalId = (propMap["proposal_id"] as? String) ?: "prop_${dto.id}",
              requestId = dto.id,
              title = (propMap["title"] as? String) ?: "${dto.destination} Custom Package",
              destination = dto.destination,
              durationDays = (propMap["duration_days"] as? Number)?.toInt() ?: dto.duration_days,
              totalPriceInr = (propMap["total_price_inr"] as? Number)?.toInt() ?: 0,
              pricePerPersonInr = ((propMap["total_price_inr"] as? Number)?.toInt() ?: 0) / dto.travellers.coerceAtLeast(1),
              travellersCount = dto.travellers,
              inclusions = (propMap["inclusions"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
              exclusions = (propMap["exclusions"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
              accommodationSummary = (propMap["accommodation_summary"] as? String) ?: "",
              transportSummary = (propMap["transport_summary"] as? String) ?: "",
              activitiesSummary = (propMap["activities_summary"] as? String) ?: "",
              assignedConsultantName = (propMap["assigned_consultant"] as? String) ?: (dto.assigned_consultant ?: "RoamingIQ Specialist")
            )
          } else null
          CustomTripRequest(
            id = dto.id,
            requestNumber = dto.id,
            destination = dto.destination,
            startDate = dto.start_date ?: "Flexible",
            durationDays = dto.duration_days,
            travellersCount = dto.travellers,
            startingCity = dto.origin,
            budgetInr = dto.budget_inr?.toInt() ?: 6000,
            travelPreferences = dto.preferences,
            notes = dto.notes ?: "",
            status = dto.status.uppercase(),
            createdAt = formatEpochTime(dto.created_at),
            assignedConsultantName = dto.assigned_consultant?.takeIf { it.isNotBlank() } ?: "RoamingIQ Lead Consultant",
            proposal = prop,
            userId = dto.owner_id
          )
        }
        synchronized(this@RoamingRepository) {
          customTripRequests.clear()
          customTripRequests.addAll(mapped)
          _customTripRequestsFlow.value = customTripRequests.toList()
        }
        Result.success(mapped)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun sendTripProposalWithBackend(
    requestId: String,
    proposal: CustomPackageProposal,
    adminNotes: String = ""
  ): Result<CustomPackageProposal> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).sendTripRequestProposal(
        token = bearer,
        requestId = requestId,
        request = BackendTripProposalRequest(
          title = proposal.title,
          total_price_inr = proposal.totalPriceInr,
          duration_days = proposal.durationDays,
          accommodation_summary = proposal.accommodationSummary,
          transport_summary = proposal.transportSummary,
          activities_summary = proposal.activitiesSummary,
          inclusions = proposal.inclusions,
          exclusions = proposal.exclusions,
          assigned_consultant = proposal.assignedConsultantName,
          admin_notes = adminNotes
        )
      )
      val savedId = (resp.proposal?.get("proposal_id") as? String) ?: proposal.proposalId
      val finalProp = proposal.copy(proposalId = savedId, status = "SENT")
      synchronized(this@RoamingRepository) {
        sendCustomPackageProposal(finalProp, "ADMIN")
      }
      Result.success(finalProp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun updateTripRequestStatusWithBackend(
    requestId: String,
    newStatus: String,
    notes: String = ""
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateTripRequestStatus(
        token = bearer,
        requestId = requestId,
        request = BackendTripRequestStatusUpdateRequest(status = newStatus, admin_notes = notes)
      )
      val applied = resp.new_status ?: newStatus.uppercase()
      synchronized(this@RoamingRepository) {
        customTripRequests.find { it.id == requestId || it.requestNumber == requestId }?.status = applied
        _customTripRequestsFlow.value = customTripRequests.toList()
      }
      Result.success(applied)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchAdminStatusAndUsageFromBackend(): Result<Pair<BackendAdminStatusResponse, BackendAdminUsageResponse>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val api = BackendClient.getApi(aiEngineSettings.backendUrl)
        val statusResp = api.getAdminStatus(bearer)
        val usageResp = api.getAdminUsage(bearer)
        val geminiConfigured = (statusResp.provider_status["gemini_api_configured"] as? Boolean) ?: false
        val cacheCount = (statusResp.cache_stats["size"] as? Number)?.toInt()
          ?: (statusResp.cache_stats["entries"] as? Number)?.toInt()
          ?: aiEngineSettings.cachedItinerariesCount
        synchronized(this@RoamingRepository) {
          aiEngineSettings.isGeminiKeyConfigured = geminiConfigured
          aiEngineSettings.activeProvider = if (geminiConfigured) "GEMINI_AI" else "HYBRID_LOCAL"
          aiEngineSettings.promptTemplateVersion = statusResp.prompt_version.ifBlank { aiEngineSettings.promptTemplateVersion }
          aiEngineSettings.rateLimitPerMinute = statusResp.rate_limit_per_minute
          aiEngineSettings.requestCountThisSession = usageResp.total_events
          aiEngineSettings.cachedItinerariesCount = cacheCount
          _aiSettingsFlow.value = aiEngineSettings.copy()
        }
        Result.success(Pair(statusResp, usageResp))
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun resetAiUsageWithBackend(): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).resetAdminUsage(bearer)
        synchronized(this@RoamingRepository) {
          resetAiUsage()
        }
        Result.success(resp.message.ifBlank { "AI request quotas reset." })
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun clearAiCacheWithBackend(): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).clearAdminCache(bearer)
        synchronized(this@RoamingRepository) {
          aiEngineSettings.cachedItinerariesCount = 0
          _aiSettingsFlow.value = aiEngineSettings.copy()
        }
        Result.success(resp.message.ifBlank { "AI research cache purged." })
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun updateKnowledgeReviewStatusWithBackend(
    docId: String,
    reviewStatus: String
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateKnowledgeStatus(
        bearer,
        docId,
        BackendKnowledgeStatusRequest(review_status = reviewStatus.uppercase())
      )
      val applied = reviewStatus.uppercase()
      synchronized(this@RoamingRepository) {
        val idx = destinationKnowledgeBase.indexOfFirst { it.id == docId }
        if (idx >= 0) {
          destinationKnowledgeBase[idx] = destinationKnowledgeBase[idx].copy(reviewStatus = applied)
          _destKnowledgeFlow.value = destinationKnowledgeBase.toList()
        }
      }
      Result.success(resp.message.ifBlank { applied })
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchAdminSettingsFromBackend(): Result<BackendPlatformSettingsDto> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getAdminSettings(bearer)
        val dto = resp.settings ?: BackendPlatformSettingsDto()
        synchronized(this@RoamingRepository) {
          platformSettings.defaultCommissionRate = dto.commission_rate
          platformSettings.cancellationWindowHours = dto.cancellation_window_hours
        }
        Result.success(dto)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun saveAdminSettingsWithBackend(
    commissionRate: Int,
    cancellationWindowHours: Int = platformSettings.cancellationWindowHours
  ): Result<BackendPlatformSettingsDto> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val req = BackendPlatformSettingsDto(
        commission_rate = commissionRate,
        cancellation_window_hours = cancellationWindowHours,
        supported_cities = platformSettings.supportedCities
      )
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateAdminSettings(bearer, req)
      val saved = resp.settings ?: req
      synchronized(this@RoamingRepository) {
        platformSettings.defaultCommissionRate = saved.commission_rate
        platformSettings.cancellationWindowHours = saved.cancellation_window_hours
      }
      Result.success(saved)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchCommunityAnnouncementsFromBackend(): Result<List<CommunityAnnouncement>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listCommunityAnnouncements()
        val mapped = resp.announcements.map { a ->
          CommunityAnnouncement(
            announcementId = a.id,
            title = a.title,
            content = a.content,
            author = a.author.ifBlank { "RoamingIQ Admin Central" },
            timestamp = formatEpochTime(a.created_at)
          )
        }
        synchronized(this@RoamingRepository) {
          if (mapped.isNotEmpty()) {
            announcements.clear()
            announcements.addAll(mapped)
            _announcementsFlow.value = announcements.toList()
          }
        }
        Result.success(mapped)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchAdminCommunityModerationFromBackend(): Result<BackendAdminCommunityReportsResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getAdminCommunityReports(bearer)
        Result.success(resp)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun moderateCommunityPostWithBackend(
    postId: String,
    action: String,
    reason: String = ""
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    val normalizedAction = when (action.trim().uppercase()) {
      "DISMISS" -> "DISMISS_REPORT"
      "REMOVE" -> "HIDE"
      else -> action.trim().uppercase()
    }
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).moderateCommunityPost(
        token = bearer,
        postId = postId,
        request = BackendCommunityModerationRequest(action = normalizedAction, reason = reason)
      )
      synchronized(this@RoamingRepository) {
        if (normalizedAction in setOf("DELETE", "HIDE")) {
          posts.removeAll { it.id == postId }
          _postsFlow.value = posts.toList()
        }
      }
      Result.success(resp.status)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  /**
   * Role-based media upload guard mirroring backend media endpoints RBAC:
   * - SUPERADMIN: full media management
   * - ADMIN: approved app content folders
   * - OPERATOR: property/listing photos ONLY for listings assigned to that operator
   * - CUSTOMER / USER: no media uploads
   */
  fun canCurrentUserUploadMedia(folder: String = "destinations", listingId: String? = null): Boolean {
    val role = currentSessionRole.trim().uppercase()
    val safeFolder = folder.trim().lowercase()
    return when (role) {
      "SUPERADMIN" -> true
      "ADMIN" -> safeFolder in setOf(
        "destinations", "packages", "activities", "banners", "cms",
        "stays", "properties", "operator_verification", "operator_listings",
        "brand", "branding", "knowledge", "general"
      )
      "OPERATOR" -> {
        val cleanListing = listingId?.trim().orEmpty()
        safeFolder in setOf("stays", "properties", "operator_listings", "operator_properties") &&
          cleanListing.isNotBlank() &&
          stays.any { it.id == cleanListing && (it.assignedOperatorId == currentOperatorId || it.assignedOperatorId.isBlank()) }
      }
      else -> false
    }
  }

  /**
   * Authenticated Admin Direct UPI Verification & Rejection (Fixes F1).
   * Calls POST /api/v1/payments/direct-upi/{transaction_id}/admin-verify using Admin Bearer JWT.
   */
  suspend fun adminVerifyDirectUpiWithBackend(
    transactionId: String,
    action: String = "APPROVE",
    utrNumber: String? = null,
    creditedAmountInr: Int? = null,
    notes: String = ""
  ): Result<BackendDirectUpiReconcileResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    if (activeEnvironment == AppEnvironment.DEMO || !activeEnvironment.allowsStaffPortals) {
      return@withContext Result.failure(IllegalStateException("Demo Mode: Payment verification is disabled."))
    }
    if (currentSessionRole !in listOf("ADMIN", "SUPERADMIN")) {
      return@withContext Result.failure(IllegalStateException("Unauthorized: Admin role required."))
    }
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication token required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).adminVerifyDirectUpi(
        token = bearer,
        transactionId = transactionId.trim(),
        request = BackendAdminDirectUpiVerifyRequest(
          action = action.trim().uppercase(),
          utr_number = utrNumber?.trim(),
          credited_amount_inr = creditedAmountInr,
          notes = notes.trim()
        )
      )
      if (resp.status == "VERIFIED") {
        synchronizeBackendReconciliationResponse(resp, notes)
      } else if (resp.status == "REJECTED") {
        synchronized(this@RoamingRepository) {
          val idx = directUpiTransactions.indexOfFirst { it.transactionId == resp.transaction_id }
          if (idx != -1) {
            val existing = directUpiTransactions[idx]
            directUpiTransactions[idx] = existing.copy(
              status = "REJECTED",
              adminNotes = notes.ifBlank { "Rejected by admin" }
            )
            _directUpiTransactionsFlow.value = directUpiTransactions.toList()
          }
          val bIdx = bookings.indexOfFirst { it.bookingId == resp.booking_id }
          if (bIdx != -1) {
            bookings[bIdx].status = "PAYMENT_REJECTED"
            _bookingsFlow.value = bookings.toList()
          }
        }
      }
      Result.success(resp)
    } catch (e: Exception) {
      val errMsg = BackendClient.parseApiError(e)
      handleAuthHttpFailure(e, expireOnForbidden = false, parsedMessage = errMsg)
      Result.failure(Exception(errMsg, e))
    }
  }

  // F6: Server-backed Admin Credit Wallet Ledger
  suspend fun fetchAdminCreditsLedgerFromBackend(
    userId: String? = null
  ): Result<BackendAdminCreditsLedgerResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getAdminCreditsLedger(
        token = bearer,
        userId = userId
      )
      Result.success(resp)
    } catch (e: Exception) {
      val errMsg = BackendClient.parseApiError(e)
      handleAuthHttpFailure(e, expireOnForbidden = false, parsedMessage = errMsg)
      Result.failure(Exception(errMsg, e))
    }
  }

  // Phase 7: Admin Knowledge Base & PostgreSQL RAG Manager
  suspend fun fetchKnowledgeDocumentsFromBackend(): Result<List<BackendKnowledgeDocumentDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listKnowledgeDocuments(bearer)
        Result.success(resp.documents)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun upsertKnowledgeDocumentWithBackend(
    title: String,
    content: String,
    region: String = "",
    tags: List<String> = emptyList(),
    docId: String? = null
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).upsertKnowledgeDocument(
        token = bearer,
        request = BackendKnowledgeUpsertRequest(
          id = docId,
          title = title.trim(),
          content = content.trim(),
          region = region.trim(),
          tags = tags
        )
      )
      Result.success(resp.id)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun updateKnowledgeStatusWithBackend(docId: String, status: String): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateKnowledgeStatus(
          token = bearer,
          docId = docId,
          request = BackendKnowledgeStatusRequest(review_status = status.trim().uppercase())
        )
        Result.success(resp.status)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun deleteKnowledgeDocumentWithBackend(docId: String): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).deleteKnowledgeDocument(bearer, docId)
        Result.success(resp.status)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun reindexKnowledgeBaseWithBackend(): Result<BackendKnowledgeReindexResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        Result.success(BackendClient.getApi(aiEngineSettings.backendUrl).reindexKnowledgeBase(bearer))
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun previewKnowledgeRagFromBackend(
    query: String,
    destination: String? = null
  ): Result<BackendRagPreviewResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      Result.success(
        BackendClient.getApi(aiEngineSettings.backendUrl).previewKnowledgeRag(
          token = bearer,
          query = query.trim(),
          destination = destination?.trim()?.ifBlank { null }
        )
      )
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun reviewMediaAssetApprovalWithBackend(
    assetId: String,
    status: String,
    reason: String = ""
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).reviewMediaAssetApproval(
        token = bearer,
        assetId = assetId,
        request = BackendMediaApprovalRequest(status = status.uppercase(), reason = reason)
      )
      Result.success(resp.status)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  // Phase 5: Trip Expense Tracker & Split Calculator
  suspend fun fetchTripExpensesFromBackend(
    tripId: String? = null,
    category: String? = null
  ): Result<BackendTripExpensesListResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to view trip expenses."))
    return@withContext try {
      Result.success(
        BackendClient.getApi(aiEngineSettings.backendUrl).listTripExpenses(
          token = bearer,
          tripId = tripId,
          category = category
        )
      )
    } catch (e: Exception) {
      val errMsg = BackendClient.parseApiError(e)
      handleAuthHttpFailure(e, expireOnForbidden = false, parsedMessage = errMsg)
      Result.failure(Exception(errMsg, e))
    }
  }

  suspend fun createTripExpenseWithBackend(
    request: BackendTripExpenseCreateRequest
  ): Result<BackendTripExpenseDto> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to log trip expenses."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).createTripExpense(bearer, request)
      val exp = resp.expense ?: return@withContext Result.failure(IllegalStateException("Invalid server response"))
      Result.success(exp)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun settleTripExpenseSplitWithBackend(
    expenseId: String,
    splitId: String,
    isSettled: Boolean
  ): Result<BackendTripExpenseDto> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Please sign in to update splits."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).settleTripExpenseSplit(
        token = bearer,
        expenseId = expenseId,
        splitId = splitId,
        request = BackendSettleSplitRequest(is_settled = isSettled)
      )
      val exp = resp.expense ?: return@withContext Result.failure(IllegalStateException("Invalid server response"))
      Result.success(exp)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun deleteTripExpenseWithBackend(expenseId: String): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to delete expenses."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).deleteTripExpense(bearer, expenseId)
        Result.success(resp.status)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  // =========================================================================
  // Complete DB-Driven Integration (Branding, Itineraries, Excel CMS,
  // Knowledge Upload/Toggle/Reprocess, Operator Inventory & Approvals)
  // =========================================================================
  private val _publishedItinerariesFlow = MutableStateFlow<List<BackendItineraryDto>>(emptyList())
  val publishedItinerariesFlow: StateFlow<List<BackendItineraryDto>> = _publishedItinerariesFlow.asStateFlow()

  private val _operatorReportsFlow = MutableStateFlow<BackendOperatorReportsResponse?>(null)
  val operatorReportsFlow: StateFlow<BackendOperatorReportsResponse?> = _operatorReportsFlow.asStateFlow()

  suspend fun fetchPublicBrandingFromBackend(): Result<BackendBrandingDto> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getPublicBranding()
        val dto = resp.branding ?: return@withContext Result.failure(IllegalStateException("Empty branding response"))
        synchronized(this@RoamingRepository) {
          branding = branding.copy(
            brandName = dto.app_name.ifBlank { branding.brandName },
            tagline = dto.tagline.ifBlank { branding.tagline },
            supportingTagline = dto.supporting_tagline.ifBlank { branding.supportingTagline },
            mainLogoUrl = dto.main_logo_url.ifBlank { branding.mainLogoUrl },
            splashLogoUrl = dto.splash_logo_url.ifBlank { branding.splashLogoUrl },
            loginLogoUrl = dto.login_logo_url.ifBlank { branding.loginLogoUrl },
            splashBackgroundUrl = dto.splash_background_url.ifBlank { branding.splashBackgroundUrl },
            loginBackgroundUrl = dto.login_background_url.ifBlank { branding.loginBackgroundUrl },
            primaryColorHex = dto.primary_color_hex.ifBlank { branding.primaryColorHex },
            secondaryColorHex = dto.secondary_color_hex.ifBlank { branding.secondaryColorHex },
            backgroundColorHex = dto.background_color_hex.ifBlank { branding.backgroundColorHex },
            cardColorHex = dto.card_color_hex.ifBlank { branding.cardColorHex },
            contactEmail = dto.contact_email.ifBlank { branding.contactEmail },
            contactPhone = dto.contact_phone.ifBlank { branding.contactPhone },
            welcomeMessage = dto.welcome_message.ifBlank { branding.welcomeMessage },
            loginButtonText = dto.login_button_text.ifBlank { branding.loginButtonText },
            brandingVersion = dto.branding_version.coerceAtLeast(1)
          )
          _brandingFlow.value = branding.copy()
        }
        Result.success(dto)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun registerFcmTokenWithBackend(
    fcmToken: String,
    deviceId: String? = null
  ): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to register notification token."))
      val uid = currentSessionUser?.userId?.takeIf { it.isNotBlank() }
        ?: return@withContext Result.failure(IllegalStateException("Missing active user ID."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).registerNotificationToken(
          token = bearer,
          request = BackendRegisterFcmTokenRequest(
            user_id = uid,
            fcm_token = fcmToken,
            device_type = "ANDROID",
            device_id = deviceId?.takeIf { it.isNotBlank() }
          )
        )
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun refreshFcmTokenWithBackend(
    fcmToken: String,
    deviceId: String? = null
  ): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to refresh notification token."))
      val uid = currentSessionUser?.userId?.takeIf { it.isNotBlank() }
        ?: return@withContext Result.failure(IllegalStateException("Missing active user ID."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).refreshNotificationToken(
          token = bearer,
          request = BackendRegisterFcmTokenRequest(
            user_id = uid,
            fcm_token = fcmToken,
            device_type = "ANDROID",
            device_id = deviceId?.takeIf { it.isNotBlank() }
          )
        )
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun unregisterFcmTokenWithBackend(
    fcmToken: String? = null,
    deviceId: String? = null
  ): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to unregister notification token."))
      val uid = currentSessionUser?.userId?.takeIf { it.isNotBlank() }
        ?: return@withContext Result.failure(IllegalStateException("Missing active user ID."))
      unregisterFcmTokenDirect(bearer, uid, fcmToken, deviceId)
    }

  internal suspend fun unregisterFcmTokenDirect(
    bearerToken: String,
    userId: String,
    fcmToken: String? = null,
    deviceId: String? = null
  ): Result<Boolean> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      BackendClient.getApi(aiEngineSettings.backendUrl).unregisterNotificationToken(
        token = bearerToken,
        request = BackendUnregisterFcmTokenRequest(
          user_id = userId,
          fcm_token = fcmToken?.takeIf { it.isNotBlank() },
          device_id = deviceId?.takeIf { it.isNotBlank() }
        )
      )
      Result.success(true)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  // Private Firebase Storage (STR-01) — Backend-authorized upload/list/signed-download/delete
  suspend fun uploadPrivateDocumentToBackend(
    filename: String,
    contentType: String,
    bytes: ByteArray,
    category: String,
    bookingId: String? = null,
    supportThreadId: String? = null,
    operatorId: String? = null
  ): Result<BackendPrivateStorageFileDto> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to upload private documents."))
    return@withContext try {
      val textMedia = "text/plain".toMediaTypeOrNull()
      val fileBody = bytes.toRequestBody(contentType.toMediaTypeOrNull())
      val part = okhttp3.MultipartBody.Part.createFormData("file", filename, fileBody)
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).uploadPrivateDocument(
        token = bearer,
        file = part,
        category = category.toRequestBody(textMedia),
        bookingId = bookingId?.takeIf { it.isNotBlank() }?.toRequestBody(textMedia),
        supportThreadId = supportThreadId?.takeIf { it.isNotBlank() }?.toRequestBody(textMedia),
        operatorId = operatorId?.takeIf { it.isNotBlank() }?.toRequestBody(textMedia)
      )
      val dto = resp.file ?: return@withContext Result.failure(IllegalStateException("Storage server did not return file metadata."))
      Result.success(dto)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun listPrivateDocumentsFromBackend(
    category: String? = null,
    bookingId: String? = null,
    supportThreadId: String? = null
  ): Result<List<BackendPrivateStorageFileDto>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to list private documents."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listPrivateDocuments(
        token = bearer,
        category = category,
        bookingId = bookingId,
        supportThreadId = supportThreadId
      )
      Result.success(resp.files)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun getPrivateDocumentDownloadUrlFromBackend(
    fileId: String,
    expiresInSeconds: Int? = null
  ): Result<BackendPrivateStorageDownloadUrlResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Authentication required to download private documents."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getPrivateDocumentDownloadUrl(
        token = bearer,
        fileId = fileId,
        expiresIn = expiresInSeconds
      )
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun deletePrivateDocumentFromBackend(fileId: String): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Authentication required to delete private documents."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).deletePrivateDocument(
          token = bearer,
          fileId = fileId
        )
        Result.success(true)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun requestRefundWithBackend(bookingId: String, reason: String, amountInr: Int? = null): Result<BackendRefundActionResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to request a refund."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).requestRefund(
          token = bearer,
          request = BackendRefundRequestPayload(booking_id = bookingId, reason = reason, amount_inr = amountInr)
        )
        Result.success(resp)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchRefundsFromBackend(status: String? = null): Result<List<BackendRefundDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Please sign in to view refunds."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listRefunds(token = bearer, status = status)
        Result.success(resp.refunds)
      } catch (e: Exception) {
        handleAuthHttpFailure(e, expireOnForbidden = false)
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun processRefundWithBackend(
    refundId: String,
    decision: String,
    gatewayRefundId: String? = null,
    adminNotes: String? = null
  ): Result<BackendRefundActionResponse> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required to process refunds."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).processRefund(
        token = bearer,
        refundId = refundId,
        request = BackendRefundProcessPayload(
          decision = decision,
          gateway_refund_id = gatewayRefundId,
          admin_notes = adminNotes
        )
      )
      Result.success(resp)
    } catch (e: Exception) {
      handleAuthHttpFailure(e, expireOnForbidden = false)
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchItinerariesFromBackend(
    destinationId: String? = null,
    destinationName: String? = null
  ): Result<List<BackendItineraryDto>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).listItineraries(
        destinationId = destinationId,
        destinationName = destinationName
      )
      if (destinationId == null && destinationName == null) {
        _publishedItinerariesFlow.value = resp.itineraries
      }
      Result.success(resp.itineraries)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun updateDestinationStatusWithBackend(destId: String, status: String): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).updateDestinationStatus(
          bearer,
          destId,
          BackendStatusPatchRequest(status = status.trim().uppercase())
        )
        Result.success(status.trim().uppercase())
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun deleteDestinationWithBackend(destId: String): Result<String> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).deleteDestination(bearer, destId)
        synchronized(this@RoamingRepository) {
          destinations.removeAll { it.id == destId }
          _destinationsFlow.value = destinations.toList()
        }
        Result.success(resp.status)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun toggleKnowledgeDocumentWithBackend(docId: String, isEnabled: Boolean): Result<Boolean> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        BackendClient.getApi(aiEngineSettings.backendUrl).toggleKnowledgeDocument(
          bearer,
          docId,
          BackendKnowledgeToggleRequest(is_enabled = isEnabled)
        )
        Result.success(isEnabled)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun reprocessKnowledgeDocumentWithBackend(
    docId: String,
    chunkSize: Int? = null
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).reprocessKnowledgeDocument(
        bearer,
        docId,
        BackendKnowledgeReprocessRequest(chunk_size = chunkSize)
      )
      Result.success(resp["status"]?.toString() ?: "SUCCESS")
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }

  suspend fun fetchExcelHistoryFromBackend(limit: Int = 50): Result<List<BackendExcelImportJobDto>> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Admin authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getExcelImportHistory(bearer, limit)
        Result.success(resp.jobs)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchOperatorInventoryFromBackend(): Result<BackendOperatorInventoryResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Operator authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getOperatorInventory(bearer)
        synchronized(this@RoamingRepository) {
          resp.stays.forEach { dto ->
            val mapped = StayItem(
              id = dto.id,
              operatorId = dto.operator_id.ifBlank { resp.operator_id },
              name = dto.name,
              category = dto.category.ifBlank { "Hotel" },
              location = dto.location.ifBlank { dto.destination },
              pricePerNightInr = dto.price_per_night_inr,
              rating = dto.rating.toFloat(),
              reviewsCount = dto.reviews_count,
              imageUrl = dto.image_url,
              images = dto.gallery.ifEmpty { if (dto.image_url.isNotBlank()) listOf(dto.image_url) else emptyList() },
              amenities = dto.amenities,
              rooms = mutableListOf(
                RoomOption(
                  id = "r_${dto.id}",
                  name = "Standard Room",
                  guests = "2 Guests",
                  bedType = "Queen Bed",
                  pricePerNightInr = dto.price_per_night_inr,
                  features = dto.amenities.take(3),
                  availableCount = dto.available_rooms
                )
              ),
              policies = dto.policies,
              sourceStatus = dto.status,
              description = dto.description,
              city = dto.destination,
              assignedOperatorId = dto.operator_id.ifBlank { resp.operator_id }
            )
            val idx = stays.indexOfFirst { it.id == mapped.id }
            if (idx >= 0) stays[idx] = mapped else stays.add(mapped)
          }
        }
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun fetchOperatorReportsFromBackend(): Result<BackendOperatorReportsResponse> =
    kotlinx.coroutines.withContext(Dispatchers.IO) {
      val bearer = authBearerOrNull()
        ?: return@withContext Result.failure(IllegalStateException("Operator authentication required."))
      return@withContext try {
        val resp = BackendClient.getApi(aiEngineSettings.backendUrl).getOperatorReports(bearer)
        _operatorReportsFlow.value = resp
        Result.success(resp)
      } catch (e: Exception) {
        Result.failure(Exception(BackendClient.parseApiError(e), e))
      }
    }

  suspend fun updateOperatorBookingNotesWithBackend(
    bookingId: String,
    operationalNotes: String
  ): Result<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
    val bearer = authBearerOrNull()
      ?: return@withContext Result.failure(IllegalStateException("Operator authentication required."))
    return@withContext try {
      val resp = BackendClient.getApi(aiEngineSettings.backendUrl).updateOperatorBookingNotes(
        bearer,
        bookingId,
        BackendBookingNotesPatchRequest(operational_notes = operationalNotes)
      )
      Result.success(resp.status)
    } catch (e: Exception) {
      Result.failure(Exception(BackendClient.parseApiError(e), e))
    }
  }
}
