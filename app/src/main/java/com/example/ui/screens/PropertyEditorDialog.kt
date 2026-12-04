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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PropertyEditorDialog(
  editingStay: StayItem? = null,
  actorRole: String = "ADMIN", // "ADMIN" or "OPERATOR"
  actorOperatorId: String = "op_beachhouse",
  onDismiss: () -> Unit,
  onSaved: (StayItem) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var propName by remember { mutableStateOf(editingStay?.name ?: "") }
  var propCategory by remember { mutableStateOf(editingStay?.category ?: "Hotel") }
  var propCity by remember { mutableStateOf(editingStay?.city ?: "Goa") }
  var propState by remember { mutableStateOf(editingStay?.state ?: "Goa") }
  var propFullAddress by remember { mutableStateOf(editingStay?.fullAddress ?: "Calangute Beach Road, North Goa") }
  var propPinCode by remember { mutableStateOf(editingStay?.pinCode ?: "403516") }
  var propPrice by remember { mutableStateOf(editingStay?.pricePerNightInr?.toString() ?: "2500") }
  var propOperatorId by remember { mutableStateOf(editingStay?.assignedOperatorId ?: actorOperatorId) }
  var propDescription by remember { mutableStateOf(editingStay?.description ?: "Boutique coastal property with modern rooms, tropical garden, fast Wi-Fi and direct beach access.") }
  var propCheckIn by remember { mutableStateOf(editingStay?.checkInTime ?: "2:00 PM") }
  var propCheckOut by remember { mutableStateOf(editingStay?.checkOutTime ?: "11:00 AM") }
  var propPolicies by remember { mutableStateOf(editingStay?.policies ?: "Free cancellation up to 48 hours before check-in.") }
  var propStarCategory by remember { mutableIntStateOf(editingStay?.starCategory ?: 4) }
  var propPublicationStatus by remember { mutableStateOf(editingStay?.publicationStatus ?: if (actorRole == "ADMIN") "PUBLISHED" else "PENDING_APPROVAL") }

  // Amenities selection
  val availableAmenitiesList = listOf("Wi-Fi", "Swimming Pool", "Breakfast", "Air Conditioning", "Parking", "Power Backup", "Gym", "Spa", "Pet-Friendly", "Beach Access", "Elevator")
  val selectedAmenities = remember {
    mutableStateListOf<String>().apply {
      addAll(editingStay?.amenities ?: listOf("Wi-Fi", "Swimming Pool", "Breakfast", "Air Conditioning"))
    }
  }

  // Photos List & Cover Selection
  val imagesList = remember {
    mutableStateListOf<String>().apply {
      addAll(editingStay?.images ?: listOf(editingStay?.imageUrl ?: "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800"))
    }
  }
  var coverImageUrl by remember { mutableStateOf(editingStay?.imageUrl ?: imagesList.firstOrNull() ?: "") }

  // Rooms List
  val roomsList = remember {
    mutableStateListOf<RoomOption>().apply {
      addAll(editingStay?.rooms ?: listOf(
        RoomOption(id = "r1_${System.currentTimeMillis()}", name = "Deluxe Sea View Room", guests = "2 Guests", bedType = "King Bed", pricePerNightInr = propPrice.toIntOrNull() ?: 2500, availableCount = 4),
        RoomOption(id = "r2_${System.currentTimeMillis()}", name = "Executive Suite", guests = "2 Adults + 1 Child", bedType = "King Bed + Sofa Bed", pricePerNightInr = (propPrice.toIntOrNull() ?: 2500) + 1200, availableCount = 2)
      ))
    }
  }

  // Room Editor Sub-modal
  var showAddRoomModal by remember { mutableStateOf(false) }
  var newRoomName by remember { mutableStateOf("") }
  var newRoomTypeCategory by remember { mutableStateOf("ROOM") } // ROOM or BED
  var newRoomBedType by remember { mutableStateOf("King Bed") }
  var newRoomGuests by remember { mutableStateOf("2 Adults") }
  var newRoomPrice by remember { mutableStateOf("2500") }
  var newRoomUnits by remember { mutableStateOf("4") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(if (editingStay == null) "Create Property Listing" else "Edit Property Listing", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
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
        // SECTION 1: BASIC INFORMATION
        Text("1. Basic Property Details", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)

        OutlinedTextField(
          value = propName,
          onValueChange = { propName = it },
          label = { Text("Property Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = propCategory,
            onValueChange = { propCategory = it },
            label = { Text("Category (Hotel, Resort, Villa, Hostel)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = propPrice,
            onValueChange = { propPrice = it },
            label = { Text("Base Rate (₹)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = propCity,
            onValueChange = { propCity = it },
            label = { Text("City") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = propState,
            onValueChange = { propState = it },
            label = { Text("State") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        OutlinedTextField(
          value = propFullAddress,
          onValueChange = { propFullAddress = it },
          label = { Text("Full Address") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = propDescription,
          onValueChange = { propDescription = it },
          label = { Text("Property Description") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth()
        )

        if (actorRole == "ADMIN") {
          OutlinedTextField(
            value = propOperatorId,
            onValueChange = { propOperatorId = it },
            label = { Text("Assigned Operator Account ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }

        Divider(color = CardBorder)

        // SECTION 2: FACILITIES & POLICIES
        Text("2. Amenities & Policies", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)

        Text("Select Property Amenities:", fontSize = 12.sp, color = TextSecondary)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          availableAmenitiesList.forEach { am ->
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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = propCheckIn,
            onValueChange = { propCheckIn = it },
            label = { Text("Check-In Time") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = propCheckOut,
            onValueChange = { propCheckOut = it },
            label = { Text("Check-Out Time") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        OutlinedTextField(
          value = propPolicies,
          onValueChange = { propPolicies = it },
          label = { Text("Cancellation & House Policies") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Divider(color = CardBorder)

        // SECTION 3: MEDIA & GALLERY MANAGER
        Text("3. Photos & Media Gallery", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
        MediaManagerComponent(
          imagesList = imagesList,
          coverImageUrl = coverImageUrl,
          onCoverSelected = { coverImageUrl = it }
        )

        Divider(color = CardBorder)

        // SECTION 4: ROOM / ACCOMMODATION UNITS
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("4. Configured Room Types (${roomsList.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
          OutlinedButton(
            onClick = { showAddRoomModal = true },
            border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Room", fontSize = 11.sp, color = PrimaryTeal)
          }
        }

        roomsList.forEachIndexed { idx, rm ->
          Surface(
            color = DarkNavyCard,
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(10.dp).fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(rm.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextPrimary)
                Text("Rate: ₹${rm.pricePerNightInr}/nt • Bed: ${rm.bedType} • Units: ${rm.availableCount}", fontSize = 11.sp, color = TextSecondary)
              }
              IconButton(onClick = { roomsList.removeAt(idx) }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete Room", tint = StatusRed, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            savePropertyData(
              scope = scope,
              status = "DRAFT",
              editingStay = editingStay,
              propName = propName,
              propCategory = propCategory,
              propCity = propCity,
              propState = propState,
              propFullAddress = propFullAddress,
              propPinCode = propPinCode,
              propPrice = propPrice,
              propOperatorId = propOperatorId,
              propDescription = propDescription,
              propCheckIn = propCheckIn,
              propCheckOut = propCheckOut,
              propPolicies = propPolicies,
              propStarCategory = propStarCategory,
              selectedAmenities = selectedAmenities,
              imagesList = imagesList,
              coverImageUrl = coverImageUrl,
              roomsList = roomsList,
              actorRole = actorRole,
              actorOperatorId = actorOperatorId,
              onSaved = onSaved,
              onDismiss = onDismiss,
              context = context
            )
          }
        ) {
          Text("Save Draft", color = TextSecondary)
        }

        Button(
          onClick = {
            if (propName.isBlank() || propPrice.toIntOrNull() == null) {
              Toast.makeText(context, "Please provide property name and valid price", Toast.LENGTH_SHORT).show()
            } else {
              savePropertyData(
                scope = scope,
                status = if (actorRole == "ADMIN") "PUBLISHED" else "PENDING_APPROVAL",
                editingStay = editingStay,
                propName = propName,
                propCategory = propCategory,
                propCity = propCity,
                propState = propState,
                propFullAddress = propFullAddress,
                propPinCode = propPinCode,
                propPrice = propPrice,
                propOperatorId = propOperatorId,
                propDescription = propDescription,
                propCheckIn = propCheckIn,
                propCheckOut = propCheckOut,
                propPolicies = propPolicies,
                propStarCategory = propStarCategory,
                selectedAmenities = selectedAmenities,
                imagesList = imagesList,
                coverImageUrl = coverImageUrl,
                roomsList = roomsList,
                actorRole = actorRole,
                actorOperatorId = actorOperatorId,
                onSaved = onSaved,
                onDismiss = onDismiss,
                context = context
              )
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Publish Property", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )

  // Sub-modal: Add Room Type
  if (showAddRoomModal) {
    AlertDialog(
      onDismissRequest = { showAddRoomModal = false },
      title = { Text("Add Room / Accommodation Unit", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = newRoomName, onValueChange = { newRoomName = it }, label = { Text("Room Name (e.g. Deluxe Sea View)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = newRoomBedType, onValueChange = { newRoomBedType = it }, label = { Text("Bed Type (e.g. King Bed)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newRoomPrice, onValueChange = { newRoomPrice = it }, label = { Text("Rate (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = newRoomUnits, onValueChange = { newRoomUnits = it }, label = { Text("Units Count") }, singleLine = true, modifier = Modifier.weight(1f))
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newRoomName.isNotBlank() && newRoomPrice.toIntOrNull() != null) {
              roomsList.add(
                RoomOption(
                  id = "r_${System.currentTimeMillis()}",
                  name = newRoomName,
                  guests = newRoomGuests,
                  bedType = newRoomBedType,
                  pricePerNightInr = newRoomPrice.toInt(),
                  availableCount = newRoomUnits.toIntOrNull() ?: 4,
                  roomTypeCategory = newRoomTypeCategory
                )
              )
              showAddRoomModal = false
              newRoomName = ""
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Add Room", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = { TextButton(onClick = { showAddRoomModal = false }) { Text("Cancel") } }
    )
  }
}

private fun savePropertyData(
  scope: CoroutineScope,
  status: String,
  editingStay: StayItem?,
  propName: String,
  propCategory: String,
  propCity: String,
  propState: String,
  propFullAddress: String,
  propPinCode: String,
  propPrice: String,
  propOperatorId: String,
  propDescription: String,
  propCheckIn: String,
  propCheckOut: String,
  propPolicies: String,
  propStarCategory: Int,
  selectedAmenities: List<String>,
  imagesList: List<String>,
  coverImageUrl: String,
  roomsList: List<RoomOption>,
  actorRole: String,
  actorOperatorId: String,
  onSaved: (StayItem) -> Unit,
  onDismiss: () -> Unit,
  context: android.content.Context
) {
  val finalCover = if (coverImageUrl.isNotBlank()) coverImageUrl else (imagesList.firstOrNull() ?: "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800")
  val finalStay = StayItem(
    id = editingStay?.id ?: "stay_${System.currentTimeMillis()}",
    operatorId = propOperatorId,
    name = propName,
    category = propCategory,
    location = "$propCity, $propState",
    pricePerNightInr = propPrice.toIntOrNull() ?: 2500,
    rating = editingStay?.rating ?: 4.8f,
    reviewsCount = editingStay?.reviewsCount ?: 120,
    imageUrl = finalCover,
    images = imagesList.ifEmpty { listOf(finalCover) },
    amenities = selectedAmenities.ifEmpty { listOf("Wi-Fi", "AC") },
    rooms = roomsList.toMutableList(),
    policies = propPolicies,
    fullAddress = propFullAddress,
    description = propDescription,
    city = propCity,
    state = propState,
    pinCode = propPinCode,
    checkInTime = propCheckIn,
    checkOutTime = propCheckOut,
    starCategory = propStarCategory,
    createdBy = actorRole.lowercase(),
    assignedOperatorId = propOperatorId,
    publicationStatus = status,
    isApproved = (status == "PUBLISHED")
  )

  if (RoamingRepository.activeEnvironment == AppEnvironment.DEMO) {
    if (editingStay == null) {
      RoamingRepository.createProperty(finalStay, actorRole, actorOperatorId)
    } else {
      RoamingRepository.updateProperty(finalStay.id, finalStay, actorRole, actorOperatorId)
    }
    onSaved(finalStay)
    Toast.makeText(context, "Demo simulation: property updated in session ($status).", Toast.LENGTH_SHORT).show()
    onDismiss()
  } else {
    scope.launch {
      val res = RoamingRepository.upsertStayWithBackend(finalStay)
      res.onSuccess { saved ->
        onSaved(saved)
        Toast.makeText(context, "Property ${saved.name} saved to backend ($status)!", Toast.LENGTH_SHORT).show()
        onDismiss()
      }.onFailure { err ->
        Toast.makeText(context, err.message ?: "Failed to save property to backend ($status).", Toast.LENGTH_LONG).show()
      }
    }
  }
}
