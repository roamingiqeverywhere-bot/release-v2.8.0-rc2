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
fun DestinationEditorDialog(
  editingDestination: Destination? = null,
  onDismiss: () -> Unit,
  onSaved: (Destination) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }

  var destName by remember { mutableStateOf(editingDestination?.name ?: "") }
  var destState by remember { mutableStateOf(editingDestination?.state ?: "Goa") }
  var destTagline by remember { mutableStateOf(editingDestination?.tagline ?: "Sun, Sand & Vibrant Nightlife") }
  var destDescription by remember { mutableStateOf(editingDestination?.description ?: "Famous for pristine beaches, Portuguese heritage architecture, water sports, and beach shacks.") }
  var destBestTime by remember { mutableStateOf(editingDestination?.bestTimeToVisit ?: "November to February") }
  var destCategory by remember { mutableStateOf(editingDestination?.category ?: "Beach") }
  var destDuration by remember { mutableStateOf(editingDestination?.duration ?: "3D/2N") }
  var destEstPrice by remember { mutableStateOf(editingDestination?.estimatedPrice?.toString() ?: "6000") }
  var destBudgetPerDay by remember { mutableStateOf(editingDestination?.sampleBudgetPerDay?.toString() ?: "3000") }

  // Attractions list
  val attractionsList = remember {
    mutableStateListOf<String>().apply {
      addAll(editingDestination?.attractions ?: listOf("Calangute Beach", "Baga Beach", "Fort Aguada", "Dudhsagar Waterfalls"))
    }
  }
  var newAttractionName by remember { mutableStateOf("") }
  var showAddAttractionModal by remember { mutableStateOf(false) }

  // Media Manager
  val imagesList = remember {
    mutableStateListOf<String>().apply {
      addAll(listOf(editingDestination?.imageUrl ?: "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800"))
    }
  }
  var coverImageUrl by remember { mutableStateOf(editingDestination?.imageUrl ?: imagesList.firstOrNull() ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(if (editingDestination == null) "Create Destination" else "Edit Destination", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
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
        Text("1. Destination Overview", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)

        OutlinedTextField(
          value = destName,
          onValueChange = { destName = it },
          label = { Text("Destination Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = destState,
            onValueChange = { destState = it },
            label = { Text("State / Region") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = destCategory,
            onValueChange = { destCategory = it },
            label = { Text("Category (Beach, Hills, Heritage)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        OutlinedTextField(
          value = destTagline,
          onValueChange = { destTagline = it },
          label = { Text("Short Tagline") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = destDescription,
          onValueChange = { destDescription = it },
          label = { Text("Full Description & Highlights") },
          minLines = 3,
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = destBestTime,
            onValueChange = { destBestTime = it },
            label = { Text("Best Time to Visit") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = destDuration,
            onValueChange = { destDuration = it },
            label = { Text("Recommended Duration") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedTextField(
            value = destEstPrice,
            onValueChange = { destEstPrice = it },
            label = { Text("Est. Trip Cost (₹)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = destBudgetPerDay,
            onValueChange = { destBudgetPerDay = it },
            label = { Text("Est. Daily Budget (₹)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }

        Divider(color = CardBorder)

        Text("2. Photos & Gallery Manager", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
        MediaManagerComponent(
          imagesList = imagesList,
          coverImageUrl = coverImageUrl,
          onCoverSelected = { coverImageUrl = it }
        )

        Divider(color = CardBorder)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("3. Key Attractions (${attractionsList.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PrimaryTeal)
          OutlinedButton(
            onClick = { showAddAttractionModal = true },
            border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Attraction", fontSize = 11.sp, color = PrimaryTeal)
          }
        }

        attractionsList.forEachIndexed { idx, attr ->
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
              Text(attr, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextPrimary)
              IconButton(onClick = { attractionsList.removeAt(idx) }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StatusRed, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isSaving,
        onClick = {
          if (destName.isBlank()) {
            Toast.makeText(context, "Please enter destination name", Toast.LENGTH_SHORT).show()
          } else {
            val finalCover = if (coverImageUrl.isNotBlank()) coverImageUrl else (imagesList.firstOrNull() ?: "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800")
            val newDest = Destination(
              id = editingDestination?.id ?: "dest_${System.currentTimeMillis()}",
              name = destName,
              state = destState,
              tagline = destTagline,
              description = destDescription,
              bestTimeToVisit = destBestTime,
              imageUrl = finalCover,
              attractions = attractionsList.toList(),
              sampleBudgetPerDay = destBudgetPerDay.toIntOrNull() ?: 3000,
              category = destCategory,
              duration = destDuration,
              estimatedPrice = destEstPrice.toIntOrNull() ?: 6000,
              rating = editingDestination?.rating ?: 4.8f
            )

            isSaving = true
            scope.launch {
              RoamingRepository.upsertDestinationWithBackend(newDest)
                .onSuccess { savedDest ->
                  isSaving = false
                  onSaved(savedDest)
                  Toast.makeText(context, "Destination ${savedDest.name} published to backend!", Toast.LENGTH_SHORT).show()
                  onDismiss()
                }
                .onFailure { err ->
                  isSaving = false
                  Toast.makeText(context, err.message ?: "Failed to publish destination", Toast.LENGTH_SHORT).show()
                }
            }
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
      ) {
        Text(if (isSaving) "Publishing..." else "Publish Destination", color = DarkNavyBg, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
  )

  if (showAddAttractionModal) {
    AlertDialog(
      onDismissRequest = { showAddAttractionModal = false },
      title = { Text("Add Attraction", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        OutlinedTextField(
          value = newAttractionName,
          onValueChange = { newAttractionName = it },
          label = { Text("Attraction Name (e.g. Fort Aguada)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (newAttractionName.isNotBlank()) {
              attractionsList.add(newAttractionName)
              newAttractionName = ""
              showAddAttractionModal = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Add", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = { TextButton(onClick = { showAddAttractionModal = false }) { Text("Cancel") } }
    )
  }
}
