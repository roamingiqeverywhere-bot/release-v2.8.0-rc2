package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

data class NotificationItem(
  val id: String,
  val title: String,
  val message: String,
  val category: String, // BOOKING, TRIP, COMMUNITY, ANNOUNCEMENT
  val timestamp: String,
  var isRead: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
  onBack: () -> Unit,
  onNavigateToTrips: () -> Unit = {},
  onNavigateToCommunity: () -> Unit = {}
) {
  val scope = rememberCoroutineScope()
  var selectedCategory by remember { mutableStateOf("All") }
  val categories = listOf("All", "Bookings", "Trips", "Community", "Announcements")

  var notifications by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  fun loadNotifications() {
    scope.launch {
      isLoading = true
      errorMessage = null
      val res = RoamingRepository.fetchNotificationsFromBackend()
      isLoading = false
      res.onSuccess { dtos ->
        notifications = dtos.map { dto ->
          val rawCat = dto.category.ifBlank { dto.type }.uppercase()
          val cat = when (rawCat) {
            "BOOKING", "PAYMENT" -> "BOOKING"
            "TRIP", "ITINERARY" -> "TRIP"
            "COMMUNITY", "CHAT", "MESSAGE" -> "COMMUNITY"
            else -> "ANNOUNCEMENT"
          }
          val ts = if (dto.created_at > 0) {
            java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.US)
              .format(java.util.Date((dto.created_at * 1000.0).toLong()))
          } else "Recent"
          NotificationItem(
            id = dto.id,
            title = dto.title,
            message = dto.body.ifBlank { dto.message },
            category = cat,
            timestamp = ts,
            isRead = dto.is_read
          )
        }
      }.onFailure { err ->
        errorMessage = err.message ?: "Unable to load notifications from server."
      }
    }
  }

  LaunchedEffect(Unit) {
    loadNotifications()
  }

  val filtered = remember(selectedCategory, notifications) {
    if (selectedCategory == "All") notifications
    else notifications.filter { it.category.equals(selectedCategory.removeSuffix("s"), ignoreCase = true) }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Notifications", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text("${notifications.count { !it.isRead }} unread alerts", fontSize = 11.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        actions = {
          IconButton(onClick = { loadNotifications() }, modifier = Modifier.testTag("notifications_refresh")) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TextSecondary)
          }
          TextButton(
            onClick = {
              scope.launch {
                val res = RoamingRepository.markAllNotificationsReadWithBackend()
                if (res.isSuccess) {
                  notifications = notifications.map { it.copy(isRead = true) }
                }
              }
            },
            modifier = Modifier.testTag("notifications_mark_all_read")
          ) {
            Text("Mark all read", color = TealAccent, fontSize = 12.sp)
          }
          if (notifications.isNotEmpty()) {
            TextButton(
              onClick = {
                scope.launch {
                  val res = RoamingRepository.clearNotificationsWithBackend()
                  if (res.isSuccess) {
                    notifications = emptyList()
                  }
                }
              },
              modifier = Modifier.testTag("notifications_clear_all")
            ) {
              Text("Clear", color = TextSecondary, fontSize = 12.sp)
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = RoamingNavy)
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (isLoading) {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth(),
          color = RoamingOrange
        )
      }

      if (!errorMessage.isNullOrBlank()) {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = RoamingCard),
          border = BorderStroke(1.dp, RoamingOrange.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              errorMessage ?: "",
              color = TextSecondary,
              fontSize = 12.sp,
              modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { loadNotifications() }) {
              Text("Retry", color = RoamingOrange, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        }
      }

      // Category Filter Chips
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        categories.forEach { cat ->
          val isSelected = selectedCategory == cat
          FilterChip(
            selected = isSelected,
            onClick = { selectedCategory = cat },
            label = { Text(cat, fontSize = 12.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = RoamingOrange,
              selectedLabelColor = Color.White,
              containerColor = RoamingCard,
              labelColor = TextSecondary
            )
          )
        }
      }

      // Notifications Stream
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (filtered.isEmpty() && !isLoading) {
          item {
            Box(
              modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
              contentAlignment = Alignment.Center
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.NotificationsNone, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(48.dp))
                Text("No notifications in this category", color = TextSecondary, fontSize = 14.sp)
              }
            }
          }
        } else {
          items(filtered, key = { it.id }) { notif ->
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = if (notif.isRead) RoamingCard else RoamingCard.copy(alpha = 0.85f)),
              border = BorderStroke(1.dp, if (!notif.isRead) RoamingOrange.copy(alpha = 0.5f) else RoamingBorder),
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  scope.launch {
                    RoamingRepository.markNotificationReadWithBackend(notif.id)
                    notifications = notifications.map { if (it.id == notif.id) it.copy(isRead = true) else it }
                  }
                  when (notif.category) {
                    "BOOKING", "TRIP" -> onNavigateToTrips()
                    "COMMUNITY" -> onNavigateToCommunity()
                  }
                }
                .testTag("notif_item_${notif.id}")
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
              ) {
                Box(
                  modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                      when (notif.category) {
                        "BOOKING" -> StatusGreen.copy(alpha = 0.2f)
                        "TRIP" -> AccentGold.copy(alpha = 0.2f)
                        "COMMUNITY" -> RoamingOrange.copy(alpha = 0.2f)
                        else -> TealAccent.copy(alpha = 0.2f)
                      }
                    ),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    when (notif.category) {
                      "BOOKING" -> Icons.Default.CheckCircle
                      "TRIP" -> Icons.Default.Event
                      "COMMUNITY" -> Icons.Default.Favorite
                      else -> Icons.Default.Campaign
                    },
                    contentDescription = null,
                    tint = when (notif.category) {
                      "BOOKING" -> StatusGreen
                      "TRIP" -> AccentGold
                      "COMMUNITY" -> RoamingOrange
                      else -> TealAccent
                    },
                    modifier = Modifier.size(20.dp)
                  )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(notif.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                    Text(notif.timestamp, fontSize = 11.sp, color = TextSecondary)
                  }
                  Text(notif.message, fontSize = 12.5.sp, color = TextSecondary, lineHeight = 17.sp)
                }

                if (!notif.isRead) {
                  Box(
                    modifier = Modifier
                      .size(8.dp)
                      .clip(CircleShape)
                      .background(RoamingOrange)
                      .align(Alignment.CenterVertically)
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
