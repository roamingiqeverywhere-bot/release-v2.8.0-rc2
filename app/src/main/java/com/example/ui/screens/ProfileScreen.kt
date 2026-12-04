package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  onBack: () -> Unit,
  onNavigateToHome: () -> Unit,
  onNavigateToExplore: () -> Unit,
  onNavigateToPlan: () -> Unit,
  onNavigateToCommunity: () -> Unit = {},
  onNavigateToTrips: () -> Unit,
  onNavigateToMembership: () -> Unit = {},
  onNavigateToSupport: () -> Unit = {},
  onNavigateToChat: () -> Unit = {},
  onLogout: () -> Unit
) {
  val context = LocalContext.current
  val profileScope = rememberCoroutineScope()
  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val devDiagnosticsEnabled by RoamingRepository.devDiagnosticsEnabledFlow.collectAsState()
  val allBookings by RoamingRepository.bookingsFlow.collectAsState()
  val allPosts by RoamingRepository.postsFlow.collectAsState()
  val savedItineraries by RoamingRepository.savedItinerariesFlow.collectAsState()
  val chatRequests by RoamingRepository.chatConnectionRequestsFlow.collectAsState()
  val walletsMap by RoamingRepository.walletsFlow.collectAsState()

  val sessionUser = RoamingRepository.currentSessionUser
  val userId = sessionUser?.userId ?: "user_akash"
  val userEmail = sessionUser?.email ?: "akash@roamingiq.in"
  val authName = sessionUser?.displayName ?: "Akash Wanve"

  // User profile & stats
  var profileData by remember(userId) { mutableStateOf(RoamingRepository.getUserProfile(userId, userEmail, authName)) }
  val userStats = remember(userId, allBookings, allPosts, savedItineraries) {
    RoamingRepository.getUserStats(userId)
  }
  val userWallet = remember(userId, walletsMap) {
    RoamingRepository.getUserWallet(userId)
  }
  val travelerBadges = remember(userId) {
    RoamingRepository.getUserBadges(userId)
  }
  val pendingIncomingRequestsCount = remember(chatRequests, userId) {
    chatRequests.count { (it.receiverId == userId || it.receiverId == "user_akash") && it.status == "PENDING" }
  }

  // Dialog states
  var showEditProfileDialog by remember { mutableStateOf(false) }
  var showShowcaseCardDialog by remember { mutableStateOf(false) }
  var showAddMoneyDialog by remember { mutableStateOf(false) }
  var showRedeemCoinsDialog by remember { mutableStateOf(false) }
  var showWalletTxnsDialog by remember { mutableStateOf(false) }
  var showEditUpiDialog by remember { mutableStateOf(false) }
  var showAddVisitedCityDialog by remember { mutableStateOf(false) }
  var showAboutUsDialog by remember { mutableStateOf(false) }
  var selectedBadgeDetail by remember { mutableStateOf<TravelerBadge?>(null) }
  var versionTapCount by remember { mutableIntStateOf(0) }

  // Edit profile form state
  var editDisplayName by remember { mutableStateOf(profileData.displayName) }
  var editUsername by remember { mutableStateOf(profileData.username) }
  var editBio by remember { mutableStateOf(profileData.bio) }
  var editTravelStyle by remember { mutableStateOf(profileData.travelStyle) }
  var editHomeCity by remember { mutableStateOf(profileData.homeCity) }
  var editPreferredSeason by remember { mutableStateOf(profileData.preferredSeason) }

  val travelStyleOptions = listOf(
    "Solo & Explorer",
    "Trekker & Adventurer",
    "Coastal & Beach Lover",
    "Road Tripper & Biker",
    "Heritage & Culture",
    "Luxury & Workation"
  )

  LaunchedEffect(userId, activeEnv) {
    if (activeEnv != AppEnvironment.DEMO) {
      RoamingRepository.fetchBookingsFromBackend()
      RoamingRepository.fetchSavedTripsFromBackend()
      RoamingRepository.fetchCommunityPostsFromBackend()
    }
  }

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      AppHeader(
        title = "My Profile & Journey",
        subtitle = "${userWallet.memberTier} • RoamingIQ Explorer",
        onBack = onBack,
        backTestTag = "profile_back_button",
        actions = {
          IconButton(
            onClick = {
              editDisplayName = profileData.displayName
              editUsername = profileData.username
              editBio = profileData.bio
              editTravelStyle = profileData.travelStyle
              editHomeCity = profileData.homeCity
              editPreferredSeason = profileData.preferredSeason
              showEditProfileDialog = true
            },
            modifier = Modifier.size(48.dp).testTag("edit_profile_button")
          ) {
            Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = VerifiedTeal)
          }
          IconButton(
            onClick = { showShowcaseCardDialog = true },
            modifier = Modifier.size(48.dp).testTag("showcase_passport_button")
          ) {
            Icon(Icons.Default.QrCode2, contentDescription = "Showcase Traveler Passport", tint = ElectricOrange)
          }
        }
      )
    },
    bottomBar = {
      RoamingBottomNavigationBar(
        currentTab = RoamingNavTab.PROFILE,
        onNavigateToHome = onNavigateToHome,
        onNavigateToExplore = onNavigateToExplore,
        onNavigateToPlan = onNavigateToPlan,
        onNavigateToCommunity = onNavigateToCommunity,
        onNavigateToTrips = onNavigateToTrips,
        onNavigateToProfile = {}
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy),
      contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 36.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      item {
        EnvironmentStatusBanner(environment = activeEnv)
      }

      // =======================================================================
      // 1. Interactive Profile Header & Showcase Card
      // =======================================================================
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, BorderMidnight),
          modifier = Modifier.fillMaxWidth().testTag("profile_identity_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Box(
                modifier = Modifier
                  .size(72.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.sweepGradient(listOf(TealAccent, ElectricOrange, AccentGold, TealAccent))
                  )
                  .padding(3.dp)
                  .testTag("profile_avatar_display")
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(DarkNavyBg),
                  contentAlignment = Alignment.Center
                ) {
                  if (profileData.photoUrl.isNotBlank()) {
                    AsyncImage(
                      model = profileData.photoUrl,
                      contentDescription = "Profile Avatar",
                      modifier = Modifier.fillMaxSize(),
                      contentScale = ContentScale.Crop
                    )
                  } else {
                    val initials = profileData.displayName
                      .split(" ")
                      .mapNotNull { it.firstOrNull()?.toString() }
                      .take(2)
                      .joinToString("")
                      .uppercase()
                      .ifBlank { "AW" }
                    Text(initials, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                  }
                }
              }

              Spacer(modifier = Modifier.width(14.dp))

              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    profileData.displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  if (profileData.isVerified) {
                    Icon(Icons.Default.Verified, contentDescription = "Verified Traveler", tint = VerifiedTeal, modifier = Modifier.size(17.dp))
                  }
                }
                Text(profileData.username, fontSize = 12.sp, color = VerifiedTeal, fontWeight = FontWeight.Medium)
                Text(profileData.email, fontSize = 11.5.sp, color = TextSecondary, maxLines = 1)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  profileData.bio,
                  fontSize = 11.5.sp,
                  color = TextMuted,
                  lineHeight = 15.sp,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
                if (shouldShowEnvironmentBanner(activeEnv, BuildConfig.DEBUG, devDiagnosticsEnabled)) {
                  Spacer(modifier = Modifier.height(4.dp))
                  val profileHealth by com.example.data.BackendClient.gatewayHealthSnapshotFlow.collectAsState()
                  val profileConfigVersion by com.example.data.BackendClient.gatewayConfigVersionFlow.collectAsState()
                  val isProfileAuth by RoamingRepository.isBackendAuthenticatedFlow.collectAsState()
                  val profileDisplayState = remember(activeEnv, profileHealth, profileConfigVersion, isProfileAuth) {
                    com.example.data.resolveEnvironmentDisplayState(
                      environment = activeEnv,
                      isEndpointConfigured = com.example.data.BackendClient.isBackendEndpointConfigured(activeEnv),
                      healthResult = com.example.data.BackendClient.getRemoteHealthStatus(activeEnv),
                      isAuthenticated = isProfileAuth
                    )
                  }
                  val profileBadgeText = when (activeEnv) {
                    AppEnvironment.DEMO -> "Demo Explorer (Simulated • Not Real Auth) • ${profileData.username}"
                    AppEnvironment.PREVIEW -> "Preview Sandbox (${if (isProfileAuth) "Preview Session" else "Unauthenticated"}) • ${profileData.username}"
                    AppEnvironment.PRODUCTION -> when {
                      profileDisplayState.isProductionVerified -> "Production Verified Traveler • ${profileData.username}"
                      profileDisplayState.isBackendUnavailable -> "Production (Backend Unavailable) • ${profileData.username}"
                      else -> "Production (Unverified Session) • ${profileData.username}"
                    }
                  }
                  val profileBadgeColor = when {
                    profileDisplayState.isProductionVerified -> TealAccent
                    profileDisplayState.isBackendUnavailable -> StatusRed
                    else -> RoamingOrange
                  }
                  Surface(
                    color = profileBadgeColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, profileBadgeColor.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("profile_environment_status_chip")
                  ) {
                    Text(
                      profileBadgeText,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = profileBadgeColor
                    )
                  }
                }
              }
            }

            // Travel Identity Chips Row
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Surface(
                color = ElectricOrange.copy(alpha = 0.15f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, ElectricOrange.copy(alpha = 0.5f))
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Default.Explore, contentDescription = null, tint = ElectricOrange, modifier = Modifier.size(13.dp))
                  Text(profileData.travelStyle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
                }
              }

              Surface(
                color = TealAccent.copy(alpha = 0.15f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, TealAccent.copy(alpha = 0.5f))
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Default.Home, contentDescription = null, tint = TealAccent, modifier = Modifier.size(13.dp))
                  Text(profileData.homeCity, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TealAccent)
                }
              }

              Surface(
                color = AccentGold.copy(alpha = 0.15f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.5f))
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Default.WbSunny, contentDescription = null, tint = AccentGold, modifier = Modifier.size(13.dp))
                  Text(profileData.preferredSeason, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = AccentGold)
                }
              }
            }

            // Action Buttons: Edit Profile & Showcase Passport
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Button(
                onClick = {
                  editDisplayName = profileData.displayName
                  editUsername = profileData.username
                  editBio = profileData.bio
                  editTravelStyle = profileData.travelStyle
                  editHomeCity = profileData.homeCity
                  editPreferredSeason = profileData.preferredSeason
                  showEditProfileDialog = true
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.weight(1f).testTag("profile_action_edit_button")
              ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Customize Profile", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
              }

              OutlinedButton(
                onClick = { showShowcaseCardDialog = true },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ElectricOrange),
                modifier = Modifier.weight(1f).testTag("profile_action_showcase_button")
              ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp), tint = ElectricOrange)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Showcase Card", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
              }
            }
          }
        }
      }

      // =======================================================================
      // 2. Wanderlust Journey & Explorer Milestones Card
      // =======================================================================
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, BorderMidnight),
          modifier = Modifier.fillMaxWidth().testTag("wanderlust_journey_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.DirectionsWalk, contentDescription = null, tint = ElectricOrange, modifier = Modifier.size(20.dp))
                Text("Travel Journey & Milestones", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color.White)
              }
              Surface(
                color = VerifiedTeal.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(
                  "Level 4: Trail Legend",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = VerifiedTeal,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Kilometers Explored Progress Banner
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = DarkNavyBg,
              border = BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Total Wandered Across India", fontSize = 11.sp, color = TextSecondary)
                  Text("${profileData.totalKmExplored} KM", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
                }
                LinearProgressIndicator(
                  progress = { (profileData.totalKmExplored % 3000) / 3000f },
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                  color = ElectricOrange,
                  trackColor = BorderMidnight
                )
                Text("550 km left to reach Level 5: Sahyadri Grandmaster", fontSize = 10.sp, color = TextMuted)
              }
            }

            // Destinations Visited Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Destinations Visited (${profileData.visitedDestinations.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                TextButton(
                  onClick = { showAddVisitedCityDialog = true },
                  contentPadding = PaddingValues(0.dp)
                ) {
                  Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = TealAccent, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("+ Add Place", fontSize = 11.5.sp, color = TealAccent, fontWeight = FontWeight.Bold)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                profileData.visitedDestinations.forEach { dest ->
                  Surface(
                    color = RoamingNavy,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BorderMidnight)
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                      Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(12.dp))
                      Text(dest, fontSize = 11.5.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                  }
                }
              }
            }

            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)

            // Badges Carousel
            Text("Earned Explorer Badges (${travelerBadges.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              travelerBadges.forEach { badge ->
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
                  border = BorderStroke(1.dp, if (badge.isUnlocked) AccentGold.copy(alpha = 0.5f) else BorderMidnight),
                  modifier = Modifier
                    .width(130.dp)
                    .clickable { selectedBadgeDetail = badge }
                    .testTag("badge_card_${badge.id}")
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Text(badge.iconEmoji, fontSize = 26.sp)
                    Text(
                      badge.title,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color.White,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text("+${badge.rewardCoins} Coins", fontSize = 10.sp, color = AccentGold, fontWeight = FontWeight.SemiBold)
                  }
                }
              }
            }
          }
        }
      }

      // =======================================================================
      // 3. RoamingIQ Cash Wallet Card (with UPI Options)
      // =======================================================================
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, BorderMidnight),
          modifier = Modifier.fillMaxWidth().testTag("profile_wallet_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = TealAccent, modifier = Modifier.size(22.dp))
                Text("RoamingIQ Cash Wallet", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
              }
              Surface(
                color = StatusGreen.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.5f))
              ) {
                Text(
                  "Instant 1-Click UPI",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = StatusGreen,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Big Balance Display
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Bottom
            ) {
              Column {
                Text("Available Wallet Balance", fontSize = 11.sp, color = TextSecondary)
                Text(
                  "₹${String.format(java.util.Locale.US, "%,.2f", userWallet.balanceInr)}",
                  fontSize = 28.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = Color.White
                )
              }

              Button(
                onClick = { showAddMoneyDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("wallet_add_money_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Money", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
              }
            }

            // Linked UPI ID Row
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = DarkNavyBg,
              border = BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(Icons.Default.Payment, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp))
                  Column {
                    Text("Linked UPI ID", fontSize = 10.sp, color = TextMuted)
                    Text(userWallet.linkedUpiId.ifBlank { "No UPI ID Linked" }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                  }
                }
                TextButton(
                  onClick = { showEditUpiDialog = true },
                  contentPadding = PaddingValues(0.dp)
                ) {
                  Text("Edit / Link", fontSize = 11.5.sp, color = TealAccent, fontWeight = FontWeight.Bold)
                }
              }
            }

            // Wallet Quick Actions
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = { showWalletTxnsDialog = true },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderMidnight),
                modifier = Modifier.weight(1f).testTag("wallet_history_button")
              ) {
                Icon(Icons.Default.History, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Passbook History", fontSize = 11.5.sp, color = TextPrimary)
              }

              OutlinedButton(
                onClick = { showAddMoneyDialog = true },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderMidnight),
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = TealAccent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Recharge via UPI", fontSize = 11.5.sp, color = TealAccent)
              }
            }
          }
        }
      }

      // =======================================================================
      // 4. RoamingCoins Rewards Vault Card
      // =======================================================================
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("rewards_vault_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🪙", fontSize = 20.sp)
                Text("RoamingCoins Rewards Vault", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AccentGold)
              }
              Surface(
                color = AccentGold.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(
                  "100 Coins = ₹50 Cash",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = AccentGold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Total Reward Coins", fontSize = 11.sp, color = TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("${userWallet.rewardCoins}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = AccentGold)
                  Text("Coins (≈ ₹${userWallet.rewardCoins * 50 / 100})", fontSize = 12.sp, color = TextSecondary)
                }
              }

              Button(
                onClick = { showRedeemCoinsDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = AccentGold),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("redeem_coins_button")
              ) {
                Text("Redeem Coins", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Black)
              }
            }

            Text(
              "★ Earn RoamingCoins automatically on every verified tour booking, package review, and social community post.",
              fontSize = 10.5.sp,
              color = TextMuted,
              lineHeight = 14.sp
            )
          }
        }
      }

      // =======================================================================
      // 5. Membership & Trip Credit Dashboard Card
      // =======================================================================
      item {
        val memberships by RoamingRepository.customerMembershipsFlow.collectAsState()
        val userMemberships = memberships.filter { it.userId == userId }
        val activeMem = userMemberships.find { it.status == "ACTIVE" }
        val tripCreditWallet = RoamingRepository.getTripCreditWallet(userId)

        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, if (activeMem != null) TealAccent else BorderMidnight),
          modifier = Modifier.fillMaxWidth().testTag("membership_dashboard_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CardMembership, contentDescription = null, tint = ElectricOrange, modifier = Modifier.size(22.dp))
                Text("RoamingIQ Membership", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
              }
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (activeMem != null) StatusGreen.copy(alpha = 0.2f) else AccentGold.copy(alpha = 0.2f)
              ) {
                Text(
                  userWallet.memberTier.uppercase(),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (activeMem != null) StatusGreen else AccentGold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }

            Text(
              if (activeMem != null) activeMem.planName else "Gold Nomad Explorer (Annual Pass)",
              fontWeight = FontWeight.Bold,
              fontSize = 14.5.sp,
              color = TealAccent
            )
            Text(
              "Includes priority custom itinerary planner, 0% platform service fee, and exclusive Western Ghats discounts.",
              fontSize = 11.5.sp,
              color = TextSecondary,
              lineHeight = 15.sp
            )

            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceAround
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${tripCreditWallet.availableCredits}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                Text("Trip Credits", fontSize = 11.sp, color = TextSecondary)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${userStats.tripsTaken}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Trips Taken", fontSize = 11.sp, color = TextSecondary)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("₹${userStats.savedTotalInr}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
                Text("Total Savings", fontSize = 11.sp, color = TextSecondary)
              }
            }

            Button(
              onClick = onNavigateToMembership,
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
              modifier = Modifier.fillMaxWidth().testTag("view_plans_button")
            ) {
              Text("Manage Membership Plans & Invoices", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
            }
          }
        }
      }

      // =======================================================================
      // 6. Main Navigation & Community Menu Card
      // =======================================================================
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, BorderMidnight),
          modifier = Modifier.fillMaxWidth().testTag("profile_menu_card")
        ) {
          Column {
            ProfileMenuRow(
              icon = Icons.Default.Forum,
              title = "Chat & Connection Requests",
              subtitle = "1-to-1 conversations & traveler buddy requests",
              badge = if (pendingIncomingRequestsCount > 0) "$pendingIncomingRequestsCount New" else null,
              badgeColor = ElectricOrange,
              onClick = {
                onNavigateToChat()
              }
            )
            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)
            ProfileMenuRow(
              icon = Icons.Default.ConfirmationNumber,
              title = "My Trips & Bookings",
              subtitle = "Active vouchers, tickets & completed journey history",
              badge = "${userStats.activeBookings}",
              badgeColor = StatusGreen,
              onClick = onNavigateToTrips
            )
            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)
            ProfileMenuRow(
              icon = Icons.Default.AutoAwesome,
              title = "AI Trip Itineraries",
              subtitle = "Saved plans, custom trip requests & Day-by-Day guides",
              badge = "${userStats.savedItineraries}",
              badgeColor = TealAccent,
              onClick = onNavigateToPlan
            )
            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)
            ProfileMenuRow(
              icon = Icons.Default.Groups,
              title = "Social Traveler Community",
              subtitle = "Stories, photo moments, reviews & group expeditions",
              badge = "${userStats.communityPosts}",
              badgeColor = AccentGold,
              onClick = onNavigateToCommunity
            )
            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)
            ProfileMenuRow(
              icon = Icons.Default.Info,
              title = "About RoamingIQ & Mission",
              subtitle = "Maharashtra travel roots, zero-commission policy & terms",
              onClick = { showAboutUsDialog = true }
            )
            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)
            ProfileMenuRow(
              icon = Icons.Default.SupportAgent,
              title = "24/7 Traveler SOS & Support",
              subtitle = "Emergency assistance, FAQs & operator helpline",
              onClick = onNavigateToSupport
            )
          }
        }
      }

      // =======================================================================
      // 7. Security, Saved Credentials & Logout Card
      // =======================================================================
      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, BorderMidnight),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.Security, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
              Text("Account & Device Security", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Credentials & Fast Login", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                Text("Username & password securely saved for next sessions", fontSize = 10.5.sp, color = TextMuted)
              }
              Icon(Icons.Default.CheckCircle, contentDescription = "Saved", tint = StatusGreen, modifier = Modifier.size(16.dp))
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Instant Push Notifications", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                Text("Real-time alerts for booking status & chat requests", fontSize = 10.5.sp, color = TextMuted)
              }
              Icon(Icons.Default.NotificationsActive, contentDescription = "Active", tint = TealAccent, modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      // Logout Row
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
          border = BorderStroke(1.dp, BorderMidnight),
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              RoamingRepository.logout()
              Toast.makeText(context, "Logged out of RoamingIQ", Toast.LENGTH_SHORT).show()
              onLogout()
            }
            .testTag("logout_button")
        ) {
          Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout", tint = StatusRed)
            Column {
              Text("Log Out", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = StatusRed)
              Text("Safe exit from active traveler session", fontSize = 11.sp, color = TextMuted)
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              versionTapCount += 1
              if (versionTapCount >= 7) {
                versionTapCount = 0
                val enabled = RoamingRepository.toggleDevDiagnostics()
                Toast.makeText(
                  context,
                  if (enabled) "Developer diagnostics enabled" else "Developer diagnostics hidden",
                  Toast.LENGTH_SHORT
                ).show()
              }
            }
            .padding(vertical = 8.dp)
            .testTag("profile_version_footer"),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            AppVersionInfo.displayVersion,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = VerifiedTeal
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            "RoamingIQ • One App. Every Journey.",
            fontSize = 11.sp,
            color = TextMuted
          )
        }
      }
    }
  }

  // ===========================================================================
  // DIALOGS & MODALS
  // ===========================================================================

  // 1. Edit Profile Dialog
  if (showEditProfileDialog) {
    AlertDialog(
      onDismissRequest = { showEditProfileDialog = false },
      title = {
        Text("Customize Traveler Profile", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = editDisplayName,
            onValueChange = { editDisplayName = it },
            label = { Text("Full Name") },
            modifier = Modifier.fillMaxWidth().testTag("edit_display_name_input"),
            singleLine = true
          )
          OutlinedTextField(
            value = editUsername,
            onValueChange = { editUsername = it },
            label = { Text("Username (@handle)") },
            modifier = Modifier.fillMaxWidth().testTag("edit_username_input"),
            singleLine = true
          )
          OutlinedTextField(
            value = editHomeCity,
            onValueChange = { editHomeCity = it },
            label = { Text("Home City") },
            modifier = Modifier.fillMaxWidth().testTag("edit_home_city_input"),
            singleLine = true
          )
          OutlinedTextField(
            value = editBio,
            onValueChange = { editBio = it },
            label = { Text("Bio & Wanderlust Philosophy") },
            modifier = Modifier.fillMaxWidth().testTag("edit_bio_input"),
            maxLines = 3
          )

          Text("Select Travel Style", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            travelStyleOptions.forEach { style ->
              FilterChip(
                selected = editTravelStyle == style,
                onClick = { editTravelStyle = style },
                label = { Text(style, fontSize = 11.sp) }
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            RoamingRepository.updateUserProfile(
              userId = userId,
              displayName = editDisplayName,
              username = editUsername,
              bio = editBio,
              travelStyle = editTravelStyle,
              homeCity = editHomeCity,
              preferredSeason = editPreferredSeason
            )
            profileData = RoamingRepository.getUserProfile(userId, userEmail, authName)
            showEditProfileDialog = false
            Toast.makeText(context, "Profile updated successfully!", Toast.LENGTH_SHORT).show()
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
          modifier = Modifier.testTag("save_profile_button")
        ) {
          Text("Save Changes", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditProfileDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 2. Showcase Traveler Passport Dialog
  if (showShowcaseCardDialog) {
    AlertDialog(
      onDismissRequest = { showShowcaseCardDialog = false },
      title = {
        Text("Digital Traveler Passport", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = AccentGold)
      },
      text = {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
          border = BorderStroke(1.5.dp, Brush.horizontalGradient(listOf(TealAccent, AccentGold))),
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("ROAMINGIQ PASSPORT", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = AccentGold, letterSpacing = 1.sp)
              Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
            }

            Box(
              modifier = Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(TealAccent.copy(alpha = 0.2f))
                .border(2.dp, TealAccent, CircleShape),
              contentAlignment = Alignment.Center
            ) {
              Text(
                profileData.displayName.take(1).uppercase().ifBlank { "A" },
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = TealAccent
              )
            }

            Text(profileData.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            Text("${profileData.username} • ${profileData.homeCity}", fontSize = 11.5.sp, color = TextSecondary)

            HorizontalDivider(color = BorderMidnight, thickness = 1.dp)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${profileData.totalKmExplored} KM", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ElectricOrange)
                Text("Wandered", fontSize = 10.sp, color = TextMuted)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${profileData.visitedDestinations.size}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TealAccent)
                Text("Destinations", fontSize = 10.sp, color = TextMuted)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${travelerBadges.size}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AccentGold)
                Text("Badges", fontSize = 10.sp, color = TextMuted)
              }
            }

            Surface(
              color = AccentGold.copy(alpha = 0.15f),
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(
                "MEMBER ID: RIQ-${userId.takeLast(6).uppercase()}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = AccentGold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val shareText = buildString {
              append("Meet ${profileData.displayName} (@${profileData.username}) on RoamingIQ!\n")
              append("✈️ Wandered: ${profileData.totalKmExplored} KM across ${profileData.visitedDestinations.size} destinations.\n")
              append("🏅 Badges: Sahyadri Scout, Coastline Wanderer.\n")
              append("Explore Maharashtra itineraries & travel together on RoamingIQ: https://roamingiq.in/user/${profileData.username}")
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_SUBJECT, "${profileData.displayName} - RoamingIQ Traveler Passport")
              putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(intent, "Share Traveler Passport"))
            showShowcaseCardDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange)
        ) {
          Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Share Passport")
        }
      },
      dismissButton = {
        TextButton(onClick = { showShowcaseCardDialog = false }) { Text("Close", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 3. Add Money via UPI Modal
  if (showAddMoneyDialog) {
    var topUpAmountText by remember { mutableStateOf("1000") }
    var selectedUpiApp by remember { mutableStateOf("Google Pay") }
    val quickAmounts = listOf(500, 1000, 2000, 5000)

    AlertDialog(
      onDismissRequest = { showAddMoneyDialog = false },
      title = {
        Text("Recharge RoamingIQ Cash Wallet", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Select Top-Up Amount (INR)", fontSize = 12.sp, color = TextSecondary)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            quickAmounts.forEach { amt ->
              FilterChip(
                selected = topUpAmountText == amt.toString(),
                onClick = { topUpAmountText = amt.toString() },
                label = { Text("₹$amt", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
              )
            }
          }

          OutlinedTextField(
            value = topUpAmountText,
            onValueChange = { topUpAmountText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Enter Custom Amount (₹)") },
            leadingIcon = { Text("₹", fontWeight = FontWeight.Bold, color = ElectricOrange) },
            modifier = Modifier.fillMaxWidth().testTag("wallet_topup_amount_input"),
            singleLine = true
          )

          Text("Choose Instant UPI Provider", fontSize = 12.sp, color = TextSecondary)
          val upiApps = listOf("Google Pay", "PhonePe", "Paytm UPI", "BHIM UPI")
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            upiApps.forEach { app ->
              FilterChip(
                selected = selectedUpiApp == app,
                onClick = { selectedUpiApp = app },
                label = { Text(app, fontSize = 11.5.sp) }
              )
            }
          }

          Text(
            "Using linked UPI ID: ${userWallet.linkedUpiId.ifBlank { "akash@okhdfcbank" }}",
            fontSize = 11.sp,
            color = VerifiedTeal
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val amount = topUpAmountText.toDoubleOrNull() ?: 0.0
            if (amount <= 0.0) {
              Toast.makeText(context, "Please enter a valid amount", Toast.LENGTH_SHORT).show()
              return@Button
            }
            val res = RoamingRepository.addMoneyToWallet(
              userId = userId,
              amountInr = amount,
              upiId = userWallet.linkedUpiId.ifBlank { "akash@okhdfcbank" },
              method = selectedUpiApp
            )
            res.onSuccess { newBal ->
              Toast.makeText(context, "₹$amount successfully added via $selectedUpiApp! New balance: ₹$newBal", Toast.LENGTH_LONG).show()
              showAddMoneyDialog = false
            }.onFailure { err ->
              Toast.makeText(context, err.message ?: "Failed to add money.", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
          modifier = Modifier.testTag("confirm_wallet_topup_button")
        ) {
          Text("Pay & Add ₹${topUpAmountText.ifBlank { "0" }}", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddMoneyDialog = false }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 4. Redeem RoamingCoins Dialog
  if (showRedeemCoinsDialog) {
    var coinsToRedeemText by remember { mutableStateOf("500") }
    val coinsToRedeem = coinsToRedeemText.toIntOrNull() ?: 0
    val cashCredit = (coinsToRedeem / 100) * 50.0

    AlertDialog(
      onDismissRequest = { showRedeemCoinsDialog = false },
      title = {
        Text("Redeem RoamingCoins for Cash", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = AccentGold)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Available Coins: ${userWallet.rewardCoins} 🪙", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
          Text("Redemption rate: 100 coins = ₹50.00 cash credit directly credited to your RoamingIQ Wallet.", fontSize = 11.5.sp, color = TextSecondary)

          OutlinedTextField(
            value = coinsToRedeemText,
            onValueChange = { coinsToRedeemText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Coins to Redeem (Min 100)") },
            modifier = Modifier.fillMaxWidth().testTag("redeem_coins_input"),
            singleLine = true
          )

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = DarkNavyBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text("You will receive:", fontSize = 11.sp, color = TextMuted)
              Text("₹${String.format(java.util.Locale.US, "%.2f", cashCredit)} Cash Credit", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (coinsToRedeem < 100) {
              Toast.makeText(context, "Minimum 100 coins required to redeem", Toast.LENGTH_SHORT).show()
              return@Button
            }
            val res = RoamingRepository.redeemRewardCoins(userId, coinsToRedeem)
            res.onSuccess { (remCoins, newBal) ->
              Toast.makeText(context, "Successfully redeemed! ₹$cashCredit added to wallet. Balance: ₹$newBal", Toast.LENGTH_LONG).show()
              showRedeemCoinsDialog = false
            }.onFailure { err ->
              Toast.makeText(context, err.message ?: "Failed to redeem coins.", Toast.LENGTH_LONG).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = AccentGold),
          modifier = Modifier.testTag("confirm_redeem_coins_button")
        ) {
          Text("Confirm Redemption", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRedeemCoinsDialog = false }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 5. Wallet Passbook / Transactions Modal
  if (showWalletTxnsDialog) {
    val txns = RoamingRepository.getUserWalletTransactions(userId)
    AlertDialog(
      onDismissRequest = { showWalletTxnsDialog = false },
      title = {
        Text("Wallet Passbook History", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (txns.isEmpty()) {
            Text("No transactions yet.", fontSize = 13.sp, color = TextSecondary)
          } else {
            txns.forEach { txn ->
              Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
                border = BorderStroke(1.dp, CardBorder)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(txn.title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
                    Text(txn.description, fontSize = 10.5.sp, color = TextSecondary, maxLines = 1)
                    Text(txn.date, fontSize = 10.sp, color = TextMuted)
                  }
                  Text(
                    "${if (txn.isCredit) "+" else "-"}₹${String.format(java.util.Locale.US, "%,.2f", txn.amountInr)}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = if (txn.isCredit) StatusGreen else StatusRed
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showWalletTxnsDialog = false }) { Text("Close") }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 6. Edit Linked UPI Dialog
  if (showEditUpiDialog) {
    var newUpiInput by remember { mutableStateOf(userWallet.linkedUpiId) }
    AlertDialog(
      onDismissRequest = { showEditUpiDialog = false },
      title = { Text("Link / Edit UPI ID", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Enter your Virtual Payment Address (e.g., yourname@okhdfcbank or 9876543210@paytm):", fontSize = 12.sp, color = TextSecondary)
          OutlinedTextField(
            value = newUpiInput,
            onValueChange = { newUpiInput = it.trim() },
            placeholder = { Text("username@upi") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newUpiInput.isNotBlank()) {
              RoamingRepository.updateLinkedUpiId(userId, newUpiInput)
              showEditUpiDialog = false
              Toast.makeText(context, "UPI ID updated to $newUpiInput", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Save UPI ID", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditUpiDialog = false }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 7. Add Visited City Dialog
  if (showAddVisitedCityDialog) {
    var newCityInput by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddVisitedCityDialog = false },
      title = { Text("Add Visited Destination", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Add a town, beach, or hill station you have explored to earn +320 KM travel milestone credit:", fontSize = 12.sp, color = TextSecondary)
          OutlinedTextField(
            value = newCityInput,
            onValueChange = { newCityInput = it },
            placeholder = { Text("e.g., Bhandardara, Matheran, Tarkarli") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newCityInput.isNotBlank()) {
              RoamingRepository.addVisitedDestination(userId, newCityInput)
              profileData = RoamingRepository.getUserProfile(userId, userEmail, authName)
              showAddVisitedCityDialog = false
              Toast.makeText(context, "Added $newCityInput! +320 KM added to your journey.", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange)
        ) {
          Text("Add Destination", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddVisitedCityDialog = false }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 8. Badge Detail Dialog
  if (selectedBadgeDetail != null) {
    val b = selectedBadgeDetail!!
    AlertDialog(
      onDismissRequest = { selectedBadgeDetail = null },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(b.iconEmoji, fontSize = 26.sp)
          Text(b.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = AccentGold)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(b.description, fontSize = 13.sp, color = Color.White)
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = AccentGold.copy(alpha = 0.15f)
          ) {
            Text(
              "Reward Granted: +${b.rewardCoins} RoamingCoins",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              color = AccentGold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedBadgeDetail = null }) { Text("Got It") }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 9. About RoamingIQ Modal
  if (showAboutUsDialog) {
    AlertDialog(
      onDismissRequest = { showAboutUsDialog = false },
      title = {
        Text("About RoamingIQ", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "One App. Every Journey.",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = VerifiedTeal
          )
          Text(
            "RoamingIQ is Maharashtra & Western India's premier community travel platform. Born out of the rugged beauty of the Sahyadris, the serene waters of Konkan, and the bustling spirit of Pune and Mumbai, we connect travelers directly with certified local tour operators, homestays, and adventure coordinators.",
            fontSize = 12.sp,
            color = TextSecondary,
            lineHeight = 17.sp
          )

          HorizontalDivider(color = BorderMidnight, thickness = 1.dp)

          Text("Our Core Pillars:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
          Text("• 0% Hidden Platform Surcharges for travelers & verified fair operator pricing.", fontSize = 11.5.sp, color = TextMuted)
          Text("• Verified Tour Operators with license and safety compliance.", fontSize = 11.5.sp, color = TextMuted)
          Text("• AI Day-by-Day Itineraries customized for budget, solo, and family travels.", fontSize = 11.5.sp, color = TextMuted)
          Text("• Direct 1-to-1 Traveler Chat & Trip Buddy connections.", fontSize = 11.5.sp, color = TextMuted)

          HorizontalDivider(color = BorderMidnight, thickness = 1.dp)

          Text("Headquarters & Contact:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
          Text("RoamingIQ Technologies Pvt Ltd\nSenapati Bapat Road, Pune, Maharashtra 411016\nEmail: contact@roamingiq.in | support@roamingiq.in\nHelpline: 1800-ROAMING (24x7 SOS Active)", fontSize = 11.sp, color = TextSecondary)
          Text("Build: ${AppVersionInfo.shortVersion} (Production Verified)", fontSize = 10.sp, color = VerifiedTeal, fontWeight = FontWeight.SemiBold)
        }
      },
      confirmButton = {
        TextButton(onClick = { showAboutUsDialog = false }) { Text("Close") }
      },
      containerColor = MidnightCardElevated
    )
  }
}

@Composable
fun ProfileMenuRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badge: String? = null,
  badgeColor: Color = Color(0xFF10B981),
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(icon, contentDescription = null, tint = TealAccent, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
      Text(subtitle, fontSize = 11.5.sp, color = TextSecondary)
    }
    if (badge != null && badge != "0") {
      Surface(
        color = badgeColor.copy(alpha = 0.15f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, badgeColor),
        modifier = Modifier.padding(end = 8.dp)
      ) {
        Text(
          badge,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = badgeColor
        )
      }
    }
    Icon(
      Icons.AutoMirrored.Filled.ArrowForwardIos,
      contentDescription = null,
      tint = TextMuted,
      modifier = Modifier.size(12.dp)
    )
  }
}
