package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BusItem
import com.example.data.LocationCity
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusSearchScreen(
  onBack: () -> Unit,
  onSelectBus: (BusItem) -> Unit
) {
  ComingSoonModuleScreen(
    moduleKey = "buses",
    title = "Bus Bookings",
    subtitle = "Verified Intercity Coach Network",
    description = "Direct bus search and live seat booking are coming soon to RoamingIQ. In the meantime, explore our curated travel packages, destination itineraries, and custom trip planning.",
    icon = Icons.Default.DirectionsBus,
    accentColor = TealAccent,
    onBack = onBack,
    primaryActionLabel = "Back to Home",
    onPrimaryAction = onBack
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegacyBusSearchScreen(
  onBack: () -> Unit,
  onSelectBus: (BusItem) -> Unit
) {
  val scope = rememberCoroutineScope()
  var fromInput by remember { mutableStateOf("Beed") }
  var toInput by remember { mutableStateOf("Pune") }
  var travelDate by remember { mutableStateOf("Thu, 28 Nov 2026") }
  var passengerCount by remember { mutableIntStateOf(1) }

  var activeFrom by remember { mutableStateOf("Beed") }
  var activeTo by remember { mutableStateOf("Pune") }
  var activeDate by remember { mutableStateOf("Thu, 28 Nov 2026") }
  var activePassengers by remember { mutableIntStateOf(1) }

  var showFromDropdown by remember { mutableStateOf(false) }
  var showToDropdown by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  var selectedCategory by remember { mutableStateOf("All") }
  var selectedOperator by remember { mutableStateOf("All Operators") }
  var selectedSort by remember { mutableStateOf("Lowest Fare") }
  var refreshTick by remember { mutableIntStateOf(0) }

  LaunchedEffect(activeFrom, activeTo, activeDate) {
    val res = RoamingRepository.searchBusesFromBackend(activeFrom, activeTo, activeDate)
    if (res.isSuccess) {
      refreshTick++
    }
  }

  val fromSuggestions = remember(fromInput) { RoamingRepository.searchCanonicalLocations(fromInput) }
  val toSuggestions = remember(toInput) { RoamingRepository.searchCanonicalLocations(toInput) }

  val searchedBuses = remember(activeFrom, activeTo, activeDate, RoamingRepository.buses.size, refreshTick) {
    RoamingRepository.searchBuses(activeFrom, activeTo, activeDate)
  }

  val availableOperators = remember(searchedBuses) {
    listOf("All Operators") + searchedBuses.map { it.operatorName }.distinct()
  }

  val filteredAndSortedBuses = remember(searchedBuses, selectedCategory, selectedOperator, selectedSort) {
    var list = searchedBuses.filter { bus ->
      val categoryMatch = when (selectedCategory) {
        "AC" -> bus.busType.contains("AC", ignoreCase = true) && !bus.busType.contains("Non-AC", ignoreCase = true)
        "Non-AC" -> bus.busType.contains("Non-AC", ignoreCase = true)
        "Sleeper" -> bus.busType.contains("Sleeper", ignoreCase = true)
        "Seater" -> bus.busType.contains("Seater", ignoreCase = true)
        else -> true
      }
      val operatorMatch = (selectedOperator == "All Operators" || bus.operatorName == selectedOperator)
      categoryMatch && operatorMatch
    }

    when (selectedSort) {
      "Lowest Fare" -> list.sortedBy { it.minFareInr }
      "Departure Time" -> list.sortedBy { it.departureTime }
      "Duration" -> list.sortedBy { it.duration }
      "Rating: High to Low" -> list.sortedByDescending { it.rating }
      else -> list
    }
  }

  fun executeSearch() {
    val validation = RoamingRepository.validateRouteSelection(fromInput, toInput, travelDate)
    if (!validation.isValid) {
      validationError = validation.errorMessage
    } else {
      validationError = null
      activeFrom = fromInput.trim()
      activeTo = toInput.trim()
      activeDate = travelDate
      activePassengers = passengerCount
      selectedOperator = "All Operators"
      showFromDropdown = false
      showToDropdown = false
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Book Bus", fontWeight = FontWeight.ExtraBold, color = TextPrimary, fontSize = 20.sp)
            Text("$activeFrom → $activeTo • $activeDate", fontSize = 12.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("bus_search_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(DarkNavyBg),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // PHASE 1 — Interactive Source & Destination Search Form
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Search Routes & Schedules", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)

            // Origin Input Field with Suggestions
            Column {
              OutlinedTextField(
                value = fromInput,
                onValueChange = {
                  fromInput = it
                  showFromDropdown = true
                  validationError = null
                },
                label = { Text("From / Source City") },
                leadingIcon = { Icon(Icons.Default.TripOrigin, contentDescription = null, tint = PrimaryTeal) },
                trailingIcon = {
                  if (fromInput.isNotEmpty()) {
                    IconButton(onClick = { fromInput = "" }) {
                      Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted)
                    }
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("from_city_input"),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = PrimaryTeal,
                  unfocusedBorderColor = CardBorder,
                  focusedLabelColor = PrimaryTeal,
                  unfocusedLabelColor = TextSecondary,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary
                ),
                singleLine = true
              )

              if (showFromDropdown && fromSuggestions.isNotEmpty()) {
                Surface(
                  color = DarkNavySecondary,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                ) {
                  Column {
                    fromSuggestions.forEach { city ->
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .clickable {
                            fromInput = city.name
                            showFromDropdown = false
                            validationError = null
                          }
                          .padding(horizontal = 12.dp, vertical = 10.dp)
                          .testTag("from_suggestion_${city.id}"),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(Icons.Default.LocationCity, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                          Text(city.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
                          Text(city.state, fontSize = 11.sp, color = TextSecondary)
                        }
                      }
                      HorizontalDivider(color = CardBorder)
                    }
                  }
                }
              }
            }

            // Swap Source & Destination Action
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              HorizontalDivider(modifier = Modifier.weight(1f), color = CardBorder)
              IconButton(
                onClick = {
                  val temp = fromInput
                  fromInput = toInput
                  toInput = temp
                  validationError = null
                  executeSearch()
                },
                modifier = Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(PrimaryTeal)
                  .testTag("swap_cities_button")
              ) {
                Icon(Icons.Default.SwapVert, contentDescription = "Swap Cities", tint = DarkNavyBg)
              }
              HorizontalDivider(modifier = Modifier.weight(1f), color = CardBorder)
            }

            // Destination Input Field with Suggestions
            Column {
              OutlinedTextField(
                value = toInput,
                onValueChange = {
                  toInput = it
                  showToDropdown = true
                  validationError = null
                },
                label = { Text("To / Destination City") },
                leadingIcon = { Icon(Icons.Default.Place, contentDescription = null, tint = AccentGold) },
                trailingIcon = {
                  if (toInput.isNotEmpty()) {
                    IconButton(onClick = { toInput = "" }) {
                      Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted)
                    }
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("to_city_input"),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = PrimaryTeal,
                  unfocusedBorderColor = CardBorder,
                  focusedLabelColor = PrimaryTeal,
                  unfocusedLabelColor = TextSecondary,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary
                ),
                singleLine = true
              )

              if (showToDropdown && toSuggestions.isNotEmpty()) {
                Surface(
                  color = DarkNavySecondary,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                ) {
                  Column {
                    toSuggestions.forEach { city ->
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .clickable {
                            toInput = city.name
                            showToDropdown = false
                            validationError = null
                          }
                          .padding(horizontal = 12.dp, vertical = 10.dp)
                          .testTag("to_suggestion_${city.id}"),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(Icons.Default.LocationCity, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                          Text(city.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
                          Text(city.state, fontSize = 11.sp, color = TextSecondary)
                        }
                      }
                      HorizontalDivider(color = CardBorder)
                    }
                  }
                }
              }
            }

            // Date Picker & Passenger Count Selector
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedTextField(
                value = travelDate,
                onValueChange = { travelDate = it },
                label = { Text("Journey Date") },
                leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, tint = PrimaryTeal) },
                modifier = Modifier.weight(1.3f),
                singleLine = true
              )

              Card(
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
                modifier = Modifier
                  .weight(1f)
                  .height(56.dp)
                  .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Pax", fontSize = 12.sp, color = TextSecondary)
                  IconButton(
                    onClick = { if (passengerCount > 1) passengerCount-- },
                    modifier = Modifier.size(24.dp)
                  ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = TextPrimary)
                  }
                  Text("$passengerCount", fontWeight = FontWeight.Bold, color = PrimaryTeal, fontSize = 15.sp)
                  IconButton(
                    onClick = { if (passengerCount < 6) passengerCount++ },
                    modifier = Modifier.size(24.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase", tint = TextPrimary)
                  }
                }
              }
            }

            // Inline Validation Warning Callout
            AnimatedVisibility(visible = validationError != null) {
              Surface(
                color = Color(0x33EF4444),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    validationError ?: "",
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("validation_error_text")
                  )
                }
              }
            }

            // Search Buses Primary Button
            Button(
              onClick = { executeSearch() },
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("search_buses_button"),
              colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
              shape = RoundedCornerShape(12.dp)
            ) {
              Icon(Icons.Default.Search, contentDescription = null, tint = Color.White)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Search Buses", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
          }
        }
      }

      // Informational Non-MSRTC Callout Banner
      item {
        Surface(
          color = Color(0x1F14B8A6),
          shape = RoundedCornerShape(10.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Private Travels Buses (Non-MSRTC)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
              Text("Verified private schedules & indicative fare ranges. Direct & assisted booking.", fontSize = 11.sp, color = TextSecondary)
            }
          }
        }
      }

      // Filter & Sort Section Header
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              "Available Buses (${filteredAndSortedBuses.size})",
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = TextPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf("Lowest Fare", "Departure Time", "Duration").forEach { sortOption ->
                FilterChip(
                  selected = selectedSort == sortOption,
                  onClick = { selectedSort = sortOption },
                  label = { Text(sortOption, fontSize = 10.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryTeal,
                    selectedLabelColor = DarkNavyBg,
                    containerColor = DarkNavySecondary,
                    labelColor = TextSecondary
                  )
                )
              }
            }
          }

          // Category Filter Chips
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("All", "AC", "Non-AC", "Sleeper", "Seater")) { cat ->
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = PrimaryTeal,
                  selectedLabelColor = DarkNavyBg,
                  containerColor = DarkNavyCard,
                  labelColor = TextSecondary
                )
              )
            }
          }

          // Operator Filter Chips (when multiple operators available)
          if (availableOperators.size > 2) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(availableOperators) { op ->
                FilterChip(
                  selected = selectedOperator == op,
                  onClick = { selectedOperator = op },
                  label = { Text(op, fontSize = 11.sp) },
                  modifier = Modifier.testTag("operator_filter_${op.replace(" ", "_")}"),
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ElectricOrange,
                    selectedLabelColor = Color.White,
                    containerColor = DarkNavySecondary,
                    labelColor = TextSecondary
                  )
                )
              }
            }
          }
        }
      }

      // Empty State when no results found
      if (filteredAndSortedBuses.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
          ) {
            Column(
              modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Icon(Icons.Default.DirectionsBus, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
              Text(
                "No private buses found for $activeFrom → $activeTo",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = TextPrimary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
              )
              Text(
                "Direction matters: Beed → Pune and Pune → Beed are distinct routes. Reverse routes are only shown when verified schedules exist. Unsupported routes return no results.",
                fontSize = 12.sp,
                color = TextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.testTag("empty_results_message")
              )
              Text("Popular Verified Routes:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
              ) {
                listOf(Pair("Beed", "Pune"), Pair("Beed", "Mumbai"), Pair("Pune", "Goa"), Pair("Pune", "Nagpur")).forEach { routePair ->
                  TextButton(
                    onClick = {
                      fromInput = routePair.first
                      toInput = routePair.second
                      executeSearch()
                    }
                  ) {
                    Text("${routePair.first} → ${routePair.second}", fontSize = 11.sp, color = ElectricOrange)
                  }
                }
              }
            }
          }
        }
      } else {
        // List of Available Bus Cards
        items(filteredAndSortedBuses) { bus ->
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
              .clickable { onSelectBus(bus) }
              .testTag("bus_card_${bus.id}")
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              // Row 1: Operator Name, Bus Type, and Verification Status Pill
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(bus.operatorName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, maxLines = 1)
                  Text(bus.busType, fontSize = 12.sp, color = TextSecondary, maxLines = 1)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  // Verification Status Pill
                  Surface(
                    color = when (bus.verificationStatus) {
                      "OPERATOR_VERIFIED" -> Color(0x3310B981)
                      else -> Color(0x33F59E0B)
                    },
                    shape = RoundedCornerShape(4.dp)
                  ) {
                    Text(
                      bus.verificationStatus.replace("_", " "),
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Bold,
                      color = when (bus.verificationStatus) {
                        "OPERATOR_VERIFIED" -> Color(0xFF10B981)
                        else -> Color(0xFFF59E0B)
                      },
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }

                  // Booking Mode Pill
                  Surface(
                    color = Color(0x3306B6D4),
                    shape = RoundedCornerShape(4.dp)
                  ) {
                    Text(
                      if (bus.isLiveConnected) "Live API" else "Assisted Booking",
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color(0xFF22D3EE),
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
              }

              // Row 2: Route Timings and Duration
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  Column {
                    Text(bus.departureTime, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                    Text(bus.origin, fontSize = 11.sp, color = TextSecondary)
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(bus.duration, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PrimaryTeal)
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column {
                    Text(bus.arrivalTime, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                    Text(bus.destination, fontSize = 11.sp, color = TextSecondary)
                  }
                }

                // Indicative Fare Range
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    bus.indicativeFareText,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = ElectricOrange
                  )
                  Text("Indicative Fare", fontSize = 10.sp, color = TextMuted)
                }
              }

              HorizontalDivider(color = CardBorder.copy(alpha = 0.5f))

              // Row 3: Capacity, Live Availability, and Request Button
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column {
                  Text("Capacity: ${bus.typicalCapacity}", fontSize = 11.sp, color = TextSecondary)
                  if (bus.isLiveConnected && bus.liveAvailableSeats != null) {
                    Text("${bus.liveAvailableSeats} seats available (Live)", fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                  } else {
                    Text("Seats subject to operator confirmation", fontSize = 10.sp, color = TextMuted)
                  }
                }

                Button(
                  onClick = { onSelectBus(bus) },
                  colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier
                    .height(36.dp)
                    .testTag("select_bus_${bus.id}"),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                ) {
                  Text("Assisted Booking", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }
      }
    }
  }
}
