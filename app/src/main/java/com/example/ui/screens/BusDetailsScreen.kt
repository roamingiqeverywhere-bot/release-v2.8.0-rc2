package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BookingRecord
import com.example.data.BusItem
import com.example.data.RoamingRepository
import com.example.data.SeatItem
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusDetailsScreen(
  bus: BusItem,
  onBack: () -> Unit,
  onBookingConfirmed: () -> Unit
) {
  val context = LocalContext.current
  val bookingCoroutineScope = rememberCoroutineScope()
  val isSeaterBus = bus.busType.contains("Seater", ignoreCase = true)

  // Fetch persisted seat layout for this bus
  val layoutSeats by remember(bus.id, bus.templateId, RoamingRepository.seatHolds.size) {
    mutableStateOf(RoamingRepository.getSeatLayoutForBus(bus.id))
  }

  // Active user selections
  var selectedSeatIds by remember { mutableStateOf(listOf<String>()) }
  var selectedDeckTab by remember { mutableIntStateOf(0) } // 0 = Lower Deck, 1 = Upper Deck

  var passengerName by remember { mutableStateOf("Akash Wanve") }
  var passengerAge by remember { mutableStateOf("26") }
  var passengerGender by remember { mutableStateOf("Male") }
  var passengerPhone by remember { mutableStateOf("+91 9876543210") }
  var passengerEmail by remember { mutableStateOf("akash@roamingiq.in") }

  var boardingPoint by remember { mutableStateOf(bus.boardingPoints.firstOrNull() ?: "Swargate, Pune (9:00 PM)") }
  var droppingPoint by remember { mutableStateOf(bus.droppingPoints.firstOrNull() ?: "Mapusa, Goa (6:30 AM)") }

  var couponCode by remember { mutableStateOf("") }
  var appliedDiscount by remember { mutableIntStateOf(0) }
  var couponMessage by remember { mutableStateOf<String?>(null) }

  var showReviewModal by remember { mutableStateOf(false) }
  var pendingDirectUpiBooking by remember { mutableStateOf<BookingRecord?>(null) }

  // Initial seat selection default if none selected
  LaunchedEffect(layoutSeats) {
    if (selectedSeatIds.isEmpty()) {
      val defaultAvail = layoutSeats.firstOrNull { it.status == "AVAILABLE" }?.seatId
      if (defaultAvail != null) {
        selectedSeatIds = listOf(defaultAvail)
      }
    }
  }

  val selectedSeatsList = remember(selectedSeatIds, layoutSeats) {
    layoutSeats.filter { selectedSeatIds.contains(it.seatId) }
  }

  val subtotalPrice = selectedSeatsList.sumOf { it.fareInr }
  val finalPayablePrice = maxOf(0, subtotalPrice - appliedDiscount)

  fun toggleSeatSelection(seat: SeatItem) {
    if (seat.status == "OCCUPIED" || seat.status == "BLOCKED") {
      Toast.makeText(context, "Seat ${seat.label} is unavailable", Toast.LENGTH_SHORT).show()
      return
    }

    if (selectedSeatIds.contains(seat.seatId)) {
      if (selectedSeatIds.size > 1) {
        selectedSeatIds = selectedSeatIds - seat.seatId
      } else {
        Toast.makeText(context, "At least one seat must be selected", Toast.LENGTH_SHORT).show()
      }
    } else {
      if (selectedSeatIds.size >= 6) {
        Toast.makeText(context, "Maximum 6 seats allowed per booking", Toast.LENGTH_SHORT).show()
        return
      }

      // Execute atomic seat hold
      val (holdSuccess, holdMessage) = RoamingRepository.holdBusSeat(
        busId = bus.id,
        seatId = seat.seatId,
        userId = "user_akash",
        holdDurationMinutes = 10
      )

      if (holdSuccess) {
        selectedSeatIds = selectedSeatIds + seat.seatId
      } else {
        Toast.makeText(context, holdMessage, Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun applyCoupon() {
    val res = RoamingRepository.validateCoupon(couponCode, subtotalPrice)
    if (res.isValid) {
      appliedDiscount = res.discountAmount
      couponMessage = res.message
    } else {
      appliedDiscount = 0
      couponMessage = res.message
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(bus.operator, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text("${bus.origin} → ${bus.destination} • ${bus.duration}", fontSize = 12.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("bus_details_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    },
    bottomBar = {
      Surface(
        color = DarkNavyCard,
        tonalElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              "Selected (${selectedSeatIds.size}): ${selectedSeatIds.joinToString(", ")}",
              fontSize = 12.sp,
              color = TextSecondary
            )
            Text(
              "Total: ₹$finalPayablePrice",
              fontSize = 18.sp,
              fontWeight = FontWeight.Bold,
              color = ElectricOrange
            )
          }

          Button(
            onClick = {
              if (selectedSeatIds.isEmpty()) {
                Toast.makeText(context, "Please select at least one seat.", Toast.LENGTH_SHORT).show()
              } else if (passengerName.isBlank() || passengerPhone.isBlank()) {
                Toast.makeText(context, "Please enter passenger name and mobile number.", Toast.LENGTH_SHORT).show()
              } else {
                showReviewModal = true
              }
            },
            modifier = Modifier
              .height(48.dp)
              .testTag("confirm_bus_booking_button"),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text("Review & Pay", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Trip Summary Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(bus.operator, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
              Badge(containerColor = DarkNavySecondary) {
                Text(bus.type, fontSize = 12.sp, color = PrimaryTeal, modifier = Modifier.padding(4.dp))
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(bus.departureTime, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(bus.origin, fontSize = 12.sp, color = TextSecondary)
              }
              Text(bus.duration, fontSize = 12.sp, color = TextMuted)
              Column(horizontalAlignment = Alignment.End) {
                Text(bus.arrivalTime, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(bus.destination, fontSize = 12.sp, color = TextSecondary)
              }
            }
            HorizontalDivider(color = CardBorder)
            Text("Amenities: ${bus.amenities.joinToString(" • ")}", fontSize = 12.sp, color = TextSecondary)
            Text(
              "Capacity: ${bus.typicalCapacity} • Indicative: ${bus.indicativeFareText}",
              fontSize = 11.sp,
              color = PrimaryTeal
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Seat Selection Map Card (44 Sleeper / 45 Seater)
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
              if (isSeaterBus) "Select Pushback Seats (45 Capacity)" else "Select Sleeper Berths (44 Capacity)",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              color = TextPrimary
            )

            // Horizontal Non-Wrapping Seat Status Legend
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              HorizontalLegendItem("Available", Color(0xFF1E293B), PrimaryTeal)
              HorizontalLegendItem("Selected", PrimaryTeal, PrimaryTeal)
              HorizontalLegendItem("Booked", Color(0xFF4B5563), Color(0xFF4B5563))
              HorizontalLegendItem("Held", Color(0xFFF59E0B), Color(0xFFF59E0B))
              HorizontalLegendItem("Blocked", Color(0xFF991B1B), Color(0xFF991B1B))
            }

            HorizontalDivider(color = CardBorder)

            if (!isSeaterBus) {
              // Deck Selector Tabs for Sleeper Bus
              TabRow(
                selectedTabIndex = selectedDeckTab,
                containerColor = DarkNavySecondary,
                contentColor = PrimaryTeal,
                modifier = Modifier.fillMaxWidth()
              ) {
                Tab(
                  selected = selectedDeckTab == 0,
                  onClick = { selectedDeckTab = 0 },
                  text = { Text("Lower Deck (22 Berths)", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                )
                Tab(
                  selected = selectedDeckTab == 1,
                  onClick = { selectedDeckTab = 1 },
                  text = { Text("Upper Deck (22 Berths)", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                )
              }

              val currentDeckName = if (selectedDeckTab == 0) "LOWER" else "UPPER"
              val deckSeats = layoutSeats.filter { it.deck == currentDeckName }

              SleeperDeckView(
                deckName = if (selectedDeckTab == 0) "Lower Deck (Single: L1-L8, Double: L1A-L7B)" else "Upper Deck (Single: U1-U8, Double: U1A-U7B)",
                deckSeats = deckSeats,
                selectedSeatIds = selectedSeatIds,
                onSeatClick = { toggleSeatSelection(it) }
              )
            } else {
              // Seater 45 Layout View
              SeaterLayoutView(
                seats = layoutSeats,
                selectedSeatIds = selectedSeatIds,
                onSeatClick = { toggleSeatSelection(it) }
              )
            }
          }
        }
      }

      // Boarding & Dropping Points Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Boarding & Dropping Points", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)

            Text("Boarding / Pickup Point", fontSize = 12.sp, color = TextSecondary)
            bus.boardingPoints.forEach { bp ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { boardingPoint = bp }
                  .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                RadioButton(selected = boardingPoint == bp, onClick = { boardingPoint = bp })
                Text(bp, fontSize = 13.sp, color = TextPrimary)
              }
            }

            HorizontalDivider(color = CardBorder)

            Text("Dropping Point", fontSize = 12.sp, color = TextSecondary)
            bus.droppingPoints.forEach { dp ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { droppingPoint = dp }
                  .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                RadioButton(selected = droppingPoint == dp, onClick = { droppingPoint = dp })
                Text(dp, fontSize = 13.sp, color = TextPrimary)
              }
            }
          }
        }
      }

      // Passenger Contact Details Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Passenger Contact Details", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)

            OutlinedTextField(
              value = passengerName,
              onValueChange = { passengerName = it },
              label = { Text("Primary Passenger Name") },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("passenger_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              OutlinedTextField(
                value = passengerAge,
                onValueChange = { passengerAge = it },
                label = { Text("Age") },
                modifier = Modifier
                  .weight(1f)
                  .testTag("passenger_age_input")
              )
              OutlinedTextField(
                value = passengerGender,
                onValueChange = { passengerGender = it },
                label = { Text("Gender") },
                modifier = Modifier.weight(1f)
              )
            }

            OutlinedTextField(
              value = passengerPhone,
              onValueChange = { passengerPhone = it },
              label = { Text("Mobile Number (SMS Updates)") },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("passenger_phone_input")
            )

            OutlinedTextField(
              value = passengerEmail,
              onValueChange = { passengerEmail = it },
              label = { Text("Email Address (Ticket Copy)") },
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      }

      // Promotional Coupon Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Promotional Coupon", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = couponCode,
                onValueChange = { couponCode = it.uppercase() },
                label = { Text("Enter Coupon (e.g. ROAMING500, EXPLORE10)") },
                modifier = Modifier
                  .weight(1f)
                  .testTag("coupon_input"),
                singleLine = true
              )
              Button(
                onClick = { applyCoupon() },
                colors = ButtonDefaults.buttonColors(containerColor = DarkNavySecondary),
                modifier = Modifier
                  .height(56.dp)
                  .testTag("apply_coupon_button")
              ) {
                Text("Apply", color = PrimaryTeal, fontWeight = FontWeight.Bold)
              }
            }

            couponMessage?.let { msg ->
              Text(
                msg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (appliedDiscount > 0) Color(0xFF10B981) else Color(0xFFEF4444)
              )
            }
          }
        }
      }
    }
  }

  // Booking Review Modal Dialog
  if (showReviewModal) {
    AlertDialog(
      onDismissRequest = { showReviewModal = false },
      title = { Text("Review & Confirm Bus Booking", fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Route: ${bus.origin} → ${bus.destination}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
          Text("Operator: ${bus.operator} (${bus.type})", fontSize = 13.sp, color = TextSecondary)
          Text("Seat(s): ${selectedSeatIds.joinToString(", ")} • Passenger: $passengerName ($passengerAge yrs)", fontSize = 13.sp, color = TextSecondary)
          Text("Boarding: $boardingPoint", fontSize = 12.sp, color = TextSecondary)
          Text("Dropping: $droppingPoint", fontSize = 12.sp, color = TextSecondary)
          HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 4.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Subtotal (${selectedSeatIds.size} seat/s):", fontSize = 13.sp, color = TextSecondary)
            Text("₹$subtotalPrice", fontSize = 13.sp, color = TextPrimary)
          }
          if (appliedDiscount > 0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Coupon Discount:", fontSize = 13.sp, color = Color(0xFF10B981))
              Text("-₹$appliedDiscount", fontSize = 13.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total Payable:", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("₹$finalPayablePrice", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
          }
          Surface(
            color = PrimaryTeal.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.padding(top = 4.dp)
          ) {
            Text(
              if (bus.isLiveConnected) {
                "Payment: Google Pay (Direct UPI) — Confirmed after server verification"
              } else {
                "Mode: Assisted Operator Confirmation (No upfront instant charge)"
              },
              modifier = Modifier.padding(8.dp),
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = PrimaryTeal
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val bookingId = "RIQ-BUS-${(100000..999999).random()}"
            val currentUid = RoamingRepository.currentSessionUser?.userId ?: "user_akash"
            val seatList = selectedSeatIds.toList()
            if (bus.isLiveConnected) {
              bookingCoroutineScope.launch {
                val res = RoamingRepository.createBookingWithBackend(
                  itemId = bus.id,
                  itemTitle = "${bus.origin} → ${bus.destination} (Bus)",
                  category = "BUS",
                  operatorId = bus.operatorId,
                  travelDate = "28 Nov",
                  quantity = seatList.size.coerceAtLeast(1),
                  subItemId = seatList.joinToString(","),
                  guestName = passengerName,
                  guestPhone = passengerPhone,
                  amountInr = finalPayablePrice,
                  paymentMode = "GOOGLE_PAY_DIRECT_UPI",
                  datesSubtitleOverride = "28 Nov • Seat(s) ${seatList.joinToString(", ")} • ${bus.operator}"
                )
                res.onSuccess { backendRec ->
                  showReviewModal = false
                  if (backendRec.status == "SIMULATED") {
                    Toast.makeText(context, "Demo Mode: Simulated bus booking ${backendRec.bookingId}.", Toast.LENGTH_LONG).show()
                    onBookingConfirmed()
                  } else {
                    pendingDirectUpiBooking = backendRec
                  }
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Unable to initiate bus booking.", Toast.LENGTH_LONG).show()
                }
              }
            } else {
              var allSeatsReserved = true
              seatList.forEach { seatId ->
                val seatObj = layoutSeats.find { it.seatId == seatId }
                val seatFare = seatObj?.fareInr ?: bus.fareInr
                val localRec = BookingRecord(
                  bookingId = if (seatList.size == 1) bookingId else "$bookingId-$seatId",
                  userId = currentUid,
                  itemTitle = "${bus.origin} → ${bus.destination} (Bus)",
                  category = "BUS",
                  datesSubtitle = "28 Nov • Seat $seatId • ${bus.operator}",
                  status = "PENDING_OPERATOR_CONFIRMATION",
                  amountPaidInr = seatFare,
                  guestName = passengerName,
                  operatorId = bus.operatorId,
                  itemId = bus.id,
                  subItemId = seatId,
                  quantity = 1,
                  paymentMode = "ASSISTED_OPERATOR_CONFIRMATION"
                )
                if (!RoamingRepository.bookBusSeat(bus.id, seatId, localRec)) {
                  allSeatsReserved = false
                }
              }
              if (!allSeatsReserved) {
                Toast.makeText(context, "One or more seats were booked by another passenger. Please pick available seats.", Toast.LENGTH_LONG).show()
              } else {
                bookingCoroutineScope.launch {
                  val res = RoamingRepository.createBookingWithBackend(
                    itemId = bus.id,
                    itemTitle = "${bus.origin} → ${bus.destination} (Bus)",
                    category = "BUS",
                    operatorId = bus.operatorId,
                    travelDate = "28 Nov",
                    quantity = seatList.size.coerceAtLeast(1),
                    subItemId = seatList.joinToString(","),
                    guestName = passengerName,
                    guestPhone = passengerPhone,
                    amountInr = finalPayablePrice,
                    paymentMode = "ASSISTED_OPERATOR_CONFIRMATION",
                    datesSubtitleOverride = "28 Nov • Seat(s) ${seatList.joinToString(", ")} • ${bus.operator}"
                  )
                  res.onSuccess { rec ->
                    Toast.makeText(
                      context,
                      "Assisted Booking Request Submitted! Ref: ${rec.referenceNumber}. Operator will confirm seat availability and final fare.",
                      Toast.LENGTH_LONG
                    ).show()
                    showReviewModal = false
                    onBookingConfirmed()
                  }.onFailure { err ->
                    seatList.forEach { seatId ->
                      val bId = if (seatList.size == 1) bookingId else "$bookingId-$seatId"
                      RoamingRepository.cancelBooking(bId)
                    }
                    Toast.makeText(context, err.message ?: "Unable to submit booking request.", Toast.LENGTH_LONG).show()
                  }
                }
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
          modifier = Modifier.testTag("pay_now_button")
        ) {
          Text(
            if (bus.isLiveConnected) "Pay ₹$finalPayablePrice with Google Pay" else "Submit Booking Request (₹$finalPayablePrice Indicative)",
            color = Color.White,
            fontWeight = FontWeight.Bold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showReviewModal = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  pendingDirectUpiBooking?.let { pendingBooking ->
    DirectUpiPaymentDialog(
      booking = pendingBooking,
      onPaymentSubmitted = { txn ->
        selectedSeatIds.forEach { seatId ->
          RoamingRepository.holdBusSeat(bus.id, seatId, pendingBooking.userId)
        }
        pendingDirectUpiBooking = null
        Toast.makeText(context, "Google Pay payment ${txn.verificationStatus}: ${txn.transactionId}", Toast.LENGTH_LONG).show()
        onBookingConfirmed()
      },
      onDismiss = { pendingDirectUpiBooking = null }
    )
  }
}

@Composable
fun HorizontalLegendItem(label: String, fillColor: Color, borderColor: Color) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(horizontal = 4.dp)
  ) {
    Box(
      modifier = Modifier
        .size(10.dp)
        .background(fillColor, RoundedCornerShape(2.dp))
        .border(1.dp, borderColor, RoundedCornerShape(2.dp))
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      label,
      fontSize = 10.sp,
      color = TextSecondary,
      fontWeight = FontWeight.SemiBold,
      softWrap = false,
      maxLines = 1
    )
  }
}

@Composable
fun SleeperDeckView(
  deckName: String,
  deckSeats: List<SeatItem>,
  selectedSeatIds: List<String>,
  onSeatClick: (SeatItem) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(deckName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Default.DirectionsBus, contentDescription = "Front", tint = TextMuted, modifier = Modifier.size(16.dp))
        Text("FRONT / DRIVER", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextMuted)
      }
    }

    // Single Side (8 rows) & Double Side (7 rows) Arrangement
    val singleSeats = deckSeats.filter { it.section == "SINGLE" }.sortedBy { it.positionRow }
    val doubleSeats = deckSeats.filter { it.section == "DOUBLE" }.sortedBy { it.positionRow }

    val totalRows = 8

    for (row in 1..totalRows) {
      val singleBerth = singleSeats.find { it.positionRow == row }
      val doubleBerthA = doubleSeats.find { it.positionRow == row && it.positionCol == 2 }
      val doubleBerthB = doubleSeats.find { it.positionRow == row && it.positionCol == 3 }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Single Berth Column (Left Side)
        if (singleBerth != null) {
          SleeperBerthCard(
            seat = singleBerth,
            isSelected = selectedSeatIds.contains(singleBerth.seatId),
            onClick = { onSeatClick(singleBerth) },
            widthDp = 58.dp
          )
        } else {
          Spacer(modifier = Modifier.width(58.dp))
        }

        // Central Aisle
        Box(
          modifier = Modifier
            .weight(1f)
            .height(60.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            "AISLE R$row",
            fontSize = 9.sp,
            color = Color(0xFF475569),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
          )
        }

        // Double Berth Column (Right Side)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (doubleBerthA != null) {
            SleeperBerthCard(
              seat = doubleBerthA,
              isSelected = selectedSeatIds.contains(doubleBerthA.seatId),
              onClick = { onSeatClick(doubleBerthA) },
              widthDp = 52.dp
            )
          }
          if (doubleBerthB != null) {
            SleeperBerthCard(
              seat = doubleBerthB,
              isSelected = selectedSeatIds.contains(doubleBerthB.seatId),
              onClick = { onSeatClick(doubleBerthB) },
              widthDp = 52.dp
            )
          }
        }
      }
    }
  }
}

@Composable
fun SleeperBerthCard(
  seat: SeatItem,
  isSelected: Boolean,
  onClick: () -> Unit,
  widthDp: androidx.compose.ui.unit.Dp
) {
  val (bgColor, borderColor, textColor) = when (seat.status) {
    "OCCUPIED" -> Triple(Color(0xFF374151), Color(0xFF4B5563), Color(0xFF9CA3AF))
    "BLOCKED" -> Triple(Color(0xFF7F1D1D), Color(0xFF991B1B), Color(0xFFFCA5A5))
    "HELD" -> Triple(Color(0xFF78350F), Color(0xFFF59E0B), Color(0xFFFDE68A))
    else -> if (isSelected) {
      Triple(PrimaryTeal, PrimaryTeal, DarkNavyBg)
    } else {
      Triple(Color(0xFF1E293B), CardBorder, Color.White)
    }
  }

  Box(
    modifier = Modifier
      .width(widthDp)
      .height(64.dp)
      .background(bgColor, RoundedCornerShape(8.dp))
      .border(1.dp, if (isSelected) PrimaryTeal else borderColor, RoundedCornerShape(8.dp))
      .clickable(enabled = (seat.status == "AVAILABLE" || isSelected)) { onClick() }
      .testTag("seat_${seat.seatId}")
      .semantics { contentDescription = "Berth ${seat.label}, Status ${seat.status}, Price ${seat.fareInr}" },
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxSize()
        .padding(4.dp)
    ) {
      // Pillow indicator bar at head of berth
      Box(
        modifier = Modifier
          .fillMaxWidth(0.8f)
          .height(5.dp)
          .background(if (isSelected) DarkNavyBg.copy(alpha = 0.4f) else Color(0xFF475569), RoundedCornerShape(2.dp))
      )

      Text(
        seat.label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = textColor
      )

      Text(
        "₹${seat.fareInr}",
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        color = textColor.copy(alpha = 0.9f)
      )
    }
  }
}

@Composable
fun SeaterLayoutView(
  seats: List<SeatItem>,
  selectedSeatIds: List<String>,
  onSeatClick: (SeatItem) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text("2x2 Pushback Seater (45 Seats)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Default.DirectionsBus, contentDescription = "Front", tint = TextMuted, modifier = Modifier.size(16.dp))
        Text("DRIVER FRONT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextMuted)
      }
    }

    // Rows 1 to 10 (2 Left, Aisle, 2 Right)
    for (row in 1..10) {
      val rowSeats = seats.filter { it.positionRow == row }
      val seatLeftW = rowSeats.find { it.positionCol == 1 }
      val seatLeftA = rowSeats.find { it.positionCol == 2 }
      val seatRightA = rowSeats.find { it.positionCol == 3 }
      val seatRightW = rowSeats.find { it.positionCol == 4 }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Left Side Pair
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          seatLeftW?.let {
            SeaterSeatCard(it, selectedSeatIds.contains(it.seatId)) { onSeatClick(it) }
          }
          seatLeftA?.let {
            SeaterSeatCard(it, selectedSeatIds.contains(it.seatId)) { onSeatClick(it) }
          }
        }

        // Aisle Spacer
        Text("R$row", fontSize = 9.sp, color = TextMuted, fontWeight = FontWeight.Bold)

        // Right Side Pair
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          seatRightA?.let {
            SeaterSeatCard(it, selectedSeatIds.contains(it.seatId)) { onSeatClick(it) }
          }
          seatRightW?.let {
            SeaterSeatCard(it, selectedSeatIds.contains(it.seatId)) { onSeatClick(it) }
          }
        }
      }
    }

    HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 4.dp))

    // Rear Row 11 (5 Seats across back)
    Text("Rear Row (5 Seats)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
    val rearSeats = seats.filter { it.positionRow == 11 }.sortedBy { it.positionCol }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly
    ) {
      rearSeats.forEach { seat ->
        SeaterSeatCard(seat, selectedSeatIds.contains(seat.seatId)) { onSeatClick(seat) }
      }
    }
  }
}

