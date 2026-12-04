package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import androidx.compose.ui.text.font.FontStyle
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
fun DestinationDetailScreen(
  destination: Destination,
  onBack: () -> Unit,
  onNavigateToBuses: () -> Unit,
  onNavigateToStays: () -> Unit,
  onNavigateToActivities: () -> Unit,
  onNavigateToPackages: () -> Unit,
  onNavigateToItinerary: () -> Unit,
  onNavigateToMap: () -> Unit = {}
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()

  LaunchedEffect(destination.id) {
    RoamingRepository.fetchDestinationsFromBackend()
    RoamingRepository.fetchStaysFromBackend(destination = destination.name)
    RoamingRepository.fetchSavedItemsFromBackend()
  }

  var isSaved by remember { mutableStateOf(RoamingRepository.isDestinationSaved(destination.id)) }
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf("Overview", "Attractions", "Itinerary", "Stays", "Food", "Transit", "Safety", "Budget")

  var selectedAttractionCategory by remember { mutableStateOf("All") }
  var selectedDayIndex by remember { mutableIntStateOf(0) }
  var showCustomizeDialog by remember { mutableStateOf(false) }
  var preferredPace by remember { mutableStateOf("Relaxed") }
  var selectedFocusCategories by remember { mutableStateOf(setOf("Beaches")) }

  var travelerCount by remember { mutableIntStateOf(2) }
  var durationDays by remember { mutableIntStateOf(2) }
  var travelStyle by remember { mutableStateOf("Moderate") }

  val dailyRate = when (travelStyle) {
    "Budget" -> (destination.sampleBudgetPerDay * 0.7).toInt().coerceAtLeast(1200)
    "Luxury" -> (destination.sampleBudgetPerDay * 1.8).toInt().coerceAtLeast(4500)
    else -> destination.sampleBudgetPerDay.coerceAtLeast(2000)
  }
  val totalEstimatedBudget = travelerCount * durationDays * dailyRate

  Scaffold(
    containerColor = RoamingNavy,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    bottomBar = {
      Surface(
        color = RoamingNavyMid,
        tonalElevation = 0.dp,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("destination_bottom_bar")
      ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
          HorizontalDivider(color = RoamingBorder, thickness = 1.dp)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.padding(end = 8.dp)) {
              Text(
                text = "Est. Trip Cost",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
              )
              Text(
                text = "₹$totalEstimatedBudget",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = RoamingOrange
              )
              Text(
                text = "$travelerCount Pax • ${durationDays}D",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryLight
              )
            }

            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedButton(
                onClick = onNavigateToMap,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("destination_map_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoamingBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
              ) {
                Icon(Icons.Default.Map, contentDescription = "View on Map", modifier = Modifier.size(16.dp), tint = VerifiedTeal)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Map", fontSize = 12.sp, color = VerifiedTeal, fontWeight = FontWeight.SemiBold)
              }

              OutlinedButton(
                onClick = onNavigateToPackages,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("book_package_action_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoamingBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
              ) {
                Icon(Icons.Default.Luggage, contentDescription = null, modifier = Modifier.size(16.dp), tint = RoamingOrange)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Packages", fontSize = 12.sp, color = TextLight, fontWeight = FontWeight.SemiBold)
              }

              Button(
                onClick = onNavigateToItinerary,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("plan_trip_cta_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
              ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Plan with AI", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
              }
            }
          }
        }
      }
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
        .testTag("destination_detail_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // 1. Hero Image & Top Actions (48dp touch targets)
      item {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
        ) {
          BrandedDestinationImage(
            imageUrl = destination.imageUrl,
            title = destination.name,
            category = destination.category,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )

          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(
                    RoamingNavy.copy(alpha = 0.62f),
                    Color.Transparent,
                    RoamingNavy.copy(alpha = 0.96f)
                  )
                )
              )
          )

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(
              onClick = onBack,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingNavy.copy(alpha = 0.72f))
                .border(1.dp, RoamingBorder, CircleShape)
                .testTag("back_button")
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextLight)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              IconButton(
                onClick = {
                  isSaved = RoamingRepository.toggleSaveDestination(destination.id)
                  coroutineScope.launch {
                    RoamingRepository.toggleSavedItemWithBackend(
                      itemId = destination.id,
                      itemType = "DESTINATION",
                      title = destination.name,
                      subtitle = destination.state,
                      imageUrl = destination.imageUrl,
                      priceLabel = "₹${destination.estimatedPrice}"
                    ).onSuccess { savedOnServer ->
                      isSaved = savedOnServer
                    }
                  }
                  val msg = if (isSaved) "Saved ${destination.name} to Wishlist!" else "Removed from Wishlist"
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(RoamingNavy.copy(alpha = 0.72f))
                  .border(1.dp, RoamingBorder, CircleShape)
                  .testTag("save_destination_button")
              ) {
                Icon(
                  if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                  contentDescription = "Save Destination",
                  tint = if (isSaved) RoamingOrange else TextLight
                )
              }

              IconButton(
                onClick = {
                  val sendIntent = Intent().apply {
                    action = Intent.ACTION_SEND
                    putExtra(
                      Intent.EXTRA_TEXT,
                      "Explore ${destination.name}, ${destination.state} on RoamingIQ!\n${destination.tagline}\nTop attractions: ${destination.attractions.take(3).joinToString(", ")}"
                    )
                    type = "text/plain"
                  }
                  val shareIntent = Intent.createChooser(sendIntent, "Share ${destination.name} Guide")
                  context.startActivity(shareIntent)
                },
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(RoamingNavy.copy(alpha = 0.72f))
                  .border(1.dp, RoamingBorder, CircleShape)
                  .testTag("share_destination_button")
              ) {
                Icon(Icons.Default.Share, contentDescription = "Share Guide", tint = TextLight)
              }
            }
          }

          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Surface(
                color = RoamingTeal,
                border = BorderStroke(1.dp, VerifiedTeal.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(
                  text = if (destination.district.isNotEmpty()) "${destination.district.uppercase()}, ${destination.state.uppercase()}" else destination.state.uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = VerifiedTeal,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }

              Surface(
                color = RoamingOrange,
                shape = RoundedCornerShape(8.dp)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("${destination.rating}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
              }

              if (destination.isCuratedGuide) {
                Surface(
                  color = RoamingCardSurface.copy(alpha = 0.85f),
                  border = BorderStroke(1.dp, RoamingBorder),
                  shape = RoundedCornerShape(8.dp)
                ) {
                  Text(
                    "VERIFIED GUIDE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextLight,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }
            }

            Text(
              text = destination.name,
              style = MaterialTheme.typography.displaySmall,
              fontWeight = FontWeight.ExtraBold,
              color = TextLight
            )

            Text(
              text = destination.tagline,
              style = MaterialTheme.typography.bodyMedium,
              fontStyle = FontStyle.Italic,
              color = TextSecondaryLight
            )
          }
        }
      }

      // 2. Highlights Row
      if (destination.highlights.isNotEmpty()) {
        item {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("highlights_row")
          ) {
            items(destination.highlights) { highlight ->
              Surface(
                shape = RoundedCornerShape(20.dp),
                color = RoamingCard,
                border = BorderStroke(1.dp, RoamingBorder)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                  Icon(
                    when {
                      highlight.contains("Beach", ignoreCase = true) -> Icons.Default.BeachAccess
                      highlight.contains("Fort", ignoreCase = true) -> Icons.Default.Castle
                      highlight.contains("Temple", ignoreCase = true) -> Icons.Default.Place
                      highlight.contains("Food", ignoreCase = true) || highlight.contains("Cuisine", ignoreCase = true) -> Icons.Default.Restaurant
                      highlight.contains("Nature", ignoreCase = true) || highlight.contains("Plantation", ignoreCase = true) -> Icons.Default.Forest
                      else -> Icons.Default.Explore
                    },
                    contentDescription = null,
                    tint = VerifiedTeal,
                    modifier = Modifier.size(14.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = highlight,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextLight
                  )
                }
              }
            }
          }
        }
      }

      // 3. Concept Board #5 Segmented Pill Tabs
      item {
        RoamingSegmentedTabs(
          options = tabs,
          selectedIndex = selectedTab,
          onSelect = { selectedTab = it },
          scrollable = true,
          modifier = Modifier
            .padding(horizontal = 16.dp)
            .testTag("destination_tab_row")
        )
      }

      // 4. Tab Content Switcher
      when (selectedTab) {
        0 -> item {
          OverviewSection(
            destination = destination,
            onNavigateToStays = onNavigateToStays,
            onNavigateToBuses = onNavigateToBuses,
            onNavigateToActivities = onNavigateToActivities,
            onNavigateToPackages = onNavigateToPackages
          )
        }
        1 -> item {
          AttractionsSection(
            destination = destination,
            selectedCategory = selectedAttractionCategory,
            onCategorySelected = { selectedAttractionCategory = it }
          )
        }
        2 -> item {
          ItinerarySection(
            destination = destination,
            selectedDayIndex = selectedDayIndex,
            onDaySelected = { selectedDayIndex = it },
            onCustomizeClick = { showCustomizeDialog = true }
          )
        }
        3 -> item {
          StaysSection(destination = destination, onBookStay = onNavigateToStays)
        }
        4 -> item {
          FoodSection(destination = destination)
        }
        5 -> item {
          TransitSection(destination = destination, onBookBus = onNavigateToBuses)
        }
        6 -> item {
          SafetySection(destination = destination)
        }
        7 -> item {
          BudgetCalculatorSection(
            travelerCount = travelerCount,
            durationDays = durationDays,
            travelStyle = travelStyle,
            onTravelerCountChange = { travelerCount = it },
            onDurationChange = { durationDays = it },
            onStyleChange = { travelStyle = it },
            dailyRate = dailyRate,
            totalEstimatedBudget = totalEstimatedBudget
          )
        }
      }

      item { Spacer(modifier = Modifier.height(24.dp)) }
    }
  }

  if (showCustomizeDialog) {
    val categoryOptions = listOf("Seafood", "Forts", "Beaches", "Heritage", "Adventure")
    AlertDialog(
      onDismissRequest = { showCustomizeDialog = false },
      containerColor = RoamingCard,
      title = { Text("Customize Itinerary", style = MaterialTheme.typography.titleLarge, color = TextLight) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Personalize your ${destination.name} experience:", style = MaterialTheme.typography.bodyMedium, color = TextSecondaryLight)
          RoamingCardContainer(containerColor = RoamingCardSurface, borderColor = RoamingBorder, cornerRadius = 14.dp) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("Preferred Pace", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                  selected = preferredPace == "Relaxed",
                  onClick = { preferredPace = "Relaxed" },
                  label = { Text("Relaxed (2-3 stops)") }
                )
                FilterChip(
                  selected = preferredPace == "Fast",
                  onClick = { preferredPace = "Fast" },
                  label = { Text("Fast (4-5 stops)") }
                )
              }
            }
          }
          RoamingCardContainer(containerColor = RoamingCardSurface, borderColor = RoamingBorder, cornerRadius = 14.dp) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("Focus Categories", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categoryOptions) { cat ->
                  val isChosen = cat in selectedFocusCategories
                  FilterChip(
                    selected = isChosen,
                    onClick = {
                      selectedFocusCategories = if (isChosen && selectedFocusCategories.size > 1) {
                        selectedFocusCategories - cat
                      } else {
                        selectedFocusCategories + cat
                      }
                    },
                    label = { Text(cat) }
                  )
                }
              }
            }
          }
          Text(
            "Applied pace: $preferredPace • Focus: ${selectedFocusCategories.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            selectedAttractionCategory = if (selectedFocusCategories.contains("Forts")) "Forts" else "All"
            showCustomizeDialog = false
            Toast.makeText(
              context,
              "Applied $preferredPace pace (${selectedFocusCategories.joinToString(", ")})",
              Toast.LENGTH_SHORT
            ).show()
          },
          colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Apply & Save", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCustomizeDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Cancel", color = TextMuted)
        }
      }
    )
  }
}

