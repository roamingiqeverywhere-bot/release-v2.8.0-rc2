package com.example.ui.screens

import androidx.activity.result.PickVisualMediaRequest

import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult

import android.widget.Toast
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
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperatorPortalScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val allBookings by RoamingRepository.bookingsFlow.collectAsState()
  val allOperators by RoamingRepository.operatorsFlow.collectAsState()
  val allStays = RoamingRepository.stays
  val settlementDto by RoamingRepository.operatorSettlementsFlow.collectAsState()
  // Never substitute a demo/default operator identity. An absent session identity
  // must resolve to no operator-owned records until the backend session is refreshed.
  val activeOpId = RoamingRepository.currentOperatorId?.trim()?.takeIf { it.isNotEmpty() }
  val currentOperatorId = activeOpId.orEmpty()
  val currentOperator = remember(currentOperatorId, allOperators) {
    allOperators.find { it.operatorId == currentOperatorId }
      ?: OperatorProfile(
        operatorId = currentOperatorId,
        businessName = "Partner Property",
        category = "Hotel",
        contactName = RoamingRepository.currentSessionUser?.displayName ?: "Partner",
        contactEmail = RoamingRepository.currentSessionUser?.email ?: "",
        status = "PENDING_REVIEW"
      )
  }

  var isLoadingOperatorData by remember { mutableStateOf(true) }
  var operatorActionBusyId by remember { mutableStateOf<String?>(null) }
  var isSyncingStay by remember { mutableStateOf(false) }

  LaunchedEffect(currentOperatorId) {
    isLoadingOperatorData = true
    RoamingRepository.fetchOperatorInventoryFromBackend()
    RoamingRepository.fetchOperatorBookingsFromBackend()
    RoamingRepository.fetchOperatorSettlementsFromBackend()
    RoamingRepository.fetchOperatorReportsFromBackend()
    isLoadingOperatorData = false
  }

  var selectedTab by remember { mutableIntStateOf(0) } // 0: Properties, 1: Bookings, 2: Earnings, 3: Profile & Onboarding, 4: Support

  // Operator-to-Admin Support State
  var operatorSupportThreads by remember { mutableStateOf<List<SupportConversation>>(emptyList()) }
  var isLoadingOperatorSupport by remember { mutableStateOf(false) }
  var operatorSupportError by remember { mutableStateOf<String?>(null) }
  var activeOperatorSupportThread by remember { mutableStateOf<SupportConversation?>(null) }
  var showNewOperatorSupportDialog by remember { mutableStateOf(false) }
  var operatorSupportSubject by remember { mutableStateOf("") }
  var operatorSupportMessage by remember { mutableStateOf("") }
  var isCreatingOperatorSupport by remember { mutableStateOf(false) }

  suspend fun refreshOperatorSupportThreads() {
    isLoadingOperatorSupport = true
    operatorSupportError = null
    RoamingRepository.fetchSupportThreadsFromBackend()
      .onSuccess { list -> operatorSupportThreads = list }
      .onFailure { err -> operatorSupportError = err.message ?: "Unable to load operator support threads." }
    isLoadingOperatorSupport = false
  }

  LaunchedEffect(selectedTab) {
    if (selectedTab == 4) {
      refreshOperatorSupportThreads()
    }
  }

  BackHandler(enabled = selectedTab != 0) {
    selectedTab = 0
  }

  // Add Property State
  var showAddPropertyModal by remember { mutableStateOf(false) }
  var propName by remember { mutableStateOf("") }
  var propCategory by remember { mutableStateOf("Hotel") }
  var propCity by remember { mutableStateOf("Goa") }
  var propAddress by remember { mutableStateOf("Calangute Beach Road, North Goa") }
  var propPrice by remember { mutableStateOf("2500") }
  var propDescription by remember { mutableStateOf("Boutique beachside resort with sea-facing rooms, pool, and tropical courtyard.") }
  var propImageUrl by remember { mutableStateOf("https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800") }
  val selectedAmenities = remember { mutableStateListOf("Wi-Fi", "Swimming Pool", "Breakfast", "Air Conditioning") }

  // Add Room State
  var showAddRoomModal by remember { mutableStateOf(false) }
  var targetPropertyForRoom by remember { mutableStateOf<StayItem?>(null) }
  var roomName by remember { mutableStateOf("") }
  var roomCategory by remember { mutableStateOf("ROOM") } // ROOM or BED
  var roomBedType by remember { mutableStateOf("King Bed") }
  var roomGuests by remember { mutableStateOf("2 Adults") }
  var roomPrice by remember { mutableStateOf("2400") }
  var roomUnits by remember { mutableStateOf("4") }

  // Manage Photos State
  var showPhotoManagerModal by remember { mutableStateOf(false) }
  var targetPropertyForPhotos by remember { mutableStateOf<StayItem?>(null) }
  var newPhotoUrlInput by remember { mutableStateOf("") }

  // Operator's properties & bookings
  val operatorStays = if (currentOperatorId.isBlank()) {
    emptyList()
  } else {
    allStays.filter { it.assignedOperatorId == currentOperatorId || it.operatorId == currentOperatorId }
  }

  val operatorBookings = remember(allBookings, currentOperatorId) {
    if (currentOperatorId.isBlank()) emptyList()
    else allBookings.filter { it.operatorId == currentOperatorId }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Operator Portal", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text(
              "${currentOperator.businessName} • Status: ${currentOperator.status}",
              fontSize = 12.sp,
              color = when (currentOperator.status) {
                "APPROVED" -> StatusGreen
                "SUSPENDED" -> StatusRed
                else -> AccentOrange
              }
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("operator_back_button")) {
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
        .background(DarkNavyBg)
        .testTag("operator_portal_list"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Operator Verification Status Banner
      item {
        val bannerBg = when (currentOperator.status) {
          "APPROVED" -> StatusGreen.copy(alpha = 0.15f)
          "SUSPENDED" -> StatusRed.copy(alpha = 0.15f)
          else -> AccentOrange.copy(alpha = 0.15f)
        }
        val bannerBorder = when (currentOperator.status) {
          "APPROVED" -> StatusGreen
          "SUSPENDED" -> StatusRed
          else -> AccentOrange
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = bannerBg,
          border = androidx.compose.foundation.BorderStroke(1.dp, bannerBorder),
          modifier = Modifier.fillMaxWidth().testTag("operator_status_banner")
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(
              when (currentOperator.status) {
                "APPROVED" -> Icons.Default.Verified
                "SUSPENDED" -> Icons.Default.Block
                else -> Icons.Default.HourglassTop
              },
              contentDescription = null,
              tint = bannerBorder,
              modifier = Modifier.size(24.dp)
            )
            Column {
              Text(
                "Account Status: ${currentOperator.status}",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = bannerBorder
              )
              Text(
                when (currentOperator.status) {
                  "APPROVED" -> "Fully verified. You can publish properties and accept booking requests."
                  "SUSPENDED" -> "Account suspended by administration. Public listings and room management are deactivated."
                  else -> "Application submitted and under review. Listings require administrator approval before appearing in public search."
                },
                fontSize = 12.sp,
                color = TextSecondary
              )
            }
          }
        }
      }

      // Performance Overview Metrics
      item {
        val commissionPct = settlementDto?.commission_rate_percent ?: currentOperator.commissionPercentage
        val commissionAmt = settlementDto?.platform_commission_inr ?: 0
        val netPayableAmt = settlementDto?.net_payable_inr ?: 0
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("My Properties", "${operatorStays.size}", modifier = Modifier.weight(1f))
            MetricCard("Bookings", "${operatorBookings.size}", modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Commission ($commissionPct%)", "₹$commissionAmt", modifier = Modifier.weight(1f))
            MetricCard("Net Payable", "₹$netPayableAmt", valueColor = PrimaryTeal, modifier = Modifier.weight(1f))
          }
        }
      }

      // Navigation Tabs
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("operator_tabs_row")) {
          val tabTitles = listOf("Properties", "Bookings", "Settlements", "Onboarding", "Support")
          items(tabTitles.indices.toList()) { idx ->
            val isSelected = selectedTab == idx
            Button(
              onClick = { selectedTab = idx },
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isSelected) PrimaryTeal else DarkNavyCard,
                contentColor = if (isSelected) DarkNavyBg else TextPrimary
              ),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.testTag("operator_tab_${tabTitles[idx]}")
            ) {
              Text(tabTitles[idx], fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
          }
        }
      }

      when (selectedTab) {
        0 -> { // TAB 0: PROPERTIES & ROOM MANAGEMENT
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                "Your Properties",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Button(
                onClick = {
                  if (currentOperator.status != "APPROVED") {
                    Toast.makeText(context, "Account must be approved to create new listings", Toast.LENGTH_LONG).show()
                  } else {
                    showAddPropertyModal = true
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                shape = RoundedCornerShape(10.dp),
                enabled = currentOperator.status == "APPROVED",
                modifier = Modifier.testTag("operator_add_property_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Property", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
              }
            }
          }

          if (operatorStays.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No properties assigned to your account yet.", color = TextSecondary)
              }
            }
          } else {
            items(operatorStays, key = { it.id }) { stay ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("operator_stay_${stay.id}")
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(stay.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                      Text("${stay.location} • ${stay.category}", fontSize = 12.sp, color = TextSecondary)
                    }

                    val pubBadgeColor = when (stay.publicationStatus) {
                      "PUBLISHED" -> StatusGreen
                      "SUSPENDED" -> StatusRed
                      else -> AccentOrange
                    }
                    Surface(
                      color = pubBadgeColor.copy(alpha = 0.15f),
                      shape = RoundedCornerShape(6.dp),
                      border = androidx.compose.foundation.BorderStroke(1.dp, pubBadgeColor)
                    ) {
                      Text(
                        stay.publicationStatus,
                        color = pubBadgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }

                  // Room Types Summary
                  Text("Configured Room Types (${stay.rooms.size}):", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                  stay.rooms.forEach { rm ->
                    Surface(
                      color = DarkNavySecondary,
                      shape = RoundedCornerShape(8.dp),
                      border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Row(
                        modifier = Modifier.padding(10.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Column {
                          Text(rm.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextPrimary)
                          Text("Units: ${rm.availableCount} • Type: ${rm.roomTypeCategory} • ₹${rm.pricePerNightInr}/nt", fontSize = 11.sp, color = TextSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          IconButton(
                            onClick = {
                              if (rm.availableCount > 0 && !isSyncingStay) {
                                val previousCount = rm.availableCount
                                rm.availableCount--
                                isSyncingStay = true
                                coroutineScope.launch {
                                  val res = RoamingRepository.upsertStayWithBackend(stay)
                                  isSyncingStay = false
                                  res.onSuccess {
                                    Toast.makeText(context, "${rm.name} units updated: ${rm.availableCount}", Toast.LENGTH_SHORT).show()
                                  }.onFailure { err ->
                                    rm.availableCount = previousCount
                                    Toast.makeText(context, err.message ?: "Failed to sync room inventory.", Toast.LENGTH_LONG).show()
                                  }
                                }
                              }
                            },
                            enabled = !isSyncingStay && rm.availableCount > 0,
                            modifier = Modifier.size(28.dp)
                          ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease units", tint = TextSecondary, modifier = Modifier.size(16.dp))
                          }
                          IconButton(
                            onClick = {
                              if (!isSyncingStay) {
                                val previousCount = rm.availableCount
                                rm.availableCount++
                                isSyncingStay = true
                                coroutineScope.launch {
                                  val res = RoamingRepository.upsertStayWithBackend(stay)
                                  isSyncingStay = false
                                  res.onSuccess {
                                    Toast.makeText(context, "${rm.name} units updated: ${rm.availableCount}", Toast.LENGTH_SHORT).show()
                                  }.onFailure { err ->
                                    rm.availableCount = previousCount
                                    Toast.makeText(context, err.message ?: "Failed to sync room inventory.", Toast.LENGTH_LONG).show()
                                  }
                                }
                              }
                            },
                            enabled = !isSyncingStay,
                            modifier = Modifier.size(28.dp)
                          ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase units", tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                          }
                        }
                      }
                    }
                  }

                  // Action Buttons Row
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                      onClick = {
                        targetPropertyForRoom = stay
                        showAddRoomModal = true
                      },
                      modifier = Modifier.weight(1f),
                      border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                      Text("+ Room", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                      onClick = {
                        targetPropertyForPhotos = stay
                        showPhotoManagerModal = true
                      },
                      modifier = Modifier.weight(1f),
                      border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                      Text("Photos (${stay.images.size})", color = TextSecondary, fontSize = 11.sp)
                    }

                    OutlinedButton(
                      onClick = {
                        targetPropertyForPhotos = stay
                        showAddPropertyModal = true
                      },
                      modifier = Modifier.weight(1f),
                      border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                      Text("Edit", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }
        }

        1 -> { // TAB 1: BOOKING MANAGEMENT
          item {
            Text("Booking Requests & Guest Check-Ins", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          }

          if (operatorBookings.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No booking requests for your properties currently.", color = TextSecondary)
              }
            }
          } else {
            items(operatorBookings, key = { it.bookingId }) { booking ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("operator_booking_${booking.id}")
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(booking.itemTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                    Surface(
                      color = when (booking.status.uppercase()) {
                        "CONFIRMED" -> StatusGreen.copy(alpha = 0.15f)
                        "CANCELLED" -> StatusRed.copy(alpha = 0.15f)
                        else -> AccentOrange.copy(alpha = 0.15f)
                      },
                      shape = RoundedCornerShape(6.dp),
                      border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        when (booking.status.uppercase()) {
                          "CONFIRMED" -> StatusGreen
                          "CANCELLED" -> StatusRed
                          else -> AccentOrange
                        }
                      )
                    ) {
                      Text(
                        booking.status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (booking.status.uppercase()) {
                          "CONFIRMED" -> StatusGreen
                          "CANCELLED" -> StatusRed
                          else -> AccentOrange
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }

                  val statusUpper = booking.status.uppercase()
                  val paymentLabel = when (statusUpper) {
                    "PAID", "CONFIRMED", "COMPLETED" -> "Paid & Verified"
                    "AWAITING_UPI_VERIFICATION" -> "Pending Verification"
                    "PAYMENT_PENDING" -> "Payment Pending"
                    "PAYMENT_FAILED", "PAYMENT_REJECTED" -> "Payment Failed"
                    "REFUND_PENDING" -> "Refund Pending"
                    "REFUNDED" -> "Refunded"
                    else -> statusUpper
                  }
                  Text("Guest: ${booking.guestName} • ${booking.datesSubtitle}", fontSize = 12.sp, color = TextSecondary)
                  Text("Booking Amount: ${booking.amount}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
                  Text(
                    "Payment: ${booking.paymentMode.ifBlank { "PAYPUR" }} • $paymentLabel",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (statusUpper in setOf("PAID", "CONFIRMED", "COMPLETED")) StatusGreen else AccentOrange
                  )

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val isBusy = operatorActionBusyId == booking.bookingId
                    if (statusUpper in setOf("REQUESTED", "PENDING_OPERATOR_CONFIRMATION", "PENDING", "PAID")) {
                      Button(
                        onClick = {
                          if (!isBusy) {
                            operatorActionBusyId = booking.bookingId
                            coroutineScope.launch {
                              val res = RoamingRepository.performOperatorBookingActionWithBackend(booking.bookingId, "ACCEPT", "Accepted by host")
                              operatorActionBusyId = null
                              res.onSuccess { nextSt ->
                                Toast.makeText(context, "Booking ${booking.id}: $nextSt", Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Action blocked by backend.", Toast.LENGTH_LONG).show()
                              }
                            }
                          }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                      ) {
                        Text(if (isBusy) "Working..." else "Accept Booking", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                      }

                      OutlinedButton(
                        onClick = {
                          if (!isBusy) {
                            operatorActionBusyId = booking.bookingId
                            coroutineScope.launch {
                              val res = RoamingRepository.performOperatorBookingActionWithBackend(booking.bookingId, "REJECT", "Host declined dates")
                              operatorActionBusyId = null
                              res.onSuccess { nextSt ->
                                Toast.makeText(context, "Booking ${booking.id}: $nextSt", Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to decline booking.", Toast.LENGTH_LONG).show()
                              }
                            }
                          }
                        },
                        enabled = !isBusy,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                      ) {
                        Text("Decline", color = StatusRed, fontSize = 12.sp)
                      }
                    } else if (statusUpper in setOf("CONFIRMED", "ACCEPTED")) {
                      Button(
                        onClick = {
                          if (!isBusy) {
                            operatorActionBusyId = booking.bookingId
                            coroutineScope.launch {
                              val res = RoamingRepository.updateBookingStatusWithBackend(booking.bookingId, "COMPLETED", "Guest checked in")
                              operatorActionBusyId = null
                              res.onSuccess {
                                Toast.makeText(context, "Guest checked in!", Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to mark checked-in.", Toast.LENGTH_LONG).show()
                              }
                            }
                          }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                      ) {
                        Text("Mark Checked-In", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        2 -> { // TAB 2: EARNINGS & SETTLEMENTS
          item {
            val commissionPct = settlementDto?.commission_rate_percent ?: currentOperator.commissionPercentage
            val grossVol = settlementDto?.total_gross_volume_inr ?: 0
            val commissionAmt = settlementDto?.platform_commission_inr ?: 0
            val netPayableAmt = settlementDto?.net_payable_inr ?: 0
            val settleStatus = settlementDto?.settlement_status ?: "PENDING"
            val nextCycle = settlementDto?.next_settlement_cycle?.ifBlank { "Weekly" } ?: "Weekly"
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Settlement Account & Commission Ledger", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Divider(color = CardBorder)
                SettlementRow("Gross Booking Volume", "₹$grossVol")
                SettlementRow("Platform Commission ($commissionPct%)", "-₹$commissionAmt", AccentOrange)
                SettlementRow("Settlement Status", "$settleStatus ($nextCycle)", TextSecondary)
                Divider(color = CardBorder)
                SettlementRow("Net Payout Ready", "₹$netPayableAmt", PrimaryTeal, isBold = true)
              }
            }
          }

          item {
            Text("Settlement History", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
          }

          items(RoamingRepository.settlements) { stl ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column {
                  Text(stl.period, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  Text("Ref: ${stl.id} • ${stl.date}", fontSize = 12.sp, color = TextSecondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text(stl.netPayable, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
                  Text(stl.status, fontSize = 12.sp, color = if (stl.status == "Paid") StatusGreen else AccentOrange, fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }

        3 -> { // TAB 3: OPERATOR ONBOARDING & BUSINESS PROFILE
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Business Profile & Verification", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text("Business Name: ${currentOperator.businessName}", fontSize = 13.sp, color = TextSecondary)
                Text("Category: ${currentOperator.category}", fontSize = 13.sp, color = TextSecondary)
                Text("Contact Lead: ${currentOperator.contactName} (${currentOperator.mobileNumber})", fontSize = 13.sp, color = TextSecondary)
                Text("Email: ${currentOperator.contactEmail}", fontSize = 13.sp, color = TextSecondary)
                Text("Address: ${currentOperator.address}, ${currentOperator.city}, ${currentOperator.pinCode}", fontSize = 13.sp, color = TextSecondary)
                Text("GSTIN: ${currentOperator.gstin}", fontSize = 13.sp, color = TextSecondary)

                Divider(color = CardBorder)

                Text("Uploaded Compliance Documents:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextPrimary)
                currentOperator.documents.forEach { doc ->
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                    Text(doc, fontSize = 12.sp, color = TextSecondary)
                  }
                }

                Divider(color = CardBorder)
                Text("Admin Review Note: ${currentOperator.adminReviewNote}", fontSize = 12.sp, color = TextMuted)
              }
            }
          }
        }

        4 -> { // TAB 4: OPERATOR-TO-ADMIN SUPPORT
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Operator Support Desk", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text("Direct channel to RoamingIQ Administration", fontSize = 11.5.sp, color = TextSecondary)
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { coroutineScope.launch { refreshOperatorSupportThreads() } },
                  modifier = Modifier.testTag("operator_support_refresh_button")
                ) {
                  Icon(Icons.Default.Refresh, contentDescription = "Refresh Support", tint = PrimaryTeal)
                }
                Button(
                  onClick = { showNewOperatorSupportDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.testTag("operator_new_support_button")
                ) {
                  Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("New Request", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
              }
            }
          }

          if (isLoadingOperatorSupport && operatorSupportThreads.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ElectricOrange)
              }
            }
          } else if (operatorSupportError != null && operatorSupportThreads.isEmpty()) {
            item {
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(operatorSupportError ?: "Unable to load support threads.", color = StatusRed, fontSize = 12.5.sp)
                  TextButton(onClick = { coroutineScope.launch { refreshOperatorSupportThreads() } }) {
                    Text("Retry", color = ElectricOrange, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          } else if (operatorSupportThreads.isEmpty()) {
            item {
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("operator_support_empty_card")
              ) {
                Column(
                  modifier = Modifier.padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(Icons.Default.SupportAgent, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(28.dp))
                  Text("No operator support requests yet", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  Text("Use New Request to contact RoamingIQ Admin regarding bookings, payouts, or listings.", fontSize = 12.sp, color = TextSecondary)
                }
              }
            }
          } else {
            items(operatorSupportThreads, key = { it.conversationId }) { thread ->
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { activeOperatorSupportThread = thread }
                  .testTag("operator_support_thread_${thread.conversationId}")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(thread.subject, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Surface(color = PrimaryTeal.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                      Text(thread.status, color = PrimaryTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                  }
                  val countLabel = maxOf(thread.messageCount, thread.messages.size)
                  val preview = thread.messages.lastOrNull { !it.isPrivateNote }?.text
                    ?: if (countLabel > 0) "$countLabel message(s) • Tap to view conversation" else "Tap to view conversation"
                  Text(preview, fontSize = 12.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  Text("Ticket Ref: ${thread.conversationId}", fontSize = 10.5.sp, color = TextMuted)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showNewOperatorSupportDialog) {
    AlertDialog(
      onDismissRequest = { if (!isCreatingOperatorSupport) showNewOperatorSupportDialog = false },
      containerColor = DarkNavyCard,
      title = { Text("Contact RoamingIQ Admin", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Open a partner support thread for ${currentOperator.businessName}:", fontSize = 12.sp, color = TextSecondary)
          OutlinedTextField(
            value = operatorSupportSubject,
            onValueChange = { operatorSupportSubject = it },
            label = { Text("Subject") },
            placeholder = { Text("e.g. Settlement clarification or listing update") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("operator_support_subject_input")
          )
          OutlinedTextField(
            value = operatorSupportMessage,
            onValueChange = { operatorSupportMessage = it },
            label = { Text("Message") },
            placeholder = { Text("Describe your request for admin review...") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("operator_support_message_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val s = operatorSupportSubject.trim()
            val m = operatorSupportMessage.trim()
            if (s.isBlank() || m.isBlank()) {
              Toast.makeText(context, "Enter both subject and message.", Toast.LENGTH_SHORT).show()
            } else if (!isCreatingOperatorSupport) {
              isCreatingOperatorSupport = true
              coroutineScope.launch {
                val res = RoamingRepository.createSupportThreadWithBackend(
                  subject = s,
                  message = m,
                  category = "OPERATOR_SUPPORT"
                )
                isCreatingOperatorSupport = false
                res.onSuccess { created ->
                  operatorSupportSubject = ""
                  operatorSupportMessage = ""
                  showNewOperatorSupportDialog = false
                  operatorSupportThreads = listOf(created) + operatorSupportThreads.filterNot { it.conversationId == created.conversationId }
                  activeOperatorSupportThread = created
                  android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(context, "Operator support ticket created (${created.conversationId})", Toast.LENGTH_SHORT).show()
                  }
                }.onFailure { err ->
                  android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(context, err.message ?: "Unable to submit operator support ticket.", Toast.LENGTH_LONG).show()
                  }
                }
              }
            }
          },
          enabled = !isCreatingOperatorSupport,
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
          modifier = Modifier.testTag("operator_support_submit_button")
        ) {
          Text(if (isCreatingOperatorSupport) "Submitting..." else "Submit", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showNewOperatorSupportDialog = false }, enabled = !isCreatingOperatorSupport) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  activeOperatorSupportThread?.let { thread ->
    SupportChatDialog(
      conversation = thread,
      actorRole = "OPERATOR",
      onDismiss = {
        activeOperatorSupportThread = null
        coroutineScope.launch { refreshOperatorSupportThreads() }
      }
    )
  }

  // ADD / EDIT PROPERTY MODAL
  if (showAddPropertyModal) {
    PropertyEditorDialog(
      editingStay = targetPropertyForPhotos,
      actorRole = "OPERATOR",
      actorOperatorId = currentOperatorId,
      onDismiss = {
        showAddPropertyModal = false
        targetPropertyForPhotos = null
      },
      onSaved = {
        showAddPropertyModal = false
        targetPropertyForPhotos = null
      }
    )
  }

  // ADD ROOM MODAL
  if (showAddRoomModal && targetPropertyForRoom != null) {
    val targetStay = targetPropertyForRoom!!
    AlertDialog(
      onDismissRequest = { showAddRoomModal = false },
      title = { Text("Add Room Type to ${targetStay.name}", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedTextField(
            value = roomName,
            onValueChange = { roomName = it },
            label = { Text("Room Type Name") },
            placeholder = { Text("e.g. Executive Sea View Suite") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = roomCategory == "ROOM",
              onClick = { roomCategory = "ROOM" },
              label = { Text("Private Room") }
            )
            FilterChip(
              selected = roomCategory == "BED",
              onClick = { roomCategory = "BED" },
              label = { Text("Dormitory Bed") }
            )
          }
          OutlinedTextField(
            value = roomBedType,
            onValueChange = { roomBedType = it },
            label = { Text("Bed Configuration") },
            placeholder = { Text("e.g. 1 King Bed or Bunk Bed") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = roomPrice,
            onValueChange = { roomPrice = it },
            label = { Text("Rate per Night (₹)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = roomUnits,
            onValueChange = { roomUnits = it },
            label = { Text("Available Units / Beds") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (roomName.isBlank() || roomPrice.toIntOrNull() == null) {
              Toast.makeText(context, "Enter valid room name and price", Toast.LENGTH_SHORT).show()
            } else if (!isSyncingStay) {
              val newRoom = RoomOption(
                id = "room_${System.currentTimeMillis()}",
                name = roomName,
                guests = roomGuests,
                bedType = roomBedType,
                pricePerNightInr = roomPrice.toInt(),
                availableCount = roomUnits.toIntOrNull() ?: 3,
                roomTypeCategory = roomCategory,
                propertyId = targetStay.id
              )
              RoamingRepository.addRoomType(targetStay.id, newRoom, "OPERATOR", currentOperatorId)
              isSyncingStay = true
              coroutineScope.launch {
                val res = RoamingRepository.upsertStayWithBackend(targetStay)
                isSyncingStay = false
                res.onSuccess {
                  Toast.makeText(context, "Room added to ${targetStay.name}!", Toast.LENGTH_SHORT).show()
                  showAddRoomModal = false
                }.onFailure { err ->
                  targetStay.rooms.removeAll { it.id == newRoom.id }
                  Toast.makeText(context, err.message ?: "Unable to persist room.", Toast.LENGTH_LONG).show()
                }
              }
            }
          },
          enabled = !isSyncingStay,
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange)
        ) {
          Text(if (isSyncingStay) "Saving..." else "Save Room", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddRoomModal = false }, enabled = !isSyncingStay) { Text("Cancel") }
      }
    )
  }

  // MANAGE PHOTOS MODAL & IMAGE SYSTEM
  var showUnsplashDiscovery by remember { mutableStateOf(false) }
  var unsplashQuery by remember { mutableStateOf("Goa hotel luxury pool") }
  var isUploading by remember { mutableStateOf(false) }
  var uploadProgress by remember { mutableFloatStateOf(0f) }
  var uploadError by remember { mutableStateOf<String?>(null) }
  val multiplePhotoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia()
  ) { uris: List<Uri> ->
    if (uris.isNotEmpty() && targetPropertyForPhotos != null) {
      val target = targetPropertyForPhotos!!
      isUploading = true
      uploadProgress = 0.1f
      uploadError = null
      coroutineScope.launch {
        try {
          val uploadedUrls = mutableListOf<String>()
          var firstFailure: String? = null
          for ((index, uri) in uris.withIndex()) {
            uploadProgress = 0.1f + ((index + 1).toFloat() / uris.size.toFloat() * 0.8f)
            val bytes = withContext(Dispatchers.IO) {
              context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes == null || bytes.isEmpty()) {
              if (firstFailure == null) firstFailure = "Unable to read selected image bytes"
              continue
            }
            val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
            val result = RoamingRepository.uploadMediaViaBackend(
              fileName = "prop_${target.id}_${System.currentTimeMillis()}_$index.jpg",
              bytes = bytes,
              mimeType = mimeType,
              folder = "stays",
              listingId = target.id
            )
            val uploaded = result.getOrNull()
            if (result.isSuccess && uploaded != null && uploaded.startsWith("https://")) {
              uploadedUrls.add(uploaded)
            } else if (firstFailure == null) {
              firstFailure = result.exceptionOrNull()?.message ?: "Cloudinary upload rejected"
            }
          }
          if (uploadedUrls.isNotEmpty()) {
            RoamingRepository.addPropertyPhotos(target.id, uploadedUrls, "OPERATOR", currentOperatorId)
            val syncRes = RoamingRepository.upsertStayWithBackend(target)
            if (syncRes.isSuccess) {
              Toast.makeText(context, "${uploadedUrls.size} listing photo(s) uploaded (Pending Admin Approval).", Toast.LENGTH_SHORT).show()
            } else {
              Toast.makeText(context, "Uploaded to CDN, property sync failed: ${syncRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
            }
          }
          if (firstFailure != null) {
            uploadError = firstFailure
            Toast.makeText(context, "Upload failed: $firstFailure", Toast.LENGTH_LONG).show()
          }
        } catch (e: Exception) {
          uploadError = e.message ?: "Cloudinary upload failed"
          Toast.makeText(context, "Upload failed: $uploadError", Toast.LENGTH_LONG).show()
        } finally {
          isUploading = false
          uploadProgress = 0f
        }
      }
    }
  }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri: Uri? ->
    if (uri != null && targetPropertyForPhotos != null) {
      val target = targetPropertyForPhotos!!
      isUploading = true
      uploadProgress = 0.1f
      uploadError = null
      coroutineScope.launch {
        try {
          uploadProgress = 0.4f
          val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
          }
          if (bytes == null || bytes.isEmpty()) {
            uploadError = "Unable to read selected image bytes."
            Toast.makeText(context, uploadError, Toast.LENGTH_LONG).show()
          } else {
            val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
            val result = RoamingRepository.uploadMediaViaBackend(
              fileName = "prop_${target.id}_${System.currentTimeMillis()}.jpg",
              bytes = bytes,
              mimeType = mimeType,
              folder = "properties"
            )
            uploadProgress = 0.9f
            val downloadUrl = result.getOrNull()
            if (result.isSuccess && downloadUrl != null && downloadUrl.startsWith("https://")) {
              RoamingRepository.addPropertyPhotos(target.id, listOf(downloadUrl), "OPERATOR", currentOperatorId)
              val syncRes = RoamingRepository.upsertStayWithBackend(target)
              if (syncRes.isSuccess) {
                Toast.makeText(context, "Image uploaded & saved to property!", Toast.LENGTH_LONG).show()
              } else {
                Toast.makeText(context, "Uploaded to CDN, property sync failed: ${syncRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
              }
            } else {
              val errMsg = result.exceptionOrNull()?.message ?: "Cloudinary upload failed"
              uploadError = errMsg
              Toast.makeText(context, "Upload failed: $errMsg", Toast.LENGTH_LONG).show()
            }
          }
        } catch (e: Exception) {
          val errMsg = e.message ?: "Cloudinary upload failed"
          uploadError = errMsg
          Toast.makeText(context, "Upload failed: $errMsg", Toast.LENGTH_LONG).show()
        } finally {
          isUploading = false
          uploadProgress = 0f
        }
      }
    }
  }

  if (showPhotoManagerModal && targetPropertyForPhotos != null) {
    val targetStay = targetPropertyForPhotos!!
    AlertDialog(
      onDismissRequest = { showPhotoManagerModal = false },
      title = { Text("Manage Photographs (${targetStay.images.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 450.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Existing Photos (tap star for cover, trash to remove):", fontSize = 12.sp, color = TextSecondary)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(targetStay.images) { photoUrl ->
              Box(modifier = Modifier.size(75.dp).clip(RoundedCornerShape(8.dp))) {
                AsyncImage(model = photoUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (targetStay.imageUrl == photoUrl) {
                  Surface(
                    color = PrimaryTeal,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.align(Alignment.BottomStart).padding(2.dp)
                  ) {
                    Text("Cover", fontSize = 8.sp, color = DarkNavyBg, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 2.dp))
                  }
                } else {
                  IconButton(
                    onClick = {
                      RoamingRepository.setCoverPhoto(targetStay.id, photoUrl, "OPERATOR", currentOperatorId)
                      coroutineScope.launch {
                        RoamingRepository.upsertStayWithBackend(targetStay)
                          .onSuccess { Toast.makeText(context, "Cover photo updated!", Toast.LENGTH_SHORT).show() }
                          .onFailure { Toast.makeText(context, it.message ?: "Unable to sync cover photo.", Toast.LENGTH_LONG).show() }
                      }
                    },
                    modifier = Modifier.size(24.dp).align(Alignment.BottomStart)
                  ) {
                    Icon(Icons.Default.Star, contentDescription = "Set Cover", tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                  }
                }
                IconButton(
                  onClick = {
                    RoamingRepository.deletePropertyPhoto(targetStay.id, photoUrl, "OPERATOR", currentOperatorId)
                    coroutineScope.launch {
                      RoamingRepository.upsertStayWithBackend(targetStay)
                        .onSuccess { Toast.makeText(context, "Photo removed", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Unable to sync photo deletion.", Toast.LENGTH_LONG).show() }
                    }
                  },
                  modifier = Modifier.size(24.dp).align(Alignment.TopEnd)
                ) {
                  Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StatusRed, modifier = Modifier.size(16.dp))
                }
              }
            }
          }
          
          if (isUploading) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth(), color = PrimaryTeal)
              Text("Uploading to Cloudinary CDN (${(uploadProgress * 100).toInt()}%)...", fontSize = 11.sp, color = PrimaryTeal)
            }
          }
          if (uploadError != null) {
            Text("Error: ${uploadError}", fontSize = 11.sp, color = StatusRed)
          }

          Divider(color = CardBorder)
          Text("Add Photographs:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
          
          Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { multiplePhotoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Select Multiple", color = DarkNavyBg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
              }
              Button(
                onClick = { showUnsplashDiscovery = true },
                colors = ButtonDefaults.buttonColors(containerColor = DarkNavySecondary),
                border = BorderStroke(1.dp, PrimaryTeal),
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Find Free Photos", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
              }
            }
          }

          Divider(color = CardBorder)
          Text("Add by Direct Image URL:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
          OutlinedTextField(
            value = newPhotoUrlInput,
            onValueChange = { newPhotoUrlInput = it },
            placeholder = { Text("https://images.unsplash.com/...", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Button(
            onClick = {
              if (newPhotoUrlInput.isNotBlank()) {
                RoamingRepository.addPropertyPhotos(targetStay.id, listOf(newPhotoUrlInput.trim()), "OPERATOR", currentOperatorId)
                newPhotoUrlInput = ""
                coroutineScope.launch {
                  RoamingRepository.upsertStayWithBackend(targetStay)
                    .onSuccess { Toast.makeText(context, "Photo added & persisted!", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, it.message ?: "Unable to persist gallery update.", Toast.LENGTH_LONG).show() }
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = DarkNavySecondary),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Add URL to Gallery", color = PrimaryTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showPhotoManagerModal = false }) { Text("Done", fontWeight = FontWeight.Bold) }
      }
    )
  }

  // UNSPLASH FREE DISCOVERY DIALOG
  if (showUnsplashDiscovery && targetPropertyForPhotos != null) {
    val targetStay = targetPropertyForPhotos!!
    val curatedFreePhotos = listOf(
      "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800",
      "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?w=800",
      "https://images.unsplash.com/photo-1590490360182-c33d57733427?w=800",
      "https://images.unsplash.com/photo-1520250497591-112f2f40a3f4?w=800",
      "https://images.unsplash.com/photo-1544620347-c4fd4a3d5957?w=800",
      "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800"
    )
    AlertDialog(
      onDismissRequest = { showUnsplashDiscovery = false },
      title = { Text("Discover Free Unsplash Photos", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedTextField(
            value = unsplashQuery,
            onValueChange = { unsplashQuery = it },
            label = { Text("Search Destination / Facility") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Text("Curated Professional Photographs (Tap to add):", fontSize = 12.sp, color = TextSecondary)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(curatedFreePhotos) { photoUrl ->
              Box(
                modifier = Modifier
                  .size(90.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable {
                    RoamingRepository.addPropertyPhotos(targetStay.id, listOf(photoUrl), "OPERATOR", currentOperatorId)
                    coroutineScope.launch {
                      RoamingRepository.upsertStayWithBackend(targetStay)
                        .onSuccess { Toast.makeText(context, "Unsplash photo added & saved!", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Unable to sync photo.", Toast.LENGTH_LONG).show() }
                    }
                    showUnsplashDiscovery = false
                  }
              ) {
                AsyncImage(model = photoUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Surface(
                  color = Color.Black.copy(alpha = 0.6f),
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.align(Alignment.BottomCenter).padding(2.dp)
                ) {
                  Text("Add +", fontSize = 9.sp, color = PrimaryTeal, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                }
              }
            }
          }
          Text("Note: Free professional photographs sourced in compliance with Unsplash API guidelines.", fontSize = 11.sp, color = TextMuted)
        }
      },
      confirmButton = {
        TextButton(onClick = { showUnsplashDiscovery = false }) { Text("Close") }
      }
    )
  }
}
