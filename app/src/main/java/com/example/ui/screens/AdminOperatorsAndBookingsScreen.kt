package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import com.example.util.CsvExportHelper
import kotlinx.coroutines.launch

/**
 * Administrative Overview Screen: Lists Active System Operators and Recent Booking Logs.
 * Accessible ONLY via a gated admin login session. Features refined Material3 Cards,
 * visual separators, crisp typography, gradient stat banner, and audit CSV export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminOperatorsAndBookingsScreen(
  onBack: () -> Unit,
  onNavigateToAdminLogin: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentRole = RoamingRepository.currentSessionRole.uppercase()
  val isAdmin = currentRole == "ADMIN" || currentRole == "SUPERADMIN"

  var selectedTab by remember { mutableIntStateOf(0) } // 0: Operators, 1: Booking Logs
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  val operators by RoamingRepository.operatorsFlow.collectAsState()
  val bookings by RoamingRepository.bookingsFlow.collectAsState()

  var operatorSearchQuery by remember { mutableStateOf("") }
  var bookingSearchQuery by remember { mutableStateOf("") }

  val filteredOperators = remember(operators, operatorSearchQuery) {
    if (operatorSearchQuery.isBlank()) operators
    else operators.filter {
      it.businessName.contains(operatorSearchQuery, ignoreCase = true) ||
      it.contactName.contains(operatorSearchQuery, ignoreCase = true) ||
      it.category.contains(operatorSearchQuery, ignoreCase = true)
    }
  }

  val filteredBookings = remember(bookings, bookingSearchQuery) {
    if (bookingSearchQuery.isBlank()) bookings
    else bookings.filter {
      it.bookingId.contains(bookingSearchQuery, ignoreCase = true) ||
      it.itemTitle.contains(bookingSearchQuery, ignoreCase = true) ||
      it.guestName.contains(bookingSearchQuery, ignoreCase = true)
    }
  }

  fun loadAdminData() {
    if (!isAdmin) return
    scope.launch {
      isLoading = true
      errorMessage = null
      val opRes = RoamingRepository.fetchAdminOperatorsFromBackend()
      val bookRes = RoamingRepository.fetchAdminBookingsFromBackend()
      if (opRes.isFailure && bookRes.isFailure) {
        errorMessage = opRes.exceptionOrNull()?.message ?: "Unable to fetch admin overview data."
        FirestoreRepository.logAdminAction("REFRESH_OVERVIEW_FAILED", errorMessage ?: "Unknown error")
      } else {
        FirestoreRepository.logAdminAction("REFRESH_OVERVIEW", "Fetched ${operators.size} operators and ${bookings.size} bookings")
      }
      isLoading = false
    }
  }

  LaunchedEffect(isAdmin) {
    if (isAdmin) {
      loadAdminData()
    }
  }

  LaunchedEffect(selectedTab) {
    if (isAdmin) {
      val tabName = if (selectedTab == 0) "Operators" else "Booking Logs"
      FirestoreRepository.logAdminAction("SWITCH_TAB", "Viewed tab: $tabName")
    }
  }

  Scaffold(
    modifier = Modifier.testTag("admin_operators_bookings_screen"),
    topBar = {
      AppHeader(
        title = "Admin System Overview",
        subtitle = "Active Operators & Recent Booking Logs",
        onBack = onBack,
        backTestTag = "admin_overview_back",
        actions = {
          IconButton(
            onClick = { loadAdminData() },
            modifier = Modifier.testTag("admin_overview_refresh")
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = RoamingOrange)
          }
        }
      )
    }
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
    ) {
      if (!isAdmin) {
        // Gated Access Denied Screen
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Box(
            modifier = Modifier
              .size(80.dp)
              .clip(CircleShape)
              .background(StatusRed.copy(alpha = 0.15f))
              .border(2.dp, StatusRed.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.Lock, contentDescription = "Locked", tint = StatusRed, modifier = Modifier.size(38.dp))
          }
          Spacer(modifier = Modifier.height(18.dp))
          Text("Admin Authentication Required", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            "This administrative overview screen is restricted to authorized platform administrators. Please sign in with an admin account.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
          )
          Spacer(modifier = Modifier.height(24.dp))
          Button(
            onClick = onNavigateToAdminLogin,
            colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            modifier = Modifier.testTag("admin_gate_login_button")
          ) {
            Icon(Icons.Default.Security, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign In as Admin", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          // Premium Gradient Summary Banner
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = BorderStroke(1.dp, VerifiedTeal.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .background(
                  Brush.linearGradient(
                    colors = listOf(
                      DarkNavyCard,
                      Color(0xFF0F2E35),
                      DarkNavySecondary
                    )
                  )
                )
                .padding(18.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text("Total Operators", fontSize = 11.sp, color = TextSecondary)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text("${operators.size}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = VerifiedTeal)
                }
                VerticalDivider(modifier = Modifier.height(32.dp), color = CardBorder)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text("Total Bookings", fontSize = 11.sp, color = TextSecondary)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text("${bookings.size}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = RoamingOrange)
                }
                VerticalDivider(modifier = Modifier.height(32.dp), color = CardBorder)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text("System Health", fontSize = 11.sp, color = TextSecondary)
                  Spacer(modifier = Modifier.height(4.dp))
                  Surface(shape = RoundedCornerShape(6.dp), color = StatusGreen.copy(alpha = 0.2f)) {
                    Text("SECURE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusGreen, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                  }
                }
              }
            }
          }

          // Tab Row: Operators vs Booking Logs
          TabRow(
            selectedTabIndex = selectedTab,
            containerColor = DarkNavyCard,
            contentColor = RoamingOrange
          ) {
            Tab(
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              text = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text(
                    "Operators (${operators.size})",
                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                    color = if (selectedTab == 0) RoamingOrange else TextSecondary,
                    fontSize = 12.sp
                  )
                }
              },
              modifier = Modifier.testTag("tab_operators").defaultMinSize(minHeight = 48.dp)
            )
            Tab(
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              text = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text(
                    "Booking Logs (${bookings.size})",
                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                    color = if (selectedTab == 1) RoamingOrange else TextSecondary,
                    fontSize = 12.sp
                  )
                }
              },
              modifier = Modifier.testTag("tab_booking_logs").defaultMinSize(minHeight = 48.dp)
            )
          }

          if (isLoading && operators.isEmpty() && bookings.isEmpty()) {
            LoadingSkeleton(cardCount = 3, cardHeight = 120.dp)
          } else if (errorMessage != null && operators.isEmpty() && bookings.isEmpty()) {
            ErrorState(
              title = "Unable to load admin overview",
              message = errorMessage ?: "Please check server connection.",
              onRetry = { loadAdminData() }
            )
          } else {
            when (selectedTab) {
              0 -> {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  OutlinedTextField(
                    value = operatorSearchQuery,
                    onValueChange = { operatorSearchQuery = it },
                    placeholder = { Text("Search operators by name or category...", color = TextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = RoamingOrange) },
                    trailingIcon = {
                      if (operatorSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { operatorSearchQuery = "" }) {
                          Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = TextMuted)
                        }
                      }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedContainerColor = DarkNavyCard,
                      unfocusedContainerColor = DarkNavyCard,
                      disabledContainerColor = DarkNavyCard,
                      focusedBorderColor = RoamingOrange,
                      unfocusedBorderColor = CardBorder,
                      focusedTextColor = TextPrimary,
                      unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("operator_search_bar")
                  )

                  if (operators.isEmpty()) {
                    EmptyState(
                      icon = Icons.Default.Storefront,
                      title = "No Active Operators",
                      message = "There are currently no partner operators registered in the platform database."
                    )
                  } else if (filteredOperators.isEmpty()) {
                    EmptyState(
                      icon = Icons.Default.Search,
                      title = "No Matching Operators",
                      message = "No operators match '$operatorSearchQuery'."
                    )
                  } else {
                    LazyColumn(
                      modifier = Modifier.weight(1f).fillMaxWidth().testTag("operators_list"),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                      contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                      items(filteredOperators, key = { it.operatorId }) { op ->
                        Card(
                          shape = RoundedCornerShape(16.dp),
                          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                          border = BorderStroke(1.dp, CardBorder),
                          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.SpaceBetween,
                              verticalAlignment = Alignment.CenterVertically
                            ) {
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                  modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(VerifiedTeal.copy(alpha = 0.2f)),
                                  contentAlignment = Alignment.Center
                                ) {
                                  Icon(Icons.Default.Storefront, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(22.dp))
                                }
                                Column {
                                  Text(op.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                                  Spacer(modifier = Modifier.height(2.dp))
                                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = RoamingOrange.copy(alpha = 0.15f)) {
                                      Text(op.category, fontSize = 10.sp, color = RoamingOrange, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    Text("• Lead: ${op.contactName}", fontSize = 11.5.sp, color = TextSecondary)
                                  }
                                }
                              }
                              Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (op.status.uppercase() == "APPROVED") StatusGreen.copy(alpha = 0.16f) else StatusRed.copy(alpha = 0.16f)
                              ) {
                                Text(
                                  op.status,
                                  fontSize = 11.sp,
                                  fontWeight = FontWeight.Bold,
                                  color = if (op.status.uppercase() == "APPROVED") StatusGreen else StatusRed,
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                              }
                            }

                            HorizontalDivider(color = CardBorder, thickness = 0.8.dp)

                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.SpaceBetween,
                              verticalAlignment = Alignment.CenterVertically
                            ) {
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Email, contentDescription = null, tint = TextMuted, modifier = Modifier.size(14.dp))
                                Text(op.contactEmail, fontSize = 12.sp, color = TextSecondary)
                              }
                              Surface(shape = RoundedCornerShape(6.dp), color = VerifiedTeal.copy(alpha = 0.15f)) {
                                Text(
                                  "Commission: ${op.commissionPercentage}%",
                                  fontSize = 11.5.sp,
                                  color = VerifiedTeal,
                                  fontWeight = FontWeight.Bold,
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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

              1 -> {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  OutlinedTextField(
                    value = bookingSearchQuery,
                    onValueChange = { bookingSearchQuery = it },
                    placeholder = { Text("Search bookings by ID, title, guest...", color = TextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = VerifiedTeal) },
                    trailingIcon = {
                      if (bookingSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { bookingSearchQuery = "" }) {
                          Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = TextMuted)
                        }
                      }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedContainerColor = DarkNavyCard,
                      unfocusedContainerColor = DarkNavyCard,
                      disabledContainerColor = DarkNavyCard,
                      focusedBorderColor = VerifiedTeal,
                      unfocusedBorderColor = CardBorder,
                      focusedTextColor = TextPrimary,
                      unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("booking_search_bar")
                  )

                  // Material3 CSV Export Button gated to only be enabled when booking data is loaded & non-empty
                  Button(
                    onClick = {
                      if (bookings.isNotEmpty()) {
                        CsvExportHelper.exportBookingsCsv(context, bookings)
                        Toast.makeText(context, "Exported booking logs to CSV successfully", Toast.LENGTH_SHORT).show()
                        scope.launch {
                          FirestoreRepository.logAdminAction("EXPORT_BOOKINGS_CSV", "Exported ${bookings.size} booking records to CSV for platform auditing")
                        }
                      }
                    },
                    enabled = bookings.isNotEmpty() && !isLoading,
                    colors = ButtonDefaults.buttonColors(
                      containerColor = VerifiedTeal,
                      disabledContainerColor = VerifiedTeal.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("export_booking_logs_csv_button")
                  ) {
                    Icon(
                      Icons.Default.Download,
                      contentDescription = null,
                      tint = if (bookings.isNotEmpty() && !isLoading) DarkNavyBg else TextSecondary,
                      modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      if (bookings.isNotEmpty()) "Export Booking Logs (${filteredBookings.size}/${bookings.size}) as CSV" else "No Booking Data Loaded for Export",
                      color = if (bookings.isNotEmpty() && !isLoading) DarkNavyBg else TextSecondary,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.5.sp
                    )
                  }

                  if (bookings.isEmpty()) {
                    EmptyState(
                      icon = Icons.Default.ReceiptLong,
                      title = "No Booking Logs Recorded",
                      message = "Recent customer bookings and transaction logs will appear here."
                    )
                  } else if (filteredBookings.isEmpty()) {
                    EmptyState(
                      icon = Icons.Default.Search,
                      title = "No Matching Bookings",
                      message = "No bookings match '$bookingSearchQuery'."
                    )
                  } else {
                    LazyColumn(
                      modifier = Modifier.weight(1f).fillMaxWidth().testTag("booking_logs_list"),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                      contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                      items(filteredBookings, key = { it.bookingId }) { booking ->
                        Card(
                          shape = RoundedCornerShape(16.dp),
                          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                          border = BorderStroke(1.dp, CardBorder),
                          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.SpaceBetween,
                              verticalAlignment = Alignment.CenterVertically
                            ) {
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                  modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(RoamingOrange.copy(alpha = 0.2f)),
                                  contentAlignment = Alignment.Center
                                ) {
                                  Icon(Icons.Default.Bookmark, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                  Text(booking.itemTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                                  Spacer(modifier = Modifier.height(2.dp))
                                  Text("Booking ID: ${booking.bookingId} • ${booking.category}", fontSize = 11.5.sp, color = TextSecondary)
                                }
                              }
                              val isConfirmed = booking.status.uppercase() in setOf("CONFIRMED", "PAID")
                              Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isConfirmed) StatusGreen.copy(alpha = 0.16f) else StatusRed.copy(alpha = 0.16f)
                              ) {
                                Text(
                                  booking.status,
                                  fontSize = 11.sp,
                                  fontWeight = FontWeight.Bold,
                                  color = if (isConfirmed) StatusGreen else StatusRed,
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                              }
                            }

                            HorizontalDivider(color = CardBorder, thickness = 0.8.dp)

                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.SpaceBetween,
                              verticalAlignment = Alignment.CenterVertically
                            ) {
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                                Text("Guest: ${booking.guestName.ifBlank { "Traveler" }}", fontSize = 12.sp, color = TextSecondary)
                              }
                              Text("₹${booking.amountPaidInr}", fontSize = 14.sp, color = VerifiedTeal, fontWeight = FontWeight.Bold)
                            }

                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.SpaceBetween,
                              verticalAlignment = Alignment.CenterVertically
                            ) {
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                                Text("Date: ${booking.date}", fontSize = 11.5.sp, color = TextSecondary)
                              }
                              Text("Mode: ${booking.paymentMode.ifBlank { "Direct UPI" }}", fontSize = 11.sp, color = TextMuted)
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
        }
      }
    }
  }
}
