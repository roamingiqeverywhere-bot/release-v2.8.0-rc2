package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BookingRecord
import com.example.data.PackageInvoice
import com.example.data.RoamingRepository
import com.example.data.SupportConversation
import com.example.ui.theme.*
import com.example.util.PdfReportHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingDetailsScreen(
  booking: BookingRecord,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var liveBooking by remember(booking.bookingId) { mutableStateOf(booking) }
  var backendInvoice by remember(booking.bookingId) { mutableStateOf<PackageInvoice?>(null) }
  var activeSupportConv by remember { mutableStateOf<SupportConversation?>(null) }
  var isCreatingSupport by remember { mutableStateOf(false) }
  var isCancelling by remember { mutableStateOf(false) }
  var showPayPurDialog by remember { mutableStateOf(false) }

  LaunchedEffect(booking.bookingId) {
    RoamingRepository.fetchBookingDetailFromBackend(booking.bookingId)
      .onSuccess { fetched -> liveBooking = fetched }
    val statusNow = liveBooking.status.uppercase()
    if (statusNow in setOf("PAID", "CONFIRMED", "TICKET_ISSUED", "VOUCHER_ISSUED", "COMPLETED")) {
      RoamingRepository.fetchBookingInvoiceFromBackend(booking.bookingId)
        .onSuccess { inv -> backendInvoice = inv }
    }
  }

  val statusLabel = getDisplayStatusLabel(liveBooking.status)
  val statusColor = getDisplayStatusColor(liveBooking.status)
  val isSettledStatus = liveBooking.status.uppercase() in setOf("PAID", "CONFIRMED", "TICKET_ISSUED", "VOUCHER_ISSUED", "COMPLETED")
  val isCancelledStatus = liveBooking.status.uppercase() in setOf("CANCELLED", "REJECTED", "REFUNDED", "REFUND_PENDING")

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Booking Details", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text(
              "Booking ID: ${liveBooking.id}",
              fontSize = 12.sp,
              color = TextSecondary
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("booking_details_back_button")) {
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
      // Booking Summary Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                liveBooking.title,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = TextPrimary,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
              )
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

            Text(
              liveBooking.datesSubtitle,
              fontSize = 13.sp,
              color = TextSecondary
            )
            Text(
              "Lead Guest: ${liveBooking.guestName}",
              fontSize = 13.sp,
              color = TextSecondary
            )
            Text(
              "Payment Method: ${liveBooking.paymentMode.ifBlank { "PAYPUR" }}",
              fontSize = 12.sp,
              color = TextSecondary
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                if (isSettledStatus) "Total Amount Paid" else "Total Booking Amount",
                fontSize = 13.sp,
                color = TextSecondary
              )
              Text(
                liveBooking.amount,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryTeal
              )
            }
          }
        }
      }

      // Booking Status Timeline Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              "Booking Status Timeline",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              color = TextPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))

            TimelineStep(
              stepNumber = 1,
              title = "Booking Request Created",
              subtitle = "Reference ${liveBooking.referenceNumber}",
              isDone = true,
              isCurrent = !isSettledStatus && !isCancelledStatus
            )
            TimelineConnector(isDone = isSettledStatus)

            TimelineStep(
              stepNumber = 2,
              title = if (isSettledStatus) "Payment & Confirmation Verified" else "Awaiting Payment Verification",
              subtitle = if (isSettledStatus) "Confirmed & voucher unlocked" else "Pay via PayPur and await server verification",
              isDone = isSettledStatus,
              isCurrent = !isSettledStatus && !isCancelledStatus
            )
            TimelineConnector(isDone = isSettledStatus)

            TimelineStep(
              stepNumber = 3,
              title = if (isCancelledStatus) "Cancelled" else if (isSettledStatus) "Ready for Check-In" else "Pending Confirmation",
              subtitle = if (isCancelledStatus) "Booking cancelled" else if (isSettledStatus) "Present Booking ID at check-in" else "Issued after bank payment settles",
              isDone = isSettledStatus || isCancelledStatus,
              isCurrent = isSettledStatus || isCancelledStatus
            )
          }
        }
      }

      // Price Breakdown Card
      item {
        val inv = backendInvoice
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth().testTag("booking_price_breakdown_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Price Breakdown", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
              if (inv != null) {
                Text(
                  "Invoice ${inv.invoiceNumber}",
                  fontSize = 11.sp,
                  color = PrimaryTeal,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.testTag("booking_invoice_number")
                )
              }
            }
            Divider(color = CardBorder)
            if (inv != null) {
              SettlementRow("Base Fare", "₹${inv.basePriceInr}")
              SettlementRow("Taxes & GST", "₹${inv.taxAmountInr}")
              SettlementRow(
                "Platform Fee",
                if (inv.feeAmountInr == 0) "₹0" else "₹${inv.feeAmountInr}",
                if (inv.feeAmountInr == 0) PrimaryTeal else TextPrimary
              )
              Divider(color = CardBorder)
              SettlementRow("Total Paid", "₹${inv.totalPaidInr}", PrimaryTeal, isBold = true)
            } else {
              SettlementRow("Base Fare", liveBooking.amount)
              SettlementRow(
                "Estimated Taxes & GST",
                if (isSettledStatus) "Pending sync" else "Issued upon settlement",
                TextSecondary
              )
              SettlementRow("Convenience Fee", "₹0", PrimaryTeal)
              Divider(color = CardBorder)
              SettlementRow(
                if (isSettledStatus) "Total Paid" else "Total Payable",
                liveBooking.amount,
                PrimaryTeal,
                isBold = true
              )
            }
          }
        }
      }

      // Action Buttons
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (!isSettledStatus && !isCancelledStatus) {
            Button(
              onClick = { showPayPurDialog = true },
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("booking_details_pay_paypur_button"),
              colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
              shape = RoundedCornerShape(12.dp)
            ) {
              Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Color.White)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Pay with PayPur (${liveBooking.amount})", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }

          OutlinedButton(
            onClick = {
              coroutineScope.launch {
                RoamingRepository.fetchBookingInvoiceFromBackend(liveBooking.bookingId)
                  .onSuccess { inv ->
                    backendInvoice = inv
                    PdfReportHelper.generateAndShareBookingPdf(context, liveBooking)
                  }
                  .onFailure { err ->
                    Toast.makeText(
                      context,
                      err.message ?: "Invoice unavailable until booking is paid.",
                      Toast.LENGTH_LONG
                    ).show()
                  }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("download_booking_invoice_button"),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal)
          ) {
            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = PrimaryTeal)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Download Invoice PDF", color = PrimaryTeal, fontWeight = FontWeight.Bold)
          }

          Button(
            onClick = {
              if (!isCreatingSupport) {
                val existing = RoamingRepository.supportConversations.find {
                  it.bookingId == liveBooking.bookingId || it.subject.contains(liveBooking.id)
                }
                if (existing != null) {
                  activeSupportConv = existing
                } else {
                  isCreatingSupport = true
                  coroutineScope.launch {
                    val res = RoamingRepository.createSupportThreadWithBackend(
                      subject = "Booking Support: ${liveBooking.id}",
                      message = "Support request regarding ${liveBooking.title} (${liveBooking.status})",
                      category = "BOOKING"
                    )
                    isCreatingSupport = false
                    res.onSuccess { created ->
                      activeSupportConv = created
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Unable to open support ticket.", Toast.LENGTH_LONG).show()
                    }
                  }
                }
              }
            },
            enabled = !isCreatingSupport,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("contact_support_button"),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            shape = RoundedCornerShape(12.dp)
          ) {
            if (isCreatingSupport) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), color = DarkNavyBg, strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Opening Support Ticket...", color = DarkNavyBg, fontWeight = FontWeight.Bold)
            } else {
              Icon(Icons.Default.SupportAgent, contentDescription = null, tint = DarkNavyBg)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Contact Support", color = DarkNavyBg, fontWeight = FontWeight.Bold)
            }
          }

          if (!isCancelledStatus && !liveBooking.status.equals("Completed", ignoreCase = true)) {
            OutlinedButton(
              onClick = {
                isCancelling = true
                coroutineScope.launch {
                  val res = RoamingRepository.cancelBookingWithBackend(liveBooking.bookingId)
                  isCancelling = false
                  res.onSuccess {
                    Toast.makeText(context, "Booking ${liveBooking.id} cancelled.", Toast.LENGTH_LONG).show()
                    onBack()
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Unable to cancel booking.", Toast.LENGTH_LONG).show()
                  }
                }
              },
              enabled = !isCancelling,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("cancel_booking_button"),
              shape = RoundedCornerShape(12.dp),
              border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed)
            ) {
              Text(if (isCancelling) "Cancelling..." else "Cancel Booking", color = StatusRed, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }
  }

  activeSupportConv?.let { conv ->
    SupportChatDialog(
      conversation = conv,
      actorRole = "CUSTOMER",
      onDismiss = { activeSupportConv = null }
    )
  }

  if (showPayPurDialog) {
    PayPurPaymentDialog(
      booking = liveBooking,
      onPaymentStatusUpdated = {
        coroutineScope.launch {
          RoamingRepository.fetchBookingDetailFromBackend(liveBooking.bookingId)
            .onSuccess { fetched -> liveBooking = fetched }
          RoamingRepository.fetchBookingInvoiceFromBackend(liveBooking.bookingId)
            .onSuccess { inv -> backendInvoice = inv }
        }
      },
      onDismiss = { showPayPurDialog = false }
    )
  }
}