@Composable
fun OverviewSection(
  destination: Destination,
  onNavigateToStays: () -> Unit,
  onNavigateToBuses: () -> Unit,
  onNavigateToActivities: () -> Unit,
  onNavigateToPackages: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingCardContainer(
      containerColor = RoamingCard,
      borderColor = RoamingBorder,
      cornerRadius = 18.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Info, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("About ${destination.name}", style = MaterialTheme.typography.titleMedium, color = TextLight)
        }
        Text(
          text = destination.description,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondaryLight
        )
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      RoamingCardContainer(
        containerColor = RoamingCard,
        borderColor = RoamingBorder,
        cornerRadius = 16.dp,
        modifier = Modifier.weight(1f)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.WbSunny, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Best Time", style = MaterialTheme.typography.labelMedium, color = TextMuted)
          }
          Text(
            text = destination.bestTimeToVisit,
            style = MaterialTheme.typography.titleSmall,
            color = TextLight,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      RoamingCardContainer(
        containerColor = RoamingCard,
        borderColor = RoamingBorder,
        cornerRadius = 16.dp,
        modifier = Modifier.weight(1f)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Suggested Stay", style = MaterialTheme.typography.labelMedium, color = TextMuted)
          }
          Text(
            text = destination.duration,
            style = MaterialTheme.typography.titleSmall,
            color = TextLight
          )
          Text(
            text = "Daily Est: ₹${destination.sampleBudgetPerDay}",
            style = MaterialTheme.typography.labelSmall,
            color = VerifiedTeal,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }

    Text("Explore Services in ${destination.name}", style = MaterialTheme.typography.titleSmall, color = TextLight)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf(
        "Buses" to onNavigateToBuses,
        "Stays" to onNavigateToStays,
        "Activities" to onNavigateToActivities,
        "Packages" to onNavigateToPackages
      ).forEach { (label, click) ->
        OutlinedButton(
          onClick = click,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, RoamingBorder),
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
        ) {
          Text(label, fontSize = 11.5.sp, color = TextLight, maxLines = 1)
        }
      }
    }
  }
}

