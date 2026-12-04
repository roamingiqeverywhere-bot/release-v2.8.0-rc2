package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
  onNavigateToBuses: () -> Unit = {},
  onNavigateToStays: () -> Unit = {},
  onNavigateToActivities: () -> Unit,
  onNavigateToPackages: () -> Unit,
  onNavigateToItinerary: () -> Unit,
  onNavigateToCustomTrip: () -> Unit,
  onNavigateToCommunity: () -> Unit,
  onNavigateToBookings: () -> Unit,
  onNavigateToExplore: () -> Unit,
  onNavigateToProfile: () -> Unit,
  onNavigateToMap: () -> Unit = {},
  onNavigateToChat: () -> Unit = {},
  onNavigateToNotifications: () -> Unit = {},
  onNavigateToSaved: () -> Unit = {},
  onNavigateToSupport: () -> Unit = {},
  onSelectDestination: (Destination) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var searchQuery by remember { mutableStateOf("") }
  var selectedMood by remember { mutableStateOf("All") }

  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val branding by RoamingRepository.brandingFlow.collectAsState()
  val homeContent by RoamingRepository.homeContentFlow.collectAsState()
  val packages by RoamingRepository.packagesFlow.collectAsState()
  val activities by RoamingRepository.activitiesFlow.collectAsState()
  val destinations by RoamingRepository.destinationsFlow.collectAsState()
  val sessionUser = RoamingRepository.currentSessionUser

  var savedDestinationIds by remember(destinations) {
    mutableStateOf(RoamingRepository.savedDestinationIds.toSet())
  }

  val firstName = remember(sessionUser) {
    val raw = sessionUser?.displayName?.trim().orEmpty()
    if (raw.isNotBlank()) raw.substringBefore(" ") else "Traveler"
  }

  val moodOptions = remember { listOf("All", "Beach", "Adventure", "Nature", "Heritage", "Hills") }

  val moodDestinations = remember(destinations, selectedMood, searchQuery) {
    val byMood = when (selectedMood) {
      "All" -> destinations
      else -> destinations.filter { dest ->
        dest.category.contains(selectedMood, ignoreCase = true) ||
          dest.tagline.contains(selectedMood, ignoreCase = true) ||
          dest.highlights.any { it.contains(selectedMood, ignoreCase = true) }
      }
    }
    val q = searchQuery.trim()
    if (q.isBlank()) {
      byMood
    } else {
      byMood.filter {
        it.name.contains(q, ignoreCase = true) ||
          it.state.contains(q, ignoreCase = true) ||
          it.category.contains(q, ignoreCase = true)
      }
    }
  }

  LaunchedEffect(Unit) {
    RoamingRepository.fetchDestinationsFromBackend()
    RoamingRepository.fetchPackagesFromBackend()
    RoamingRepository.fetchActivitiesFromBackend()
  }

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      Surface(
        color = RoamingNavy,
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        Column {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "Roaming",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.ExtraBold,
                  color = TextLight
                )
                Text(
                  text = "IQ",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.ExtraBold,
                  color = RoamingOrange
                )
                Text(
                  text = ".in",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = VerifiedTeal
                )
              }
              Text(
                text = branding.tagline.ifBlank { "Curated Indian Journeys" },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              HomeTopActionIcon(
                icon = Icons.Default.Notifications,
                contentDesc = "Notifications",
                tint = RoamingOrange,
                testTag = "home_notifications_button",
                onClick = onNavigateToNotifications
              )
              HomeTopActionIcon(
                icon = Icons.Default.BookmarkBorder,
                contentDesc = "Saved Wishlist",
                tint = VerifiedTeal,
                testTag = "home_saved_button",
                onClick = onNavigateToSaved
              )
              HomeTopActionIcon(
                icon = Icons.Default.Forum,
                contentDesc = "Connect — Community & Messages",
                tint = RoamingOrange,
                testTag = "home_connect_button",
                onClick = onNavigateToCommunity
              )
            }
          }
          HorizontalDivider(color = RoamingBorder.copy(alpha = 0.45f), thickness = 0.8.dp)
        }
      }
    },
    bottomBar = {
      RoamingBottomNavigationBar(
        currentTab = RoamingNavTab.HOME,
        onNavigateToHome = {},
        onNavigateToExplore = onNavigateToExplore,
        onNavigateToPlan = onNavigateToItinerary,
        onNavigateToCommunity = onNavigateToCommunity,
        onNavigateToTrips = onNavigateToBookings,
        onNavigateToProfile = onNavigateToProfile
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
      // Personalized Greeting Header (Concept Board Screen #2)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Hi, $firstName",
                style = MaterialTheme.typography.headlineLarge,
                color = TextLight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = "Where do you want to go next?",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
              )
            }
            Surface(
              onClick = onNavigateToMap,
              shape = RoundedCornerShape(20.dp),
              color = RoamingCard,
              border = BorderStroke(1.dp, RoamingBorder),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("home_open_map_button")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  Icons.Default.Map,
                  contentDescription = "Interactive Map",
                  tint = VerifiedTeal,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = "Map",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextLight
                )
              }
            }
          }
          EnvironmentStatusBanner(environment = activeEnv)
        }
      }

      // Sleek Pill Search Bar
      item {
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = RoamingCardSurface,
          border = BorderStroke(1.dp, RoamingBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              Icons.Default.Search,
              contentDescription = "Search",
              tint = VerifiedTeal,
              modifier = Modifier.size(20.dp)
            )
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = {
                Text(
                  "Search destinations, forts, beaches...",
                  color = TextMuted,
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              },
              modifier = Modifier
                .weight(1f)
                .testTag("home_search_input"),
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(
                onSearch = {
                  if (searchQuery.isNotBlank()) {
                    val dest = RoamingRepository.searchDestination(searchQuery)
                    onSelectDestination(dest)
                  } else {
                    onNavigateToExplore()
                  }
                }
              ),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = TextLight,
                unfocusedTextColor = TextLight
              )
            )
            if (searchQuery.isNotBlank()) {
              IconButton(
                onClick = {
                  val dest = RoamingRepository.searchDestination(searchQuery)
                  onSelectDestination(dest)
                },
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(RoamingOrange)
                  .testTag("search_destination_button")
              ) {
                Icon(
                  Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = "Go to destination",
                  tint = Color.White,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }
      }

      // 3x2 Quick Access Grid (Concept Board Screen #2)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            HomeQuickAccessTile(
              title = "Plan Trip AI",
              icon = Icons.Default.AutoAwesome,
              tintColor = RoamingPurpleAi,
              bgTint = RoamingPurpleAi.copy(alpha = 0.16f),
              modifier = Modifier.weight(1f),
              testTag = "category_ai_planner",
              onClick = onNavigateToItinerary
            )
            HomeQuickAccessTile(
              title = "Packages",
              icon = Icons.Default.Luggage,
              tintColor = RoamingOrange,
              bgTint = RoamingOrange.copy(alpha = 0.16f),
              modifier = Modifier.weight(1f),
              testTag = "category_packages",
              onClick = onNavigateToPackages
            )
            HomeQuickAccessTile(
              title = "Activities",
              icon = Icons.Default.LocalActivity,
              tintColor = VerifiedTeal,
              bgTint = VerifiedTeal.copy(alpha = 0.16f),
              modifier = Modifier.weight(1f),
              testTag = "category_activities",
              onClick = onNavigateToActivities
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            HomeQuickAccessTile(
              title = "Destinations",
              icon = Icons.Default.Explore,
              tintColor = ChartSkyBlue,
              bgTint = ChartSkyBlue.copy(alpha = 0.16f),
              modifier = Modifier.weight(1f),
              testTag = "category_explore",
              onClick = onNavigateToExplore
            )
            HomeQuickAccessTile(
              title = "Custom Trip",
              icon = Icons.Default.Tune,
              tintColor = AccentGold,
              bgTint = AccentGold.copy(alpha = 0.16f),
              modifier = Modifier.weight(1f),
              testTag = "category_custom_trips",
              onClick = onNavigateToCustomTrip
            )
            HomeQuickAccessTile(
              title = "Group Trips",
              icon = Icons.Default.Groups,
              tintColor = ChartCoral,
              bgTint = ChartCoral.copy(alpha = 0.16f),
              modifier = Modifier.weight(1f),
              testTag = "category_group_trips",
              onClick = onNavigateToPackages
            )
          }
        }
      }

      // Featured Trip Horizontal Card (Concept Board Screen #2) or AI Concierge Hero when fresh-start packages = 0
      item {
        val featuredPkg = packages.firstOrNull()
        if (featuredPkg != null) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoamingSectionHeader(
              title = "Featured Trip",
              subtitle = "Curated journey ready to book",
              actionLabel = "All Packages",
              onActionClick = onNavigateToPackages
            )
            RoamingCardContainer(
              containerColor = RoamingCard,
              borderColor = RoamingBorder,
              cornerRadius = 18.dp,
              onClick = onNavigateToPackages,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("featured_package_${featuredPkg.id}")
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(14.dp))
                ) {
                  AsyncImage(
                    model = featuredPkg.imageUrl,
                    contentDescription = featuredPkg.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                }
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = VerifiedTeal.copy(alpha = 0.16f)
                  ) {
                    Text(
                      text = featuredPkg.category.ifBlank { "Curated" },
                      style = MaterialTheme.typography.labelSmall,
                      color = VerifiedTeal,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                  }
                  Text(
                    text = featuredPkg.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextLight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "${featuredPkg.destination} • ${featuredPkg.durationDays}D / ${maxOf(1, featuredPkg.durationDays - 1)}N",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "₹${featuredPkg.priceInr}",
                    style = MaterialTheme.typography.titleSmall,
                    color = RoamingOrange,
                    fontWeight = FontWeight.ExtraBold
                  )
                }
                IconButton(
                  onClick = onNavigateToPackages,
                  modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(RoamingOrange)
                ) {
                  Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open featured package",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }
        } else {
          // Fresh-start AI Concierge + Custom Trip Card (Zero synthetic fake packages)
          RoamingCardContainer(
            containerColor = RoamingCard,
            borderColor = RoamingBorder,
            cornerRadius = 20.dp,
            onClick = onNavigateToItinerary,
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
            ) {
              AsyncImage(
                model = homeContent.heroBannerUrl,
                contentDescription = "AI Trip Planner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.horizontalGradient(
                      colors = listOf(
                        RoamingNavy.copy(alpha = 0.96f),
                        RoamingNavy.copy(alpha = 0.78f),
                        RoamingNavy.copy(alpha = 0.35f)
                      )
                    )
                  )
              )
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
              ) {
                Surface(
                  shape = RoundedCornerShape(20.dp),
                  color = RoamingPurpleAi.copy(alpha = 0.2f),
                  border = BorderStroke(1.dp, RoamingPurpleAi.copy(alpha = 0.45f))
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Icon(
                      Icons.Default.AutoAwesome,
                      contentDescription = null,
                      tint = RoamingPurpleAi,
                      modifier = Modifier.size(12.dp)
                    )
                    Text(
                      text = "AI Concierge",
                      style = MaterialTheme.typography.labelSmall,
                      color = TextLight,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = homeContent.heroTitle.ifBlank { "Build Your Dream Trip" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextLight,
                    fontWeight = FontWeight.ExtraBold
                  )
                  Text(
                    text = "Generate custom day-wise itineraries or request curated packages",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryLight,
                    maxLines = 2
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Surface(
                    onClick = onNavigateToItinerary,
                    shape = RoundedCornerShape(14.dp),
                    color = RoamingOrange,
                    modifier = Modifier.heightIn(min = 38.dp)
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Text(
                        text = "Open Planner",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                        color = Color.White
                      )
                      Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                      )
                    }
                  }
                  Surface(
                    onClick = onNavigateToCustomTrip,
                    shape = RoundedCornerShape(14.dp),
                    color = RoamingCardSurface.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, RoamingBorder),
                    modifier = Modifier.heightIn(min = 38.dp)
                  ) {
                    Box(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      Text(
                        text = "Custom Request",
                        style = MaterialTheme.typography.labelMedium,
                        color = VerifiedTeal
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // "Picked for your mood ✨" Filter Pills + Destination Carousel (Concept Board Screen #2)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          RoamingSectionHeader(
            title = "Picked for your mood ✨",
            subtitle = if (destinations.isEmpty()) "No published destinations yet" else "${moodDestinations.size} curated guides",
            actionLabel = "Explore All",
            onActionClick = onNavigateToExplore
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(moodOptions) { mood ->
              RoamingFilterPill(
                label = mood,
                selected = selectedMood == mood,
                onClick = { selectedMood = mood },
                modifier = Modifier.testTag("home_mood_chip_${mood.lowercase()}")
              )
            }
          }

          if (moodDestinations.isEmpty()) {
            RoamingEmptyStateCard(
              icon = Icons.Default.Explore,
              title = if (destinations.isEmpty()) "Fresh Catalogue Ready" else "No $selectedMood destinations found",
              message = if (destinations.isEmpty()) {
                "Published destinations from the RoamingIQ catalogue will appear here."
              } else {
                "Reset mood or search filters to view available guides."
              },
              actionLabel = if (selectedMood != "All" || searchQuery.isNotBlank()) "Show All" else "Open Explore",
              onAction = {
                if (selectedMood != "All" || searchQuery.isNotBlank()) {
                  selectedMood = "All"
                  searchQuery = ""
                } else {
                  onNavigateToExplore()
                }
              }
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(moodDestinations.take(8), key = { it.id }) { dest ->
                val isSaved = savedDestinationIds.contains(dest.id)
                HomeDestinationPosterCard(
                  dest = dest,
                  isSaved = isSaved,
                  onClick = { onSelectDestination(dest) },
                  onToggleSave = {
                    scope.launch {
                      RoamingRepository.toggleSavedItemWithBackend(
                        itemId = dest.id,
                        itemType = "DESTINATION",
                        title = dest.name,
                        subtitle = dest.state,
                        imageUrl = dest.imageUrl,
                        priceLabel = "₹${dest.sampleBudgetPerDay}/day"
                      ).onSuccess { saved ->
                        savedDestinationIds = RoamingRepository.savedDestinationIds.toSet()
                        Toast.makeText(
                          context,
                          if (saved) "Saved ${dest.name}" else "Removed ${dest.name}",
                          Toast.LENGTH_SHORT
                        ).show()
                      }.onFailure { err ->
                        Toast.makeText(
                          context,
                          err.message ?: "Sign in to save destinations",
                          Toast.LENGTH_SHORT
                        ).show()
                      }
                    }
                  }
                )
              }
            }
          }
        }
      }

      // Additional Published Packages Carousel (only when >1 packages exist in PostgreSQL)
      if (packages.size > 1) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoamingSectionHeader(
              title = "More Curated Packages",
              subtitle = "${packages.size} live packages",
              actionLabel = "See All",
              onActionClick = onNavigateToPackages
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(packages.drop(1).take(6), key = { it.id }) { pkg ->
                RoamingCardContainer(
                  containerColor = RoamingCard,
                  borderColor = RoamingBorder,
                  cornerRadius = 18.dp,
                  onClick = onNavigateToPackages,
                  modifier = Modifier
                    .width(220.dp)
                    .testTag("featured_package_${pkg.id}")
                ) {
                  Box(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                    AsyncImage(
                      model = pkg.imageUrl,
                      contentDescription = pkg.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = RoamingNavy.copy(alpha = 0.86f),
                      modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    ) {
                      Text(
                        text = pkg.category,
                        color = VerifiedTeal,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                      )
                    }
                  }
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = pkg.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = TextLight,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = "${pkg.destination} • ${pkg.durationDays}D/${maxOf(1, pkg.durationDays - 1)}N",
                      style = MaterialTheme.typography.bodySmall,
                      color = TextMuted,
                      maxLines = 1
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(
                        text = "₹${pkg.priceInr}",
                        style = MaterialTheme.typography.titleSmall,
                        color = RoamingOrange,
                        fontWeight = FontWeight.ExtraBold
                      )
                      Text(
                        text = "View Details",
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedTeal,
                        fontWeight = FontWeight.Bold
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Trending Activities Carousel (rendered only when live activities exist in DB)
      if (activities.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoamingSectionHeader(
              title = "Trending Activities",
              subtitle = "Guided experiences & adventures",
              actionLabel = "See All",
              onActionClick = onNavigateToActivities
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(activities.take(6), key = { it.id }) { act ->
                RoamingCardContainer(
                  containerColor = RoamingCard,
                  borderColor = RoamingBorder,
                  cornerRadius = 18.dp,
                  onClick = onNavigateToActivities,
                  modifier = Modifier
                    .width(196.dp)
                    .testTag("trending_activity_${act.id}")
                ) {
                  Box(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                    AsyncImage(
                      model = act.imageUrl,
                      contentDescription = act.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = (if (act.isExternallyVerified) StatusGreen else VerifiedTeal).copy(alpha = 0.9f),
                      modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    ) {
                      Text(
                        text = act.availabilityType.ifBlank { "Verified" },
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = act.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = TextLight,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = "${act.destination} • ${act.durationHours} hrs",
                      style = MaterialTheme.typography.bodySmall,
                      color = TextMuted,
                      maxLines = 1
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(
                        text = "₹${act.priceInr}",
                        style = MaterialTheme.typography.titleSmall,
                        color = VerifiedTeal,
                        fontWeight = FontWeight.Bold
                      )
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("${act.rating}", style = MaterialTheme.typography.labelSmall, color = TextLight, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Launching Soon Modules Card (Preserved Play Policy & Navigation Compatibility)
      item {
        RoamingCardContainer(
          containerColor = RoamingCard,
          borderColor = RoamingBorder,
          cornerRadius = 18.dp,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("home_coming_soon_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Launching Soon on RoamingIQ",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextLight
                )
                Text(
                  text = "Traveler Community, Intercity Buses & Curated Stays",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextMuted
                )
              }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = RoamingOrangeSoft,
                border = BorderStroke(1.dp, RoamingOrange.copy(alpha = 0.5f))
              ) {
                Text(
                  text = "COMING SOON",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.ExtraBold,
                  color = RoamingOrange,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = onNavigateToCommunity,
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("home_community_coming_soon_btn"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoamingBorder),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
              ) {
                Text("Community", style = MaterialTheme.typography.labelMedium, color = TextLight, maxLines = 1)
              }
              OutlinedButton(
                onClick = onNavigateToBuses,
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("home_buses_coming_soon_btn"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoamingBorder),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
              ) {
                Text("Buses", style = MaterialTheme.typography.labelMedium, color = TextLight, maxLines = 1)
              }
              OutlinedButton(
                onClick = onNavigateToStays,
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("home_stays_coming_soon_btn"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoamingBorder),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
              ) {
                Text("Stays", style = MaterialTheme.typography.labelMedium, color = TextLight, maxLines = 1)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HomeTopActionIcon(
  icon: ImageVector,
  contentDesc: String,
  tint: Color,
  testTag: String,
  onClick: () -> Unit
) {
  IconButton(
    onClick = onClick,
    modifier = Modifier
      .size(40.dp)
      .clip(CircleShape)
      .background(RoamingCardSurface)
      .border(1.dp, RoamingBorder, CircleShape)
      .testTag(testTag)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDesc,
      tint = tint,
      modifier = Modifier.size(18.dp)
    )
  }
}

@Composable
private fun HomeQuickAccessTile(
  title: String,
  icon: ImageVector,
  tintColor: Color,
  bgTint: Color,
  modifier: Modifier = Modifier,
  testTag: String,
  onClick: () -> Unit
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = RoamingCard,
    border = BorderStroke(1.dp, RoamingBorder),
    modifier = modifier
      .heightIn(min = 84.dp)
      .testTag(testTag)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(bgTint),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = tintColor,
          modifier = Modifier.size(20.dp)
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
        color = TextLight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )
    }
  }
}

@Composable
private fun HomeDestinationPosterCard(
  dest: Destination,
  isSaved: Boolean,
  onClick: () -> Unit,
  onToggleSave: () -> Unit
) {
  RoamingCardContainer(
    containerColor = RoamingCard,
    borderColor = RoamingBorder,
    cornerRadius = 18.dp,
    onClick = onClick,
    modifier = Modifier
      .width(178.dp)
      .height(216.dp)
      .testTag("destination_card_${dest.name}")
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      BrandedDestinationImage(
        imageUrl = dest.imageUrl,
        title = dest.name,
        category = dest.category,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                Color.Transparent,
                RoamingNavy.copy(alpha = 0.45f),
                RoamingNavy.copy(alpha = 0.96f)
              ),
              startY = 70f
            )
          )
      )
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = RoamingNavy.copy(alpha = 0.78f),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(10.dp)
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            Icons.Default.Star,
            contentDescription = null,
            tint = AccentGold,
            modifier = Modifier.size(12.dp)
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = dest.rating.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = TextLight,
            fontWeight = FontWeight.Bold
          )
        }
      }

      IconButton(
        onClick = onToggleSave,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(2.dp)
          .size(48.dp)
          .testTag("home_save_dest_${dest.id}")
      ) {
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(RoamingNavy.copy(alpha = 0.72f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (isSaved) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (isSaved) "Remove ${dest.name} from saved" else "Save ${dest.name}",
            tint = if (isSaved) RoamingOrange else TextLight,
            modifier = Modifier.size(17.dp)
          )
        }
      }

      Column(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          text = dest.name,
          style = MaterialTheme.typography.titleMedium,
          color = TextLight,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = if (dest.district.isNotBlank()) "${dest.district}, ${dest.state}" else dest.state,
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "${dest.category.ifBlank { "Guide" }} • ₹${dest.sampleBudgetPerDay}/day",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = VerifiedTeal,
          maxLines = 1
        )
      }
    }
  }
}

@Composable
fun HomeServiceTile(
  title: String,
  icon: ImageVector,
  tintColor: Color,
  bgTint: Color,
  modifier: Modifier = Modifier,
  testTag: String,
  onClick: () -> Unit
) {
  HomeQuickAccessTile(
    title = title,
    icon = icon,
    tintColor = tintColor,
    bgTint = bgTint,
    modifier = modifier,
    testTag = testTag,
    onClick = onClick
  )
}
