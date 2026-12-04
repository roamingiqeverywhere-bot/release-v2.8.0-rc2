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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
fun PlannedItineraryScreen(
  destination: Destination,
  onBack: () -> Unit,
  onNavigateToCustomTrip: (String) -> Unit,
  onNavigateToBuses: (String) -> Unit,
  onNavigateToStays: (StayItem) -> Unit,
  onNavigateToBookings: () -> Unit,
  onNavigateToMap: (Destination) -> Unit,
  onNavigateToMembership: () -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val entitlements by RoamingRepository.itineraryAccessEntitlementsFlow.collectAsState()
  val purchases by RoamingRepository.itineraryPurchasesFlow.collectAsState()
  val memberships by RoamingRepository.customerMembershipsFlow.collectAsState()
  val allPackages by RoamingRepository.packagesFlow.collectAsState()
  var backendStays by remember { mutableStateOf(RoamingRepository.stays.toList()) }

  LaunchedEffect(destination.name) {
    RoamingRepository.fetchPackagesFromBackend()
    val staysRes = RoamingRepository.fetchStaysFromBackend(destination = destination.name)
    staysRes.onSuccess { backendStays = it }
  }

  val currentUserId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"
  var accessCheck by remember(destination.id, entitlements.size, purchases.size, memberships.size, currentUserId) {
    mutableStateOf(RoamingRepository.checkItineraryAccess(destination.id, currentUserId))
  }
  var showUnlockModal by remember { mutableStateOf(false) }
  var isUnlocking by remember { mutableStateOf(false) }

  var selectedSectionTab by remember { mutableIntStateOf(0) } // 0 = Day Itinerary, 1 = Stays & Cost, 2 = Packages
  var selectedDayTab by remember { mutableIntStateOf(0) }
  var showBookingModal by remember { mutableStateOf(false) }
  var selectedPackageForBooking by remember { mutableStateOf<TravelPackage?>(null) }

  var selectedTravelDate by remember { mutableStateOf("2026-11-28") }
  var adultsCount by remember { mutableIntStateOf(2) }
  var childrenCount by remember { mutableIntStateOf(0) }
  var isProcessingPayment by remember { mutableStateOf(false) }
  var pendingDirectUpiBooking by remember { mutableStateOf<BookingRecord?>(null) }
  var pendingDirectUpiCategory by remember { mutableStateOf("") }

  val dayPlans = remember(destination) { destination.dayItinerary }

  val destinationStays = remember(destination.name, backendStays) {
    backendStays.filter { stay ->
      stay.location.contains(destination.name, ignoreCase = true) || stay.city.contains(destination.name, ignoreCase = true)
    }
  }

  // Strictly DB-backed packages (no synthetic fake fallback packages in Fresh-Start mode)
  val destinationPackages = remember(destination.name, allPackages) {
    allPackages.filter { pkg ->
      pkg.destination.contains(destination.name, ignoreCase = true)
    }
  }

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      RoamingTopBar(
        title = "${destination.name} Itinerary",
        subtitle = "${destination.duration} • ${dayPlans.size} Day Plan${if (dayPlans.size == 1) "" else "s"}",
        onBack = onBack,
        backTestTag = "planned_itinerary_back_button",
        actions = {
          IconButton(
            onClick = {
              scope.launch {
                val res = RoamingRepository.saveItineraryWithBackend(
                  id = "itin_${destination.id}",
                  title = "${destination.name} ${maxOf(1, dayPlans.size)}-Day Guide",
                  origin = "Pune",
                  destination = destination.name,
                  durationDays = maxOf(1, dayPlans.size),
                  travellers = 2,
                  budgetInr = destination.estimatedPrice.toDouble(),
                  summary = destination.tagline
                )
                if (res.isSuccess) {
                  Toast.makeText(context, "Saved ${destination.name} itinerary!", Toast.LENGTH_SHORT).show()
                } else {
                  RoamingRepository.toggleSavedItemWithBackend(
                    itemId = destination.id,
                    itemType = "DESTINATION",
                    title = destination.name,
                    subtitle = destination.state,
                    imageUrl = destination.imageUrl,
                    priceLabel = "₹${destination.estimatedPrice}"
                  )
                  Toast.makeText(context, "Saved ${destination.name} to bookmarks!", Toast.LENGTH_SHORT).show()
                }
              }
            },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(RoamingCardSurface)
              .testTag("itinerary_save_button")
          ) {
            Icon(Icons.Default.BookmarkBorder, contentDescription = "Save Itinerary", tint = VerifiedTeal)
          }
          IconButton(
            onClick = { onNavigateToMap(destination) },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(RoamingCardSurface)
              .testTag("itinerary_map_button")
          ) {
            Icon(Icons.Default.Map, contentDescription = "Map View", tint = RoamingOrange)
          }
        }
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
        .testTag("planned_itinerary_screen"),
      contentPadding = PaddingValues(bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // 1. Hero Cover Banner
      item {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
        ) {
          AsyncImage(
            model = destination.imageUrl,
            contentDescription = destination.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Transparent, RoamingNavy.copy(alpha = 0.96f))
                )
              )
          )
          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Surface(shape = RoundedCornerShape(8.dp), color = RoamingOrange) {
                Text(
                  text = "${destination.duration} Plan",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (accessCheck.hasAccess) RoamingTeal else StatusAmber.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, if (accessCheck.hasAccess) VerifiedTeal else StatusAmber)
              ) {
                Text(
                  text = if (accessCheck.hasAccess) accessCheck.message else "Locked • ₹${accessCheck.priceInr}",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = if (accessCheck.hasAccess) VerifiedTeal else StatusAmber,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
            Text(destination.name, style = MaterialTheme.typography.headlineLarge, color = TextLight)
            Text(
              text = destination.tagline.ifBlank { "Curated day-by-day travel route & attractions." },
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondaryLight,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      // 2. Concept Board #5 Segmented Tabs (Itinerary • Cost & Stays • Packages)
      item {
        RoamingSegmentedTabs(
          options = listOf("Itinerary", "Cost & Stays", "Packages"),
          selectedIndex = selectedSectionTab,
          onSelect = { selectedSectionTab = it },
          modifier = Modifier.padding(horizontal = 16.dp)
        )
      }

      when (selectedSectionTab) {
        0 -> {
          // Day Selector Chips
          if (dayPlans.isNotEmpty()) {
            item {
              Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Day-Wise Route", style = MaterialTheme.typography.titleMedium, color = TextLight)
                LazyRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("day_tabs_row")
                ) {
                  itemsIndexed(dayPlans) { idx, plan ->
                    RoamingFilterPill(
                      label = "Day ${plan.dayNumber}",
                      selected = selectedDayTab == idx,
                      onClick = { selectedDayTab = idx }
                    )
                  }
                }
              }
            }
          }

          if (!accessCheck.hasAccess) {
            item {
              RoamingCardContainer(
                containerColor = RoamingCard,
                borderColor = RoamingOrange,
                cornerRadius = 18.dp,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp)
                  .testTag("locked_itinerary_card")
              ) {
                Column(
                  modifier = Modifier.padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(56.dp)
                      .background(RoamingOrangeSoft, CircleShape),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(28.dp))
                  }
                  Text("Curated Itinerary Locked", style = MaterialTheme.typography.titleMedium, color = TextLight)
                  Text(
                    text = "Unlock ${destination.name}'s complete day-wise route permanently via Direct UPI or subscribe to a RoamingIQ Membership.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                  )
                  RoamingPrimaryButton(
                    text = "Unlock Permanently for ₹${accessCheck.priceInr}",
                    onClick = { showUnlockModal = true },
                    icon = Icons.Default.LockOpen,
                    modifier = Modifier.testTag("unlock_itinerary_button")
                  )
                  OutlinedButton(
                    onClick = onNavigateToMembership,
                    border = BorderStroke(1.dp, VerifiedTeal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("view_membership_from_locked_button")
                  ) {
                    Icon(Icons.Default.CardMembership, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Memberships (Full Library + Credits)", color = VerifiedTeal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                  }
                }
              }
            }
          } else if (dayPlans.isNotEmpty()) {
            val currentPlan = dayPlans.getOrNull(selectedDayTab) ?: dayPlans.first()
            item {
              RoamingCardContainer(
                containerColor = RoamingCard,
                borderColor = RoamingBorder,
                cornerRadius = 18.dp,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp)
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Today, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                      Text("Day ${currentPlan.dayNumber}: ${currentPlan.title}", style = MaterialTheme.typography.titleSmall, color = TextLight)
                      Text(currentPlan.theme, style = MaterialTheme.typography.bodySmall, color = VerifiedTeal)
                    }
                  }
                  HorizontalDivider(color = RoamingBorder)
                  currentPlan.stops.forEachIndexed { idx, stop ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(24.dp)) {
                        Box(
                          modifier = Modifier
                            .padding(top = 4.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (stop.isMeal) RoamingOrange else VerifiedTeal)
                        )
                        if (idx < currentPlan.stops.lastIndex) {
                          Box(
                            modifier = Modifier
                              .width(2.dp)
                              .height(48.dp)
                              .background(RoamingBorder)
                          )
                        }
                      }
                      Spacer(modifier = Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                          Text(stop.time, style = MaterialTheme.typography.labelSmall, color = RoamingOrange, fontWeight = FontWeight.Bold)
                          if (stop.category.isNotBlank()) {
                            Surface(color = RoamingCardSurface, shape = RoundedCornerShape(6.dp)) {
                              Text(stop.category, style = MaterialTheme.typography.labelSmall, color = VerifiedTeal, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                          }
                        }
                        Text(stop.title, style = MaterialTheme.typography.titleSmall, color = TextLight)
                        Text(stop.description, style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
                      }
                    }
                  }
                }
              }
            }
          } else {
            item {
              Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RoamingEmptyStateCard(
                  icon = Icons.Default.Today,
                  title = "Day-by-day stops not added yet",
                  message = "Use the AI Trip Planner or request a custom itinerary tailored to your schedule for ${destination.name}.",
                  actionLabel = "Request Custom Trip",
                  onAction = { onNavigateToCustomTrip(destination.name) }
                )
              }
            }
          }

          // Top Places Horizontal Strip
          if (destination.richAttractions.isNotEmpty() || destination.attractions.isNotEmpty()) {
            item {
              Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Top Highlights in ${destination.name}", style = MaterialTheme.typography.titleMedium, color = TextLight)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                  if (destination.richAttractions.isNotEmpty()) {
                    items(destination.richAttractions) { attr ->
                      RoamingCardContainer(
                        containerColor = RoamingCard,
                        borderColor = RoamingBorder,
                        cornerRadius = 14.dp,
                        modifier = Modifier.width(196.dp)
                      ) {
                        AsyncImage(
                          model = attr.imageUrl.ifBlank { destination.imageUrl },
                          contentDescription = attr.name,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.fillMaxWidth().height(98.dp)
                        )
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                          Text(attr.name, style = MaterialTheme.typography.titleSmall, color = TextLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                          Text(attr.category, style = MaterialTheme.typography.labelSmall, color = VerifiedTeal)
                          Text(attr.description, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                      }
                    }
                  } else {
                    items(destination.attractions) { attrName ->
                      RoamingCardContainer(
                        containerColor = RoamingCard,
                        borderColor = RoamingBorder,
                        cornerRadius = 14.dp,
                        modifier = Modifier.width(156.dp)
                      ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                          Icon(Icons.Default.Place, contentDescription = null, tint = RoamingOrange)
                          Text(attrName, style = MaterialTheme.typography.titleSmall, color = TextLight, maxLines = 2)
                          Text("Must-visit spot", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          // Cost Breakdown & Stays
          item {
            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
              RoamingCardContainer(
                containerColor = RoamingCard,
                borderColor = RoamingBorder,
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("Estimated Trip Cost (Per Person)", style = MaterialTheme.typography.titleMedium, color = TextLight)
                  HorizontalDivider(color = RoamingBorder)
                  SettlementRow("Daily Budget Estimate", "₹${destination.sampleBudgetPerDay}/day", VerifiedTeal)
                  SettlementRow("Suggested Duration", destination.duration, TextSecondaryLight)
                  HorizontalDivider(color = RoamingBorder)
                  SettlementRow("Total Estimated Cost", "₹${destination.estimatedPrice}", RoamingOrange, isBold = true)
                }
              }

              Text("Matched Stays in ${destination.name}", style = MaterialTheme.typography.titleMedium, color = TextLight)
              if (destinationStays.isEmpty()) {
                RoamingEmptyStateCard(
                  icon = Icons.Default.Hotel,
                  title = "No live stays synced for ${destination.name}",
                  message = "Stays approved by Admin for ${destination.name} will appear here automatically."
                )
              } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  items(destinationStays) { stay ->
                    RoamingCardContainer(
                      containerColor = RoamingCard,
                      borderColor = RoamingBorder,
                      cornerRadius = 16.dp,
                      onClick = { onNavigateToStays(stay) },
                      modifier = Modifier.width(220.dp)
                    ) {
                      AsyncImage(
                        model = stay.imageUrl,
                        contentDescription = stay.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(110.dp)
                      )
                      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stay.name, style = MaterialTheme.typography.titleSmall, color = TextLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${stay.category} • ${stay.location}", style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                          Text("₹${stay.pricePerNightInr}/night", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = RoamingOrange)
                          Text("★ ${stay.rating}", style = MaterialTheme.typography.labelSmall, color = VerifiedTeal, fontWeight = FontWeight.Bold)
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        2 -> {
          // Packages & Custom Request
          item {
            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
              Text("Package Options for ${destination.name}", style = MaterialTheme.typography.titleMedium, color = TextLight)

              if (destinationPackages.isEmpty()) {
                RoamingEmptyStateCard(
                  icon = Icons.Default.Luggage,
                  title = "No published packages for ${destination.name} yet",
                  message = "Published partner packages for ${destination.name} will appear here. Or request a custom quote tailored to your dates.",
                  actionLabel = "Request Custom Package",
                  onAction = { onNavigateToCustomTrip(destination.name) }
                )
              } else {
                destinationPackages.forEach { pkg ->
                  RoamingCardContainer(
                    containerColor = RoamingCard,
                    borderColor = RoamingBorder,
                    cornerRadius = 18.dp,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Surface(shape = RoundedCornerShape(6.dp), color = RoamingOrangeSoft) {
                        Text(pkg.category.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = RoamingOrange, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                      }
                      Text(pkg.title, style = MaterialTheme.typography.titleMedium, color = TextLight)
                      Text("${pkg.durationDays}D / ${maxOf(1, pkg.durationDays - 1)}N • By ${pkg.organizer}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Column {
                          Text("₹${pkg.priceInr}", style = MaterialTheme.typography.titleLarge, color = RoamingOrange, fontWeight = FontWeight.ExtraBold)
                          Text("Per Person", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Button(
                          onClick = {
                            selectedPackageForBooking = pkg
                            showBookingModal = true
                          },
                          modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("book_readymade_package_button"),
                          shape = RoundedCornerShape(12.dp),
                          colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange)
                        ) {
                          Text("Book Now", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                      }
                    }
                  }
                }
              }

              RoamingCardContainer(
                containerColor = RoamingCard,
                borderColor = VerifiedTeal.copy(alpha = 0.6f),
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Surface(shape = RoundedCornerShape(6.dp), color = RoamingTeal) {
                    Text("CUSTOM TRIP REQUEST", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = VerifiedTeal, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                  }
                  Text("Tailor Your Own Itinerary & Budget", style = MaterialTheme.typography.titleMedium, color = TextLight)
                  Text("Prefer custom dates, private transfers, or specific hotels? Request a personalized quote.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                  RoamingPrimaryButton(
                    text = "Customize My Trip",
                    onClick = { onNavigateToCustomTrip(destination.name) },
                    icon = Icons.Default.Edit,
                    containerColor = VerifiedTeal,
                    modifier = Modifier.testTag("customize_my_trip_button")
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // Ready-Made Package Booking Modal
  if (showBookingModal && selectedPackageForBooking != null) {
    val pkg = selectedPackageForBooking!!
    val totalAmount = pkg.priceInr * (adultsCount + childrenCount)
    AlertDialog(
      onDismissRequest = { if (!isProcessingPayment) showBookingModal = false },
      containerColor = RoamingCard,
      title = { Text("Book Package: ${pkg.title}", style = MaterialTheme.typography.titleMedium, color = TextLight) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = selectedTravelDate,
            onValueChange = { selectedTravelDate = it },
            label = { Text("Travel Date (YYYY-MM-DD)") },
            modifier = Modifier.fillMaxWidth()
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Adults Count", style = MaterialTheme.typography.bodyMedium, color = TextLight)
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = { if (adultsCount > 1) adultsCount-- }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = TextLight)
              }
              Text("$adultsCount", style = MaterialTheme.typography.titleSmall, color = VerifiedTeal)
              IconButton(onClick = { adultsCount++ }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Increase", tint = TextLight)
              }
            }
          }
          Surface(shape = RoundedCornerShape(10.dp), color = RoamingCardSurface) {
            Text(
              "Direct UPI payment will be created on the RoamingIQ server and remain awaiting bank verification until reconciled.",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
              modifier = Modifier.padding(10.dp)
            )
          }
          HorizontalDivider(color = RoamingBorder)
          SettlementRow("Total Amount", "₹$totalAmount", RoamingOrange, isBold = true)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            isProcessingPayment = true
            scope.launch {
              val travelerName = RoamingRepository.currentSessionUser?.displayName ?: "Traveler"
              val res = RoamingRepository.createBookingWithBackend(
                itemId = pkg.id,
                itemTitle = pkg.title,
                category = "PACKAGE",
                operatorId = "op_packages",
                travelDate = selectedTravelDate,
                quantity = (adultsCount + childrenCount).coerceAtLeast(1),
                guestName = travelerName,
                amountInr = totalAmount,
                paymentMode = "GOOGLE_PAY_DIRECT_UPI",
                datesSubtitleOverride = "$selectedTravelDate • ${adultsCount + childrenCount} Guest(s)"
              )
              isProcessingPayment = false
              res.onSuccess { backendBooking ->
                showBookingModal = false
                if (backendBooking.status == "SIMULATED") {
                  Toast.makeText(context, "Demo booking simulated (${backendBooking.bookingId}).", Toast.LENGTH_LONG).show()
                  onNavigateToBookings()
                } else {
                  pendingDirectUpiCategory = "PACKAGE"
                  pendingDirectUpiBooking = backendBooking
                }
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Unable to create package booking.", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isProcessingPayment,
          colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_package_booking_button")
        ) {
          if (isProcessingPayment) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text("Pay via UPI / QR (₹$totalAmount)", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { if (!isProcessingPayment) showBookingModal = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Cancel", color = TextMuted)
        }
      }
    )
  }

  // Individual Itinerary Purchase Dialog (₹99)
  if (showUnlockModal) {
    AlertDialog(
      onDismissRequest = { if (!isUnlocking) showUnlockModal = false },
      containerColor = RoamingCard,
      title = { Text("Unlock ${destination.name} Itinerary", style = MaterialTheme.typography.titleMedium, color = TextLight) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("One-Time Purchase: ₹${accessCheck.priceInr}", style = MaterialTheme.typography.titleSmall, color = RoamingOrange, fontWeight = FontWeight.Bold)
          Text(
            "Receive permanent lifetime access to this complete itinerary guide, day-by-day plans, maps and attractions once your Direct UPI transfer is reconciled.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryLight
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            isUnlocking = true
            scope.launch {
              val travelerName = RoamingRepository.currentSessionUser?.displayName ?: "Traveler"
              val res = RoamingRepository.createBookingWithBackend(
                itemId = destination.id,
                itemTitle = "${destination.name} Curated Itinerary Unlock",
                category = "ITINERARY",
                operatorId = "op_roamingiq",
                travelDate = "2026-11-28",
                quantity = 1,
                guestName = travelerName,
                amountInr = accessCheck.priceInr,
                paymentMode = "GOOGLE_PAY_DIRECT_UPI",
                datesSubtitleOverride = "Lifetime Single Destination Access"
              )
              isUnlocking = false
              res.onSuccess { backendBooking ->
                showUnlockModal = false
                if (backendBooking.status == "SIMULATED") {
                  Toast.makeText(context, "Demo Mode: Real ₹${accessCheck.priceInr} unlock requires Preview or Production account.", Toast.LENGTH_LONG).show()
                } else {
                  pendingDirectUpiCategory = "ITINERARY"
                  pendingDirectUpiBooking = backendBooking
                }
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Unable to initiate itinerary unlock.", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isUnlocking,
          colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_single_itin_purchase_button")
        ) {
          if (isUnlocking) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text("Pay via UPI / QR (₹${accessCheck.priceInr})", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { if (!isUnlocking) showUnlockModal = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Cancel", color = TextMuted)
        }
      }
    )
  }

  pendingDirectUpiBooking?.let { pendingBooking ->
    DirectUpiPaymentDialog(
      booking = pendingBooking,
      onPaymentSubmitted = { txn ->
        pendingDirectUpiBooking = null
        accessCheck = RoamingRepository.checkItineraryAccess(destination.id, currentUserId)
        Toast.makeText(
          context,
          "UPI payment submitted (${txn.transactionId}). Status: ${txn.verificationStatus}",
          Toast.LENGTH_LONG
        ).show()
        if (pendingDirectUpiCategory == "PACKAGE") {
          onNavigateToBookings()
        }
      },
      onDismiss = {
        pendingDirectUpiBooking = null
        accessCheck = RoamingRepository.checkItineraryAccess(destination.id, currentUserId)
      }
    )
  }
}
