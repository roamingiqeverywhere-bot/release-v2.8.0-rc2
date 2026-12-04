package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomProposalDialog(
  request: CustomTripRequest,
  onDismiss: () -> Unit,
  onSent: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var isSubmitting by remember { mutableStateOf(false) }
  var submitError by remember { mutableStateOf<String?>(null) }
  var title by remember { mutableStateOf(request.proposal?.title ?: "${request.destination} Curated Experience (${request.durationDays}D/${request.durationDays - 1}N)") }
  var consultantName by remember { mutableStateOf(request.assignedConsultantName.ifBlank { "Akash Wanve (Senior Consultant)" }) }
  var accommodationSummary by remember { mutableStateOf(request.proposal?.accommodationSummary ?: "3-Star Deluxe Beach Resort / Cottage (AC Room)") }
  var transportSummary by remember { mutableStateOf(request.proposal?.transportSummary ?: "Dedicated AC Cab with Driver for Local Sightseeing") }
  var activitiesSummary by remember { mutableStateOf(request.proposal?.activitiesSummary ?: "Guided Island Tour, Fort Exploration & Water Sports Voucher") }
  var inclusionsText by remember { mutableStateOf(request.proposal?.inclusions?.joinToString("\n") ?: "Curated Accommodation\nDaily Breakfast & Dinner\nPrivate AC Vehicle\nSightseeing & Activity Permits") }
  var exclusionsText by remember { mutableStateOf(request.proposal?.exclusions?.joinToString("\n") ?: "Flight/Train Tickets\nPersonal Expenses & Extra Meals\nCamera/Video Charges") }
  
  var stayCost by remember { mutableStateOf("6000") }
  var transportCost by remember { mutableStateOf("3000") }
  var activityCost by remember { mutableStateOf("1500") }
  var marginFee by remember { mutableStateOf("1500") }

  val computedTotal by remember {
    derivedStateOf {
      (stayCost.toIntOrNull() ?: 0) +
      (transportCost.toIntOrNull() ?: 0) +
      (activityCost.toIntOrNull() ?: 0) +
      (marginFee.toIntOrNull() ?: 0)
    }
  }

  var selectedStatus by remember { mutableStateOf(request.status) }
  val statusOptions = listOf(
    "REQUESTED",
    "UNDER_REVIEW",
    "IN_PROGRESS",
    "PROPOSAL_SENT",
    "REVISION_REQUESTED",
    "ACCEPTED",
    "PAYMENT_PENDING",
    "CONFIRMED",
    "REJECTED",
    "CANCELLED"
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Manage Custom Request", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          Text("Ref: #${request.requestNumber} • ${request.destination}", fontSize = 12.sp, color = TextSecondary)
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
        }
      }
    },
    text = {
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 520.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        item {
          Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
            border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Customer Requirements", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PrimaryTeal)
              Text("Travelers: ${request.travellersCount} (${request.adultsCount} Adults, ${request.childrenCount} Kids)", fontSize = 12.sp, color = TextPrimary)
              Text("Starting City: ${request.startingCity} • Duration: ${request.durationDays} Days", fontSize = 12.sp, color = TextPrimary)
              Text("Budget: ₹${request.budgetInr} / person • Dates: ${request.startDate}", fontSize = 12.sp, color = TextPrimary)
              Text("Stay Preference: ${request.preferredAccommodationType}", fontSize = 12.sp, color = TextPrimary)
              if (request.notes.isNotBlank()) {
                Text("Notes: ${request.notes}", fontSize = 11.sp, color = TextSecondary)
              }
            }
          }
        }

        item {
          Text("Update Request Status", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            statusOptions.take(4).forEach { st ->
              FilterChip(
                selected = selectedStatus == st,
                onClick = { selectedStatus = st },
                label = { Text(st, fontSize = 10.sp) }
              )
            }
          }
          OutlinedButton(
            onClick = {
              if (!isSubmitting) {
                isSubmitting = true
                submitError = null
                coroutineScope.launch {
                  val res = RoamingRepository.updateTripRequestStatusWithBackend(request.requestNumber, selectedStatus)
                  isSubmitting = false
                  res.onSuccess { applied ->
                    Toast.makeText(context, "Status updated to $applied", Toast.LENGTH_SHORT).show()
                  }.onFailure { err ->
                    submitError = err.message ?: "Unable to update request status."
                    Toast.makeText(context, submitError, Toast.LENGTH_LONG).show()
                  }
                }
              }
            },
            enabled = !isSubmitting,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.padding(top = 4.dp)
          ) {
            Text("Save Status ($selectedStatus)", fontSize = 11.sp, color = PrimaryTeal)
          }
        }

        item {
          Text("Proposal Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Proposal Package Title") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
          )
        }

        item {
          OutlinedTextField(
            value = consultantName,
            onValueChange = { consultantName = it },
            label = { Text("Assigned Travel Specialist") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
          )
        }

        item {
          OutlinedTextField(
            value = accommodationSummary,
            onValueChange = { accommodationSummary = it },
            label = { Text("Accommodation Details") },
            modifier = Modifier.fillMaxWidth()
          )
        }

        item {
          OutlinedTextField(
            value = transportSummary,
            onValueChange = { transportSummary = it },
            label = { Text("Transport Details") },
            modifier = Modifier.fillMaxWidth()
          )
        }

        item {
          OutlinedTextField(
            value = activitiesSummary,
            onValueChange = { activitiesSummary = it },
            label = { Text("Activities & Sightseeing") },
            modifier = Modifier.fillMaxWidth()
          )
        }

        item {
          Text("Itemized Costs & Pricing (INR)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = stayCost,
              onValueChange = { stayCost = it },
              label = { Text("Stay Cost") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
            OutlinedTextField(
              value = transportCost,
              onValueChange = { transportCost = it },
              label = { Text("Transport") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = activityCost,
              onValueChange = { activityCost = it },
              label = { Text("Activities") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
            OutlinedTextField(
              value = marginFee,
              onValueChange = { marginFee = it },
              label = { Text("Margin/Fee") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
          }
        }

        item {
          OutlinedTextField(
            value = inclusionsText,
            onValueChange = { inclusionsText = it },
            label = { Text("Inclusions (one per line)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
          )
        }

        item {
          OutlinedTextField(
            value = exclusionsText,
            onValueChange = { exclusionsText = it },
            label = { Text("Exclusions (one per line)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
          )
        }

        item {
          Card(
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
            modifier = Modifier.fillMaxWidth().border(1.dp, CardBorder, RoundedCornerShape(8.dp))
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Total Package Price:", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
              Text("₹$computedTotal", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ElectricOrange)
            }
          }
        }
        if (submitError != null) {
          item {
            Surface(
              color = Color(0xFFFF5252).copy(alpha = 0.15f),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(submitError!!, color = Color(0xFFFF5252), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (isSubmitting) return@Button
          val propId = request.proposal?.proposalId ?: "PROP-${System.currentTimeMillis().toString().takeLast(6)}"
          val itemsList = listOf(
            PackageProposalItem(title = "Accommodation ($accommodationSummary)", category = "STAY", costInr = stayCost.toIntOrNull() ?: 0),
            PackageProposalItem(title = "Transport ($transportSummary)", category = "TRANSPORT", costInr = transportCost.toIntOrNull() ?: 0),
            PackageProposalItem(title = "Activities ($activitiesSummary)", category = "ACTIVITY", costInr = activityCost.toIntOrNull() ?: 0),
            PackageProposalItem(title = "Service Fee & Local Taxes", category = "FEE", costInr = marginFee.toIntOrNull() ?: 0)
          )

          val prop = CustomPackageProposal(
            proposalId = propId,
            requestId = request.requestNumber,
            title = title,
            destination = request.destination,
            durationDays = request.durationDays,
            totalPriceInr = computedTotal,
            pricePerPersonInr = if (request.travellersCount > 0) computedTotal / request.travellersCount else computedTotal,
            travellersCount = request.travellersCount,
            inclusions = inclusionsText.lines().filter { it.isNotBlank() },
            exclusions = exclusionsText.lines().filter { it.isNotBlank() },
            items = itemsList,
            accommodationSummary = accommodationSummary,
            transportSummary = transportSummary,
            activitiesSummary = activitiesSummary,
            assignedConsultantName = consultantName,
            status = "SENT"
          )

          isSubmitting = true
          submitError = null
          coroutineScope.launch {
            val res = RoamingRepository.sendTripProposalWithBackend(request.requestNumber, prop)
            isSubmitting = false
            res.onSuccess {
              Toast.makeText(context, "Proposal sent & saved to backend!", Toast.LENGTH_SHORT).show()
              onSent()
            }.onFailure { err ->
              submitError = err.message ?: "Failed to send proposal"
              Toast.makeText(context, submitError, Toast.LENGTH_LONG).show()
            }
          }
        },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
      ) {
        Text(if (isSubmitting) "Sending..." else "Send Proposal to Customer", color = DarkNavyBg, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSubmitting) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}
