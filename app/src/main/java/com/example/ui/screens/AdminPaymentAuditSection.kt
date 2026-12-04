package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PaymentAuditLogEntry
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AdminPaymentAuditSection() {
  val coroutineScope = rememberCoroutineScope()
  val auditLogs by RoamingRepository.selectedPaymentAuditLogsFlow.collectAsState()
  var searchQuery by remember { mutableStateOf("") }
  var selectedStatusFilter by remember { mutableStateOf("ALL") }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var selectedLogDetail by remember { mutableStateOf<PaymentAuditLogEntry?>(null) }

  fun loadAuditLogs() {
    isLoading = true
    errorMessage = null
    coroutineScope.launch {
      val res = RoamingRepository.fetchAdminPaymentAuditHistoryWithBackend("")
      isLoading = false
      res.onFailure { err ->
        errorMessage = err.message ?: "Failed to fetch payment audit logs."
      }
    }
  }

  LaunchedEffect(Unit) {
    loadAuditLogs()
  }

  val filteredLogs = auditLogs.filter { log ->
    val matchesSearch = searchQuery.isBlank() ||
      log.paymentId.contains(searchQuery, ignoreCase = true) ||
      log.bookingId.contains(searchQuery, ignoreCase = true) ||
      log.actorId.contains(searchQuery, ignoreCase = true) ||
      log.detailsJson.contains(searchQuery, ignoreCase = true)

    val matchesStatus = selectedStatusFilter == "ALL" ||
      log.newStatus.uppercase() == selectedStatusFilter ||
      log.eventType.uppercase().contains(selectedStatusFilter)

    matchesSearch && matchesStatus
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // Header & Controls
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column {
        Text("Payment Audit Log & Snapshots", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = TextPrimary)
        Text("Immutable audit trail of UPI payment attempts, verification events, and status transitions", fontSize = 12.sp, color = TextSecondary)
      }
      IconButton(
        onClick = { loadAuditLogs() },
        modifier = Modifier
          .background(DarkNavyCard, RoundedCornerShape(10.dp))
          .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
          .testTag("refresh_payment_audit_btn")
      ) {
        if (isLoading) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PrimaryTeal, strokeWidth = 2.dp)
        } else {
          Icon(Icons.Default.Refresh, contentDescription = "Refresh audit logs", tint = PrimaryTeal)
        }
      }
    }

    // Search and Filters
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Search payment ID, booking, actor...", fontSize = 12.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = PrimaryTeal,
          unfocusedBorderColor = CardBorder,
          focusedTextColor = TextPrimary,
          unfocusedTextColor = TextPrimary,
          cursorColor = PrimaryTeal
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .weight(1f)
          .testTag("audit_search_input")
      )

      val statuses = listOf("ALL", "SUCCESS", "PENDING", "FAILED", "CANCELLED")
      ScrollableTabRow(
        selectedTabIndex = statuses.indexOf(selectedStatusFilter).coerceAtLeast(0),
        containerColor = DarkNavyCard,
        edgePadding = 0.dp,
        modifier = Modifier
          .widthIn(max = 240.dp)
      ) {
        statuses.forEach { status ->
          Tab(
            selected = selectedStatusFilter == status,
            onClick = { selectedStatusFilter = status },
            text = { Text(status, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
          )
        }
      }
    }

    errorMessage?.let { err ->
      Surface(
        color = StatusRed.copy(alpha = 0.15f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, StatusRed)
      ) {
        Text(err, fontSize = 12.sp, color = StatusRed, modifier = Modifier.padding(12.dp))
      }
    }

    // Audit Logs List
    if (filteredLogs.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.Security, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
          Text("No payment audit logs found.", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
          Text("Immutable payment snapshots will appear here as transactions occur.", color = TextMuted, fontSize = 12.sp)
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        items(filteredLogs, key = { it.id }) { log ->
          val badgeColor = when (log.newStatus.uppercase()) {
            "SUCCESS", "VERIFIED" -> StatusGreen
            "FAILED", "REJECTED" -> StatusRed
            "CANCELLED" -> TextMuted
            else -> RoamingOrange
          }
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("audit_log_card_${log.id}")
          ) {
            Column(
              modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  Surface(color = PrimaryTeal.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
                    Text(log.eventType, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                  }
                  Text("Booking: ${log.bookingId}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                  Text(log.newStatus, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("Payment ID: ${log.paymentId}", fontSize = 11.sp, color = TextSecondary)
                Text("Actor: ${log.actorId} (${log.actorRole})", fontSize = 11.sp, color = TextMuted)
              }

              if (log.detailsJson.isNotBlank()) {
                Surface(
                  color = DarkNavyBg,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    text = log.detailsJson,
                    fontSize = 11.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = TextSecondary,
                    modifier = Modifier.padding(8.dp),
                    maxLines = 3
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Transition: ${log.previousStatus} ➔ ${log.newStatus}", fontSize = 10.sp, color = TextMuted)
                TextButton(
                  onClick = { selectedLogDetail = log },
                  modifier = Modifier.height(32.dp)
                ) {
                  Text("Inspect Snapshot", fontSize = 11.sp, color = PrimaryTeal, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
    }
  }

  // Snapshot Inspection Dialog
  selectedLogDetail?.let { log ->
    AlertDialog(
      onDismissRequest = { selectedLogDetail = null },
      containerColor = DarkNavyCard,
      title = {
        Text("Immutable Payment Snapshot", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          HorizontalDivider(color = CardBorder)
          Text("Audit Log ID: ${log.id}", fontSize = 12.sp, color = TextSecondary)
          Text("Payment ID: ${log.paymentId}", fontSize = 12.sp, color = TextSecondary)
          Text("Booking ID: ${log.bookingId}", fontSize = 12.sp, color = TextSecondary)
          Text("Actor: ${log.actorId} [${log.actorRole}]", fontSize = 12.sp, color = TextSecondary)
          Text("Event Type: ${log.eventType}", fontSize = 12.sp, color = PrimaryTeal, fontWeight = FontWeight.Bold)
          Text("Status Transition: ${log.previousStatus} ➔ ${log.newStatus}", fontSize = 12.sp, color = TextPrimary)
          Text("Timestamp: ${java.time.Instant.ofEpochSecond(log.createdAt.toLong())}", fontSize = 11.sp, color = TextMuted)
          Spacer(modifier = Modifier.height(4.dp))
          Text("Full Details / JSON Snapshot:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
          Surface(
            color = DarkNavyBg,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = log.detailsJson,
              fontSize = 11.sp,
              fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
              color = TextPrimary,
              modifier = Modifier.padding(10.dp)
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { selectedLogDetail = null },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          shape = RoundedCornerShape(8.dp)
        ) {
          Text("Close", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}
