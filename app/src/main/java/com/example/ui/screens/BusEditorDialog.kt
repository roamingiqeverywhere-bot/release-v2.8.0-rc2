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
fun BusEditorDialog(
  editingBus: BusItem? = null,
  onDismiss: () -> Unit,
  onSaved: (BusItem) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var busOpName by remember { mutableStateOf(editingBus?.operatorName ?: "VRL Travels") }
  var busType by remember { mutableStateOf(editingBus?.busType ?: "AC Sleeper · 10h 30m") }
  var busOrigin by remember { mutableStateOf(editingBus?.origin ?: "Pune") }
  var busDest by remember { mutableStateOf(editingBus?.destination ?: "Goa") }
  var busDeptTime by remember { mutableStateOf(editingBus?.departureTime ?: "8:30 PM") }
  var busArrTime by remember { mutableStateOf(editingBus?.arrivalTime ?: "7:00 AM") }
  var busDuration by remember { mutableStateOf(editingBus?.duration ?: "10h 30m") }
  var busFare by remember { mutableStateOf(editingBus?.fareInr?.toString() ?: "750") }
  var busMinFare by remember { mutableStateOf(editingBus?.minFareInr?.toString() ?: "750") }
  var busMaxFare by remember { mutableStateOf(editingBus?.maxFareInr?.toString() ?: "950") }
  var busTypicalCapacity by remember { mutableStateOf(editingBus?.typicalCapacity ?: "30 seats") }
  var busVerificationStatus by remember { mutableStateOf(editingBus?.verificationStatus ?: "OPERATOR_VERIFIED") }
  var busIsActive by remember { mutableStateOf(editingBus?.isActive ?: true) }
  var busAvailableSeats by remember { mutableIntStateOf(editingBus?.availableSeats ?: 14) }
  var selectedTemplateId by remember { mutableStateOf(editingBus?.templateId ?: "TEMPLATE_SLEEPER_44") }

  val availableAmenities = listOf("AC", "Sleeper", "Charging", "Blanket", "Water", "WiFi", "Live Tracking")
  val selectedAmenities = remember {
    mutableStateListOf<String>().apply {
      addAll(editingBus?.amenities ?: listOf("AC", "Sleeper", "Charging", "Blanket", "Water"))
    }
  }

  val boardingPoints = remember {
    mutableStateListOf<String>().apply {
      addAll(editingBus?.boardingPoints ?: listOf("Swargate, Pune (8:30 PM)", "Wakad, Pune (9:15 PM)", "Katraj (9:45 PM)"))
    }
  }

  val droppingPoints = remember {
    mutableStateListOf<String>().apply {
      addAll(editingBus?.droppingPoints ?: listOf("Mapusa, Goa (6:30 AM)", "Panjim, Goa (7:15 AM)", "Margao (8:30 AM)"))
    }
  }

  val imagesList = remember {
    mutableStateListOf<String>().apply {
      addAll(listOf("https://images.unsplash.com/photo-1544620347-c4fd4a3d5957?w=800"))
    }
  }
  var coverImageUrl by remember { mutableStateOf(imagesList.first()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(if (editingBus == null) "Add Intercity Bus Route" else "Edit Bus Route", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 520.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Text("1. Operator & Route Overview", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)

        OutlinedTextField(
          value = busOpName,
          onValueChange = { busOpName = it },
          label = { Text("Operator Display Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = busOrigin,
            onValueChange = { busOrigin = it },
            label = { Text("Origin City") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = busDest,
            onValueChange = { busDest = it },
            label = { Text("Destination City") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        // Template & Layout Selection
        val isEditing = editingBus != null
        val (canModifyLayout, layoutLockMsg) = remember(editingBus?.id) {
          if (editingBus != null) RoamingRepository.canModifyBusLayout(editingBus.id) else Pair(true, "")
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(DarkNavyCard, RoundedCornerShape(8.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Standard Physical Bus Layout Spec", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)

          RoamingRepository.standardTemplates.forEach { template ->
            val isSelected = selectedTemplateId == template.templateId
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = canModifyLayout) {
                  selectedTemplateId = template.templateId
                  busType = if (template.busCategory == "SLEEPER") "AC Sleeper · ${busDuration}" else "AC Seater · ${busDuration}"
                  busAvailableSeats = template.totalCapacity
                }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              RadioButton(
                selected = isSelected,
                onClick = {
                  if (canModifyLayout) {
                    selectedTemplateId = template.templateId
                    busType = if (template.busCategory == "SLEEPER") "AC Sleeper · ${busDuration}" else "AC Seater · ${busDuration}"
                    busAvailableSeats = template.totalCapacity
                  }
                },
                enabled = canModifyLayout
              )
              Column(modifier = Modifier.padding(start = 6.dp)) {
                Text("${template.name} (${template.totalCapacity} Places)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(template.description, fontSize = 11.sp, color = TextSecondary)
              }
            }
          }

          if (!canModifyLayout) {
            Text("⚠️ $layoutLockMsg", fontSize = 11.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
          }
        }

        OutlinedTextField(
          value = busType,
          onValueChange = { busType = it },
          label = { Text("Bus Type / Fleet Spec") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = busDeptTime,
            onValueChange = { busDeptTime = it },
            label = { Text("Departure Time") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = busArrTime,
            onValueChange = { busArrTime = it },
            label = { Text("Arrival Time") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = busMinFare,
            onValueChange = { busMinFare = it },
            label = { Text("Min Indicative Fare (₹)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = busMaxFare,
            onValueChange = { busMaxFare = it },
            label = { Text("Max Indicative Fare (₹)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = busDuration,
            onValueChange = { busDuration = it },
            label = { Text("Trip Duration (e.g. 7h 30m)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = busTypicalCapacity,
            onValueChange = { busTypicalCapacity = it },
            label = { Text("Typical Capacity (e.g. 21 seats)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        // Verification Status & Active Status Row
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(DarkNavyCard, RoundedCornerShape(8.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Verification & Visibility", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Schedule Verification:", fontSize = 12.sp, color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf("OPERATOR_VERIFIED", "INDICATIVE").forEach { st ->
                FilterChip(
                  selected = busVerificationStatus == st,
                  onClick = { busVerificationStatus = st },
                  label = { Text(if (st == "OPERATOR_VERIFIED") "Verified" else "Indicative", fontSize = 10.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (st == "OPERATOR_VERIFIED") StatusGreen else AccentGold,
                    selectedLabelColor = DarkNavyBg,
                    containerColor = DarkNavySecondary,
                    labelColor = TextSecondary
                  )
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Route Active in Search:", fontSize = 12.sp, color = TextPrimary)
            Switch(
              checked = busIsActive,
              onCheckedChange = { busIsActive = it },
              colors = SwitchDefaults.colors(checkedThumbColor = PrimaryTeal, checkedTrackColor = DarkNavySecondary)
            )
          }
        }

        Divider(color = CardBorder)

        // SECTION 2: AMENITIES & STOPS
        Text("2. Bus Amenities & Boarding Points", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          availableAmenities.forEach { am ->
            val isSelected = selectedAmenities.contains(am)
            FilterChip(
              selected = isSelected,
              onClick = {
                if (isSelected) selectedAmenities.remove(am) else selectedAmenities.add(am)
              },
              label = { Text(am, fontSize = 11.sp) }
            )
          }
        }

        Text("Boarding Points (${boardingPoints.size}):", fontSize = 12.sp, color = TextSecondary)
        boardingPoints.forEachIndexed { idx, bp ->
          Text("• $bp", fontSize = 12.sp, color = TextPrimary)
        }

        Divider(color = CardBorder)

        // SECTION 3: MEDIA & PHOTOS
        Text("3. Fleet & Route Photos", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
        MediaManagerComponent(
          imagesList = imagesList,
          coverImageUrl = coverImageUrl,
          onCoverSelected = { coverImageUrl = it }
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val minF = busMinFare.toIntOrNull() ?: 500
          val maxF = busMaxFare.toIntOrNull() ?: minF
          if (busOpName.isBlank()) {
            Toast.makeText(context, "Please enter operator name", Toast.LENGTH_SHORT).show()
          } else {
            val newBus = BusItem(
              id = editingBus?.id ?: "sch_${System.currentTimeMillis()}",
              operatorId = editingBus?.operatorId ?: (RoamingRepository.currentOperatorId ?: "op_${busOpName.lowercase().replace(" ", "_")}"),
              operatorName = busOpName,
              busType = busType,
              origin = busOrigin,
              destination = busDest,
              departureTime = busDeptTime,
              arrivalTime = busArrTime,
              duration = busDuration,
              fareInr = minF,
              minFareInr = minF,
              maxFareInr = maxF,
              typicalCapacity = busTypicalCapacity,
              rating = editingBus?.rating ?: 4.5f,
              availableSeats = busAvailableSeats,
              templateId = selectedTemplateId,
              sourceStatus = busVerificationStatus,
              verificationStatus = busVerificationStatus,
              isActive = busIsActive,
              amenities = selectedAmenities.toList(),
              boardingPoints = boardingPoints.toList(),
              droppingPoints = droppingPoints.toList(),
              lastUpdated = "31 Oct 2026"
            )

            if (RoamingRepository.activeEnvironment == AppEnvironment.DEMO) {
              RoamingRepository.addOrUpdateBusSchedule(newBus)
              onSaved(newBus)
              Toast.makeText(context, "Demo simulation: bus schedule updated in session.", Toast.LENGTH_SHORT).show()
              onDismiss()
            } else {
              scope.launch {
                val res = RoamingRepository.upsertBusScheduleWithBackend(newBus)
                res.onSuccess { saved ->
                  onSaved(saved)
                  Toast.makeText(context, "Bus Schedule ${saved.origin} ➔ ${saved.destination} saved to backend!", Toast.LENGTH_SHORT).show()
                  onDismiss()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Failed to save bus schedule to backend.", Toast.LENGTH_LONG).show()
                }
              }
            }
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
      ) {
        Text("Save Schedule", color = DarkNavyBg, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
  )
}
