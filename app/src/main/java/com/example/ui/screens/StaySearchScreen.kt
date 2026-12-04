package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import com.example.data.RoamingRepository
import com.example.data.StayItem
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaySearchScreen(
  onBack: () -> Unit,
  onSelectStay: (StayItem) -> Unit
) {
  ComingSoonModuleScreen(
    moduleKey = "stays",
    title = "Stays & Hotels",
    subtitle = "Curated Resorts, Villas & Homestays",
    description = "Standalone hotel, resort, and homestay bookings are coming soon to RoamingIQ. You can book all-inclusive travel packages or request a custom stay-included trip today.",
    icon = Icons.Default.Hotel,
    accentColor = AccentGold,
    onBack = onBack,
    primaryActionLabel = "Back to Home",
    onPrimaryAction = onBack
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegacyStaySearchScreen(
  onBack: () -> Unit,
  onSelectStay: (StayItem) -> Unit
) {
  val scope = rememberCoroutineScope()
  var searchQuery by remember { mutableStateOf("Goa") }
  var checkInDate by remember { mutableStateOf("28 Nov") }
  var checkOutDate by remember { mutableStateOf("30 Nov") }
  var adultsCount by remember { mutableIntStateOf(2) }
  var roomsCount by remember { mutableIntStateOf(1) }
  var selectedCategory by remember { mutableStateOf("All") }
  val categories = listOf("All", "Hotel", "Hostel", "Resort", "Villa", "Homestay")
  var maxPriceFilter by remember { mutableFloatStateOf(18000f) }
  var showFilterModal by remember { mutableStateOf(false) }
  val favoriteStayIds = remember { mutableStateListOf<String>() }
  var refreshTick by remember { mutableIntStateOf(0) }

  LaunchedEffect(searchQuery, selectedCategory) {
    val res = RoamingRepository.fetchStaysFromBackend(
      destination = searchQuery.takeIf { it.isNotBlank() },
      category = selectedCategory.takeIf { it != "All" }
    )
    if (res.isSuccess) {
      refreshTick++
    }
  }

  val filteredStays = remember(searchQuery, selectedCategory, maxPriceFilter, RoamingRepository.stays.size, refreshTick) {
    RoamingRepository.searchPublishedAccommodations(
      destination = searchQuery,
      category = selectedCategory,
      maxPrice = maxPriceFilter.toInt()
    )
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Stays in ${searchQuery.ifBlank { "India" }}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text("$checkInDate – $checkOutDate • $adultsCount Guests, $roomsCount Room", fontSize = 12.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("stay_search_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        actions = {
          IconButton(
            onClick = { showFilterModal = true },
            modifier = Modifier.testTag("stay_filter_button")
          ) {
            Icon(Icons.Default.Tune, contentDescription = "Filter", tint = PrimaryTeal)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(DarkNavyBg)
    ) {
      // Search Box Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search destination, area, or property...", color = TextMuted, fontSize = 14.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PrimaryTeal) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(18.dp))
              }
            }
          },
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = DarkNavyCard,
            unfocusedContainerColor = DarkNavyCard,
            focusedBorderColor = PrimaryTeal,
            unfocusedBorderColor = CardBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("stay_search_text_input"),
          singleLine = true
        )
      }

      // Horizontal Category Filter Chips
      LazyRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(categories) { cat ->
          val isSelected = selectedCategory == cat
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isSelected) PrimaryTeal else DarkNavyCard,
            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) PrimaryTeal else CardBorder),
            modifier = Modifier
              .clickable { selectedCategory = cat }
              .testTag("category_chip_$cat")
          ) {
            Text(
              text = cat,
              fontSize = 12.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = if (isSelected) DarkNavyBg else TextSecondary,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
          }
        }
      }

      // Results header count
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          "${filteredStays.size} Properties Available",
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = TextSecondary
        )
        Text(
          "Max ₹${maxPriceFilter.toInt()}/night",
          fontSize = 12.sp,
          color = PrimaryTeal
        )
      }

      if (filteredStays.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Hotel, contentDescription = null, tint = TextMuted, modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text("No properties found", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Try clearing filters or search another destination", fontSize = 13.sp, color = TextSecondary)
            Spacer(modifier = Modifier.height(16.dp))
            Button(
              onClick = {
                searchQuery = ""
                selectedCategory = "All"
                maxPriceFilter = 25000f
              },
              colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
              shape = RoundedCornerShape(10.dp)
            ) {
              Text("Reset Filters", color = DarkNavyBg, fontWeight = FontWeight.Bold)
            }
          }
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          modifier = Modifier
            .fillMaxSize()
            .testTag("stays_list")
        ) {
          items(filteredStays, key = { it.id }) { stay ->
            val isFavorite = favoriteStayIds.contains(stay.id)
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectStay(stay) }
                .testTag("stay_card_${stay.id}")
            ) {
              Column {
                // 16:9 Image container
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                ) {
                  AsyncImage(
                    model = stay.imageUrl,
                    contentDescription = stay.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                      .fillMaxSize()
                      .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                  )

                  // Category pill badge on top left
                  Surface(
                    color = Color(0xCC071426),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                      .align(Alignment.TopStart)
                      .padding(10.dp)
                  ) {
                    Text(
                      stay.category.uppercase(),
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      color = PrimaryTeal
                    )
                  }

                  // Favorite Action
                  Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0x99071426),
                    modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(8.dp)
                      .size(36.dp)
                      .clickable {
                        if (isFavorite) favoriteStayIds.remove(stay.id) else favoriteStayIds.add(stay.id)
                      }
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) StatusRed else Color.White,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }

                  // Rating pill on bottom left over image
                  Surface(
                    color = Color(0xDD071426),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                      .align(Alignment.BottomStart)
                      .padding(10.dp)
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(13.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(
                        "${stay.rating} (${stay.reviewsCount})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                      )
                    }
                  }
                }

                // Property Info block
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      stay.name,
                      fontWeight = FontWeight.Bold,
                      fontSize = 17.sp,
                      color = TextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f)
                    )
                  }

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                    Text(stay.location, fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }

                  // Amenities Chips Row
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    stay.amenities.take(3).forEach { amenity ->
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = DarkNavySecondary,
                        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
                      ) {
                        Text(
                          amenity,
                          fontSize = 11.sp,
                          color = TextSecondary,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                      }
                    }
                  }

                  Divider(color = CardBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 2.dp))

                  // Price and View Rooms CTA
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column {
                      Text(
                        "₹${stay.pricePerNightInr}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = ElectricOrange
                      )
                      Text(
                        "/ night • Inclusive of taxes",
                        fontSize = 11.sp,
                        color = TextSecondary
                      )
                    }

                    Button(
                      onClick = { onSelectStay(stay) },
                      colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier
                        .height(40.dp)
                        .testTag("stay_view_rooms_${stay.id}")
                    ) {
                      Text(
                        "View Rooms",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                      )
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

  // Filter Bottom Sheet Modal
  if (showFilterModal) {
    ModalBottomSheet(
      onDismissRequest = { showFilterModal = false },
      containerColor = DarkNavyCard
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(24.dp)
          .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Filters & Preferences", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
          IconButton(onClick = { showFilterModal = false }) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
          }
        }

        Divider(color = CardBorder)

        // Guests & Rooms counter
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Guests & Rooms", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Adults: $adultsCount", fontSize = 14.sp, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(
                onClick = { if (adultsCount > 1) adultsCount-- },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = DarkNavySecondary)
              ) { Text("-", fontSize = 16.sp, color = TextPrimary) }
              FilledTonalButton(
                onClick = { if (adultsCount < 10) adultsCount++ },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = DarkNavySecondary)
              ) { Text("+", fontSize = 16.sp, color = TextPrimary) }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Rooms: $roomsCount", fontSize = 14.sp, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(
                onClick = { if (roomsCount > 1) roomsCount-- },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = DarkNavySecondary)
              ) { Text("-", fontSize = 16.sp, color = TextPrimary) }
              FilledTonalButton(
                onClick = { if (roomsCount < 5) roomsCount++ },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = DarkNavySecondary)
              ) { Text("+", fontSize = 16.sp, color = TextPrimary) }
            }
          }
        }

        Divider(color = CardBorder)

        // Price slider
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text("Max Price per Night", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
            Text("₹${maxPriceFilter.toInt()}", color = PrimaryTeal, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }

          Slider(
            value = maxPriceFilter,
            onValueChange = { maxPriceFilter = it },
            valueRange = 800f..30000f,
            steps = 29,
            colors = SliderDefaults.colors(
              thumbColor = PrimaryTeal,
              activeTrackColor = PrimaryTeal,
              inactiveTrackColor = DarkNavySecondary
            )
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
          onClick = { showFilterModal = false },
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("apply_stay_filters_button"),
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          shape = RoundedCornerShape(12.dp)
        ) {
          Text("Apply Filters (${filteredStays.size} Results)", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
