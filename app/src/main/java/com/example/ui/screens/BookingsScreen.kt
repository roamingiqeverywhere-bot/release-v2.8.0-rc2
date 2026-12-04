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
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BookingRecord
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import com.example.util.PdfReportHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingsScreen(
  onBack: () -> Unit,
  onSelectBooking: ((BookingRecord) -> Unit)? = null,
  onNavigateToExpenses: () -> Unit = {},
  onNavigateToHome: () -> Unit = {},
  onNavigateToExplore: () -> Unit = {},
  onNavigateToPlan: () -> Unit = {},
  onNavigateToCommunity: () -> Unit = {},
  onNavigateToProfile: () -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var selectedCategory by remember { mutableStateOf("All") }
  val categories = listOf("All", "Packages", "Activities")

  // State observation for live synchronization
  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val allBookingsList by RoamingRepository.bookingsFlow.collectAsState()
  val currentUser = RoamingRepository.currentSessionUser
  val currentUserId = currentUser?.userId

  var isSyncing by remember { mutableStateOf(false) }
  var syncError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(activeEnv) {
    if (activeEnv == com.example.data.AppEnvironment.DEMO) {
      isSyncing = false
      syncError = null
    } else {
      isSyncing = true
      syncError = null
      RoamingRepository.fetchBookingsFromBackend()
        .onFailure { syncError = it.message }
      isSyncing = false
    }
  }

  var selectedBookingForDetails by remember { mutableStateOf<BookingRecord?>(null) }
  var bookingForPayment by remember { mutableStateOf<BookingRecord?>(null) }
  var bookingForTicketModal by remember { mutableStateOf<BookingRecord?>(null) }
  var activeSupportConv by remember { mutableStateOf<com.example.data.SupportConversation?>(null) }
  var isOpeningSupport by remember { mutableStateOf(false) }

  // User-isolated bookings query + active count matching Profile (Step 1.6)
  val userBookings = remember(currentUserId, allBookingsList) {
    RoamingRepository.getBookingsForUser(currentUserId)
  }
  val activeBookingsCount = remember(currentUserId, allBookingsList) {
    RoamingRepository.getActiveBookingsForUser(currentUserId).size
  }

  // Category filtering mapping
  val filteredBookings = remember(selectedCategory, userBookings) {
    when (selectedCategory) {
      "Packages" -> userBookings.filter {
        it.category.equals("PACKAGE", ignoreCase = true) ||
        it.category.equals("PACKAGES", ignoreCase = true) ||
        it.category.equals("CUSTOM_TRIP", ignoreCase = true) ||
        it.category.equals("ITINERARY", ignoreCase = true)
      }
      "Activities" -> userBookings.filter {
        it.category.equals("ACTIVITY", ignoreCase = true) ||
        it.category.equals("ACTIVITIES", ignoreCase = true)
      }
      else -> userBookings
    }
  }

  BackHandler(
    enabled = selectedBookingForDetails != null || bookingForPayment != null || bookingForTicketModal != null || activeSupportConv != null
  ) {
    when {
      activeSupportConv != null -> activeSupportConv = null
      bookingForTicketModal != null -> bookingForTicketModal = null
      bookingForPayment != null -> bookingForPayment = null
      selectedBookingForDetails != null -> selectedBookingForDetails = null
    }
  }

  // Handle selected booking detail view if requested
  selectedBookingForDetails?.let { booking ->
    BookingDetailsScreen(
      booking = booking,
      onBack = { selectedBookingForDetails = null }
    )
    return
  }

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      AppHeader(
        title = "My Trips",
        subtitle = "$activeBookingsCount active • ${userBookings.size} total bookings",
        onBack = onBack,
        backTestTag = "bookings_back_button",
        actions = {
          TextButton(
            onClick = onNavigateToExpenses,
            modifier = Modifier
              .defaultMinSize(minHeight = 48.dp)
              .testTag("bookings_open_expenses_button")
          ) {
            Icon(
              Icons.Default.AccountBalanceWallet,
              contentDescription = "Trip Expenses",
              tint = RoamingOrange,
              modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text("Expenses", color = RoamingOrange, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
          IconButton(
            onClick = {
              isSyncing = true
              syncError = null
              coroutineScope.launch {
                RoamingRepository.fetchBookingsFromBackend()
                  .onFailure { syncError = it.message }
                isSyncing = false
              }
            },
            modifier = Modifier
              .size(48.dp)
              .testTag("bookings_refresh_button")
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Bookings", tint = VerifiedTeal)
          }
        }
      )
    },
    bottomBar = {
      RoamingBottomNavigationBar(
        currentTab = RoamingNavTab.TRIPS,
        onNavigateToHome = onNavigateToHome,
        onNavigateToExplore = onNavigateToExplore,
        onNavigateToPlan = onNavigateToPlan,
        onNavigateToCommunity = onNavigateToCommunity,
        onNavigateToTrips = {},
        onNavigateToProfile = onNavigateToProfile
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
      item {
        EnvironmentStatusBanner(environment = activeEnv)
      }

      if (activeEnv == com.example.data.AppEnvironment.DEMO) {
        item {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = RoamingOrange.copy(alpha = 0.14f),
            border = androidx.compose.foundation.BorderStroke(1.dp, RoamingOrange.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("demo_bookings_notice_banner")
          ) {
            Text(
              "Simulated Demo Bookings Only — Items here are local sample previews. No real bookings, database writes, or payments occur in Demo Mode.",
              color = RoamingOrange,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(10.dp)
            )
          }
        }
      }

      // Filter Chips
      item {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("bookings_filter_row")
        ) {
          items(categories) { cat ->
            AppChip(
              label = cat,
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat }
            )
          }
        }
      }

      if (isSyncing && filteredBookings.isEmpty()) {
        item {
          LoadingSkeleton(cardCount = 3, cardHeight = 118.dp)
        }
      } else if (syncError != null && filteredBookings.isEmpty()) {
        item {
          ErrorState(
            title = "Couldn't load your trips",
            message = syncError ?: "Please check your connection and try again.",
            onRetry = {
              isSyncing = true
              syncError = null
              coroutineScope.launch {
                RoamingRepository.fetchBookingsFromBackend()
                  .onFailure { syncError = it.message }
                isSyncing = false
              }
            },
            testTagPrefix = "bookings_error_state"
          )
        }
      } else if (filteredBookings.isEmpty()) {
        item {
          EmptyState(
            icon = Icons.Default.Luggage,
            title = "No trips in $selectedCategory yet",
            message = "Explore curated India destinations, build an AI itinerary, or book a verified travel package to see your trips here.",
            actionLabel = "Explore Destinations",
            onAction = onNavigateToExplore,
            accentColor = RoamingOrange,
            modifier = Modifier.testTag("bookings_empty_state")
          )
        }
      } else {
        items(filteredBookings, key = { it.bookingId }) { booking ->
          BookingCardItem(
            booking = booking,
            onSelect = {
              if (onSelectBooking != null) {
                onSelectBooking.invoke(booking)
              } else {
                selectedBookingForDetails = booking
              }
            },
            onPayNow = { bookingForPayment = booking },
            onViewTicket = { bookingForTicketModal = booking },
            onDownloadInvoice = {
              coroutineScope.launch {
                RoamingRepository.fetchBookingInvoiceFromBackend(booking.bookingId)
                  .onSuccess {
                    PdfReportHelper.generateAndShareBookingPdf(context, booking)
                  }
                  .onFailure { err ->
                    Toast.makeText(
                      context,
                      err.message ?: "Invoice is only available for paid bookings.",
                      Toast.LENGTH_LONG
                    ).show()
                  }
              }
            },
            onContactSupport = {
              if (!isOpeningSupport) {
                val existing = RoamingRepository.supportConversations.find {
                  it.bookingId == booking.bookingId ||
                    it.subject.contains(booking.referenceNumber, ignoreCase = true) ||
                    it.subject.contains(booking.bookingId, ignoreCase = true)
                }
                if (existing != null) {
                  activeSupportConv = existing
                } else {
                  isOpeningSupport = true
                  coroutineScope.launch {
                    val res = RoamingRepository.createSupportThreadWithBackend(
                      subject = "Booking Concierge: ${booking.referenceNumber}",
                      message = "Concierge assistance requested for ${booking.itemTitle} (${booking.bookingId}, status: ${booking.status}).",
                      category = "BOOKING",
                      bookingId = booking.bookingId
                    )
                    isOpeningSupport = false
                    res.onSuccess { created ->
                      activeSupportConv = created
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Unable to open concierge support ticket.", Toast.LENGTH_LONG).show()
                    }
                  }
                }
              }
            },
            onCancelRequest = {
              coroutineScope.launch {
                RoamingRepository.cancelBookingWithBackend(booking.bookingId)
                  .onSuccess {
                    Toast.makeText(context, "Booking ${booking.referenceNumber} cancelled.", Toast.LENGTH_SHORT).show()
                  }
                  .onFailure { err ->
                    Toast.makeText(context, err.message ?: "Unable to cancel booking.", Toast.LENGTH_LONG).show()
                  }
              }
            }
          )
        }
      }
    }
  }

  // Modals
  bookingForPayment?.let { booking ->
    DirectUpiPaymentDialog(
      booking = booking,
      onDismiss = {
        bookingForPayment = null
        coroutineScope.launch { RoamingRepository.fetchBookingsFromBackend() }
      },
      onPaymentSubmitted = { txn ->
        Toast.makeText(
          context,
          "Google Pay payment ${txn.verificationStatus} for ${booking.referenceNumber} (${txn.transactionId}).",
          Toast.LENGTH_LONG
        ).show()
        bookingForPayment = null
        coroutineScope.launch { RoamingRepository.fetchBookingsFromBackend() }
      }
    )
  }

  bookingForTicketModal?.let { booking ->
    AlertDialog(
      onDismissRequest = { bookingForTicketModal = null },
      title = { Text("E-Ticket / Voucher", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Ref: ${booking.referenceNumber}", fontWeight = FontWeight.Bold, color = PrimaryTeal)
          Text("Item: ${booking.itemTitle}", color = TextPrimary)
          Text("Guest: ${booking.guestName}", color = TextSecondary)
          Text("Details: ${booking.datesSubtitle}", color = TextSecondary)
          Text("Status: ${getDisplayStatusLabel(booking.status)}", fontWeight = FontWeight.Bold, color = getDisplayStatusColor(booking.status))
          Text("Operator Ref: ${booking.operatorId}", fontSize = 12.sp, color = TextMuted)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              RoamingRepository.fetchBookingInvoiceFromBackend(booking.bookingId)
                .onSuccess {
                  PdfReportHelper.generateAndShareBookingPdf(context, booking)
                  bookingForTicketModal = null
                }
                .onFailure { err ->
                  Toast.makeText(context, err.message ?: "Voucher unavailable until payment settles.", Toast.LENGTH_LONG).show()
                }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Download Voucher PDF", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { bookingForTicketModal = null }) {
          Text("Close", color = TextSecondary)
        }
      },
      containerColor = DarkNavyCard
    )
  }

  activeSupportConv?.let { conv ->
    SupportChatDialog(
      conversation = conv,
      actorRole = "CUSTOMER",
      onDismiss = { activeSupportConv = null }
    )
  }
}

