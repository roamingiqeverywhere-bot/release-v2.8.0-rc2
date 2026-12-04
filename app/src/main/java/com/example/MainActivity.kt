package com.example

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.example.data.*
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
  private val pendingNotificationNavTargetState = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    RoamingRepository.initializeWithContext(applicationContext)
    FcmNotificationManager.ensureNotificationChannels(applicationContext)
    pendingNotificationNavTargetState.value = FcmNotificationManager.extractNavTargetFromIntent(intent)
    setContent {
      MyApplicationTheme {
        // Start at Animated Adventure Splash screen
        var currentScreen by remember { mutableStateOf(Screen.SPLASH) }
        var selectedDestination by remember { mutableStateOf<Destination?>(RoamingRepository.destinations.firstOrNull()) }
        var plannerPrefillDestination by remember { mutableStateOf<String?>(null) }
        var selectedStay by remember { mutableStateOf<StayItem?>(RoamingRepository.stays.firstOrNull()) }
        var selectedBus by remember { mutableStateOf<BusItem?>(RoamingRepository.buses.firstOrNull()) }
        var selectedBooking by remember { mutableStateOf<BookingRecord?>(RoamingRepository.bookings.firstOrNull()) }
        var selectedTravellerId by remember { mutableStateOf(RoamingRepository.currentSessionUser?.userId ?: "") }
        val sessionExpiredTs by RoamingRepository.sessionExpiredEvents.collectAsState()
        val isBackendAuthenticated by RoamingRepository.isBackendAuthenticatedFlow.collectAsState()
        var notificationPermissionRequested by remember { mutableStateOf(false) }
        val pendingNavTarget = pendingNotificationNavTargetState.value

        val notificationPermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
          if (granted) {
            FcmNotificationManager.syncCurrentTokenInBackground(applicationContext)
          }
        }

        LaunchedEffect(isBackendAuthenticated) {
          if (isBackendAuthenticated) {
            FcmNotificationManager.syncCurrentTokenInBackground(applicationContext)
            if (FcmNotificationManager.requiresNotificationRuntimePermission() &&
              !FcmNotificationManager.hasNotificationPermission(this@MainActivity) &&
              !notificationPermissionRequested
            ) {
              notificationPermissionRequested = true
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          }
        }

        LaunchedEffect(pendingNavTarget, isBackendAuthenticated, currentScreen) {
          if (!pendingNavTarget.isNullOrBlank() && isBackendAuthenticated && currentScreen != Screen.SPLASH) {
            val destination = when (pendingNavTarget) {
              "BOOKINGS" -> Screen.BOOKINGS
              "CHAT" -> Screen.CHAT
              "SUPPORT_CHAT" -> Screen.SUPPORT_CHAT
              "COMMUNITY" -> Screen.COMMUNITY
              "NOTIFICATIONS" -> Screen.NOTIFICATIONS
              "HOME" -> Screen.HOME
              else -> null
            }
            if (destination != null) {
              currentScreen = destination
            }
            pendingNotificationNavTargetState.value = null
          }
        }

        LaunchedEffect(sessionExpiredTs) {
          if (sessionExpiredTs > 0L && currentScreen !in setOf(
              Screen.SPLASH, Screen.LOGIN, Screen.REGISTER,
              Screen.FORGOT_PASSWORD, Screen.ADMIN_LOGIN, Screen.OPERATOR_LOGIN
            )
          ) {
            Toast.makeText(this@MainActivity, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show()
            currentScreen = Screen.LOGIN
          }
        }

        BackHandler(
          enabled = currentScreen !in setOf(Screen.SPLASH, Screen.LOGIN, Screen.HOME)
        ) {
          currentScreen = when (currentScreen) {
            Screen.ONBOARDING, Screen.REGISTER, Screen.FORGOT_PASSWORD, Screen.ADMIN_LOGIN, Screen.OPERATOR_LOGIN -> Screen.LOGIN
            Screen.BUS_DETAILS -> Screen.BUSES
            Screen.STAY_DETAILS -> Screen.STAYS
            Screen.BOOKING_DETAILS -> Screen.BOOKINGS
            Screen.PLANNED_ITINERARY -> Screen.DESTINATION_DETAIL
            Screen.GROUP_TRIP_COMMUNITY, Screen.TRAVELLER_PROFILE -> Screen.COMMUNITY
            Screen.MEMBERSHIP_PLANS -> Screen.PROFILE
            Screen.OPERATOR, Screen.ADMIN -> {
              RoamingRepository.logout()
              Screen.LOGIN
            }
            else -> Screen.HOME
          }
        }

        when (currentScreen) {
          Screen.SPLASH -> SplashAdventureScreen(
            onSplashFinished = { targetScreen -> currentScreen = targetScreen }
          )
          Screen.ONBOARDING -> OnboardingScreen(
            onFinish = {
              getSharedPreferences("roamingiq_ui_prefs", android.content.Context.MODE_PRIVATE)
                .edit()
                .putBoolean("onboarding_completed", true)
                .apply()
              currentScreen = Screen.LOGIN
            }
          )
          Screen.LOGIN -> LoginScreen(
            onLoginSuccess = { currentScreen = Screen.HOME },
            onNavigateToRegister = { currentScreen = Screen.REGISTER },
            onNavigateToForgot = { currentScreen = Screen.FORGOT_PASSWORD },
            onLoginAsOperator = { opId ->
              RoamingRepository.currentOperatorId = opId
              currentScreen = Screen.OPERATOR
            },
            onLoginAsAdmin = { currentScreen = Screen.ADMIN },
            onNavigateToAdminLogin = { currentScreen = Screen.ADMIN_LOGIN },
            onNavigateToOperatorLogin = { currentScreen = Screen.OPERATOR_LOGIN }
          )
          Screen.ADMIN_LOGIN -> AdminLoginScreen(
            onBack = { currentScreen = Screen.LOGIN },
            onAdminSuccess = { currentScreen = Screen.ADMIN }
          )
          Screen.OPERATOR_LOGIN -> OperatorLoginScreen(
            onBack = { currentScreen = Screen.LOGIN },
            onOperatorSuccess = { opId ->
              RoamingRepository.currentOperatorId = opId
              currentScreen = Screen.OPERATOR
            }
          )
          Screen.REGISTER -> RegisterScreen(
            onRegisterSuccess = { currentScreen = Screen.HOME },
            onNavigateToLogin = { currentScreen = Screen.LOGIN }
          )
          Screen.FORGOT_PASSWORD -> ForgotPasswordScreen(
            onBackToLogin = { currentScreen = Screen.LOGIN }
          )
          Screen.HOME -> HomeFeedScreen(
            onNavigateToBuses = { currentScreen = Screen.BUSES },
            onNavigateToStays = { currentScreen = Screen.STAYS },
            onNavigateToActivities = { currentScreen = Screen.ACTIVITIES },
            onNavigateToPackages = { currentScreen = Screen.PACKAGES },
            onNavigateToItinerary = { currentScreen = Screen.ITINERARY },
            onNavigateToCustomTrip = { currentScreen = Screen.CUSTOM_TRIP },
            onNavigateToCommunity = { currentScreen = Screen.COMMUNITY },
            onNavigateToBookings = { currentScreen = Screen.BOOKINGS },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE },
            onNavigateToProfile = { currentScreen = Screen.PROFILE },
            onNavigateToMap = { currentScreen = Screen.MAP },
            onNavigateToChat = { currentScreen = Screen.CHAT },
            onNavigateToNotifications = { currentScreen = Screen.NOTIFICATIONS },
            onNavigateToSaved = { currentScreen = Screen.SAVED_ITEMS },
            onNavigateToSupport = { currentScreen = Screen.SUPPORT_CHAT },
            onSelectDestination = { dest ->
              selectedDestination = dest
              currentScreen = Screen.DESTINATION_DETAIL
            }
          )
          Screen.EXPLORE -> ExploreScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectDestination = { dest ->
              selectedDestination = dest
              currentScreen = Screen.DESTINATION_DETAIL
            },
            onNavigateToHome = { currentScreen = Screen.HOME },
            onNavigateToPlan = { currentScreen = Screen.ITINERARY },
            onNavigateToCommunity = { currentScreen = Screen.COMMUNITY },
            onNavigateToTrips = { currentScreen = Screen.BOOKINGS },
            onNavigateToProfile = { currentScreen = Screen.PROFILE },
            onNavigateToMap = { currentScreen = Screen.MAP }
          )
          Screen.BUSES -> BusSearchScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectBus = { bus ->
              selectedBus = bus
              currentScreen = Screen.BUS_DETAILS
            }
          )
          Screen.BUS_DETAILS -> BusSearchScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectBus = {}
          )
          Screen.STAYS -> StaySearchScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectStay = { stay ->
              selectedStay = stay
              currentScreen = Screen.STAYS
            }
          )
          Screen.STAY_DETAILS -> StaySearchScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectStay = {}
          )
          Screen.ACTIVITIES, Screen.ACTIVITY_DETAIL -> ActivityScreen(
            onBack = { currentScreen = Screen.HOME },
            onBookingConfirmed = { currentScreen = Screen.BOOKINGS }
          )
          Screen.PACKAGES, Screen.PACKAGE_DETAIL -> PackagesScreen(
            onBack = { currentScreen = Screen.HOME },
            onBookingConfirmed = { currentScreen = Screen.BOOKINGS }
          )
          Screen.ITINERARY -> ItineraryPlannerScreen(
            onBack = { currentScreen = Screen.HOME },
            initialDestination = plannerPrefillDestination,
            onNavigateToStays = { currentScreen = Screen.STAYS },
            onNavigateToBuses = { bus ->
              if (bus != null) selectedBus = bus
              currentScreen = if (bus != null) Screen.BUS_DETAILS else Screen.BUSES
            },
            onNavigateToStayDetail = { stay ->
              if (stay != null) selectedStay = stay
              currentScreen = if (stay != null) Screen.STAY_DETAILS else Screen.STAYS
            },
            onNavigateToActivities = { currentScreen = Screen.ACTIVITIES },
            onNavigateToPackages = { currentScreen = Screen.PACKAGES },
            onNavigateToCustomTrip = { currentScreen = Screen.CUSTOM_TRIP },
            onNavigateToBookings = { currentScreen = Screen.BOOKINGS },
            onNavigateToHome = { currentScreen = Screen.HOME },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE },
            onNavigateToProfile = { currentScreen = Screen.PROFILE }
          )
          Screen.CUSTOM_TRIP -> CustomTripRequestScreen(
            onBack = { currentScreen = Screen.HOME },
            initialDestination = selectedDestination?.name ?: ""
          )
          Screen.COMMUNITY -> SocialCommunityScreen(
            onBack = { currentScreen = Screen.HOME },
            onNavigateToGroupTrip = { currentScreen = Screen.GROUP_TRIP_COMMUNITY },
            onNavigateToTravellerProfile = { uid ->
              selectedTravellerId = uid
              currentScreen = Screen.TRAVELLER_PROFILE
            },
            onNavigateToChat = { currentScreen = Screen.CHAT },
            onNavigateToHome = { currentScreen = Screen.HOME },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE },
            onNavigateToPlan = { currentScreen = Screen.ITINERARY },
            onNavigateToTrips = { currentScreen = Screen.BOOKINGS },
            onNavigateToProfile = { currentScreen = Screen.PROFILE }
          )
          Screen.GROUP_TRIP_COMMUNITY -> SocialCommunityScreen(
            onBack = { currentScreen = Screen.HOME },
            onNavigateToChat = { currentScreen = Screen.CHAT },
            onNavigateToHome = { currentScreen = Screen.HOME },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE },
            onNavigateToPlan = { currentScreen = Screen.ITINERARY },
            onNavigateToTrips = { currentScreen = Screen.BOOKINGS },
            onNavigateToProfile = { currentScreen = Screen.PROFILE }
          )
          Screen.CHAT -> DirectChatScreen(
            onBack = { currentScreen = Screen.HOME },
            onNavigateToTravellerProfile = { uid ->
              selectedTravellerId = uid
              currentScreen = Screen.TRAVELLER_PROFILE
            }
          )
          Screen.SUPPORT_CHAT -> SupportCenterScreen(
            onBack = { currentScreen = Screen.HOME }
          )
          Screen.NOTIFICATIONS -> NotificationsScreen(
            onBack = { currentScreen = Screen.HOME },
            onNavigateToTrips = { currentScreen = Screen.BOOKINGS },
            onNavigateToCommunity = { currentScreen = Screen.COMMUNITY }
          )
          Screen.SAVED_ITEMS -> SavedItemsScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectPackage = { pkg ->
              currentScreen = Screen.PACKAGE_DETAIL
            },
            onSelectActivity = { act ->
              currentScreen = Screen.ACTIVITY_DETAIL
            },
            onSelectDestination = { dest ->
              selectedDestination = dest
              currentScreen = Screen.DESTINATION_DETAIL
            },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE }
          )
          Screen.TRAVELLER_PROFILE -> TravellerProfileScreen(
            userId = selectedTravellerId,
            onBack = { currentScreen = Screen.COMMUNITY },
            onNavigateToChat = { uid ->
              currentScreen = Screen.CHAT
            }
          )
          Screen.OPERATOR -> {
            if (RoamingRepository.currentSessionRole != "OPERATOR" || RoamingRepository.currentOperatorId.isNullOrBlank()) {
              currentScreen = Screen.OPERATOR_LOGIN
            } else {
              OperatorPortalScreen(
                onBack = {
                  RoamingRepository.logout()
                  currentScreen = Screen.LOGIN
                }
              )
            }
          }
          Screen.ADMIN -> {
            if (RoamingRepository.currentSessionRole !in setOf("ADMIN", "SUPERADMIN")) {
              currentScreen = Screen.ADMIN_LOGIN
            } else {
              AdminPortalScreen(
                onBack = {
                  RoamingRepository.logout()
                  currentScreen = Screen.LOGIN
                },
                onNavigateToOperatorsAndBookings = {
                  currentScreen = Screen.ADMIN_OPERATORS_BOOKINGS
                }
              )
            }
          }
          Screen.ADMIN_OPERATORS_BOOKINGS -> AdminOperatorsAndBookingsScreen(
            onBack = { currentScreen = Screen.ADMIN },
            onNavigateToAdminLogin = { currentScreen = Screen.ADMIN_LOGIN }
          )
          Screen.BOOKINGS -> BookingsScreen(
            onBack = { currentScreen = Screen.HOME },
            onSelectBooking = { booking ->
              selectedBooking = booking
              currentScreen = Screen.BOOKING_DETAILS
            },
            onNavigateToExpenses = { currentScreen = Screen.TRIP_EXPENSES },
            onNavigateToHome = { currentScreen = Screen.HOME },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE },
            onNavigateToPlan = { currentScreen = Screen.ITINERARY },
            onNavigateToCommunity = { currentScreen = Screen.COMMUNITY },
            onNavigateToProfile = { currentScreen = Screen.PROFILE }
          )
          Screen.TRIP_EXPENSES -> TripExpensesScreen(
            onBack = { currentScreen = Screen.BOOKINGS }
          )
          Screen.BOOKING_DETAILS -> {
            val targetBooking = selectedBooking ?: RoamingRepository.bookings.firstOrNull()
            if (targetBooking == null) {
              currentScreen = Screen.BOOKINGS
            } else {
              BookingDetailsScreen(
                booking = targetBooking,
                onBack = { currentScreen = Screen.BOOKINGS }
              )
            }
          }
          Screen.DESTINATION_DETAIL -> {
            val targetDest = selectedDestination ?: RoamingRepository.destinations.firstOrNull()
            if (targetDest == null) {
              currentScreen = Screen.HOME
            } else {
              DestinationDetailScreen(
                destination = targetDest,
                onBack = { currentScreen = Screen.HOME },
                onNavigateToBuses = { currentScreen = Screen.BUSES },
                onNavigateToStays = { currentScreen = Screen.STAYS },
                onNavigateToActivities = { currentScreen = Screen.ACTIVITIES },
                onNavigateToPackages = { currentScreen = Screen.PACKAGES },
                onNavigateToItinerary = {
                  plannerPrefillDestination = targetDest.name
                  currentScreen = Screen.ITINERARY
                },
                onNavigateToMap = { currentScreen = Screen.MAP }
              )
            }
          }
          Screen.PLANNED_ITINERARY -> {
            val targetDest = selectedDestination ?: RoamingRepository.destinations.firstOrNull()
            if (targetDest == null) {
              currentScreen = Screen.HOME
            } else {
              PlannedItineraryScreen(
                destination = targetDest,
                onBack = { currentScreen = Screen.DESTINATION_DETAIL },
                onNavigateToCustomTrip = { destName ->
                  currentScreen = Screen.CUSTOM_TRIP
                },
                onNavigateToBuses = { busDest ->
                  currentScreen = Screen.BUSES
                },
                onNavigateToStays = { stay ->
                  selectedStay = stay
                  currentScreen = Screen.STAY_DETAILS
                },
                onNavigateToBookings = { currentScreen = Screen.BOOKINGS },
                onNavigateToMap = { dest ->
                  selectedDestination = dest
                  currentScreen = Screen.MAP
                },
                onNavigateToMembership = { currentScreen = Screen.MEMBERSHIP_PLANS }
              )
            }
          }
          Screen.PROFILE -> ProfileScreen(
            onBack = { currentScreen = Screen.HOME },
            onNavigateToHome = { currentScreen = Screen.HOME },
            onNavigateToExplore = { currentScreen = Screen.EXPLORE },
            onNavigateToPlan = { currentScreen = Screen.ITINERARY },
            onNavigateToCommunity = { currentScreen = Screen.COMMUNITY },
            onNavigateToTrips = { currentScreen = Screen.BOOKINGS },
            onNavigateToMembership = { currentScreen = Screen.MEMBERSHIP_PLANS },
            onNavigateToSupport = { currentScreen = Screen.SUPPORT_CHAT },
            onNavigateToChat = { currentScreen = Screen.CHAT },
            onLogout = {
              RoamingRepository.logout()
              currentScreen = Screen.LOGIN
            }
          )
          Screen.MEMBERSHIP_PLANS -> MembershipPlansScreen(
            onBack = { currentScreen = Screen.PROFILE },
            onMembershipActivated = { currentScreen = Screen.PROFILE }
          )
          Screen.MAP -> MapScreen(
            onBack = { currentScreen = Screen.HOME },
            initialDestination = selectedDestination,
            onSelectDestination = { dest ->
              selectedDestination = dest
              currentScreen = Screen.DESTINATION_DETAIL
            }
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    FcmNotificationManager.extractNavTargetFromIntent(intent)?.let { target ->
      pendingNotificationNavTargetState.value = target
    }
  }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Main App Home Preview", showBackground = true)
@Composable
fun MainActivityPreview() {
  MyApplicationTheme {
    HomeFeedScreen(
      onNavigateToBuses = {},
      onNavigateToStays = {},
      onNavigateToActivities = {},
      onNavigateToPackages = {},
      onNavigateToItinerary = {},
      onNavigateToCustomTrip = {},
      onNavigateToCommunity = {},
      onNavigateToBookings = {},
      onNavigateToExplore = {},
      onNavigateToProfile = {},
      onSelectDestination = {}
    )
  }
}
