package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
  val scope = rememberCoroutineScope()
  var isSaving by remember { mutableStateOf(false) }
  var section by remember { mutableIntStateOf(0) }

  var title by remember { mutableStateOf(editingPackage?.title.orEmpty()) }
  var destination by remember { mutableStateOf(editingPackage?.destination.orEmpty()) }
  var origin by remember { mutableStateOf(editingPackage?.origin ?: "Pune") }
  var category by remember { mutableStateOf(editingPackage?.category ?: "Adventure") }
  var description by remember { mutableStateOf(editingPackage?.description.orEmpty()) }
  var durationDays by remember { mutableStateOf((editingPackage?.durationDays ?: 3).toString()) }
  var durationNights by remember { mutableStateOf((editingPackage?.durationNights ?: ((editingPackage?.durationDays ?: 3) - 1).coerceAtLeast(0)).toString()) }
  var price by remember { mutableStateOf((editingPackage?.priceInr ?: 0).toString()) }
  var discountedPrice by remember { mutableStateOf((editingPackage?.discountedPriceInr ?: 0).toString()) }
  var minGroup by remember { mutableStateOf((editingPackage?.minGroupSize ?: 1).toString()) }
  var maxGroup by remember { mutableStateOf((editingPackage?.maxGroupSize ?: 15).toString()) }
  var bookingDeadline by remember { mutableStateOf((editingPackage?.bookingDeadlineDays ?: 3).toString()) }
  var coverUrl by remember { mutableStateOf(editingPackage?.imageUrl.orEmpty()) }
  var cancellation by remember { mutableStateOf(editingPackage?.cancellationPolicy ?: "Free cancellation up to 7 days before departure.") }
  var status by remember { mutableStateOf(editingPackage?.status ?: "DRAFT") }
  var includeTransport by remember { mutableStateOf(editingPackage?.includesTransport ?: true) }
  var includeStay by remember { mutableStateOf(editingPackage?.includesStay ?: true) }
  var featured by remember { mutableStateOf(editingPackage?.isFeatured ?: false) }
  var trending by remember { mutableStateOf(editingPackage?.isTrending ?: false) }
  var recommended by remember { mutableStateOf(editingPackage?.isRecommended ?: false) }

  val itinerary = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.itineraryDays ?: listOf("Day 1: Arrival and check-in", "Day 2: Local sightseeing", "Day 3: Return journey")) } }
  val inclusions = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.inclusions ?: emptyList()) } }
  val exclusions = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.exclusions ?: emptyList()) } }
  val highlights = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.highlights ?: emptyList()) } }
  val terms = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.terms ?: emptyList()) } }
  val gallery = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.galleryUrls ?: listOfNotNull(editingPackage?.imageUrl?.takeIf { it.isNotBlank() })) } }
  val departures = remember { mutableStateListOf<String>().apply { addAll(editingPackage?.departures?.map { it.departureDate } ?: emptyList()) } }

  fun validNumber(value: String, min: Int = 0) = value.toIntOrNull()?.takeIf { it >= min }
  fun sectionTitle(index: Int) = listOf("Basic Details", "Itinerary", "Transport", "Stays", "Pricing & Inventory", "Media & Content", "Review & Publish")[index]

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
          Text(if (editingPackage == null) "Create Travel Package" else "Edit Travel Package", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
          Text("Section ${section + 1} of 7 · ${sectionTitle(section)}", color = PrimaryTeal, fontSize = 12.sp)
        }
        IconButton(onClick = onDismiss, enabled = !isSaving) { Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary) }
      }
    },
    text = {
      Column(
        Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        LinearProgressIndicator(progress = { (section + 1) / 7f }, modifier = Modifier.fillMaxWidth(), color = PrimaryTeal)
        when (section) {
          0 -> {
            PackageField(title, { title = it }, "Package title")
            PackageField(destination, { destination = it }, "Destination")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PackageField(origin, { origin = it }, "Departure city", Modifier.weight(1f))
              PackageField(category, { category = it }, "Category", Modifier.weight(1f))
            }
            PackageField(description, { description = it }, "Description", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PackageField(durationDays, { durationDays = it.filter(Char::isDigit) }, "Days", Modifier.weight(1f))
              PackageField(durationNights, { durationNights = it.filter(Char::isDigit) }, "Nights", Modifier.weight(1f))
            }
          }
          1 -> {
            Text("Add each day's schedule in visit order.", color = TextSecondary, fontSize = 12.sp)
            itinerary.forEachIndexed { index, day ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                PackageField(day, { itinerary[index] = it }, "Day ${index + 1}", Modifier.weight(1f), singleLine = false)
                TextButton(onClick = { itinerary.removeAt(index) }) { Text("Remove", color = StatusRed) }
              }
            }
            AddListItemButton("Add itinerary day") { itinerary.add("Day ${itinerary.size + 1}: ") }
            Text("Highlights", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            EditableStringList(highlights, "Add highlight")
          }
          2 -> {
            Text("Transport arrangements", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(includeTransport, { includeTransport = it })
              Text("Transport included in package", color = TextPrimary)
            }
            Text("Describe transport type, pickup and drop details in inclusions.", color = TextSecondary, fontSize = 12.sp)
            EditableStringList(inclusions, "Add transport / package inclusion")
          }
          3 -> {
            Text("Stay arrangements", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(includeStay, { includeStay = it })
              Text("Accommodation included in package", color = TextPrimary)
            }
            Text("Add property category, room sharing and meal details as inclusions.", color = TextSecondary, fontSize = 12.sp)
            Text("Exclusions", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            EditableStringList(exclusions, "Add exclusion")
            PackageField(cancellation, { cancellation = it }, "Cancellation policy", singleLine = false)
          }
          4 -> {
            Text("All prices are in INR per person.", color = TextSecondary, fontSize = 12.sp)
            PackageField(price, { price = it.filter(Char::isDigit) }, "Base price (₹)")
            PackageField(discountedPrice, { discountedPrice = it.filter(Char::isDigit) }, "Offer price (₹)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PackageField(minGroup, { minGroup = it.filter(Char::isDigit) }, "Minimum group", Modifier.weight(1f))
              PackageField(maxGroup, { maxGroup = it.filter(Char::isDigit) }, "Maximum group", Modifier.weight(1f))
            }
            PackageField(bookingDeadline, { bookingDeadline = it.filter(Char::isDigit) }, "Booking deadline (days before departure)")
            Text("Departure dates (YYYY-MM-DD)", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            EditableStringList(departures, "Add departure date")
            Text("Terms & conditions", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            EditableStringList(terms, "Add term")
          }
          5 -> {
            PackageField(coverUrl, { coverUrl = it }, "Cover image HTTPS URL")
            Text("Gallery image URLs", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            EditableStringList(gallery, "Add image URL")
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(featured, { featured = it })
              Text("Featured package", color = TextPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(trending, { trending = it })
              Text("Trending package", color = TextPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(recommended, { recommended = it })
              Text("Recommended package", color = TextPrimary)
            }
          }
          6 -> {
            Text(title.ifBlank { "Untitled package" }, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("$destination · $durationDays days / $durationNights nights", color = TextSecondary)
            Text("₹${discountedPrice.ifBlank { price }} per person", color = RoamingOrange, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("Group size: ${minGroup.ifBlank { "1" }}–${maxGroup.ifBlank { "15" }} · Departure dates: ${departures.size}", color = TextSecondary)
            Text("Itinerary: ${itinerary.size} days · Gallery: ${gallery.size} images", color = TextSecondary)
            Text("Publishing", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(selected = status == "DRAFT", onClick = { status = "DRAFT" }, label = { Text("Save draft") })
              FilterChip(selected = status == "PUBLISHED", onClick = { status = "PUBLISHED" }, label = { Text("Publish") })
            }
            Text("Publishing makes this package visible to travellers. Save as draft if details are not final.", color = TextSecondary, fontSize = 12.sp)
          }
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (section > 0) TextButton(onClick = { section-- }, enabled = !isSaving) { Text("Back") }
        if (section < 6) {
          Button(onClick = { section++ }, colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)) { Text("Next", color = DarkNavyBg) }
        } else {
          Button(
            enabled = !isSaving,
            onClick = {
              val base = validNumber(price, 1)
              val offer = validNumber(discountedPrice, 0) ?: 0
              val days = validNumber(durationDays, 1)
              val nights = validNumber(durationNights, 0)
              val minPax = validNumber(minGroup, 1)
              val maxPax = validNumber(maxGroup, 1)
              if (title.isBlank() || destination.isBlank() || base == null || days == null || nights == null || minPax == null || maxPax == null || maxPax < minPax) {
                Toast.makeText(context, "Check title, destination, prices, duration and group-size values.", Toast.LENGTH_LONG).show()
                return@Button
              }
              if (offer > 0 && offer > base) {
                Toast.makeText(context, "Offer price cannot exceed base price.", Toast.LENGTH_LONG).show()
                return@Button
              }
              if (coverUrl.isNotBlank() && !coverUrl.startsWith("https://")) {
                Toast.makeText(context, "Cover image URL must start with https://.", Toast.LENGTH_LONG).show()
                return@Button
              }
              isSaving = true
              val pkg = TravelPackage(
                id = editingPackage?.id ?: "pkg_${System.currentTimeMillis()}",
                title = title.trim(),
                destination = destination.trim(),
                durationDays = days,
                priceInr = base,
                category = category.trim().ifBlank { "Explore" },
                organizer = editingPackage?.organizer ?: "RoamingIQ Official",
                imageUrl = coverUrl.trim(),
                includesStay = includeStay,
                includesTransport = includeTransport,
                maxGroupSize = maxPax,
                bookedCount = editingPackage?.bookedCount ?: 0,
                isRoamingIQOrganized = editingPackage?.isRoamingIQOrganized ?: true,
                itineraryDays = itinerary.toList(),
                inclusions = inclusions.toList().filterNot { it == "Transport included" || it == "Accommodation included" } +
                  listOfNotNull(if (includeTransport) "Transport included" else null, if (includeStay) "Accommodation included" else null),
                exclusions = exclusions.toList(),
                origin = origin.trim(),
                totalPriceInr = if (offer > 0) offer else base,
                description = description.trim(),
                discountedPriceInr = if (offer > 0) offer else base,
                originalPriceInr = base,
                gallery = gallery.toList().ifEmpty { listOf(coverUrl.trim()) },
                galleryUrls = gallery.toList().ifEmpty { listOf(coverUrl.trim()) },
                highlights = highlights.toList(),
                terms = terms.toList(),
                cancellationPolicy = cancellation.trim(),
                minGroupSize = minPax,
                isFeatured = featured,
                isTrending = trending,
                isRecommended = recommended,
                status = status,
                bookingDeadlineDays = validNumber(bookingDeadline, 0) ?: 3,
                departures = departures.filter { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }.map {
                  PackageDeparture(departureDate = it, availableSlots = maxPax, totalCapacity = maxPax)
                },
                durationNights = nights,
                itinerary = editingPackage?.itinerary ?: emptyList()
              )
              scope.launch {
                val result = RoamingRepository.createOrUpdatePackageWithBackend(pkg, editingPackage != null)
                isSaving = false
                result.onSuccess {
                  onSaved(it)
                  Toast.makeText(context, "Package saved successfully.", Toast.LENGTH_SHORT).show()
                  onDismiss()
                }.onFailure {
                  Toast.makeText(context, it.message ?: "Unable to save package.", Toast.LENGTH_LONG).show()
                }
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange)
          ) {
            if (isSaving) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
            else Text(if (status == "PUBLISHED") "Publish package" else "Save draft", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } },
    containerColor = DarkNavyCard
  )
}

@Composable
private fun PackageField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier.fillMaxWidth(),
  singleLine: Boolean = true
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label) },
    modifier = modifier,
    singleLine = singleLine,
    minLines = if (singleLine) 1 else 2
  )
}

@Composable
private fun EditableStringList(items: MutableList<String>, placeholder: String) {
  items.forEachIndexed { index, item ->
    Row(verticalAlignment = Alignment.CenterVertically) {
      PackageField(item, { items[index] = it }, placeholder, Modifier.weight(1f), singleLine = false)
      TextButton(onClick = { items.removeAt(index) }) { Text("×", color = StatusRed, fontSize = 20.sp) }
    }
  }
  AddListItemButton(placeholder) { items.add("") }
}

@Composable
private fun AddListItemButton(label: String, onClick: () -> Unit) {
  OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text("+ $label", color = PrimaryTeal) }
}
