package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.FirestoreRepository
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun MediaManagerComponent(
  imagesList: MutableList<String>,
  coverImageUrl: String = "",
  onCoverSelected: (String) -> Unit = {},
  modifier: Modifier = Modifier,
  entityId: String = "media_asset",
  uploaderId: String = RoamingRepository.currentSessionUser?.userId ?: "staff_uploader"
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var customUrlInput by remember { mutableStateOf("") }
  var uploadProgressText by remember { mutableStateOf("") }
  var uploadErrorText by remember { mutableStateOf<String?>(null) }
  var isUploading by remember { mutableStateOf(false) }

  // Android System Photo Picker Launcher -> Cloudinary Persistent Upload (fail closed on errors)
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
  ) { uris: List<Uri> ->
    if (uris.isNotEmpty()) {
      isUploading = true
      uploadErrorText = null
      uploadProgressText = "Uploading ${uris.size} photo(s) to Cloudinary..."
      coroutineScope.launch {
        var addedCount = 0
        var firstFailure: String? = null
        uris.forEach { uri ->
          val res = FirestoreRepository.uploadImageToStorage(
            context = context,
            propertyId = entityId,
            operatorId = uploaderId,
            imageUriStr = uri.toString(),
            onProgress = {}
          )
          val remoteUrl = res.getOrNull()
          if (res.isSuccess && remoteUrl != null && remoteUrl.startsWith("https://")) {
            if (!imagesList.contains(remoteUrl)) {
              imagesList.add(remoteUrl)
              addedCount++
            }
          } else if (firstFailure == null) {
            firstFailure = res.exceptionOrNull()?.message ?: "Cloudinary upload failed"
          }
        }
        isUploading = false
        if (addedCount > 0 && coverImageUrl.isBlank() && imagesList.isNotEmpty()) {
          onCoverSelected(imagesList.first())
        }
        if (addedCount > 0) {
          uploadProgressText = "Uploaded $addedCount photo(s) to Cloudinary CDN."
          Toast.makeText(context, "Uploaded $addedCount image(s) to gallery", Toast.LENGTH_SHORT).show()
        } else {
          uploadProgressText = ""
        }
        if (firstFailure != null) {
          uploadErrorText = firstFailure
          Toast.makeText(context, "Upload failed: $firstFailure", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(DarkNavySecondary, RoundedCornerShape(12.dp))
      .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column {
        Text("Photos & Media Manager", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
        Text("${imagesList.size} photo(s) in gallery", fontSize = 11.sp, color = TextSecondary)
      }

      Button(
        onClick = {
          photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
          )
        },
        enabled = !isUploading,
        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = Modifier.testTag("admin_media_manager_add_photos_button")
      ) {
        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Pick Photos", tint = DarkNavyBg, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(if (isUploading) "Uploading..." else "Add Photos", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }

    if (uploadProgressText.isNotBlank()) {
      Text(uploadProgressText, fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Medium)
    }
    val errTxt = uploadErrorText
    if (errTxt != null) {
      Text("Error: $errTxt", fontSize = 11.sp, color = StatusRed, fontWeight = FontWeight.Medium)
    }

    // Direct Image URL Input (HTTPS Remote URL only)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      OutlinedTextField(
        value = customUrlInput,
        onValueChange = { customUrlInput = it; uploadErrorText = null },
        placeholder = { Text("https://example.com/photo.jpg", fontSize = 11.sp, color = TextMuted) },
        singleLine = true,
        modifier = Modifier.weight(1f),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = PrimaryTeal,
          unfocusedBorderColor = CardBorder,
          focusedTextColor = TextPrimary,
          unfocusedTextColor = TextPrimary
        )
      )
      OutlinedButton(
        onClick = {
          val trimmed = customUrlInput.trim()
          if (!trimmed.startsWith("https://")) {
            uploadErrorText = "Only verified HTTPS media URLs are allowed."
          } else if (!imagesList.contains(trimmed)) {
            imagesList.add(trimmed)
            if (coverImageUrl.isBlank()) onCoverSelected(trimmed)
            Toast.makeText(context, "Added photo URL!", Toast.LENGTH_SHORT).show()
            customUrlInput = ""
          }
        },
        border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
        shape = RoundedCornerShape(8.dp)
      ) {
        Text("Add URL", fontSize = 11.sp, color = PrimaryTeal)
      }
    }

    // Thumbnail Carousel with Controls
    if (imagesList.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(90.dp)
          .border(1.dp, CardBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = TextMuted, modifier = Modifier.size(28.dp))
          Text("No photos added yet. Tap 'Add Photos' to select from device.", fontSize = 11.sp, color = TextMuted)
        }
      }
    } else {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        itemsIndexed(imagesList) { index, imgUrl ->
          val isCover = (imgUrl == coverImageUrl) || (index == 0 && coverImageUrl.isBlank())

          Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = androidx.compose.foundation.BorderStroke(
              1.5.dp,
              if (isCover) PrimaryTeal else CardBorder
            ),
            modifier = Modifier.width(130.dp)
          ) {
            Column(modifier = Modifier.padding(6.dp)) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(80.dp)
                  .clip(RoundedCornerShape(8.dp))
              ) {
                AsyncImage(
                  model = imgUrl,
                  contentDescription = "Listing Photo",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )

                if (isCover) {
                  Surface(
                    color = PrimaryTeal,
                    shape = RoundedCornerShape(bottomEnd = 6.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                  ) {
                    Text(
                      "COVER",
                      color = DarkNavyBg,
                      fontWeight = FontWeight.Bold,
                      fontSize = 9.sp,
                      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(6.dp))

              // Controls: Reorder, Cover Badge, Delete
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                // Move Left
                IconButton(
                  onClick = {
                    if (index > 0) {
                      val temp = imagesList[index]
                      imagesList[index] = imagesList[index - 1]
                      imagesList[index - 1] = temp
                    }
                  },
                  enabled = index > 0,
                  modifier = Modifier.size(24.dp)
                ) {
                  Icon(Icons.Default.ArrowBack, contentDescription = "Move Left", tint = if (index > 0) TextPrimary else TextMuted, modifier = Modifier.size(14.dp))
                }

                // Set Cover
                IconButton(
                  onClick = { onCoverSelected(imgUrl) },
                  modifier = Modifier.size(24.dp)
                ) {
                  Icon(
                    if (isCover) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Set Cover",
                    tint = if (isCover) Color(0xFFFFC107) else TextSecondary,
                    modifier = Modifier.size(16.dp)
                  )
                }

                // Move Right
                IconButton(
                  onClick = {
                    if (index < imagesList.size - 1) {
                      val temp = imagesList[index]
                      imagesList[index] = imagesList[index + 1]
                      imagesList[index + 1] = temp
                    }
                  },
                  enabled = index < imagesList.size - 1,
                  modifier = Modifier.size(24.dp)
                ) {
                  Icon(Icons.Default.ArrowForward, contentDescription = "Move Right", tint = if (index < imagesList.size - 1) TextPrimary else TextMuted, modifier = Modifier.size(14.dp))
                }

                // Delete
                IconButton(
                  onClick = {
                    imagesList.removeAt(index)
                    if (isCover && imagesList.isNotEmpty()) {
                      onCoverSelected(imagesList.first())
                    }
                  },
                  modifier = Modifier.size(24.dp)
                ) {
                  Icon(Icons.Default.Delete, contentDescription = "Remove", tint = StatusRed, modifier = Modifier.size(14.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}