@Composable
fun TimelineStep(
  stepNumber: Int,
  title: String,
  subtitle: String,
  isDone: Boolean,
  isCurrent: Boolean
) {
  val stepColor = if (isDone) PrimaryTeal else TextMuted

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top
  ) {
    Box(
      modifier = Modifier
        .size(24.dp)
        .background(if (isDone) PrimaryTeal else DarkNavySecondary, CircleShape)
        .border(1.dp, stepColor, CircleShape),
      contentAlignment = Alignment.Center
    ) {
      if (isDone) {
        Icon(Icons.Default.Check, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
      } else {
        Text("$stepNumber", fontSize = 11.sp, color = TextPrimary)
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column {
      Text(
        title,
        fontWeight = if (isDone || isCurrent) FontWeight.Bold else FontWeight.Normal,
        fontSize = 14.sp,
        color = if (isDone || isCurrent) TextPrimary else TextSecondary
      )
      Text(
        subtitle,
        fontSize = 12.sp,
        color = TextSecondary
      )
    }
  }
}

@Composable
fun TimelineConnector(isDone: Boolean) {
  Box(
    modifier = Modifier
      .padding(start = 11.dp)
      .width(2.dp)
      .height(20.dp)
      .background(if (isDone) PrimaryTeal else CardBorder)
  )
}
