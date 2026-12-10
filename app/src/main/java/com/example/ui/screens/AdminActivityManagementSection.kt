package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.example.data.ActivityItem
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

fun LazyListScope.adminActivityManagementSection(
  activitiesList: List<ActivityItem> = RoamingRepository.activities,
  selectedCategory: String,
  onCategorySelected: (String) -> Unit,
  onAddActivity: () -> Unit,
  onEditActivity: (ActivityItem) -> Unit
) {
  item {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Activity & Experience Management", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          Text("${activitiesList.size} curated activities listed", fontSize = 11.sp, color = TextSecondary)
        }
        Button(
          onClick = onAddActivity,
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("admin_add_activity_button")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Add Activity", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }

      // Filter chips
      val categories = listOf("All", "Water Sports", "Trekking", "Adventure", "Heritage", "Sightseeing")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        categories.forEach { cat ->
          val isSel = selectedCategory == cat
          FilterChip(
            selected = isSel,
            onClick = { onCategorySelected(cat) },
            label = { Text(cat, fontSize = 11.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = PrimaryTeal,
              selectedLabelColor = DarkNavyBg,
              containerColor = DarkNavyCard,
              labelColor = TextSecondary
            )
          )
        }
      }
    }
  }

  val filtered = if (selectedCategory == "All") activitiesList
  else activitiesList.filter { it.category.equals(selectedCategory, ignoreCase = true) }

  items(filtered, key = { it.id }) { act ->
    val cardContext = LocalContext.current
    val cardScope = rememberCoroutineScope()
    var isMutating by remember(act.id) { mutableStateOf(false) }

    Card(
      shape = RoundedCornerShape(14.dp),
      colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
      border = BorderStroke(1.dp, CardBorder),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("admin_activity_${act.id}")
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(act.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
            Text("${act.location} • ${act.duration} • ₹${act.discountedPriceInr}", fontSize = 12.sp, color = TextSecondary)
          }

          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (act.isExternallyVerified) StatusGreen.copy(alpha = 0.2f) else AccentGold.copy(alpha = 0.2f),
            modifier = Modifier.clickable(enabled = !isMutating) {
              isMutating = true
              cardScope.launch {
                val updated = act.copy(isExternallyVerified = !act.isExternallyVerified)
                val res = RoamingRepository.createOrUpdateActivityWithBackend(updated, isEdit = true)
                isMutating = false
                res.onFailure { err ->
                  Toast.makeText(cardContext, err.message ?: "Unable to update activity.", Toast.LENGTH_LONG).show()
                }
              }
            }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Icon(
                if (act.isExternallyVerified) Icons.Default.Verified else Icons.Default.Schedule,
                contentDescription = null,
                tint = if (act.isExternallyVerified) StatusGreen else AccentGold,
                modifier = Modifier.size(12.dp)
              )
              Text(
                if (act.isExternallyVerified) "Verified Live" else "Admin Managed",
                color = if (act.isExternallyVerified) StatusGreen else AccentGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Slots: ${act.availableSlots}/${act.maxCapacity} • ${act.category}", fontSize = 11.sp, color = PrimaryTeal)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
              onClick = { onEditActivity(act) },
              enabled = !isMutating,
              border = BorderStroke(1.dp, PrimaryTeal),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Text("Edit", color = PrimaryTeal, fontSize = 11.sp)
            }
            OutlinedButton(
              onClick = {
                isMutating = true
                cardScope.launch {
                  val res = RoamingRepository.deleteActivityWithBackend(act.id)
                  isMutating = false
                  res.onSuccess {
                    Toast.makeText(cardContext, "Activity deleted", Toast.LENGTH_SHORT).show()
                  }.onFailure { err ->
                    Toast.makeText(cardContext, err.message ?: "Unable to delete activity.", Toast.LENGTH_LONG).show()
                  }
                }
              },
              enabled = !isMutating,
              border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.6f)),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Text("Delete", color = StatusRed, fontSize = 11.sp)
            }
          }
        }
      }
    }
  }
}

