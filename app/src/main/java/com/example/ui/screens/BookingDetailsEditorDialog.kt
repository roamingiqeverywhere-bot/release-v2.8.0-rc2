package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookingDetailsEditorDialog(
  booking: BookingRecord,
  onDismiss: () -> Unit,
  onOpenLinkedSupportChat: (String) -> Unit = {},
  onSaved: (BookingRecord) -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }

  var editGuestName by remember { mutableStateOf(booking.guestName) }
  var editDatesSubtitle by remember { mutableStateOf(booking.datesSubtitle) }
  var editQuantity by remember { mutableStateOf(booking.quantity.toString()) }
  var editStatus by remember { mutableStateOf(booking.status) }
  var editAdminNotes by remember { mutableStateOf(booking.adminNotes) }
  var editCancellationReason by remember { mutableStateOf(booking.cancellationReason) }
  var isInventoryRestoredState by remember { mutableStateOf(booking.isInventoryRestored) }

  val statusOptions = listOf(
    "REQUESTED",
    "PENDING_CONFIRMATION",
    "CONFIRMED",
    "REJECTED",
    "CANCELLED",
    "COMPLETED",
    "REFUND_PENDING",
    "REFUNDED"
  )

  val commissionInr = (booking.amountPaidInr * 0.12).toInt()
  val operatorPayableInr = booking.amountPaidInr - commissionInr

  val matchingEvents = remember(booking.bookingId) {
    RoamingRepository.bookingEvents.filter { it.bookingId == booking.bookingId }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Manage Booking #${booking.referenceNumber}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          Text("Category: ${booking.category} • Ref: ${booking.bookingId}", fontSize = 11.sp, color = TextSecondary)
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 500.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        // SECTION 1: FINANCIAL & ITEM OVERVIEW
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(booking.itemTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
            Text("Guest Name: ${booking.guestName} • User ID: ${booking.userId}", fontSize = 12.sp, color = TextSecondary)
            Text("Operator ID: ${booking.operatorId} • Payment: ${booking.paymentMode}", fontSize = 12.sp, color = TextSecondary)

            Divider(color = CardBorder, modifier = Modifier.padding(vertical = 4.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Total Amount Paid:", fontSize = 12.sp, color = TextSecondary)
              Text("₹${booking.amountPaidInr}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Platform Commission (12%):", fontSize = 12.sp, color = TextSecondary)
              Text("₹$commissionInr", fontSize = 12.sp, color = TextPrimary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Operator Net Payable:", fontSize = 12.sp, color = TextSecondary)
              Text("₹$operatorPayableInr", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = StatusGreen)
            }
          }
        }

        // SECTION 2: EDITABLE DETAILS & WORKFLOW TRANSITION
        Text("Booking Status & Details Control", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)

        OutlinedTextField(
          value = editGuestName,
          onValueChange = { editGuestName = it },
          label = { Text("Primary Guest Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = editDatesSubtitle,
            onValueChange = { editDatesSubtitle = it },
            label = { Text("Travel Dates / Subtitle") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = editQuantity,
            onValueChange = { editQuantity = it },
            label = { Text("Quantity / Guests") },
            singleLine = true,
            modifier = Modifier.weight(0.7f)
          )
        }

        Text("Select Booking Status Transition:", fontSize = 12.sp, color = TextSecondary)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          statusOptions.forEach { st ->
            val isSelected = editStatus.equals(st, ignoreCase = true)
            FilterChip(
              selected = isSelected,
              onClick = { editStatus = st },
              label = { Text(st, fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) }
            )
          }
        }

        if (editStatus.equals("CANCELLED", ignoreCase = true) || editStatus.equals("REJECTED", ignoreCase = true)) {
          OutlinedTextField(
            value = editCancellationReason,
            onValueChange = { editCancellationReason = it },
            label = { Text("Cancellation / Rejection Reason") },
            modifier = Modifier.fillMaxWidth()
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Restock / Release Reserved Inventory:", fontSize = 12.sp, color = TextSecondary)
            Switch(
              checked = isInventoryRestoredState,
              onCheckedChange = { checked ->
                isInventoryRestoredState = checked
                if (checked) {
                  Toast.makeText(context, "Inventory seat/room restocked for booking #${booking.bookingId}", Toast.LENGTH_SHORT).show()
                }
              }
            )
          }
        }

        OutlinedTextField(
          value = editAdminNotes,
          onValueChange = { editAdminNotes = it },
          label = { Text("Private Admin Notes (Hidden from customer & operator)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth()
        )

        Divider(color = CardBorder)

        // SECTION 3: LINKED SUPPORT CHAT & ACTIONS
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = {
              onDismiss()
              onOpenLinkedSupportChat(booking.bookingId)
            },
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.Chat, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Open Support Chat", color = DarkNavyBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }

        // SECTION 4: AUDIT HISTORY TIMELINE
        Text("Audit History Timeline (${matchingEvents.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
        if (matchingEvents.isEmpty()) {
          Text("No prior state transition logs recorded.", fontSize = 11.sp, color = TextMuted)
        } else {
          matchingEvents.forEach { evt ->
            Surface(
              color = DarkNavyCard,
              shape = RoundedCornerShape(6.dp),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("${evt.fromStatus} ➔ ${evt.toStatus}", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = PrimaryTeal)
                  Text(evt.timestamp, fontSize = 10.sp, color = TextMuted)
                }
                Text("Actor: ${evt.actorId} (${evt.actorRole}) • ${evt.note}", fontSize = 11.sp, color = TextSecondary)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (!isSaving) {
            isSaving = true
            coroutineScope.launch {
              val reasonText = editAdminNotes.ifBlank { editCancellationReason }
              val res = if (!booking.status.equals(editStatus, ignoreCase = true)) {
                RoamingRepository.updateBookingStatusWithBackend(
                  bookingId = booking.bookingId,
                  newStatus = editStatus,
                  reason = reasonText
                )
              } else {
                Result.success(booking.status)
              }
              isSaving = false
              res.onSuccess { appliedStatus ->
                booking.guestName = editGuestName
                booking.datesSubtitle = editDatesSubtitle
                booking.quantity = editQuantity.toIntOrNull() ?: booking.quantity
                booking.adminNotes = editAdminNotes
                booking.cancellationReason = editCancellationReason
                booking.isInventoryRestored = isInventoryRestoredState
                booking.status = appliedStatus
                onSaved(booking)
                Toast.makeText(context, "Booking #${booking.referenceNumber} updated!", Toast.LENGTH_SHORT).show()
                onDismiss()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Unable to update booking status.", Toast.LENGTH_LONG).show()
              }
            }
          }
        },
        enabled = !isSaving,
        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
      ) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), color = DarkNavyBg, strokeWidth = 2.dp)
        } else {
          Text("Save Booking Changes", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
    }
  )
}