@Composable
fun AttractionsSection(
  destination: Destination,
  selectedCategory: String,
  onCategorySelected: (String) -> Unit
) {
  val context = LocalContext.current
  val categories = remember(destination) {
    val cats = mutableListOf("All")
    destination.richAttractions.forEach { if (!cats.contains(it.category)) cats.add(it.category) }
    cats
  }

  val filteredAttractions = remember(destination, selectedCategory) {
    if (selectedCategory == "All") destination.richAttractions
    else destination.richAttractions.filter { it.category.equals(selectedCategory, ignoreCase = true) }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingSectionHeader(
      title = "Top Places (${filteredAttractions.size})",
      subtitle = "Direct map directions & curated timings"
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      items(categories) { cat ->
        RoamingFilterPill(
          label = cat,
          selected = selectedCategory == cat,
          onClick = { onCategorySelected(cat) }
        )
      }
    }

    if (filteredAttractions.isEmpty()) {
      RoamingEmptyStateCard(
        icon = Icons.Default.Explore,
        title = "No attractions under $selectedCategory",
        message = "Select another category or view all verified highlights for ${destination.name}.",
        actionLabel = if (selectedCategory != "All") "Show All" else null,
        onAction = if (selectedCategory != "All") ({ onCategorySelected("All") }) else null
      )
    } else {
      filteredAttractions.forEach { attr ->
        var isPlaceSaved by remember(attr.id) { mutableStateOf(RoamingRepository.isPlaceSaved(attr.id)) }

        RoamingCardContainer(
          containerColor = RoamingCard,
          borderColor = RoamingBorder,
          cornerRadius = 18.dp,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("attraction_card_${attr.id}")
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(172.dp)
          ) {
            AsyncImage(
              model = attr.imageUrl,
              contentDescription = attr.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
            Surface(
              color = RoamingNavy.copy(alpha = 0.85f),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
            ) {
              Text(
                text = attr.category.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = VerifiedTeal,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }

            IconButton(
              onClick = {
                isPlaceSaved = RoamingRepository.toggleSavePlace(attr.id)
                val msg = if (isPlaceSaved) "Saved ${attr.name}!" else "Removed"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              },
              modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(48.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(CircleShape)
                  .background(RoamingNavy.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  if (isPlaceSaved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                  contentDescription = "Save Place",
                  tint = if (isPlaceSaved) RoamingOrange else TextLight,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }

          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(attr.name, style = MaterialTheme.typography.titleMedium, color = TextLight)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Place, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(attr.locationLabel, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Text(attr.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondaryLight)
            HorizontalDivider(color = RoamingBorder.copy(alpha = 0.7f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Column {
                Text("Duration", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(attr.visitDuration, style = MaterialTheme.typography.labelMedium, color = TextLight)
              }
              Column {
                Text("Entry Fee", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(attr.entryFee, style = MaterialTheme.typography.labelMedium, color = RoamingOrange)
              }
              Column {
                Text("Best Timing", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(attr.bestTime, style = MaterialTheme.typography.labelMedium, color = TextLight)
              }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  val query = attr.mapQuery.ifEmpty { "${attr.name}, ${destination.name}" }
                  val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}"))
                  try {
                    context.startActivity(mapIntent)
                  } catch (e: Exception) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=${Uri.encode(query)}")))
                  }
                },
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoamingBorder)
              ) {
                Icon(Icons.Default.Navigation, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Directions", color = TextLight, fontSize = 12.sp)
              }
              Button(
                onClick = { Toast.makeText(context, "Added ${attr.name} to Day Itinerary!", Toast.LENGTH_SHORT).show() },
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange)
              ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add to Plan", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun ItinerarySection(
  destination: Destination,
  selectedDayIndex: Int,
  onDaySelected: (Int) -> Unit,
  onCustomizeClick: () -> Unit
) {
  val days = destination.dayItinerary
  val currentPlan = days.getOrNull(selectedDayIndex)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Sample Day Plans", style = MaterialTheme.typography.titleMedium, color = TextLight)
        Text("Hour-by-hour verified travel route", style = MaterialTheme.typography.bodySmall, color = TextMuted)
      }
      OutlinedButton(
        onClick = onCustomizeClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RoamingBorder),
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
      ) {
        Icon(Icons.Default.Tune, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Customize", fontSize = 12.sp, color = TextLight)
      }
    }

    if (days.isNotEmpty()) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days.size) { idx ->
          val plan = days[idx]
          RoamingFilterPill(
            label = "Day ${plan.dayNumber}: ${plan.theme}",
            selected = selectedDayIndex == idx,
            onClick = { onDaySelected(idx) }
          )
        }
      }

      if (currentPlan != null) {
        RoamingCardContainer(
          containerColor = RoamingCard,
          borderColor = RoamingBorder,
          cornerRadius = 16.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .padding(14.dp)
              .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "DAY ${currentPlan.dayNumber}: ${currentPlan.title.uppercase()}",
                style = MaterialTheme.typography.titleSmall,
                color = TextLight
              )
              Text("Theme: ${currentPlan.theme}", style = MaterialTheme.typography.bodySmall, color = VerifiedTeal)
            }
            Surface(shape = RoundedCornerShape(8.dp), color = RoamingOrange) {
              Text(
                text = "₹${currentPlan.estimatedBudgetInr} est.",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }

        currentPlan.stops.forEachIndexed { index, stop ->
          Row(modifier = Modifier.fillMaxWidth()) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.width(40.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(30.dp)
                  .clip(CircleShape)
                  .background(if (stop.isMeal) RoamingOrange else RoamingTeal)
                  .border(1.5.dp, if (stop.isMeal) RoamingOrange else VerifiedTeal, CircleShape),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  when {
                    stop.isMeal -> Icons.Default.Restaurant
                    stop.category.contains("Beach", ignoreCase = true) -> Icons.Default.BeachAccess
                    stop.category.contains("Fort", ignoreCase = true) -> Icons.Default.Castle
                    stop.category.contains("Temple", ignoreCase = true) -> Icons.Default.Place
                    stop.category.contains("Check", ignoreCase = true) -> Icons.Default.Hotel
                    stop.category.contains("Sunset", ignoreCase = true) -> Icons.Default.WbTwilight
                    else -> Icons.Default.LocationOn
                  },
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(16.dp)
                )
              }
              if (index < currentPlan.stops.size - 1) {
                Box(
                  modifier = Modifier
                    .width(2.dp)
                    .height(74.dp)
                    .background(RoamingBorder)
                )
              }
            }

            Spacer(modifier = Modifier.width(8.dp))

            RoamingCardContainer(
              containerColor = RoamingCard,
              borderColor = RoamingBorder,
              cornerRadius = 14.dp,
              modifier = Modifier
                .weight(1f)
                .padding(bottom = 12.dp)
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = stop.time,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (stop.isMeal) RoamingOrange else VerifiedTeal
                  )
                  Surface(color = RoamingCardSurface, shape = RoundedCornerShape(6.dp)) {
                    Text(
                      text = stop.category,
                      style = MaterialTheme.typography.labelSmall,
                      color = TextMuted,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
                Text(stop.title, style = MaterialTheme.typography.titleSmall, color = TextLight)
                Text(stop.description, style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
                if (stop.travelTip.isNotEmpty()) {
                  Surface(
                    color = RoamingCardSurface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                      Icon(Icons.Default.Lightbulb, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(13.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(stop.travelTip, style = MaterialTheme.typography.labelSmall, color = TextSecondaryLight)
                    }
                  }
                }
              }
            }
          }
        }

        if (currentPlan.alternativeOptions.isNotEmpty()) {
          Text("Alternative Route Options", style = MaterialTheme.typography.labelLarge, color = TextLight)
          currentPlan.alternativeOptions.forEach { opt ->
            RoamingCardContainer(
              containerColor = RoamingCardSurface,
              borderColor = RoamingBorder,
              cornerRadius = 12.dp,
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                Icon(Icons.Default.AltRoute, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(opt, style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
              }
            }
          }
        }
      }
    } else {
      RoamingEmptyStateCard(
        icon = Icons.Default.Schedule,
        title = "Day-wise route pending",
        message = "Itinerary details are being curated for ${destination.name}."
      )
    }
  }
}

@Composable
fun StaysSection(
  destination: Destination,
  onBookStay: () -> Unit
) {
  val stays = destination.stayRecommendations
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingSectionHeader(
      title = "Where to Stay in ${destination.name}",
      subtitle = "Curated resorts, homestays & comfort hotels"
    )
    if (stays.isEmpty()) {
      RoamingEmptyStateCard(
        icon = Icons.Default.Hotel,
        title = "Browse Curated Stays",
        message = "Check stay options and availability in the Stays section.",
        actionLabel = "Open Stays",
        onAction = onBookStay
      )
    } else {
      stays.forEach { stay ->
        RoamingCardContainer(
          containerColor = RoamingCard,
          borderColor = RoamingBorder,
          cornerRadius = 16.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Surface(color = VerifiedTeal.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                  Text(
                    text = stay.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = VerifiedTeal,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(stay.name, style = MaterialTheme.typography.titleMedium, color = TextLight)
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.LocationOn, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text(stay.location, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
              }
              Surface(color = RoamingOrangeSoft, shape = RoundedCornerShape(8.dp)) {
                Text(
                  text = stay.priceRange,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = RoamingOrange,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(stay.amenities) { amenity ->
                Surface(color = RoamingCardSurface, shape = RoundedCornerShape(6.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(11.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(amenity, style = MaterialTheme.typography.labelSmall, color = TextSecondaryLight)
                  }
                }
              }
            }
            RoamingPrimaryButton(
              text = "View Stay Options",
              onClick = onBookStay
            )
          }
        }
      }
    }
  }
}

@Composable
fun FoodSection(destination: Destination) {
  val foodItems = destination.localFoodGuide
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingSectionHeader(
      title = "Local Cuisine to Try",
      subtitle = "Authentic regional dishes & verified eateries"
    )
    if (foodItems.isEmpty()) {
      RoamingEmptyStateCard(
        icon = Icons.Default.Restaurant,
        title = "Local food highlights coming soon",
        message = "Regional specialties and restaurant guides are being updated for ${destination.name}."
      )
    } else {
      foodItems.forEach { food ->
        RoamingCardContainer(
          containerColor = RoamingCard,
          borderColor = RoamingBorder,
          cornerRadius = 16.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
              modifier = Modifier
                .size(18.dp)
                .border(1.5.dp, if (food.isVeg) StatusGreen else StatusRed, RoundedCornerShape(4.dp))
                .padding(3.dp),
              contentAlignment = Alignment.Center
            ) {
              Box(
                modifier = Modifier
                  .size(8.dp)
                  .background(if (food.isVeg) StatusGreen else StatusRed, CircleShape)
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
              ) {
                Text(food.name, style = MaterialTheme.typography.titleSmall, color = TextLight)
                Text(food.estimatedPrice, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = RoamingOrange)
              }
              Text(food.description, style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
              Surface(color = RoamingCardSurface, shape = RoundedCornerShape(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                  Icon(Icons.Default.Storefront, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(12.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Try at: ${food.recommendedPlaces}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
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
fun TransitSection(
  destination: Destination,
  onBookBus: () -> Unit
) {
  val guide = destination.transportGuide
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingSectionHeader(
      title = "How to Reach ${destination.name}",
      subtitle = "Road, bus, rail, air & ferry connectivity"
    )
    if (guide == null) {
      RoamingEmptyStateCard(
        icon = Icons.Default.DirectionsBus,
        title = "Transit info syncing",
        message = "Check intercity bus routes directly via the Transport tab.",
        actionLabel = "Explore Transport",
        onAction = onBookBus
      )
    } else {
      TransitModeCard(Icons.Default.DirectionsCar, "By Road", guide.byRoad, VerifiedTeal)
      RoamingCardContainer(
        containerColor = RoamingCard,
        borderColor = RoamingBorder,
        cornerRadius = 16.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.DirectionsBus, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("By Bus", style = MaterialTheme.typography.titleSmall, color = TextLight)
          }
          Text(guide.byBus, style = MaterialTheme.typography.bodyMedium, color = TextSecondaryLight)
          RoamingPrimaryButton(
            text = "Find Buses to ${destination.name}",
            onClick = onBookBus,
            icon = Icons.Default.Search
          )
        }
      }
      TransitModeCard(Icons.Default.Train, "By Train", guide.byTrain, VerifiedTeal)
      TransitModeCard(Icons.Default.Flight, "By Air", guide.byAir, ChartSkyBlue)
      if (guide.byFerry.isNotEmpty()) {
        TransitModeCard(Icons.Default.DirectionsBoat, "By Ferry / Sea", guide.byFerry, VerifiedTeal)
      }
    }
  }
}

@Composable
fun TransitModeCard(
  icon: ImageVector,
  title: String,
  description: String,
  accentColor: Color
) {
  RoamingCardContainer(
    containerColor = RoamingCard,
    borderColor = RoamingBorder,
    cornerRadius = 16.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextLight)
      }
      Text(description, style = MaterialTheme.typography.bodyMedium, color = TextSecondaryLight)
    }
  }
}

@Composable
fun SafetySection(destination: Destination) {
  val safety = destination.safetyTips
  val travel = destination.travelTips

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingCardContainer(
      containerColor = StatusRed.copy(alpha = 0.12f),
      borderColor = StatusRed.copy(alpha = 0.45f),
      cornerRadius = 18.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Warning, contentDescription = null, tint = ChartCoral, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "SAFETY FIRST & TRAVEL RESPONSIBLY",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = ChartCoral
          )
        }
        if (safety.isEmpty()) {
          Text("Follow standard local coastal & trail advisories.", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
        } else {
          safety.forEach { tip ->
            Row(verticalAlignment = Alignment.Top) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ChartCoral, modifier = Modifier.size(16.dp).padding(top = 2.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(tip, style = MaterialTheme.typography.bodySmall, color = TextLight)
            }
          }
        }
      }
    }

    RoamingCardContainer(
      containerColor = RoamingCard,
      borderColor = RoamingBorder,
      cornerRadius = 18.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Checklist, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("BEST TIME & TRAVEL TIPS", style = MaterialTheme.typography.titleSmall, color = TextLight)
        }
        if (travel.isEmpty()) {
          Text("Carry reusable hydration and confirm local weather before water activities.", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
        } else {
          travel.forEach { tip ->
            Row(verticalAlignment = Alignment.Top) {
              Icon(Icons.Default.Check, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(15.dp).padding(top = 2.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(tip, style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
            }
          }
        }
      }
    }
  }
}

@Composable
fun BudgetCalculatorSection(
  travelerCount: Int,
  durationDays: Int,
  travelStyle: String,
  onTravelerCountChange: (Int) -> Unit,
  onDurationChange: (Int) -> Unit,
  onStyleChange: (String) -> Unit,
  dailyRate: Int,
  totalEstimatedBudget: Int
) {
  val stayShare = (totalEstimatedBudget * 0.40).toInt()
  val transitShare = (totalEstimatedBudget * 0.25).toInt()
  val foodShare = (totalEstimatedBudget * 0.20).toInt()
  val activitiesShare = (totalEstimatedBudget * 0.15).toInt()

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    RoamingSectionHeader(
      title = "Dynamic Budget Planner",
      subtitle = "Estimate spend from group size, days & travel style (₹$dailyRate/day)"
    )

    RoamingCardContainer(
      containerColor = RoamingCard,
      borderColor = RoamingBorder,
      cornerRadius = 18.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Travelers: $travelerCount people", style = MaterialTheme.typography.titleSmall, color = TextLight)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(
              onClick = { if (travelerCount > 1) onTravelerCountChange(travelerCount - 1) },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
            ) {
              Icon(Icons.Default.Remove, contentDescription = "Decrease travelers", tint = TextLight)
            }
            Text("$travelerCount", style = MaterialTheme.typography.titleSmall, color = VerifiedTeal)
            IconButton(
              onClick = { if (travelerCount < 10) onTravelerCountChange(travelerCount + 1) },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
            ) {
              Icon(Icons.Default.Add, contentDescription = "Increase travelers", tint = TextLight)
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Duration: $durationDays days", style = MaterialTheme.typography.titleSmall, color = TextLight)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(
              onClick = { if (durationDays > 1) onDurationChange(durationDays - 1) },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
            ) {
              Icon(Icons.Default.Remove, contentDescription = "Decrease days", tint = TextLight)
            }
            Text("$durationDays", style = MaterialTheme.typography.titleSmall, color = VerifiedTeal)
            IconButton(
              onClick = { if (durationDays < 7) onDurationChange(durationDays + 1) },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
            ) {
              Icon(Icons.Default.Add, contentDescription = "Increase days", tint = TextLight)
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Travel Style", style = MaterialTheme.typography.titleSmall, color = TextLight)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Budget", "Moderate", "Luxury").forEach { style ->
              RoamingFilterPill(
                label = style,
                selected = travelStyle == style,
                onClick = { onStyleChange(style) },
                modifier = Modifier.weight(1f)
              )
            }
          }
        }

        HorizontalDivider(color = RoamingBorder)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Cost Breakdown", style = MaterialTheme.typography.titleSmall, color = TextLight)
          SettlementRow("Stays & Accommodation (40%)", "₹$stayShare", TextSecondaryLight)
          SettlementRow("Buses & Transit (25%)", "₹$transitShare", TextSecondaryLight)
          SettlementRow("Food & Dining (20%)", "₹$foodShare", TextSecondaryLight)
          SettlementRow("Sightseeing & Activities (15%)", "₹$activitiesShare", TextSecondaryLight)
          HorizontalDivider(color = RoamingBorder)
          SettlementRow("Total Estimated Budget", "₹$totalEstimatedBudget", RoamingOrange, isBold = true)
        }
      }
    }
  }
}
