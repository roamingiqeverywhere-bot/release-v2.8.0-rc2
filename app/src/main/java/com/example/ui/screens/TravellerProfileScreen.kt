package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravellerProfileScreen(
  userId: String = "user_akash",
  onBack: () -> Unit,
  onNavigateToChat: (String) -> Unit = {},
  onSelectPost: (SocialPost) -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  // Fetch user profile data
  val profile = remember(userId) {
    RoamingRepository.getUserProfile(
      userId = userId,
      email = if (userId.contains("@")) userId else "$userId@roamingiq.in",
      authName = if (userId == "user_akash") "Akash Wanve" else "Verified Roamer"
    )
  }

  var displayName by remember(userId) { mutableStateOf(profile.displayName) }
  var bioText by remember(userId) { mutableStateOf(profile.bio) }
  var avatarUrl by remember(userId) { mutableStateOf(profile.photoUrl) }
  var isFollowing by remember { mutableStateOf(false) }
  var followersCount by remember { mutableIntStateOf(profile.followersCount) }
  var followingCount by remember { mutableIntStateOf(profile.followingCount) }
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf("Posts", "Trips", "Badges")

  // Community posts for this user
  var userPosts by remember(userId) {
    mutableStateOf(
      RoamingRepository.posts.filter {
        it.authorName.contains("Akash", ignoreCase = true) ||
          it.authorHandle.contains(userId, ignoreCase = true)
      }
    )
  }

  LaunchedEffect(userId) {
    val res = RoamingRepository.fetchTravellerProfileFromBackend(userId)
    res.onSuccess { dto ->
      if (dto.full_name.isNotBlank()) displayName = dto.full_name
      if (dto.bio.isNotBlank()) bioText = dto.bio
      if (dto.avatar.isNotBlank()) avatarUrl = dto.avatar
      followersCount = dto.followers_count
      followingCount = dto.following_count
      isFollowing = dto.is_following
      if (dto.posts.isNotEmpty()) {
        userPosts = dto.posts.map { p ->
          SocialPost(
            id = p.id,
            authorName = p.author_name.ifBlank { displayName },
            authorHandle = p.author_handle.ifBlank { "@${p.user_id}" },
            authorAvatar = p.author_avatar.ifBlank { avatarUrl },
            destinationTag = p.destination_tag?.ifBlank { "Explore" } ?: "Explore",
            caption = p.caption,
            imageUrl = p.media_urls.firstOrNull()
              ?: "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800",
            likesCount = p.likes_count,
            commentsCount = p.comments_count,
            timestamp = "Recent"
          )
        }
      }
    }
  }

  // Check verified traveler status (user has confirmed bookings or verified badge)
  val isVerified = remember(userId) {
    val bookings = RoamingRepository.getBookingsForUser(userId)
    bookings.any { it.status.equals("Confirmed", true) || it.status.equals("Completed", true) } || userId == "user_akash"
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(profile.username, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("traveller_profile_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        actions = {
          IconButton(
            onClick = {
              val shareText = buildString {
                append("Check out $displayName (@${profile.username}) on RoamingIQ!")
                if (bioText.isNotBlank()) append("\n$bioText")
                append("\nFollowers: $followersCount • Following: $followingCount")
              }
              val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "$displayName on RoamingIQ")
                putExtra(Intent.EXTRA_TEXT, shareText)
              }
              context.startActivity(Intent.createChooser(sendIntent, "Share Traveller Profile"))
            },
            modifier = Modifier.testTag("traveller_profile_share")
          ) {
            Icon(Icons.Default.Share, contentDescription = "Share Profile", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = RoamingNavy)
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
    ) {
      // Header Section
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            // Avatar
            Box(
              modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .border(2.dp, if (isVerified) VerifiedTeal else RoamingOrange, CircleShape)
            ) {
              AsyncImage(
                model = avatarUrl,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            }

            // Stats Row
            Row(
              modifier = Modifier.weight(1f),
              horizontalArrangement = Arrangement.SpaceEvenly
            ) {
              StatColumn(count = "${userPosts.size}", label = "Posts")
              StatColumn(count = "$followersCount", label = "Followers")
              StatColumn(count = "$followingCount", label = "Following")
            }
          }

          // User info
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                displayName,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
              )
              if (isVerified) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = VerifiedTeal.copy(alpha = 0.15f),
                  border = BorderStroke(1.dp, VerifiedTeal.copy(alpha = 0.5f))
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                  ) {
                    Icon(Icons.Default.Verified, contentDescription = "Verified Traveler", tint = VerifiedTeal, modifier = Modifier.size(13.dp))
                    Text("Verified Traveler", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VerifiedTeal)
                  }
                }
              }
            }

            Text(bioText, fontSize = 13.sp, color = TextSecondary, lineHeight = 18.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Icon(Icons.Default.Place, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(14.dp))
              Text("Maharashtra & Goa Explorer • RoamingIQ Member", fontSize = 11.sp, color = TextSecondary)
            }
          }

          // Action Buttons: Follow / Following & Message
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Button(
              onClick = {
                scope.launch {
                  val res = RoamingRepository.toggleFollowUserWithBackend(userId, displayName)
                  res.onSuccess { nowFollowing ->
                    if (nowFollowing != isFollowing) {
                      isFollowing = nowFollowing
                      followersCount = (followersCount + if (nowFollowing) 1 else -1).coerceAtLeast(0)
                    }
                  }.onFailure {
                    isFollowing = !isFollowing
                    followersCount = (followersCount + if (isFollowing) 1 else -1).coerceAtLeast(0)
                  }
                }
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isFollowing) RoamingCard else RoamingOrange,
                contentColor = if (isFollowing) TextPrimary else Color.White
              ),
              border = if (isFollowing) BorderStroke(1.dp, RoamingBorder) else null,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .weight(1f)
                .testTag("follow_toggle_button")
            ) {
              Text(
                if (isFollowing) "Following" else "Follow",
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
              )
            }

            OutlinedButton(
              onClick = { onNavigateToChat(userId) },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
              border = BorderStroke(1.dp, RoamingBorder),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .weight(1f)
                .testTag("direct_message_button")
            ) {
              Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Message", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            }
          }
        }
      }

      // Tab selector
      item {
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = RoamingNavy,
          contentColor = RoamingOrange,
          indicator = { tabPositions ->
            TabRowDefaults.SecondaryIndicator(
              modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
              color = RoamingOrange
            )
          }
        ) {
          tabs.forEachIndexed { index, label ->
            Tab(
              selected = selectedTab == index,
              onClick = { selectedTab = index },
              text = {
                Text(
                  label,
                  fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                  color = if (selectedTab == index) RoamingOrange else TextSecondary
                )
              }
            )
          }
        }
      }

      // Tab Content
      when (selectedTab) {
        0 -> {
          // Posts Grid
          item {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              userPosts.forEach { post ->
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = RoamingCard),
                  border = BorderStroke(1.dp, RoamingBorder),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPost(post) }
                ) {
                  Column {
                    AsyncImage(
                      model = post.imageUrl,
                      contentDescription = post.caption,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                    )
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Surface(
                          color = RoamingOrange.copy(alpha = 0.15f),
                          shape = RoundedCornerShape(6.dp)
                        ) {
                          Text(
                            "#${post.destinationTag}",
                            color = RoamingOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                        Text(post.timestamp, fontSize = 11.sp, color = TextSecondary)
                      }
                      Text(post.caption, fontSize = 13.sp, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                      Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          Icon(Icons.Default.Favorite, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(14.dp))
                          Text("${post.likesCount}", fontSize = 12.sp, color = TextSecondary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          Icon(Icons.Default.Comment, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                          Text("${post.commentsCount}", fontSize = 12.sp, color = TextSecondary)
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          // Trips Completed
          item {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              val trips = listOf(
                "Goa Coastal Explorer" to "Completed in Oct 2026 • 4 Days",
                "Alibaug Heritage & Beach Trail" to "Completed in Sep 2026 • 2 Days",
                "Mahabaleshwar Highland Trek" to "Completed in Aug 2026 • 3 Days"
              )
              trips.forEach { (title, subtitle) ->
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = RoamingCard),
                  border = BorderStroke(1.dp, RoamingBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Box(
                      modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TealAccent.copy(alpha = 0.2f)),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TealAccent, modifier = Modifier.size(20.dp))
                    }
                    Column {
                      Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                      Text(subtitle, fontSize = 11.5.sp, color = TextSecondary)
                    }
                  }
                }
              }
            }
          }
        }

        2 -> {
          // Badges
          item {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              val badges = listOf(
                Triple("Verified Traveler", "Has confirmed bookings on RoamingIQ", VerifiedTeal),
                Triple("Sahyadri Trekker", "Completed 3+ mountain and fort expeditions", RoamingOrange),
                Triple("Goa Beach Hopper", "Explored coastal beaches and water activities", TealAccent),
                Triple("Community Storyteller", "Shared verified photos and travel tips", AccentGold)
              )
              badges.forEach { (name, desc, color) ->
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = RoamingCard),
                  border = BorderStroke(1.dp, RoamingBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Box(
                      modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.2f)),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(Icons.Default.MilitaryTech, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                      Text(desc, fontSize = 12.sp, color = TextSecondary)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatColumn(count: String, label: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(count, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
    Text(label, fontSize = 11.sp, color = TextSecondary)
  }
}
