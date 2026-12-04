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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageEditorDialog(
  editingPackage: TravelPackage? = null,
  onDismiss: () -> Unit,
  onSaved: (TravelPackage) -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }

  var pkgTitle by remember { mutableStateOf(editingPackage?.title ?: "") }
  var pkgDest by remember { mutableStateOf(editingPackage?.destination ?: "Goa") }
  var pkgCategory by remember { mutableStateOf(editingPackage?.category ?: "Adventure") }
  var pkgDuration by remember { mutableStateOf(editingPackage?.durationDays?.toString() ?: "3") }
  var pkgPrice by remember { mutableStateOf(editingPackage?.priceInr?.toString() ?: "8500") }
  var pkgMaxGroup by remember { mutableStateOf(editingPackage?.maxGroupSize?.toString() ?: "15") }
  var pkgOrganizer by remember { mutableStateOf(editingPackage?.organizer ?: "RoamingIQ Official") }

  // Day-by-Day Itinerary Builder
  val itineraryList = remember {
    mutableStateListOf<String>().apply {
      addAll(editingPackage?.itineraryDays ?: listOf(
        "Day 1: Arrival, Check-In & North Goa Beach Walk",
        "Day 2: South Goa Heritage, spice plantation tour & sunset boat cruise",
        "Day 3: Water sports activity & Departure"
      ))
    }
  }
  var newDayTitle by remember { mutableStateOf("") }
  var showAddDayModal by remember { mutableStateOf(false) }

  // Inclusions & Exclusions
  val inclusionsList = remember {
    mutableStateListOf<String>().apply {
      addAll(editingPackage?.inclusions ?: listOf("3-Star Resort Stay", "Daily Breakfast & Dinner", "Guided AC Transport", "Watersports Voucher"))
    }
  }

  val exclusionsList = remember {
    mutableStateListOf<String>().apply {
      addAll(editingPackage?.exclusions ?: listOf("Flight / Train Tickets", "Personal Expenses", "Camera Fees"))
    }
  }

  // Media Manager
  val imagesList = remember {
    mutableStateListOf<String>().apply {
      addAll(listOf(editingPackage?.imageUrl ?: "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800"))
    }
  }
  var coverImageUrl by remember { mutableStateOf(editingPackage?.imageUrl ?: imagesList.firstOrNull() ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(if (editingPackage == null) "Create Travel Package" else "Edit Travel Package", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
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
        Text("1. Package Overview", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)

        OutlinedTextField(
          value = pkgTitle,
          onValueChange = { pkgTitle = it },
          label = { Text("Package Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = pkgDest,
            onValueChange = { pkgDest = it },
            label = { Text("Destination") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = pkgCategory,
            onValueChange = { pkgCategory = it },
            label = { Text("Category (Adventure, Trekking)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = pkgPrice,
            onValueChange = { pkgPrice = it },
            label = { Text("Price per Person (₹)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = pkgDuration,
            onValueChange = { pkgDuration = it },
            label = { Text("Duration (Days)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = pkgMaxGroup,
            onValueChange = { pkgMaxGroup = it },
            label = { Text("Max Group Size") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = pkgOrganizer,
            onValueChange = { pkgOrganizer = it },
            label = { Text("Organizer Name") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Divider(color = CardBorder)

        // SECTION 2: DAY-BY-DAY ITINERARY BUILDER
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("2. Day-by-Day Itinerary (${itineraryList.size} Days)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
          OutlinedButton(
            onClick = { showAddDayModal = true },
            border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Day", fontSize = 11.sp, color = PrimaryTeal)
          }
        }

        itineraryList.forEachIndexed { idx, dayText ->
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
              Text(dayText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = TextPrimary, modifier = Modifier.weight(1f))
              IconButton(onClick = { itineraryList.removeAt(idx) }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete Day", tint = StatusRed, modifier = Modifier.size(16.dp))
              }
            }
          }
        }

        Divider(color = CardBorder)

        // SECTION 3: INCLUSIONS & EXCLUSIONS
        Text("3. Inclusions & Exclusions", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
        Text("Inclusions: ${inclusionsList.joinToString(" • ")}", fontSize = 12.sp, color = TextSecondary)
        Text("Exclusions: ${exclusionsList.joinToString(" • ")}", fontSize = 12.sp, color = TextMuted)

        Divider(color = CardBorder)

        // SECTION 4: PHOTOS & GALLERY
        Text("4. Package Photos & Media", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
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
          if (pkgTitle.isBlank() || pkgPrice.toIntOrNull() == null) {
            Toast.makeText(context, "Please enter package title and valid price", Toast.LENGTH_SHORT).show()
          } else if (!isSaving) {
            isSaving = true
            val finalCover = if (coverImageUrl.isNotBlank()) coverImageUrl else (imagesList.firstOrNull() ?: "")
            val newPkg = TravelPackage(
              id = editingPackage?.id ?: "pkg_${System.currentTimeMillis()}",
              title = pkgTitle.trim(),
              destination = pkgDest.trim(),
              durationDays = pkgDuration.toIntOrNull() ?: 3,
              priceInr = pkgPrice.toInt(),
              category = pkgCategory.trim(),
              organizer = pkgOrganizer.trim(),
              imageUrl = finalCover,
              includesStay = true,
              includesTransport = true,
              maxGroupSize = pkgMaxGroup.toIntOrNull() ?: 15,
              bookedCount = editingPackage?.bookedCount ?: 0,
              isRoamingIQOrganized = true,
              itineraryDays = itineraryList.toList(),
              inclusions = inclusionsList.toList(),
              exclusions = exclusionsList.toList()
            )
            coroutineScope.launch {
              val res = RoamingRepository.createOrUpdatePackageWithBackend(
                pkg = newPkg,
                isEdit = editingPackage != null
              )
              isSaving = false
              res.onSuccess { savedPkg ->
                onSaved(savedPkg)
                Toast.makeText(context, "Package ${savedPkg.title} saved on backend!", Toast.LENGTH_SHORT).show()
                onDismiss()
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Unable to save package.", Toast.LENGTH_LONG).show()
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
          Text("Publish Package", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } }
  )

  if (showAddDayModal) {
    AlertDialog(
      onDismissRequest = { showAddDayModal = false },
      title = { Text("Add Itinerary Day", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        OutlinedTextField(
          value = newDayTitle,
          onValueChange = { newDayTitle = it },
          label = { Text("Day Schedule (e.g. Day 4: Spice Plantation & Waterfalls)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (newDayTitle.isNotBlank()) {
              itineraryList.add(newDayTitle)
              newDayTitle = ""
              showAddDayModal = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Add", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = { TextButton(onClick = { showAddDayModal = false }) { Text("Cancel") } }
    )
  }
}
