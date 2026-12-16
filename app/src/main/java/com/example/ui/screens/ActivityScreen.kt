package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
fun ActivityScreen(
  onBack: () -> Unit,
  onBookingConfirmed: () -> Unit = onBack
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val activities by RoamingRepository.activitiesFlow.collectAsState()

  var selectedActivity by remember { mutableStateOf<ActivityItem?>(null) }
  var selectedCategory by remember { mutableStateOf("All") }
  var searchQuery by remember { mutableStateOf("") }
  var showBookingModal by remember { mutableStateOf(false) }
  var selectedSlot by remember { mutableStateOf("09:00 AM - 12:00 PM") }
  var participantsCount by remember { mutableIntStateOf(1) }
  var isSubmittingBooking by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    RoamingRepository.fetchActivitiesFromBackend()
  }

  val categories = listOf(
    "All",
    "Water Sports & Marine",
    "Trekking & Hiking",
    "Camping & Bonfires",
    "Heritage Walks",
    "Local Food Trails",
    "Photography Tours",
    "Adventure & Adrenaline",
    "Sightseeing"
  )

  val filteredActivities = remember(activities, selectedCategory, searchQuery) {
    activities.filter { act ->
      val matchesCat = if (selectedCategory == "All") true else act.category.contains(selectedCategory, ignoreCase = true)
      val matchesSearch = searchQuery.isBlank() ||
        act.title.contains(searchQuery.trim(), ignoreCase = true) ||
        act.destination.contains(searchQuery.trim(), ignoreCase = true) ||
        act.description.contains(searchQuery.trim(), ignoreCase = true)
      matchesCat && matchesSearch
    }
  }

  BackHandler(enabled = selectedActivity != null || showBookingModal) {
    if (showBookingModal) showBookingModal = false else selectedActivity = null
  }

  if (selectedActivity != null) {
    val act = selectedActivity!!
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text(act.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${act.destination} • ${act.category}", fontSize = 11.sp, color = TextSecondary)
            }
          },
          navigationIcon = {
            IconButton(onClick = { selectedActivity = null }, modifier = Modifier.testTag("activity_detail_back")) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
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
            Column {
              Text("Total per person", fontSize = 11.sp, color = TextSecondary)
              Row(verticalAlignment = Alignment.Bottom) {
                Text("₹${act.priceInr}", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = ElectricOrange)
                if (act.originalPriceInr > act.priceInr) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    "₹${act.originalPriceInr}",
                    fontSize = 13.sp,
                    color = TextSecondary,
                    style = androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                  )
                }
              }
            }
            Button(
              onClick = { showBookingModal = true },
              colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.height(48.dp).testTag("book_activity_button")
            ) {
              Text("Book Experience", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
          val gallery = if (act.galleryUrls.isNotEmpty()) act.galleryUrls else listOf(act.imageUrl)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(gallery) { imgUrl ->
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                modifier = Modifier
                  .width(280.dp)
                  .height(180.dp)
              ) {
                AsyncImage(
                  model = imgUrl,
                  contentDescription = act.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              }
            }
          }
        }

        // Title & Verification Badge
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = if (act.isExternallyVerified) StatusGreen.copy(alpha = 0.15f) else PrimaryTeal.copy(alpha = 0.15f)
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Icon(
                      if (act.isExternallyVerified) Icons.Default.Verified else Icons.Default.AdminPanelSettings,
                      contentDescription = null,
                      tint = if (act.isExternallyVerified) StatusGreen else PrimaryTeal,
                      modifier = Modifier.size(14.dp)
                    )
                    Text(
                      act.availabilityType.ifBlank { if (act.isExternallyVerified) "Externally Verified" else "Admin Managed Availability" },
                      color = if (act.isExternallyVerified) StatusGreen else PrimaryTeal,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("${act.rating}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
              }

              Text(act.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = TextPrimary)
              Text(act.description, fontSize = 13.sp, color = TextSecondary, lineHeight = 19.sp)

              Divider(color = CardBorder)

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column {
                  Text("Duration", fontSize = 11.sp, color = TextSecondary)
                  Text("${act.durationHours} Hours", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                Column {
                  Text("Capacity", fontSize = 11.sp, color = TextSecondary)
                  Text("Up to ${act.maxCapacity} Guests", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                Column {
                  Text("Type", fontSize = 11.sp, color = TextSecondary)
                  Text(if (act.isPackageLinked) "Package-Linked" else "Standalone", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TealAccent)
                }
              }
            }
          }
        }

        // Available Daily Time Slots
        if (act.availableSchedules.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Available Time Slots", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                act.availableSchedules.forEach { slot ->
                  val isSelected = selectedSlot == slot
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) ElectricOrange.copy(alpha = 0.2f) else DarkNavyCard,
                    border = BorderStroke(1.dp, if (isSelected) ElectricOrange else CardBorder),
                    modifier = Modifier.clickable { selectedSlot = slot }
                  ) {
                    Text(
                      slot,
                      color = if (isSelected) ElectricOrange else Color.White,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                  }
                }
              }
            }
          }
        }

        // Inclusions & Equipment
        if (act.inclusions.isNotEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("What's Included", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                act.inclusions.forEach { inc ->
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(15.dp))
                    Text(inc, fontSize = 12.5.sp, color = TextPrimary)
                  }
                }
              }
            }
          }
        }
      }
    }

    // Booking Dialog
    if (showBookingModal) {
      val totalPayable = act.priceInr * participantsCount
      AlertDialog(
        onDismissRequest = { showBookingModal = false },
        title = {
          Text("Book Experience", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(act.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TealAccent)
            Text("Selected Slot: $selectedSlot", fontSize = 13.sp, color = TextPrimary)

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Number of participants:", fontSize = 13.sp, color = TextSecondary)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                  onClick = { if (participantsCount > 1) participantsCount-- },
                  modifier = Modifier.size(32.dp).background(DarkNavySecondary, CircleShape)
                ) {
                  Text("-", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text("$participantsCount", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                IconButton(
                  onClick = { if (participantsCount < act.maxCapacity) participantsCount++ },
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
                  Text("Rate per person:", fontSize = 12.sp, color = TextSecondary)
                  Text("₹${act.priceInr}", fontSize = 12.sp, color = TextPrimary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Total payable:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                  Text("₹$totalPayable", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
                }
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              val currentName = RoamingRepository.currentSessionUser?.displayName.orEmpty()
              isSubmittingBooking = true
              coroutineScope.launch {
                val res = RoamingRepository.createBookingWithBackend(
                  itemId = act.id,
                  itemTitle = act.title,
                  category = "ACTIVITY",
                  operatorId = "op_activity",
                  travelDate = "2026-12-10",
                  quantity = participantsCount,
                  subItemId = selectedSlot,
                  guestName = currentName,
                  amountInr = totalPayable,
                  paymentMode = "ASSISTED_BOOKING",
                  datesSubtitleOverride = "$selectedSlot • $participantsCount Guests • ${act.destination}"
                )
                isSubmittingBooking = false
                res.onSuccess { booking ->
                  showBookingModal = false
                  selectedActivity = null
                  Toast.makeText(context, "Activity Booking Requested! Ref: ${booking.referenceNumber}", Toast.LENGTH_LONG).show()
                  onBookingConfirmed()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Booking failed. Please sign in and retry.", Toast.LENGTH_LONG).show()
                }
              }
            },
            enabled = !isSubmittingBooking,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
            modifier = Modifier.testTag("confirm_activity_booking_button")
          ) {
            if (isSubmittingBooking) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
              Text("Confirm Booking", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
        },
        dismissButton = {
          TextButton(onClick = { showBookingModal = false }) {
            Text("Cancel", color = TextSecondary)
          }
        },
        containerColor = DarkNavyCard
      )
    }
  } else {
    // Activities List
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text("Activities & Experiences", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
              Text("Scuba, Trekking, Water Sports & Heritage", fontSize = 11.sp, color = TextSecondary)
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("activities_back_button")) {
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
        // Search Box
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search activities, diving, trekking, tours...", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TealAccent) },
            modifier = Modifier.fillMaxWidth().testTag("activities_search_input"),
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

        // Category Filter Chips
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
              val isSelected = selectedCategory == cat
              FilterChip(
                selected = isSelected,
                onClick = { selectedCategory = cat },
                label = { Text(cat, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = TealAccent,
                  selectedLabelColor = Color.White,
                  containerColor = DarkNavyCard,
                  labelColor = TextSecondary
                )
              )
            }
          }
        }

        // Results Count
        item {
          Text("${filteredActivities.size} activities available", fontSize = 12.sp, color = TextSecondary)
        }

        // Empty catalogue: never leave travellers at a blank screen.
        if (filteredActivities.isEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("activities_empty_state")
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(Icons.Default.Explore, contentDescription = null, tint = TealAccent, modifier = Modifier.size(42.dp))
                Text("No activities listed yet", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                  "Tell our travel team what you would like to experience. We can help arrange a customised activity for your destination.",
                  color = TextSecondary, fontSize = 13.sp
                )
                Button(
                  onClick = {
                    val message = "Hi RoamingIQ! I would like to request customised activities for my destination. Please share options, availability and a confirmed price."
                    val url = "https://wa.me/917020061857?text=" + Uri.encode(message)
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                      .onFailure { Toast.makeText(context, "Unable to open WhatsApp. Please try again.", Toast.LENGTH_LONG).show() }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                  modifier = Modifier.fillMaxWidth().testTag("request_custom_activity_whatsapp")
                ) {
                  Icon(Icons.Default.Chat, contentDescription = null)
                  Spacer(Modifier.width(8.dp))
                  Text("Request a Custom Activity")
                }
                OutlinedButton(
                  onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/roamingiq.in"))) }
                      .onFailure { Toast.makeText(context, "Unable to open Instagram.", Toast.LENGTH_LONG).show() }
                  },
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Icon(Icons.Default.PhotoCamera, contentDescription = null)
                  Spacer(Modifier.width(8.dp))
                  Text("Chat on Instagram")
                }
              }
            }
          }
        }

        // Activities List Stream
        items(filteredActivities, key = { it.id }) { act ->
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { selectedActivity = act }
              .testTag("activity_card_${act.id}")
          ) {
            Column {
              Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                AsyncImage(
                  model = act.imageUrl,
                  contentDescription = act.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = if (act.isExternallyVerified) StatusGreen.copy(alpha = 0.9f) else TealAccent.copy(alpha = 0.9f),
                  modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                ) {
                  Text(
                    act.availabilityType.ifBlank { "Verified" },
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
              }

              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(act.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("${act.rating}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }

                Text("${act.destination} • ${act.durationHours} hours", fontSize = 12.sp, color = TealAccent, fontWeight = FontWeight.Medium)
                Text(act.description, fontSize = 12.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column {
                    Text("Price", fontSize = 10.sp, color = TextSecondary)
                    Text("₹${act.priceInr} / person", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ElectricOrange)
                  }
                  Button(
                    onClick = { selectedActivity = act },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                  ) {
                    Text("Explore Slot", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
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
