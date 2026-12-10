package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PackagesScreen(
  onBack: () -> Unit,
  onBookingConfirmed: () -> Unit = onBack
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val packages by RoamingRepository.packagesFlow.collectAsState()

  var selectedPackage by remember { mutableStateOf<TravelPackage?>(null) }
  var selectedCategory by remember { mutableStateOf("All") }
  var searchQuery by remember { mutableStateOf("") }
  var maxBudgetFilter by remember { mutableFloatStateOf(100000f) }
  var packageDetailTab by remember { mutableIntStateOf(0) } // 0: Departures, 1: Itinerary, 2: Inclusions, 3: Policies
  var showBookingModal by remember { mutableStateOf(false) }
  var selectedDepartureIndex by remember { mutableIntStateOf(0) }
  var travelersCount by remember { mutableIntStateOf(1) }

  var isLoadingPackages by remember { mutableStateOf(false) }
  var packagesError by remember { mutableStateOf<String?>(null) }
  var leadPassengerName by remember { mutableStateOf(RoamingRepository.currentSessionUser?.displayName ?: "") }
  var leadPassengerPhone by remember { mutableStateOf("") }
  var isSubmittingBooking by remember { mutableStateOf(false) }
  var bookingError by remember { mutableStateOf<String?>(null) }
  var pendingPackageUpiBooking by remember { mutableStateOf<BookingRecord?>(null) }

  LaunchedEffect(Unit) {
    isLoadingPackages = true
    packagesError = null
    RoamingRepository.fetchSavedItemsFromBackend()
    RoamingRepository.fetchPackagesFromBackend()
      .onFailure { packagesError = it.message ?: "Unable to sync live packages from backend." }
    isLoadingPackages = false
  }

  LaunchedEffect(selectedPackage?.id) {
    val pkgId = selectedPackage?.id ?: return@LaunchedEffect
    RoamingRepository.fetchPackageDetailFromBackend(pkgId)
      .onSuccess { refreshed -> selectedPackage = refreshed }
  }

  val categories = listOf(
    "All",
    "Group Trips",
    "Customizable Trips",
    "Adventure Trips",
    "Weekend Getaways",
    "Heritage & Cultural Trips",
    "Nature & Wildlife",
    "Spiritual Trips",
    "Beach Experiences",
    "Trekking & Camping",
    "International Trips"
  )

  val filteredPackages = remember(packages, selectedCategory, searchQuery, maxBudgetFilter) {
    packages.filter { pkg ->
      val matchesCategory = if (selectedCategory == "All") true else pkg.category.equals(selectedCategory, ignoreCase = true)
      val matchesSearch = searchQuery.isBlank() ||
        pkg.title.contains(searchQuery.trim(), ignoreCase = true) ||
        pkg.destination.contains(searchQuery.trim(), ignoreCase = true) ||
        pkg.highlights.any { it.contains(searchQuery.trim(), ignoreCase = true) }
      val matchesBudget = pkg.priceInr <= maxBudgetFilter
      matchesCategory && matchesSearch && matchesBudget
    }
  }

  BackHandler(enabled = selectedPackage != null || showBookingModal) {
    if (showBookingModal) showBookingModal = false else selectedPackage = null
  }

  if (selectedPackage != null) {
    val pkg = selectedPackage!!
    val isFavorited = RoamingRepository.isPackageFavourited(pkg.id)

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text(pkg.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${pkg.durationDays} Days • ${pkg.destination}", fontSize = 11.sp, color = TextSecondary)
            }
          },
          navigationIcon = {
            IconButton(onClick = { selectedPackage = null }, modifier = Modifier.testTag("package_detail_back")) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
          },
          actions = {
            // Favorite Button
            IconButton(
              onClick = {
                coroutineScope.launch {
                  RoamingRepository.toggleSavedItemWithBackend(
                    itemId = pkg.id,
                    itemType = "PACKAGE",
                    title = pkg.title,
                    subtitle = pkg.destination,
                    imageUrl = pkg.imageUrl,
                    priceLabel = "₹${pkg.discountedPriceInr}"
                  ).onSuccess { savedNow ->
                    selectedPackage = pkg.copy(isFavourite = savedNow)
                    Toast.makeText(context, if (savedNow) "Saved to Favorites" else "Removed from Saved", Toast.LENGTH_SHORT).show()
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Unable to update favorite on backend.", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              modifier = Modifier.testTag("toggle_favorite_package")
            ) {
              Icon(
                if (isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (isFavorited) StatusRed else TextPrimary
              )
            }
            // Share Button
            IconButton(
              onClick = {
                val sendIntent = Intent().apply {
                  action = Intent.ACTION_SEND
                  putExtra(Intent.EXTRA_TEXT, "Check out this trip package on RoamingIQ: ${pkg.title} (${pkg.durationDays} Days in ${pkg.destination}) for ₹${pkg.priceInr}!")
                  type = "text/plain"
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Package"))
              }
            ) {
              Icon(Icons.Default.Share, contentDescription = "Share", tint = TextPrimary)
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
        )
      },
      bottomBar = {
        Surface(
          color = DarkNavySecondary,
          border = BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            val pricing = pkg.getPricing()
            Column {
              Text("Starting per person", fontSize = 11.sp, color = TextSecondary)
              Row(verticalAlignment = Alignment.Bottom) {
                Text("₹${pricing.netPricePerPerson}", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = ElectricOrange)
                if (pricing.discountPerPerson > 0) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    "₹${pricing.originalPricePerPerson}",
                    fontSize = 13.sp,
                    color = TextSecondary,
                    style = androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    "(-₹${pricing.discountPerPerson})",
                    fontSize = 11.sp,
                    color = StatusGreen,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
            Button(
              onClick = { showBookingModal = true },
              colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.height(48.dp).testTag("book_package_request_button")
            ) {
              Text("Request Booking", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
          }
        }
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
        // Multi-image gallery carousel
        item {
          val gallery = if (pkg.galleryUrls.isNotEmpty()) pkg.galleryUrls else listOf(pkg.imageUrl)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(gallery) { imgUrl ->
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                modifier = Modifier
                  .width(280.dp)
                  .height(190.dp)
              ) {
                AsyncImage(
                  model = imgUrl,
                  contentDescription = pkg.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              }
            }
          }
        }

        // Title, Category, Rating & Group Size Card
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = TealAccent.copy(alpha = 0.15f)
                ) {
                  Text(
                    pkg.category,
                    color = TealAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("${pkg.rating}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
              }

              Text(pkg.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = TextPrimary)
              Text(pkg.description, fontSize = 13.sp, color = TextSecondary, lineHeight = 19.sp)

              Divider(color = CardBorder, modifier = Modifier.padding(vertical = 4.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column {
                  Text("Duration", fontSize = 11.sp, color = TextSecondary)
                  Text("${pkg.durationDays} Days / ${maxOf(1, pkg.durationDays - 1)} Nights", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                Column {
                  Text("Group Size", fontSize = 11.sp, color = TextSecondary)
                  Text("${pkg.minGroupSize} - ${pkg.maxGroupSize} People", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                Column {
                  Text("Destination", fontSize = 11.sp, color = TextSecondary)
                  Text(pkg.destination, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TealAccent)
                }
              }
            }
          }
        }

        // Key Highlights Chips
        if (pkg.highlights.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("Trip Highlights", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                pkg.highlights.forEach { hl ->
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MidnightCardElevated,
                    border = BorderStroke(1.dp, BorderMidnight)
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Icon(Icons.Default.Check, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                      Text(hl, fontSize = 12.sp, color = Color.White)
                    }
                  }
                }
              }
            }
          }
        }

        // Details Tab Row
        item {
          TabRow(
            selectedTabIndex = packageDetailTab,
            containerColor = DarkNavySecondary,
            contentColor = PrimaryTeal
          ) {
            listOf("Departures", "Itinerary", "Inclusions", "Policy", "Reviews").forEachIndexed { idx, label ->
              Tab(
                selected = packageDetailTab == idx,
                onClick = { packageDetailTab = idx },
                text = { Text(label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
              )
            }
          }
        }

        // Tab Content
        when (packageDetailTab) {
          0 -> { // Departures & Slots
            if (pkg.departures.isEmpty()) {
              item {
                Text("Standard daily departures available on request.", fontSize = 13.sp, color = TextSecondary)
              }
            } else {
              items(pkg.departures.size) { idx ->
                val dep = pkg.departures[idx]
                val isSelected = selectedDepartureIndex == idx
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = if (isSelected) MidnightCardElevated else DarkNavyCard),
                  border = BorderStroke(1.dp, if (isSelected) ElectricOrange else CardBorder),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedDepartureIndex = idx }
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Event, contentDescription = null, tint = ElectricOrange, modifier = Modifier.size(16.dp))
                        Text(dep.departureDate, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                      }
                      Text("Booking closes: ${dep.bookingDeadline}", fontSize = 11.sp, color = TextSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (dep.availableSlots > 5) StatusGreen.copy(alpha = 0.2f) else AccentGold.copy(alpha = 0.2f)
                      ) {
                        Text(
                          "${dep.availableSlots} / ${dep.totalCapacity} Slots Left",
                          color = if (dep.availableSlots > 5) StatusGreen else AccentGold,
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                      }
                      Text("₹${dep.priceInr ?: pkg.priceInr}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                    }
                  }
                }
              }
            }
          }
          1 -> { // Itinerary
            items(pkg.itineraryDays.size) { idx ->
              val dayPlan = pkg.itineraryDays[idx]
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(PrimaryTeal.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                  ) {
                    Text("${idx + 1}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PrimaryTeal)
                  }
                  Column {
                    Text("Day ${idx + 1}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ElectricOrange)
                    Text(dayPlan, fontSize = 13.5.sp, color = TextPrimary, lineHeight = 19.sp)
                  }
                }
              }
            }
          }
          2 -> { // Inclusions & Exclusions
            item {
              Text("Inclusions", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
            }
            items(pkg.inclusions) { inc ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                Text(inc, fontSize = 13.sp, color = TextPrimary)
              }
            }
            item {
              Spacer(modifier = Modifier.height(10.dp))
              Text("Exclusions", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StatusRed)
            }
            items(pkg.exclusions) { exc ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(Icons.Default.Cancel, contentDescription = null, tint = StatusRed, modifier = Modifier.size(16.dp))
                Text(exc, fontSize = 13.sp, color = TextSecondary)
              }
            }
          }
          3 -> { // Policies
            item {
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text("Cancellation & Refund Policy", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  Text(
                    pkg.cancellationPolicy.ifBlank {
                      "• Full refund if cancelled 15+ days prior to departure.\n• 50% refund if cancelled 7-14 days prior.\n• Non-refundable within 7 days of trip start."
                    },
                    fontSize = 12.5.sp,
                    color = TextSecondary,
                    lineHeight = 18.sp
                  )
                  Divider(color = CardBorder)
                  Text("Important Guidelines", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  Text(
                    "Government-issued photo ID required at check-in. RoamingIQ verified trips include coordinator assistance and emergency coverage.",
                    fontSize = 12.sp,
                    color = TextSecondary
                  )
                }
              }
            }
          }
          4 -> { // Reviews & Ratings
            item {
              PackageReviewsSection(pkg = pkg)
            }
          }
        }
      }
    }

    // Booking Request Confirmation Modal
    if (showBookingModal) {
      val chosenDate = pkg.departures.getOrNull(selectedDepartureIndex)?.departureDate ?: pkg.startDate.ifBlank { "2026-12-15" }
      val pricing = pkg.getPricing(travelersCount)
      val totalAmount = pricing.totalPayablePrice

      AlertDialog(
        onDismissRequest = { if (!isSubmittingBooking) showBookingModal = false },
        title = {
          Text("Request Package Booking", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(pkg.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TealAccent)
            Text("Selected Departure: $chosenDate", fontSize = 13.sp, color = TextPrimary)

            val bErr = bookingError
            if (bErr != null) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = StatusRed.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, StatusRed)
              ) {
                Text(bErr, color = StatusRed, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
              }
            }

            OutlinedTextField(
              value = leadPassengerName,
              onValueChange = { leadPassengerName = it; bookingError = null },
              label = { Text("Lead Passenger Name", fontSize = 12.sp) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("package_passenger_name_input")
            )

            OutlinedTextField(
              value = leadPassengerPhone,
              onValueChange = { leadPassengerPhone = it; bookingError = null },
              label = { Text("Contact Phone", fontSize = 12.sp) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("package_passenger_phone_input")
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Travelers count:", fontSize = 13.sp, color = TextSecondary)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                  onClick = { if (travelersCount > 1) travelersCount-- },
                  modifier = Modifier.size(32.dp).background(DarkNavySecondary, CircleShape)
                ) {
                  Text("-", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text("$travelersCount", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                IconButton(
                  onClick = { if (travelersCount < pkg.maxGroupSize) travelersCount++ },
                  modifier = Modifier.size(32.dp).background(DarkNavySecondary, CircleShape)
                ) {
                  Text("+", color = Color.White, fontWeight = FontWeight.Bold)
                }
              }
            }

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MidnightBg,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Original Rate (${travelersCount}x):", fontSize = 11.sp, color = TextSecondary)
                  Text("₹${pricing.totalOriginalPrice}", fontSize = 11.sp, color = TextSecondary, style = androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough))
                }
                if (pricing.totalDiscount > 0) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Early Bird / Member Promo:", fontSize = 11.sp, color = StatusGreen)
                    Text("-₹${pricing.totalDiscount} (${pricing.discountPercent}% OFF)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
                  }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Net rate per person:", fontSize = 12.sp, color = TextSecondary)
                  Text("₹${pricing.netPricePerPerson}", fontSize = 12.sp, color = TextPrimary)
                }
                HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Total payable:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                  Text("₹$totalAmount", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
                }
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              if (leadPassengerName.isBlank() || leadPassengerPhone.isBlank()) {
                bookingError = "Please enter lead passenger name and contact phone."
                return@Button
              }
              isSubmittingBooking = true
              bookingError = null
              coroutineScope.launch {
                val res = RoamingRepository.createPackageBookingWithBackend(
                  packageId = pkg.id,
                  itemTitle = pkg.title,
                  operatorId = pkg.organizer.ifBlank { "op_packages" },
                  travelDate = chosenDate,
                  passengerCount = travelersCount,
                  guestName = leadPassengerName,
                  guestPhone = leadPassengerPhone,
                  amountInr = totalAmount,
                  notes = "${pkg.durationDays}D/${maxOf(1, pkg.durationDays - 1)}N • $travelersCount Travelers • ${pkg.destination}"
                )
                isSubmittingBooking = false
                res.onSuccess { created ->
                  showBookingModal = false
                  selectedPackage = null
                  if (created.status == "SIMULATED") {
                    Toast.makeText(context, "Demo booking simulated (${created.bookingId}).", Toast.LENGTH_LONG).show()
                    onBookingConfirmed()
                  } else {
                    pendingPackageUpiBooking = created
                  }
                }.onFailure { err ->
                  bookingError = err.message ?: "Unable to submit booking to backend."
                }
              }
            },
            enabled = !isSubmittingBooking,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
            modifier = Modifier.testTag("confirm_package_booking_button")
          ) {
            if (isSubmittingBooking) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
              Text("Pay ₹$totalAmount with PayPur", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
        },
        dismissButton = {
          TextButton(onClick = { showBookingModal = false }, enabled = !isSubmittingBooking) {
            Text("Cancel", color = TextSecondary)
          }
        },
        containerColor = DarkNavyCard
      )
    }
  } else {
    // Packages List Screen
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text("Curated Travel Packages", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
              Text("10 Categories • Group, Adventure, Heritage & More", fontSize = 11.sp, color = TextSecondary)
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("packages_back_button")) {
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        // Search & Filter Box
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search packages, destinations, activities...", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TealAccent) },
            modifier = Modifier.fillMaxWidth().testTag("packages_search_input"),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = DarkNavyCard,
              unfocusedContainerColor = DarkNavyCard,
              focusedBorderColor = TealAccent,
              unfocusedBorderColor = CardBorder,
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White
            )
          )
        }

        // Category Horizontal Filter Chips
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
              val isSelected = selectedCategory == cat
              FilterChip(
                selected = isSelected,
                onClick = { selectedCategory = cat },
                label = { Text(cat, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ElectricOrange,
                  selectedLabelColor = Color.White,
                  containerColor = DarkNavyCard,
                  labelColor = TextSecondary
                )
              )
            }
          }
        }

        if (isLoadingPackages) {
          item {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth(),
              color = ElectricOrange,
              trackColor = DarkNavyCard
            )
          }
        }

        val pErr = packagesError
        if (pErr != null) {
          item {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = StatusRed.copy(alpha = 0.15f),
              border = BorderStroke(1.dp, StatusRed),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(pErr, color = StatusRed, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                  isLoadingPackages = true
                  packagesError = null
                  coroutineScope.launch {
                    RoamingRepository.fetchPackagesFromBackend()
                      .onFailure { packagesError = it.message }
                    isLoadingPackages = false
                  }
                }) {
                  Text("Retry", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }

        // Count indicator
        item {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${filteredPackages.size} packages available", fontSize = 12.sp, color = TextSecondary)
            Text(if (selectedCategory != "All") "Filter: $selectedCategory" else "All Categories", fontSize = 12.sp, color = TealAccent)
          }
        }

        // Packages Cards Stream
        items(filteredPackages, key = { it.id }) { pkg ->
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { selectedPackage = pkg }
              .testTag("package_card_${pkg.id}")
          ) {
            Column {
              Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                AsyncImage(
                  model = pkg.imageUrl,
                  contentDescription = pkg.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = MidnightBg.copy(alpha = 0.85f),
                  modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                ) {
                  Text(
                    pkg.category,
                    color = TealAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = Color.Black.copy(alpha = 0.7f),
                  modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                ) {
                  Text(
                    "${pkg.durationDays}D / ${maxOf(1, pkg.durationDays - 1)}N",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }

              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(pkg.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("${pkg.rating}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }

                Text(pkg.description, fontSize = 12.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  val cardPricing = pkg.getPricing()
                  Column {
                    Text("Starts at", fontSize = 10.sp, color = TextSecondary)
                    Row(verticalAlignment = Alignment.Bottom) {
                      Text("₹${cardPricing.netPricePerPerson} / person", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = ElectricOrange)
                      if (cardPricing.discountPerPerson > 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                          "₹${cardPricing.originalPricePerPerson}",
                          fontSize = 11.sp,
                          color = TextSecondary,
                          style = androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                        )
                      }
                    }
                  }
                  Button(
                    onClick = { selectedPackage = pkg },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                  ) {
                    Text("View Plan", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  pendingPackageUpiBooking?.let { bk ->
    PayPurPaymentDialog(
      booking = bk,
      onPaymentStatusUpdated = {
        pendingPackageUpiBooking = null
        onBookingConfirmed()
      },
      onDismiss = { pendingPackageUpiBooking = null },
      itemTitleOverride = bk.itemTitle,
      categoryOverride = "PACKAGE"
    )
  }
}

@Composable
fun PackageReviewsSection(pkg: TravelPackage) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var packageReviews by remember(pkg.id) { mutableStateOf<List<PackageReview>>(emptyList()) }
  var isLoadingReviews by remember(pkg.id) { mutableStateOf(false) }
  var showWriteReviewDialog by remember(pkg.id) { mutableStateOf(false) }
  var reviewRating by remember(pkg.id) { mutableFloatStateOf(5.0f) }
  var reviewComment by remember(pkg.id) { mutableStateOf("") }
  var isSubmittingReview by remember(pkg.id) { mutableStateOf(false) }

  LaunchedEffect(pkg.id) {
    isLoadingReviews = true
    packageReviews = FirestoreRepository.fetchPackageReviewsFromFirestore(pkg.id)
    isLoadingReviews = false
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
      border = BorderStroke(1.dp, CardBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier.padding(16.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Traveler Reviews", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          val avgRating = if (packageReviews.isNotEmpty()) packageReviews.map { it.rating }.average().toFloat() else pkg.rating
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(String.format("%.1f / 5.0", avgRating), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("(${packageReviews.size} reviews)", fontSize = 12.sp, color = TextSecondary)
          }
        }

        Button(
          onClick = { showWriteReviewDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("write_review_button")
        ) {
          Icon(Icons.Default.RateReview, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Write Review", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
    }

    if (isLoadingReviews) {
      Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = PrimaryTeal)
      }
    } else if (packageReviews.isEmpty()) {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(24.dp).fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Icon(Icons.Default.RateReview, contentDescription = null, tint = TextMuted, modifier = Modifier.size(36.dp))
          Spacer(modifier = Modifier.height(8.dp))
          Text("No Reviews Yet", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
          Text("Be the first traveler to leave a star rating and comment on this experience!", fontSize = 12.sp, color = TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
      }
    } else {
      packageReviews.forEach { review ->
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                  modifier = Modifier.size(32.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.2f)),
                  contentAlignment = Alignment.Center
                ) {
                  Text(review.userName.firstOrNull()?.uppercase() ?: "T", fontWeight = FontWeight.Bold, color = PrimaryTeal, fontSize = 13.sp)
                }
                Column {
                  Text(review.userName, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary)
                  Text("Verified Traveler", fontSize = 10.sp, color = VerifiedTeal)
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(review.rating.toInt().coerceIn(1, 5)) {
                  Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(14.dp))
                }
              }
            }
            if (review.comment.isNotBlank()) {
              Text(review.comment, fontSize = 12.5.sp, color = TextSecondary)
            }
          }
        }
      }
    }
  }

  if (showWriteReviewDialog) {
    AlertDialog(
      onDismissRequest = { showWriteReviewDialog = false },
      containerColor = DarkNavyCard,
      title = { Text("Write Package Review", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Select Rating (1 to 5 Stars):", fontSize = 13.sp, color = TextSecondary)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
          ) {
            (1..5).forEach { star ->
              IconButton(
                onClick = { reviewRating = star.toFloat() },
                modifier = Modifier.size(40.dp)
              ) {
                Icon(
                  imageVector = if (star <= reviewRating) Icons.Default.Star else Icons.Default.StarBorder,
                  contentDescription = "$star Stars",
                  tint = AccentGold,
                  modifier = Modifier.size(28.dp)
                )
              }
            }
          }
          OutlinedTextField(
            value = reviewComment,
            onValueChange = { reviewComment = it },
            label = { Text("Share your experience...") },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("review_comment_input"),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = DarkNavyBg,
              unfocusedContainerColor = DarkNavyBg,
              focusedBorderColor = PrimaryTeal,
              unfocusedBorderColor = CardBorder,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary
            )
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (reviewComment.isBlank()) {
              Toast.makeText(context, "Please enter a comment for your review.", Toast.LENGTH_SHORT).show()
              return@Button
            }
            isSubmittingReview = true
            coroutineScope.launch {
              val sessionUser = RoamingRepository.currentSessionUser
              val newReview = PackageReview(
                reviewId = java.util.UUID.randomUUID().toString(),
                packageId = pkg.id,
                userId = sessionUser?.userId ?: "guest_traveler",
                userName = sessionUser?.displayName?.takeIf { it.isNotBlank() } ?: "Verified Traveler",
                rating = reviewRating,
                comment = reviewComment,
                timestamp = System.currentTimeMillis()
              )
              val success = FirestoreRepository.savePackageReviewToFirestore(newReview)
              isSubmittingReview = false
              if (success) {
                Toast.makeText(context, "Review submitted successfully!", Toast.LENGTH_SHORT).show()
                showWriteReviewDialog = false
                reviewComment = ""
                packageReviews = FirestoreRepository.fetchPackageReviewsFromFirestore(pkg.id)
              } else {
                Toast.makeText(context, "Failed to submit review. Saved locally.", Toast.LENGTH_SHORT).show()
                packageReviews = listOf(newReview) + packageReviews
                showWriteReviewDialog = false
              }
            }
          },
          enabled = !isSubmittingReview,
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          shape = RoundedCornerShape(10.dp)
        ) {
          if (isSubmittingReview) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text("Submit Review", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { showWriteReviewDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }
}