@Composable
fun SeaterSeatCard(
  seat: SeatItem,
  isSelected: Boolean,
  onClick: () -> Unit
) {
  val (bgColor, borderColor, textColor) = when (seat.status) {
    "OCCUPIED" -> Triple(Color(0xFF374151), Color(0xFF4B5563), Color(0xFF9CA3AF))
    "BLOCKED" -> Triple(Color(0xFF7F1D1D), Color(0xFF991B1B), Color(0xFFFCA5A5))
    "HELD" -> Triple(Color(0xFF78350F), Color(0xFFF59E0B), Color(0xFFFDE68A))
    else -> if (isSelected) {
      Triple(PrimaryTeal, PrimaryTeal, DarkNavyBg)
    } else {
      Triple(Color(0xFF1E293B), CardBorder, Color.White)
    }
  }

  Box(
    modifier = Modifier
      .size(46.dp)
      .background(bgColor, RoundedCornerShape(8.dp))
      .border(1.dp, if (isSelected) PrimaryTeal else borderColor, RoundedCornerShape(8.dp))
      .clickable(enabled = (seat.status == "AVAILABLE" || isSelected)) { onClick() }
      .testTag("seat_${seat.seatId}")
      .semantics { contentDescription = "Seat ${seat.label}, Status ${seat.status}, Price ${seat.fareInr}" },
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        seat.label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = textColor
      )
      Text(
        "₹${seat.fareInr}",
        fontSize = 8.sp,
        color = textColor.copy(alpha = 0.85f)
      )
    }
  }
}
