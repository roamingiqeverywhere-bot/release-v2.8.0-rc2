package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedItemsScreen(
  onBack: () -> Unit,
  onSelectPackage: (TravelPackage) -> Unit,
  onSelectActivity: (ActivityItem) -> Unit,
  onSelectDestination: (Destination) -> Unit,
  onNavigateToExplore: () -> Unit = {}
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  var selectedTab by remember { mutableStateOf(0) }
  val tabs = listOf("Packages", "Activities", "Destinations")
  var refreshTrigger by remember { mutableIntStateOf(0) }

  LaunchedEffect(Unit) {
    RoamingRepository.fetchSavedItemsFromBackend()
    RoamingRepository.fetchPackagesFromBackend()
    RoamingRepository.fetchActivitiesFromBackend()
    RoamingRepository.fetchDestinationsFromBackend()
    refreshTrigger++
  }

  // Collect reactive data from RoamingRepository
  val packages by RoamingRepository.packagesFlow.collectAsState()
  val activities by RoamingRepository.activitiesFlow.collectAsState()
  val destinations by RoamingRepository.destinationsFlow.collectAsState()

  val savedPackages = remember(packages, refreshTrigger) {
    packages.filter { it.isFavourite }
  }
  val savedActivities = remember(activities, refreshTrigger) {
    activities.filter { RoamingRepository.isActivitySaved(it.id) }
  }
  val savedDestinations = remember(destinations, refreshTrigger) {
    destinations.filter { RoamingRepository.isDestinationSaved(it.id) }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Saved Wishlist", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text(
              "${savedPackages.size + savedActivities.size + savedDestinations.size} total saved items",
              fontSize = 11.sp,
              color = TextSecondary
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("saved_items_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = RoamingNavy)
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
    ) {
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = RoamingNavy,
        contentColor = RoamingOrange,
        indicator = { tabPositions ->
          TabRowDefaults.SecondaryIndicator(
            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
            color = RoamingOrange
          )
        }
      ) {
        tabs.forEachIndexed { index, title ->
          val count = when (index) {
            0 -> savedPackages.size
            1 -> savedActivities.size
            else -> savedDestinations.size
          }
          Tab(
            selected = selectedTab == index,
            onClick = { selectedTab = index },
            text = {
              Text(
                "$title ($count)",
                fontSize = 13.sp,
                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                color = if (selectedTab == index) RoamingOrange else TextSecondary
              )
            }
          )
        }
      }

      Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        when (selectedTab) {
          0 -> {
            if (savedPackages.isEmpty()) {
              EmptySavedView(
                icon = Icons.Default.CardTravel,
                title = "No saved packages yet",
                subtitle = "Explore curated Maharashtra & Goa packages and tap the heart icon to save for later.",
                buttonText = "Explore Packages",
                onAction = onNavigateToExplore
              )
            } else {
              LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
              ) {
                items(savedPackages, key = { it.id }) { pkg ->
                  Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RoamingCard),
                    border = BorderStroke(1.dp, RoamingBorder),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable { onSelectPackage(pkg) }
                      .testTag("saved_pkg_${pkg.id}")
                  ) {
                    Column {
                      Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                        AsyncImage(
                          model = pkg.imageUrl,
                          contentDescription = pkg.title,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                          color = RoamingNavy.copy(alpha = 0.85f),
                          shape = RoundedCornerShape(bottomEnd = 10.dp),
                          modifier = Modifier.align(Alignment.TopStart)
                        ) {
                          Text(
                            text = "${pkg.durationDays} Days / ${pkg.durationDays - 1} Nights",
                            color = TealAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                          )
                        }
                        IconButton(
                          onClick = {
                            scope.launch {
                              RoamingRepository.toggleSavedItemWithBackend(
                                itemId = pkg.id,
                                itemType = "PACKAGE",
                                title = pkg.title,
                                subtitle = pkg.destination,
                                imageUrl = pkg.imageUrl,
                                priceLabel = "₹${pkg.discountedPriceInr}"
                              ).onSuccess {
                                refreshTrigger++
                              }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to update saved package.", Toast.LENGTH_SHORT).show()
                              }
                            }
                          },
                          modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(RoamingNavy.copy(alpha = 0.7f))
                        ) {
                          Icon(
                            Icons.Default.Favorite,
                            contentDescription = "Remove from favorites",
                            tint = RoamingOrange,
                            modifier = Modifier.size(20.dp)
                          )
                        }
                      }
                      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Text(
                            pkg.destination.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RoamingOrange
                          )
                          Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${pkg.rating}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                          }
                        }
                        Text(
                          pkg.title,
                          fontSize = 15.sp,
                          fontWeight = FontWeight.Bold,
                          color = TextPrimary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                              "₹${pkg.discountedPriceInr}",
                              fontSize = 16.sp,
                              fontWeight = FontWeight.Bold,
                              color = VerifiedTeal
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                              "₹${pkg.originalPriceInr}",
                              fontSize = 12.sp,
                              color = TextSecondary,
                              style = androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                            )
                          }
                          Text("View Details →", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RoamingOrange)
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          1 -> {
            if (savedActivities.isEmpty()) {
              EmptySavedView(
                icon = Icons.Default.Kayaking,
                title = "No saved activities",
                subtitle = "Find thrilling water sports, guided treks, and scuba adventures to bookmark.",
                buttonText = "Discover Activities",
                onAction = onNavigateToExplore
              )
            } else {
              LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
              ) {
                items(savedActivities, key = { it.id }) { act ->
                  Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RoamingCard),
                    border = BorderStroke(1.dp, RoamingBorder),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable { onSelectActivity(act) }
                      .testTag("saved_act_${act.id}")
                  ) {
                    Row(
                      modifier = Modifier.padding(10.dp),
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      AsyncImage(
                        model = act.imageUrl,
                        contentDescription = act.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                          .size(90.dp)
                          .clip(RoundedCornerShape(12.dp))
                      )
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                          Text(act.category.uppercase(), fontSize = 10.sp, color = RoamingOrange, fontWeight = FontWeight.Bold)
                          IconButton(
                            onClick = {
                              scope.launch {
                                RoamingRepository.toggleSavedItemWithBackend(
                                  itemId = act.id,
                                  itemType = "ACTIVITY",
                                  title = act.title,
                                  subtitle = act.location,
                                  imageUrl = act.imageUrl,
                                  priceLabel = "₹${act.discountedPriceInr}"
                                )
                                refreshTrigger++
                              }
                            },
                            modifier = Modifier.size(24.dp)
                          ) {
                            Icon(Icons.Default.Favorite, contentDescription = "Unsave", tint = RoamingOrange, modifier = Modifier.size(18.dp))
                          }
                        }
                        Text(act.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${act.duration} • ${act.location}", fontSize = 11.sp, color = TextSecondary)
                        Text("₹${act.discountedPriceInr}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VerifiedTeal)
                      }
                    }
                  }
                }
              }
            }
          }

          2 -> {
            if (savedDestinations.isEmpty()) {
              EmptySavedView(
                icon = Icons.Default.Landscape,
                title = "No saved destinations",
                subtitle = "Browse scenic forts, coastal havens, and hill stations across Maharashtra & Goa.",
                buttonText = "Explore Destinations",
                onAction = onNavigateToExplore
              )
            } else {
              LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
              ) {
                items(savedDestinations, key = { it.id }) { dest ->
                  Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RoamingCard),
                    border = BorderStroke(1.dp, RoamingBorder),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable { onSelectDestination(dest) }
                      .testTag("saved_dest_${dest.id}")
                  ) {
                    Row(
                      modifier = Modifier.padding(10.dp),
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      AsyncImage(
                        model = dest.imageUrl,
                        contentDescription = dest.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                          .size(90.dp)
                          .clip(RoundedCornerShape(12.dp))
                      )
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                          Text(dest.category.uppercase(), fontSize = 10.sp, color = RoamingOrange, fontWeight = FontWeight.Bold)
                          IconButton(
                            onClick = {
                              scope.launch {
                                RoamingRepository.toggleSavedItemWithBackend(
                                  itemId = dest.id,
                                  itemType = "DESTINATION",
                                  title = dest.name,
                                  subtitle = dest.state,
                                  imageUrl = dest.imageUrl,
                                  priceLabel = "₹${dest.estimatedPrice}"
                                )
                                refreshTrigger++
                              }
                            },
                            modifier = Modifier.size(24.dp)
                          ) {
                            Icon(Icons.Default.Bookmark, contentDescription = "Unsave", tint = RoamingOrange, modifier = Modifier.size(18.dp))
                          }
                        }
                        Text(dest.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text("${dest.state} • Best: ${dest.bestTimeToVisit}", fontSize = 11.sp, color = TextSecondary, maxLines = 1)
                        Text("Est. ₹${dest.estimatedPrice} (${dest.duration})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TealAccent)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptySavedView(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  buttonText: String,
  onAction: () -> Unit
) {
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(24.dp)
    ) {
      Box(
        modifier = Modifier
          .size(72.dp)
          .clip(RoundedCornerShape(20.dp))
          .background(RoamingCard),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(36.dp))
      }
      Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
      Text(
        subtitle,
        fontSize = 12.5.sp,
        color = TextSecondary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        lineHeight = 18.sp
      )
      Spacer(Modifier.height(8.dp))
      Button(
        onClick = onAction,
        colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
        shape = RoundedCornerShape(12.dp)
      ) {
        Text(buttonText, fontWeight = FontWeight.SemiBold, color = Color.White)
      }
    }
  }
}
