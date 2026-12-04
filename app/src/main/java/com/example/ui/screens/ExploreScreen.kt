package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.Destination
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
  onBack: () -> Unit,
  onSelectDestination: (Destination) -> Unit,
  onNavigateToHome: () -> Unit,
  onNavigateToPlan: () -> Unit,
  onNavigateToCommunity: () -> Unit = {},
  onNavigateToTrips: () -> Unit,
  onNavigateToProfile: () -> Unit,
  onNavigateToMap: () -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var selectedCategory by remember { mutableStateOf("All") }
  var searchQuery by remember { mutableStateOf("") }
  val categories = listOf("All", "Beach", "Heritage", "Hill", "Adventure", "Spiritual", "Wildlife")
  var showFilterSheet by remember { mutableStateOf(false) }

  var selectedState by remember { mutableStateOf("All") }
  var maxBudgetPerDay by remember { mutableIntStateOf(0) }
  var minRating by remember { mutableFloatStateOf(0f) }
  var sortBy by remember { mutableStateOf("Recommended") }

  var isLoading by remember { mutableStateOf(false) }
  var isLoadingMore by remember { mutableStateOf(false) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var refreshNonce by remember { mutableIntStateOf(0) }
  var currentPage by remember { mutableIntStateOf(1) }
  var totalCatalogCount by remember { mutableIntStateOf(0) }
  var hasMorePages by remember { mutableStateOf(false) }
  var catalogItems by remember { mutableStateOf<List<Destination>>(emptyList()) }

  val allDestinations by RoamingRepository.destinationsFlow.collectAsState()
  var savedIds by remember(allDestinations) {
    mutableStateOf(RoamingRepository.savedDestinationIds.toSet())
  }

  val activeSourceDestinations = if (catalogItems.isNotEmpty()) catalogItems else allDestinations

  val stateOptions = remember(activeSourceDestinations) {
    listOf("All") + activeSourceDestinations.map { it.state.trim() }.filter { it.isNotBlank() }.distinct().sorted()
  }

  val activeFiltersCount = (if (selectedState != "All") 1 else 0) +
    (if (maxBudgetPerDay > 0) 1 else 0) +
    (if (minRating > 0f) 1 else 0) +
    (if (sortBy != "Recommended") 1 else 0)

  LaunchedEffect(selectedCategory, searchQuery, refreshNonce) {
    isLoading = true
    loadError = null
    currentPage = 1
    val catParam = selectedCategory.takeIf { it != "All" }
    val searchParam = searchQuery.trim().takeIf { it.isNotBlank() }
    RoamingRepository.fetchDestinationsCatalogFromBackend(
      category = catParam,
      search = searchParam,
      page = 1,
      limit = 20
    ).onSuccess { pageResult ->
      catalogItems = pageResult.destinations
      totalCatalogCount = pageResult.total
      hasMorePages = pageResult.hasMore
    }.onFailure {
      // Fallback to legacy endpoint if catalog route not yet deployed
      RoamingRepository.fetchDestinationsFromBackend(
        category = catParam,
        search = searchParam
      ).onSuccess { list ->
        catalogItems = list
        totalCatalogCount = list.size
        hasMorePages = false
      }.onFailure { err ->
        if (allDestinations.isEmpty()) {
          loadError = err.message ?: "Unable to load destinations right now."
        }
      }
    }
    isLoading = false
  }

  val filteredDestinations = remember(
    selectedCategory, searchQuery, selectedState, maxBudgetPerDay, minRating, sortBy, activeSourceDestinations
  ) {
    val categoryFiltered = when (selectedCategory) {
      "All" -> activeSourceDestinations
      else -> activeSourceDestinations.filter { dest ->
        dest.category.contains(selectedCategory, ignoreCase = true) ||
          dest.tagline.contains(selectedCategory, ignoreCase = true) ||
          dest.highlights.any { it.contains(selectedCategory, ignoreCase = true) }
      }
    }

    val queryFiltered = if (searchQuery.isBlank()) {
      categoryFiltered
    } else {
      val q = searchQuery.trim()
      categoryFiltered.filter {
        it.name.contains(q, ignoreCase = true) ||
          it.district.contains(q, ignoreCase = true) ||
          it.state.contains(q, ignoreCase = true) ||
          it.category.contains(q, ignoreCase = true) ||
          it.attractions.any { a -> a.contains(q, ignoreCase = true) }
      }
    }

    val attributeFiltered = queryFiltered.filter { dest ->
      val stateOk = selectedState == "All" || dest.state.equals(selectedState, ignoreCase = true)
      val budgetOk = maxBudgetPerDay == 0 || dest.sampleBudgetPerDay <= maxBudgetPerDay
      val ratingOk = dest.rating >= minRating
      stateOk && budgetOk && ratingOk
    }

    when (sortBy) {
      "Top Rated" -> attributeFiltered.sortedByDescending { it.rating }
      "Budget: Low to High" -> attributeFiltered.sortedBy { it.sampleBudgetPerDay }
      "Budget: High to Low" -> attributeFiltered.sortedByDescending { it.sampleBudgetPerDay }
      else -> attributeFiltered
    }
  }

  val displayTotalCount = maxOf(totalCatalogCount, filteredDestinations.size)

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      AppHeader(
        title = "Explore India",
        subtitle = if (activeFiltersCount > 0) {
          "$activeFiltersCount filters active • ${filteredDestinations.size} of $displayTotalCount guides"
        } else {
          "$displayTotalCount curated destinations"
        },
        onBack = onBack,
        backTestTag = "explore_back_button",
        subtitleTestTag = "explore_filter_summary",
        actions = {
          IconButton(
            onClick = onNavigateToMap,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(RoamingCardSurface)
              .testTag("explore_open_map_button")
          ) {
            Icon(
              imageVector = Icons.Default.Map,
              contentDescription = "Interactive Map",
              tint = VerifiedTeal
            )
          }
          IconButton(
            onClick = { showFilterSheet = true },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(if (activeFiltersCount > 0) RoamingOrangeSoft else RoamingCardSurface)
              .testTag("explore_filter_button")
          ) {
            Icon(
              imageVector = Icons.Default.Tune,
              contentDescription = "Open Filters",
              tint = if (activeFiltersCount > 0) RoamingOrange else TextLight
            )
          }
        }
      )
    },
    bottomBar = {
      RoamingBottomNavigationBar(
        currentTab = RoamingNavTab.EXPLORE,
        onNavigateToHome = onNavigateToHome,
        onNavigateToExplore = {},
        onNavigateToPlan = onNavigateToPlan,
        onNavigateToCommunity = onNavigateToCommunity,
        onNavigateToTrips = onNavigateToTrips,
        onNavigateToProfile = onNavigateToProfile
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Sleek Pill Search Bar (Concept Board Screen #3)
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("explore_search_input"),
        placeholder = {
          Text(
            "Search destinations, states, beaches, hills...",
            color = TextMuted,
            style = MaterialTheme.typography.bodyMedium
          )
        },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = VerifiedTeal) },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { searchQuery = "" },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted)
            }
          }
        },
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = RoamingCardSurface,
          unfocusedContainerColor = RoamingCardSurface,
          focusedBorderColor = RoamingOrange,
          unfocusedBorderColor = RoamingBorder,
          focusedTextColor = TextLight,
          unfocusedTextColor = TextLight
        ),
        singleLine = true
      )

      // 48dp Pill Category Chips with subtle edge fade indicating horizontal scrollability (Step 4.3)
      Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(end = 28.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("explore_categories_row")
        ) {
          items(categories) { cat ->
            AppChip(
              label = cat,
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              modifier = Modifier.testTag("explore_category_$cat")
            )
          }
        }
        Box(
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .width(28.dp)
            .height(48.dp)
            .background(
              Brush.horizontalGradient(
                colors = listOf(Color.Transparent, RoamingNavy.copy(alpha = 0.92f))
              )
            )
        )
      }

      if (isLoading && filteredDestinations.isEmpty()) {
        LoadingSkeleton(cardCount = 3, cardHeight = 140.dp)
      } else if (loadError != null && filteredDestinations.isEmpty()) {
        ErrorState(
          title = "Couldn't load destinations",
          message = loadError ?: "Please check your connection and try again.",
          onRetry = { refreshNonce++ },
          testTagPrefix = "explore_error_banner"
        )
      } else if (filteredDestinations.isEmpty()) {
        val hasFiltersApplied = selectedCategory != "All" || searchQuery.isNotBlank() || activeFiltersCount > 0
        EmptyState(
          icon = if (hasFiltersApplied) Icons.Default.SearchOff else Icons.Default.TravelExplore,
          title = if (hasFiltersApplied) "No destinations match your filters" else "No destinations available yet",
          message = if (hasFiltersApplied) {
            "Try clearing your search, category, state, or budget filters to browse all India guides."
          } else {
            "Pull to refresh or tap below to load curated destinations across India."
          },
          actionLabel = if (hasFiltersApplied) "Clear All Filters" else "Refresh Catalogue",
          onAction = {
            if (hasFiltersApplied) {
              selectedCategory = "All"
              searchQuery = ""
              selectedState = "All"
              maxBudgetPerDay = 0
              minRating = 0f
              sortBy = "Recommended"
            } else {
              refreshNonce++
            }
          },
          modifier = Modifier
            .padding(top = 8.dp)
            .testTag("explore_empty_state")
        )
      } else {
        // 2-Column Scenic Destination Grid (Concept Board Screen #3)
        LazyVerticalGrid(
          columns = GridCells.Fixed(2),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 24.dp),
          modifier = Modifier
            .fillMaxSize()
            .testTag("explore_destinations_grid")
        ) {
          items(filteredDestinations, key = { it.id }) { dest ->
            val isSaved = savedIds.contains(dest.id)
            ExploreDestinationCard(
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
                    savedIds = RoamingRepository.savedDestinationIds.toSet()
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

          if (hasMorePages) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
              AppButton(
                text = "Load More Destinations",
                isLoading = isLoadingMore,
                onClick = {
                  if (!isLoadingMore) {
                    isLoadingMore = true
                    scope.launch {
                      val nextPage = currentPage + 1
                      RoamingRepository.fetchDestinationsCatalogFromBackend(
                        category = selectedCategory.takeIf { it != "All" },
                        search = searchQuery.trim().takeIf { it.isNotBlank() },
                        page = nextPage,
                        limit = 20
                      ).onSuccess { nextResult ->
                        catalogItems = (catalogItems + nextResult.destinations).distinctBy { it.id }
                        currentPage = nextPage
                        totalCatalogCount = nextResult.total
                        hasMorePages = nextResult.hasMore
                      }
                      isLoadingMore = false
                    }
                  }
                },
                containerColor = RoamingCardElevated,
                modifier = Modifier
                  .padding(top = 6.dp)
                  .testTag("explore_load_more_button")
              )
            }
          }
        }
      }
    }
  }

  if (showFilterSheet) {
    var draftState by remember(showFilterSheet) { mutableStateOf(selectedState) }
    var draftBudget by remember(showFilterSheet) { mutableIntStateOf(maxBudgetPerDay) }
    var draftRating by remember(showFilterSheet) { mutableFloatStateOf(minRating) }
    var draftSort by remember(showFilterSheet) { mutableStateOf(sortBy) }

    ModalBottomSheet(
      onDismissRequest = { showFilterSheet = false },
      containerColor = RoamingCard,
      contentColor = TextLight
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "Filter & Sort Destinations",
            style = MaterialTheme.typography.titleLarge,
            color = TextLight
          )
          TextButton(
            onClick = {
              draftState = "All"
              draftBudget = 0
              draftRating = 0f
              draftSort = "Recommended"
            },
            modifier = Modifier
              .defaultMinSize(minHeight = 48.dp)
              .testTag("explore_filter_clear")
          ) {
            Text("Reset All", color = RoamingOrange, fontWeight = FontWeight.SemiBold)
          }
        }

        Text("State / Region", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          stateOptions.forEach { stateName ->
            FilterChip(
              selected = draftState == stateName,
              onClick = { draftState = stateName },
              label = { Text(stateName, fontSize = 12.sp) },
              modifier = Modifier.testTag("filter_state_$stateName")
            )
          }
        }

        Text("Max Budget / Day", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(0 to "Any", 2500 to "<= ₹2,500", 4000 to "<= ₹4,000", 6000 to "<= ₹6,000").forEach { (budgetVal, label) ->
            FilterChip(
              selected = draftBudget == budgetVal,
              onClick = { draftBudget = budgetVal },
              label = { Text(label, fontSize = 12.sp) },
              modifier = Modifier.testTag("filter_budget_$budgetVal")
            )
          }
        }

        Text("Minimum Rating", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(0f to "Any", 4.0f to "4.0+", 4.5f to "4.5+", 4.8f to "4.8+").forEach { (rVal, label) ->
            FilterChip(
              selected = draftRating == rVal,
              onClick = { draftRating = rVal },
              label = { Text(label, fontSize = 12.sp) },
              modifier = Modifier.testTag("filter_rating_$label")
            )
          }
        }

        Text("Sort By", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("Recommended", "Top Rated", "Budget: Low to High", "Budget: High to Low").forEach { sortOpt ->
            FilterChip(
              selected = draftSort == sortOpt,
              onClick = { draftSort = sortOpt },
              label = { Text(sortOpt, fontSize = 12.sp) },
              modifier = Modifier.testTag("filter_sort_$sortOpt")
            )
          }
        }

        RoamingPrimaryButton(
          text = "Apply Filters",
          onClick = {
            selectedState = draftState
            maxBudgetPerDay = draftBudget
            minRating = draftRating
            sortBy = draftSort
            showFilterSheet = false
          },
          modifier = Modifier
            .padding(bottom = 16.dp)
            .testTag("explore_filter_sheet_apply")
        )
      }
    }
  }
}