@Composable
fun BookingCardItem(
  booking: BookingRecord,
  onSelect: () -> Unit,
  onPayNow: () -> Unit,
  onViewTicket: () -> Unit,
  onDownloadInvoice: () -> Unit,
  onContactSupport: () -> Unit,
  onCancelRequest: () -> Unit
) {
  val statusLabel = getDisplayStatusLabel(booking.status)
  val statusColor = getDisplayStatusColor(booking.status)

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
    border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onSelect() }
      .testTag("booking_card_${booking.id}")
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      // Header: Title & Status Badge
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            booking.title,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            "Ref: ${booking.referenceNumber} • ${booking.category}",
            fontSize = 12.sp,
            color = TextSecondary
          )
        }

        Surface(
          color = statusColor.copy(alpha = 0.15f),
          shape = RoundedCornerShape(8.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, statusColor)
        ) {
          Text(
            statusLabel,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = statusColor
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Middle: Dates & Amount
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            booking.datesSubtitle,
            fontSize = 13.sp,
            color = TextSecondary
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            "Lead Guest: ${booking.guestName}",
            fontSize = 12.sp,
            color = TextMuted
          )
        }

        Text(
          booking.amount,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = ElectricOrange
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      Divider(color = CardBorder)

      // Actions Row
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Details Button
        OutlinedButton(
          onClick = onSelect,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
          modifier = Modifier.weight(1f)
        ) {
          Text("Details", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
        }

        // Contextual Action based on Status
        val uppercaseStatus = booking.status.uppercase()
        if (uppercaseStatus == "CONFIRMED" || uppercaseStatus == "TICKET_ISSUED" || uppercaseStatus == "VOUCHER_ISSUED") {
          Button(
            onClick = onViewTicket,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Text("Voucher", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DarkNavyBg)
          }
        } else if (uppercaseStatus == "AWAITING_PAYMENT" || uppercaseStatus == "PAYMENT_PENDING" || uppercaseStatus == "PROPOSAL_SENT" || uppercaseStatus == "REQUESTED") {
          Button(
            onClick = onPayNow,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Text("Pay Now", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
          }
        } else if (uppercaseStatus == "AWAITING_UPI_VERIFICATION" || uppercaseStatus == "PAYMENT_VERIFICATION_PENDING" || uppercaseStatus == "CANDIDATE_MATCHED" || uppercaseStatus == "PENDING_ADMIN_VERIFICATION") {
          OutlinedButton(
            onClick = onPayNow,
            colors = ButtonDefaults.outlinedButtonColors(containerColor = AccentOrange.copy(alpha = 0.15f)),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, AccentOrange),
            modifier = Modifier.weight(1f).testTag("booking_submit_utr_or_status_button")
          ) {
            Text(
              "UPI Status / UTR",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = AccentOrange
            )
          }
        }

        // Support & Invoice Actions
        IconButton(
          onClick = onDownloadInvoice,
          modifier = Modifier.size(36.dp)
        ) {
          Icon(Icons.Default.ReceiptLong, contentDescription = "Download Invoice", tint = TextSecondary, modifier = Modifier.size(18.dp))
        }

        IconButton(
          onClick = onContactSupport,
          modifier = Modifier.size(36.dp)
        ) {
          Icon(Icons.Default.SupportAgent, contentDescription = "Contact Support", tint = PrimaryTeal, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

fun getDisplayStatusLabel(status: String): String {
  return when (status.uppercase()) {
    "REQUESTED", "REQUEST_SUBMITTED" -> "Request Submitted"
    "PENDING_ADMIN_REVIEW" -> "Pending Admin Review"
    "PENDING_CONFIRMATION", "PENDING_OPERATOR_CONFIRMATION", "AWAITING_CONFIRMATION" -> "Pending Operator Confirmation"
    "AWAITING_PAYMENT", "PAYMENT_PENDING" -> "Awaiting Payment"
    "AWAITING_UPI_VERIFICATION", "PAYMENT_VERIFICATION_PENDING" -> "Payment Verification Pending"
    "LEGACY_UNVERIFIED" -> "Legacy Record (Unverified)"
    "CONFIRMED" -> "Confirmed"
    "TICKET_ISSUED" -> "Ticket Issued"
    "VOUCHER_ISSUED" -> "Voucher Issued"
    "COMPLETED" -> "Completed"
    "CANCELLATION_REQUESTED" -> "Cancellation Requested"
    "CANCELLED" -> "Cancelled"
    "REJECTED" -> "Rejected"
    "REFUND_PENDING" -> "Refund Pending"
    "REFUNDED" -> "Refunded"
    "PROPOSAL_SENT" -> "Proposal Received"
    "SIMULATED" -> "Simulated Demo (Not Real Booking)"
    else -> status.replace("_", " ").lowercase().capitalize()
  }
}

fun getDisplayStatusColor(status: String): Color {
  return when (status.uppercase()) {
    "CONFIRMED", "TICKET_ISSUED", "VOUCHER_ISSUED" -> StatusGreen
    "LEGACY_UNVERIFIED", "AWAITING_PAYMENT", "PAYMENT_PENDING", "AWAITING_UPI_VERIFICATION", "PAYMENT_VERIFICATION_PENDING", "PENDING_ADMIN_REVIEW", "PENDING_CONFIRMATION", "PENDING_OPERATOR_CONFIRMATION", "AWAITING_CONFIRMATION", "REFUND_PENDING" -> AccentOrange
    "CANCELLED", "REJECTED", "REFUNDED", "CANCELLATION_REQUESTED" -> StatusRed
    "PROPOSAL_SENT" -> ElectricOrange
    else -> PrimaryTeal
  }
}