@Composable
fun ActivityEditorDialog(
  editingActivity: ActivityItem?,
  onDismiss: () -> Unit,
  onSaved: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }
  var title by remember { mutableStateOf(editingActivity?.title ?: "") }
  var category by remember { mutableStateOf(editingActivity?.category ?: "Water Sports") }
  var location by remember { mutableStateOf(editingActivity?.location ?: "Goa") }
  var duration by remember { mutableStateOf(editingActivity?.duration ?: "2 Hours") }
  var price by remember { mutableStateOf(editingActivity?.priceInr?.toString() ?: "1499") }
  var slots by remember { mutableStateOf(editingActivity?.availableSlots?.toString() ?: "15") }
  var isVerified by remember { mutableStateOf(editingActivity?.isExternallyVerified ?: true) }
  var description by remember { mutableStateOf(editingActivity?.description ?: "Guided coastal and water experience with safety certified instructors.") }
  var validationError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = {
      Text(if (editingActivity == null) "Add New Activity" else "Edit Activity", fontWeight = FontWeight.Bold, color = TextPrimary)
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        validationError?.let { err ->
          Surface(
            color = StatusRed.copy(alpha = 0.15f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StatusRed)
          ) {
            Text(err, color = StatusRed, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it; validationError = null },
          label = { Text("Activity Title") },
          modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = category,
            onValueChange = { category = it; validationError = null },
            label = { Text("Category") },
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = location,
            onValueChange = { location = it; validationError = null },
            label = { Text("Location") },
            modifier = Modifier.weight(1f)
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = price,
            onValueChange = { price = it; validationError = null },
            label = { Text("Price (INR)") },
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = duration,
            onValueChange = { duration = it; validationError = null },
            label = { Text("Duration") },
            modifier = Modifier.weight(1f)
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = slots,
            onValueChange = { slots = it; validationError = null },
            label = { Text("Max Slots") },
            modifier = Modifier.weight(1f)
          )
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Checkbox(checked = isVerified, onCheckedChange = { isVerified = it })
            Text("Verified Live", fontSize = 12.sp, color = TextPrimary)
          }
        }
        if (isVerified) {
          Text(
            "Verified Live requires certified instructor, safety gear checklist & licensed operator.",
            fontSize = 10.sp,
            color = TealAccent
          )
        }
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description") },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 3
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (title.isBlank()) {
            validationError = "Please enter activity title."
            return@Button
          }
          if (location.isBlank()) {
            validationError = "Please enter activity location."
            return@Button
          }
          val priceVal = price.toIntOrNull()
          if (priceVal == null || priceVal <= 0) {
            validationError = "Please enter a valid price in INR (> 0)."
            return@Button
          }
          val slotsVal = slots.toIntOrNull()
          if (slotsVal == null || slotsVal <= 0) {
            validationError = "Please enter valid capacity slots (> 0)."
            return@Button
          }

          if (!isSaving) {
            isSaving = true
            validationError = null
            val candidate = if (editingActivity == null) {
              ActivityItem(
                id = "act_${System.currentTimeMillis()}",
                title = title.trim(),
                category = category.trim(),
                location = location.trim(),
                duration = duration.trim(),
                priceInr = priceVal,
                difficulty = "Moderate",
                imageUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800",
                description = description.trim(),
                isExternallyVerified = isVerified,
                availableSlots = slotsVal,
                maxCapacity = slotsVal
              )
            } else {
              editingActivity.copy(
                title = title.trim(),
                category = category.trim(),
                location = location.trim(),
                duration = duration.trim(),
                priceInr = priceVal,
                description = description.trim(),
                isExternallyVerified = isVerified,
                availableSlots = slotsVal
              )
            }
            coroutineScope.launch {
              val res = RoamingRepository.createOrUpdateActivityWithBackend(candidate, isEdit = editingActivity != null)
              isSaving = false
              res.onSuccess {
                Toast.makeText(context, if (editingActivity == null) "Activity added!" else "Activity updated!", Toast.LENGTH_SHORT).show()
                onSaved()
              }.onFailure { err ->
                validationError = err.message ?: "Unable to save activity."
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
          Text("Save", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}