@Composable
private fun ExploreDestinationCard(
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
      .fillMaxWidth()
      .height(232.dp)
      .testTag("destination_card_${dest.id}")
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
                RoamingNavy.copy(alpha = 0.48f),
                RoamingNavy.copy(alpha = 0.96f)
              ),
              startY = 65f
            )
          )
      )

      // Top Left Category Pill
      Surface(
        color = RoamingNavy.copy(alpha = 0.78f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(10.dp)
      ) {
        Text(
          text = dest.category.ifBlank { "Guide" },
          style = MaterialTheme.typography.labelSmall,
          color = VerifiedTeal,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
      }

      // Top Right Rating Badge
      Surface(
        color = RoamingNavy.copy(alpha = 0.78f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(10.dp)
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(12.dp))
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = dest.rating.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = TextLight,
            fontWeight = FontWeight.Bold
          )
        }
      }

      // Bottom Content + Bottom-Right Wishlist Heart Toggle (Concept Board Screen #3)
      Row(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth()
          .padding(start = 12.dp, end = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          modifier = Modifier.weight(1f),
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
            text = dest.state,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "₹${dest.sampleBudgetPerDay}/day",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = VerifiedTeal,
            maxLines = 1
          )
        }

        IconButton(
          onClick = onToggleSave,
          modifier = Modifier
            .size(48.dp)
            .testTag("explore_save_dest_${dest.id}")
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(RoamingCardSurface.copy(alpha = 0.88f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (isSaved) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = if (isSaved) "Remove ${dest.name} from wishlist" else "Save ${dest.name} to wishlist",
              tint = if (isSaved) RoamingOrange else TextLight,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
    }
  }
}
