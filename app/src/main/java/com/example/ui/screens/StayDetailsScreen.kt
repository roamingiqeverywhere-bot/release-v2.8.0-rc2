package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.BookingRecord
import com.example.data.RoamingRepository
import com.example.data.RoomOption
import com.example.data.StayItem
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StayDetailsScreen(
  stay: StayItem,
  onBack: () -> Unit,
  onBookingConfirmed: () -> Unit
) {
  val context = LocalContext.current
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf("Rooms", "About", "Amenities", "Policies")

  var selectedRoom by remember { mutableStateOf(stay.rooms.firstOrNull()) }
  var checkInDate by remember { mutableStateOf("28 Nov") }
  var nights by remember { mutableIntStateOf(2) }
  val checkOutDate by remember(nights) {
    derivedStateOf {
      when (nights) {
        1 -> "29 Nov"
        2 -> "30 Nov"
        3 -> "01 Dec"
        4 -> "02 Dec"
        5 -> "03 Dec"
        else -> "${28 + nights} Nov"
      }
    }
  }
  var guestsCount by remember { mutableIntStateOf(2) }
  var roomsQuantity by remember { mutableIntStateOf(1) }
  var selectedMealPlan by remember { mutableStateOf("Room Only") }
  var selectedImageIndex by remember { mutableIntStateOf(0) }
  var isFullscreenImageOpen by remember { mutableStateOf(false) }

  // 5-Step Checkout State
  var showCheckoutModal by remember { mutableStateOf(false) }
  var checkoutStep by remember { mutableIntStateOf(1) }
  var leadGuestName by remember { mutableStateOf("Akash Wanve") }
  var guestEmail by remember { mutableStateOf("akash@roamingiq.in") }
  var guestPhone by remember { mutableStateOf("+91 9876543210") }
  var specialRequests by remember { mutableStateOf("Quiet room, upper floor preferred") }
  var gstNumber by remember { mutableStateOf("") }
  var couponCode by remember { mutableStateOf("") }
  var discountAmount by remember { mutableIntStateOf(0) }
  var couponMessage by remember { mutableStateOf("") }
  var selectedPaymentMode by remember { mutableStateOf("Google Pay") }
  var confirmedBookingRecord by remember { mutableStateOf<BookingRecord?>(null) }
  var isProcessingBooking by remember { mutableStateOf(false) }

  val basePricePerNight = selectedRoom?.pricePerNightInr ?: stay.pricePerNightInr
  val mealAddition = if (selectedMealPlan == "Breakfast Included") 500 else 0
  val nightlyRate = basePricePerNight + mealAddition
  val subtotal = nightlyRate * nights * roomsQuantity
  val taxesAndFees = (subtotal * 0.12).toInt()
  val totalPayable = (subtotal + taxesAndFees - discountAmount).coerceAtLeast(0)

  BackHandler(enabled = showCheckoutModal || isFullscreenImageOpen) {
    if (isFullscreenImageOpen) isFullscreenImageOpen = false else showCheckoutModal = false
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(stay.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${stay.location} • ${stay.category}", fontSize = 12.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("stay_details_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        actions = {
          IconButton(onClick = {
            Toast.makeText(context, "Saved to favorites", Toast.LENGTH_SHORT).show()
          }) {
            Icon(Icons.Default.BookmarkBorder, contentDescription = "Save", tint = PrimaryTeal)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    },
    bottomBar = {
      Surface(
        color = DarkNavyCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text("$nights Nights • $roomsQuantity Room(s)", fontSize = 12.sp, color = TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                "₹$subtotal",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = ElectricOrange
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("+ ₹$taxesAndFees tax", fontSize = 11.sp, color = TextMuted)
            }
          }

          Button(
            onClick = {
              val available = selectedRoom?.availableCount ?: 1
              if (roomsQuantity > available) {
                Toast.makeText(context, "Only $available room(s) available for these dates!", Toast.LENGTH_SHORT).show()
              } else {
                checkoutStep = 1
                showCheckoutModal = true
              }
            },
            modifier = Modifier
              .height(48.dp)
              .testTag("stay_book_now_button"),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text("Book Now", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Hero Gallery Image (16:9 Landscape)
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clickable { isFullscreenImageOpen = true }
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
              model = stay.images.getOrElse(selectedImageIndex) { stay.imageUrl },
              contentDescription = stay.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )

            // Category badge on top left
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

            // Rating pill on bottom right
            Surface(
              color = Color(0xDD071426),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = AccentGold, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${stay.rating} (${stay.reviewsCount} reviews)", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // Thumbnail Strip (Tap to switch hero, tap hero to full screen)
      if (stay.images.isNotEmpty()) {
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(stay.images.indices.toList()) { idx ->
              val isSelected = selectedImageIndex == idx
              Box(
                modifier = Modifier
                  .size(68.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .border(2.dp, if (isSelected) PrimaryTeal else CardBorder, RoundedCornerShape(8.dp))
                  .clickable { selectedImageIndex = idx }
              ) {
                AsyncImage(
                  model = stay.images[idx],
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              }
            }
          }
        }
      }

      // Dates & Stay Duration Selector
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text("Trip Dates & Duration", fontSize = 11.sp, color = TextMuted)
              Text("$checkInDate – $checkOutDate ($nights Nights)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { if (nights > 1) nights-- },
                modifier = Modifier.size(32.dp)
              ) {
                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease nights", tint = PrimaryTeal, modifier = Modifier.size(20.dp))
              }
              Text("$nights N", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
              IconButton(
                onClick = { if (nights < 14) nights++ },
                modifier = Modifier.size(32.dp)
              ) {
                Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase nights", tint = PrimaryTeal, modifier = Modifier.size(20.dp))
              }
            }
          }
        }
      }

      // EXACT 4 TABS: Rooms, About, Amenities, Policies
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = DarkNavyCard,
          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
          ) {
            tabs.forEachIndexed { index, tabTitle ->
              val isSelected = selectedTab == index
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) PrimaryTeal else Color.Transparent,
                modifier = Modifier
                  .weight(1f)
                  .clickable { selectedTab = index }
                  .testTag("stay_tab_$tabTitle")
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.padding(vertical = 10.dp)
                ) {
                  Text(
                    tabTitle,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) DarkNavyBg else TextSecondary
                  )
                }
              }
            }
          }
        }
      }

      // Tab Content
      when (selectedTab) {
        0 -> { // TAB 1: ROOMS
          item {
            Text(
              "Available Room Types",
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = TextPrimary
            )
          }

          items(stay.rooms, key = { it.id }) { room ->
            val isSelected = selectedRoom?.id == room.id
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) PrimaryTeal else CardBorder
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clickable { selectedRoom = room }
                .testTag("room_card_${room.id}")
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(room.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                  Text(
                    "₹${room.pricePerNightInr} / night",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = PrimaryTeal
                  )
                }

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(Icons.Default.People, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                  Text(room.guests, fontSize = 12.sp, color = TextSecondary)
                  Text("•", color = TextSecondary)
                  Icon(Icons.Default.KingBed, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                  Text(room.bedType, fontSize = 12.sp, color = TextSecondary)
                }

                // Room amenities chips
                Row(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  room.amenities.take(3).forEach { am ->
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = DarkNavySecondary,
                      border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
                    ) {
                      Text(am, fontSize = 11.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                  }
                }

                // Meal Plan Toggle
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                      selected = selectedMealPlan == "Room Only",
                      onClick = { selectedMealPlan = "Room Only" },
                      label = { Text("Room Only", fontSize = 11.sp) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryTeal,
                        selectedLabelColor = DarkNavyBg,
                        containerColor = DarkNavySecondary,
                        labelColor = TextSecondary
                      )
                    )
                    FilterChip(
                      selected = selectedMealPlan == "Breakfast Included",
                      onClick = { selectedMealPlan = "Breakfast Included" },
                      label = { Text("Breakfast (+₹500)", fontSize = 11.sp) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryTeal,
                        selectedLabelColor = DarkNavyBg,
                        containerColor = DarkNavySecondary,
                        labelColor = TextSecondary
                      )
                    )
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    if (room.availableCount <= 3) "Only ${room.availableCount} left!" else "Available: ${room.availableCount}",
                    fontSize = 12.sp,
                    color = if (room.availableCount <= 3) AccentOrange else StatusGreen,
                    fontWeight = FontWeight.SemiBold
                  )

                  if (isSelected) {
                    Button(
                      onClick = { /* already selected */ },
                      colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier
                        .height(36.dp)
                        .testTag("select_room_${room.id}")
                    ) {
                      Text("✓ Selected", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                  } else {
                    OutlinedButton(
                      onClick = { selectedRoom = room },
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryTeal),
                      border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier
                        .height(36.dp)
                        .testTag("select_room_${room.id}")
                    ) {
                      Text("Select Room", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                  }
                }
              }
            }
          }
        }

        1 -> { // TAB 2: ABOUT
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("About Property", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(stay.description, fontSize = 13.sp, color = TextSecondary, lineHeight = 20.sp)

                Divider(color = CardBorder)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Column {
                    Text("Check-In", fontSize = 12.sp, color = TextMuted)
                    Text("2:00 PM", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  }
                  Column {
                    Text("Check-Out", fontSize = 12.sp, color = TextMuted)
                    Text("11:00 AM", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  }
                  Column {
                    Text("Property Category", fontSize = 12.sp, color = TextMuted)
                    Text(stay.category, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                  }
                }

                Divider(color = CardBorder)

                Text("Host & Operator", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
                Text("Managed by ${stay.operatorId} • Verified Partner on RoamingIQ", fontSize = 13.sp, color = TextSecondary)
                Text("Status: ${stay.sourceStatus}", fontSize = 12.sp, color = PrimaryTeal)
              }
            }
          }
        }

        2 -> { // TAB 3: AMENITIES
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Property Amenities", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)

                val amenityIcons = mapOf(
                  "Wi-Fi" to Icons.Default.Wifi,
                  "Swimming Pool" to Icons.Default.Pool,
                  "Breakfast" to Icons.Default.Restaurant,
                  "Air Conditioning" to Icons.Default.AcUnit,
                  "Beach Access" to Icons.Default.BeachAccess,
                  "Parking" to Icons.Default.LocalParking,
                  "Bar / Lounge" to Icons.Default.LocalBar,
                  "Spa" to Icons.Default.Spa,
                  "Gym" to Icons.Default.FitnessCenter,
                  "24/7 Security" to Icons.Default.Security
                )

                stay.amenities.forEach { am ->
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    val icon = amenityIcons[am] ?: Icons.Default.CheckCircle
                    Icon(icon, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(20.dp))
                    Text(am, fontSize = 14.sp, color = TextPrimary)
                  }
                }
              }
            }
          }
        }

        3 -> { // TAB 4: POLICIES
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rules & Policies", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                    Text("Government-issued photo ID required at check-in (Aadhaar, Passport, Driving License).", fontSize = 13.sp, color = TextSecondary)
                  }

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.ChildCare, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                    Text("Children up to 5 years stay free using existing bedding.", fontSize = 13.sp, color = TextSecondary)
                  }

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.SmokeFree, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                    Text("Non-smoking rooms. Dedicated smoking zones available on premises.", fontSize = 13.sp, color = TextSecondary)
                  }
                }

                Divider(color = CardBorder)

                Text("Cancellation Terms", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = DarkNavySecondary,
                  border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Column(modifier = Modifier.padding(12.dp)) {
                    Text(stay.policies, fontSize = 12.sp, color = TextPrimary, lineHeight = 18.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("• Free cancellation up to 48 hours prior to check-in.", fontSize = 11.sp, color = StatusGreen)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Fullscreen Photo Viewer Dialog
  if (isFullscreenImageOpen) {
    Dialog(
      onDismissRequest = { isFullscreenImageOpen = false },
      properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black)
      ) {
        AsyncImage(
          model = stay.images.getOrElse(selectedImageIndex) { stay.imageUrl },
          contentDescription = stay.name,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize()
        )

        IconButton(
          onClick = { isFullscreenImageOpen = false },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(16.dp)
        ) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(28.dp))
        }

        // Bottom thumbnail selector
        LazyRow(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(stay.images.indices.toList()) { idx ->
            Box(
              modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(2.dp, if (selectedImageIndex == idx) PrimaryTeal else Color.Gray, RoundedCornerShape(6.dp))
                .clickable { selectedImageIndex = idx }
            ) {
              AsyncImage(model = stay.images[idx], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
          }
        }
      }
    }
  }

  // 5-STEP CHECKOUT BOTTOM SHEET MODAL
  if (showCheckoutModal) {
    ModalBottomSheet(
      onDismissRequest = {
        if (!isProcessingBooking) showCheckoutModal = false
      },
      containerColor = DarkNavyCard
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp)
          .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        // Step progress header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              when (checkoutStep) {
                1 -> "Step 1 of 5: Room Confirmation"
                2 -> "Step 2 of 5: Price & Coupon"
                3 -> "Step 3 of 5: Guest Details"
                4 -> "Step 4 of 5: Payment Method"
                else -> "Step 5 of 5: Booking Confirmed"
              },
              fontSize = 12.sp,
              color = PrimaryTeal,
              fontWeight = FontWeight.Bold
            )
            Text(
              when (checkoutStep) {
                1 -> "Confirm Selection"
                2 -> "Review Fare Breakdown"
                3 -> "Lead Guest Info"
                4 -> "Secure Payment"
                else -> "Booking Reference"
              },
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = TextPrimary
            )
          }

          if (checkoutStep < 5) {
            IconButton(onClick = { showCheckoutModal = false }) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
            }
          }
        }

        LinearProgressIndicator(
          progress = { checkoutStep / 5f },
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp)),
          color = PrimaryTeal,
          trackColor = DarkNavySecondary
        )

        when (checkoutStep) {
          1 -> { // STEP 1: ROOM SELECTION REVIEW
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stay.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text("Selected: ${selectedRoom?.name ?: "Standard Room"}", fontSize = 14.sp, color = PrimaryTeal)
                Text("Dates: $checkInDate to $checkOutDate ($nights Nights)", fontSize = 13.sp, color = TextSecondary)
                Text("Guests: $guestsCount Adults • $roomsQuantity Room(s)", fontSize = 13.sp, color = TextSecondary)
                Text("Meal Plan: $selectedMealPlan", fontSize = 13.sp, color = TextSecondary)
              }
            }

            Button(
              onClick = { checkoutStep = 2 },
              colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("checkout_step1_next"),
              shape = RoundedCornerShape(12.dp)
            ) {
              Text("Continue to Review Fare", color = DarkNavyBg, fontWeight = FontWeight.Bold)
            }
          }

          2 -> { // STEP 2: FARE BREAKDOWN & COUPON
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Base Room Rate (x$nights nights)", fontSize = 13.sp, color = TextSecondary)
                  Text("₹${basePricePerNight * nights * roomsQuantity}", fontSize = 13.sp, color = TextPrimary)
                }
                if (mealAddition > 0) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Breakfast Meals (x$nights nights)", fontSize = 13.sp, color = TextSecondary)
                    Text("₹${mealAddition * nights * roomsQuantity}", fontSize = 13.sp, color = TextPrimary)
                  }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Taxes & GST (12%)", fontSize = 13.sp, color = TextSecondary)
                  Text("₹$taxesAndFees", fontSize = 13.sp, color = TextPrimary)
                }
                if (discountAmount > 0) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Coupon Discount", fontSize = 13.sp, color = StatusGreen)
                    Text("-₹$discountAmount", fontSize = 13.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
                  }
                }
                Divider(color = CardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Total Payable", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                  Text("₹$totalPayable", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PrimaryTeal)
                }
              }
            }

            // Coupon Code Field
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedTextField(
                value = couponCode,
                onValueChange = { couponCode = it.uppercase() },
                placeholder = { Text("Code: ROAMING500", fontSize = 13.sp, color = TextMuted) },
                singleLine = true,
                modifier = Modifier
                  .weight(1f)
                  .testTag("coupon_input"),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = DarkNavySecondary,
                  unfocusedContainerColor = DarkNavySecondary,
                  focusedBorderColor = PrimaryTeal,
                  unfocusedBorderColor = CardBorder,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary
                )
              )
              Button(
                onClick = {
                  val res = RoamingRepository.validateCoupon(couponCode, subtotal)
                  discountAmount = res.discountAmount
                  couponMessage = res.message
                },
                colors = ButtonDefaults.buttonColors(containerColor = DarkNavySecondary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("apply_coupon_button")
              ) {
                Text("Apply", color = PrimaryTeal, fontWeight = FontWeight.Bold)
              }
            }
            if (couponMessage.isNotEmpty()) {
              Text(
                couponMessage,
                fontSize = 12.sp,
                color = if (discountAmount > 0) StatusGreen else StatusRed
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { checkoutStep = 1 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
              ) { Text("Back") }
              Button(
                onClick = { checkoutStep = 3 },
                modifier = Modifier
                  .weight(2f)
                  .testTag("checkout_step2_next"),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
              ) { Text("Enter Guest Details", color = DarkNavyBg, fontWeight = FontWeight.Bold) }
            }
          }

          3 -> { // STEP 3: GUEST DETAILS
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              OutlinedTextField(
                value = leadGuestName,
                onValueChange = { leadGuestName = it },
                label = { Text("Lead Guest Name") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("guest_name_input"),
                shape = RoundedCornerShape(10.dp)
              )
              OutlinedTextField(
                value = guestEmail,
                onValueChange = { guestEmail = it },
                label = { Text("Email Address (for voucher)") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("guest_email_input"),
                shape = RoundedCornerShape(10.dp)
              )
              OutlinedTextField(
                value = guestPhone,
                onValueChange = { guestPhone = it },
                label = { Text("Phone Number") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("guest_phone_input"),
                shape = RoundedCornerShape(10.dp)
              )
              OutlinedTextField(
                value = specialRequests,
                onValueChange = { specialRequests = it },
                label = { Text("Special Requests (Optional)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
              )
              OutlinedTextField(
                value = gstNumber,
                onValueChange = { gstNumber = it },
                label = { Text("GSTIN for Business Invoice (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { checkoutStep = 2 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
              ) { Text("Back") }
              Button(
                onClick = {
                  if (leadGuestName.isBlank() || guestPhone.isBlank()) {
                    Toast.makeText(context, "Please fill in lead guest name and phone", Toast.LENGTH_SHORT).show()
                  } else {
                    checkoutStep = 4
                  }
                },
                modifier = Modifier
                  .weight(2f)
                  .testTag("checkout_step3_next"),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
              ) { Text("Proceed to Payment", color = DarkNavyBg, fontWeight = FontWeight.Bold) }
            }
          }

          4 -> { // STEP 4: GOOGLE PAY DIRECT UPI CHECKOUT
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = DarkNavySecondary,
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                Column {
                  Text("GOOGLE PAY DIRECT UPI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
                  Text("Pay directly with Google Pay (roamingiq@ptyes). Confirmed once server verification settles.", fontSize = 11.sp, color = TextSecondary)
                }
              }
            }

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = DarkNavySecondary,
              border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
              modifier = Modifier
                .fillMaxWidth()
                .clickable { selectedPaymentMode = "Google Pay" }
                .testTag("checkout_google_pay_option")
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Google Pay", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  Text("Pay directly via Google Pay (UPI • INR)", fontSize = 12.sp, color = TextSecondary)
                }
                RadioButton(
                  selected = true,
                  onClick = { selectedPaymentMode = "Google Pay" },
                  colors = RadioButtonDefaults.colors(selectedColor = PrimaryTeal)
                )
              }
            }

            val bookingCoroutineScope = rememberCoroutineScope()
            var showDirectUpiModal by remember { mutableStateOf(false) }
            var pendingBookingForUpi by remember { mutableStateOf<BookingRecord?>(null) }

            if (showDirectUpiModal && pendingBookingForUpi != null) {
              DirectUpiPaymentDialog(
                booking = pendingBookingForUpi!!,
                onPaymentSubmitted = { txn ->
                  showDirectUpiModal = false
                  confirmedBookingRecord = pendingBookingForUpi
                  checkoutStep = 5
                  Toast.makeText(context, "Google Pay Payment ${txn.verificationStatus}: ${txn.transactionId}", Toast.LENGTH_LONG).show()
                },
                onDismiss = { showDirectUpiModal = false }
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { checkoutStep = 3 },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
              ) { Text("Back") }
              Button(
                onClick = {
                  val roomObj = selectedRoom
                  if (roomObj != null && roomObj.availableCount < roomsQuantity) {
                    Toast.makeText(context, "Inventory error: Room no longer available!", Toast.LENGTH_LONG).show()
                    return@Button
                  }

                  isProcessingBooking = true
                  bookingCoroutineScope.launch {
                    val res = RoamingRepository.createBookingWithBackend(
                      itemId = stay.id,
                      itemTitle = "${stay.name} (${selectedRoom?.name ?: "Room"})",
                      category = "STAY",
                      operatorId = stay.operatorId,
                      travelDate = checkInDate,
                      quantity = roomsQuantity,
                      subItemId = selectedRoom?.id ?: "r1",
                      guestName = leadGuestName,
                      amountInr = totalPayable,
                      paymentMode = "GOOGLE_PAY_DIRECT_UPI",
                      datesSubtitleOverride = "$checkInDate - $checkOutDate ($nights Nights)"
                    )
                    isProcessingBooking = false
                    res.onSuccess { backendRecord ->
                      if (backendRecord.status != "SIMULATED") {
                        pendingBookingForUpi = backendRecord
                        showDirectUpiModal = true
                      } else {
                        confirmedBookingRecord = backendRecord
                        checkoutStep = 5
                      }
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Booking submission failed.", Toast.LENGTH_LONG).show()
                    }
                  }
                },
                modifier = Modifier
                  .weight(2f)
                  .heightIn(min = 48.dp)
                  .testTag("confirm_pay_button"),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                enabled = !isProcessingBooking
              ) {
                if (isProcessingBooking) {
                  CircularProgressIndicator(modifier = Modifier.size(20.dp), color = DarkNavyBg)
                } else {
                  Text(
                    "Pay ₹$totalPayable with Google Pay",
                    color = DarkNavyBg,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }

          5 -> { // STEP 5: SUBMISSION / VERIFICATION STATUS
            val isConfirmed = confirmedBookingRecord?.status == "CONFIRMED" || confirmedBookingRecord?.status == "PAID"
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(
                if (isConfirmed) Icons.Default.CheckCircle else Icons.Default.HourglassTop,
                contentDescription = null,
                tint = if (isConfirmed) StatusGreen else AccentOrange,
                modifier = Modifier.size(60.dp)
              )
              Text(
                when (confirmedBookingRecord?.status) {
                  "CONFIRMED", "PAID" -> "Booking Confirmed!"
                  "AWAITING_UPI_VERIFICATION", "PAYMENT_PENDING" -> "Google Pay Payment Pending Verification"
                  else -> "Booking Request Submitted!"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = TextPrimary
              )

              val refId = confirmedBookingRecord?.id ?: "RIQ-HTL-774921"
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = DarkNavySecondary,
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
              ) {
                Text(
                  "Booking Reference: $refId",
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  color = PrimaryTeal,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
              }

              Text(
                if (isConfirmed) {
                  "Your Google Pay payment is verified and your stay voucher is unlocked in My Trips."
                } else {
                  "Your Google Pay transfer is pending verification. Once verified on our server, your booking confirmation and voucher will unlock in My Trips."
                },
                fontSize = 12.sp,
                color = TextSecondary,
                lineHeight = 18.sp
              )

              Button(
                onClick = {
                  showCheckoutModal = false
                  onBookingConfirmed()
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("view_in_my_trips_button"),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                shape = RoundedCornerShape(12.dp)
              ) {
                Text("View in My Trips", color = DarkNavyBg, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    }
  }
}
