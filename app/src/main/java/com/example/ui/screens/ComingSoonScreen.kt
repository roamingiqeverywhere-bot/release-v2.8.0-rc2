package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComingSoonModuleScreen(
  moduleKey: String,
  title: String,
  subtitle: String,
  description: String,
  icon: ImageVector,
  accentColor: Color = ElectricOrange,
  onBack: () -> Unit,
  primaryActionLabel: String = "Explore Destinations & Packages",
  onPrimaryAction: () -> Unit = onBack,
  bottomBar: @Composable () -> Unit = {}
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
            Text(subtitle, fontSize = 11.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("${moduleKey}_coming_soon_back_button")
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = Color.White
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MidnightBg)
      )
    },
    bottomBar = bottomBar
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(MidnightBg)
        .verticalScroll(rememberScrollState())
        .padding(24.dp)
        .testTag("${moduleKey}_coming_soon_screen"),
      contentAlignment = Alignment.Center
    ) {
      Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MidnightCardElevated),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 520.dp)
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          Box(
            modifier = Modifier
              .size(76.dp)
              .clip(CircleShape)
              .background(accentColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = icon,
              contentDescription = title,
              tint = accentColor,
              modifier = Modifier.size(38.dp)
            )
          }

          Surface(
            shape = RoundedCornerShape(20.dp),
            color = accentColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
            modifier = Modifier.testTag("${moduleKey}_coming_soon_badge")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = "COMING SOON",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
              )
            }
          }

          Text(
            text = "$title — Coming Soon",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center
          )

          Text(
            text = description,
            fontSize = 13.5.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
          )

          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MidnightBg,
            border = BorderStroke(1.dp, BorderMidnight),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "Available now in RoamingIQ 2.5.0: Destination Guides, Curated Itineraries, Travel Packages, Custom Trip Planning, My Trips, and Direct Support Chat.",
              fontSize = 11.5.sp,
              color = TealAccent,
              textAlign = TextAlign.Center,
              lineHeight = 17.sp,
              modifier = Modifier.padding(12.dp)
            )
          }

          Button(
            onClick = onPrimaryAction,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("${moduleKey}_coming_soon_cta"),
            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
            shape = RoundedCornerShape(12.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Explore,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = primaryActionLabel,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White
            )
          }
        }
      }
    }
  }
}
