package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.RoamingRepository
import com.example.ui.theme.RoamingCream
import com.example.ui.theme.RoamingOrange

/**
 * Step 1.3: Renders the RoamingIQ emblem inside a high-contrast warm cream pill surface
 * so it stays crisp and readable on dark navy backgrounds, and avoids duplicating the tagline
 * unless explicitly requested via [showTagline].
 */
@Composable
fun RoamingIqLogo(
  size: Dp = 72.dp,
  showWordmark: Boolean = true,
  showTagline: Boolean = false,
  textSize: TextUnit = 28.sp,
  customLogoUrl: String? = null,
  modifier: Modifier = Modifier
) {
  val branding by RoamingRepository.brandingFlow.collectAsState()
  val effectiveLogoUrl = if (!customLogoUrl.isNullOrBlank()) customLogoUrl else branding.mainLogoUrl
  val primaryColor = runCatching {
    Color(android.graphics.Color.parseColor(branding.primaryColorHex))
  }.getOrDefault(RoamingOrange)

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = RoamingCream,
      border = BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.45f)),
      shadowElevation = 4.dp,
      modifier = Modifier.size(size)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(8.dp),
        contentAlignment = Alignment.Center
      ) {
        if (effectiveLogoUrl.isNotBlank() &&
          (effectiveLogoUrl.startsWith("http") || effectiveLogoUrl.startsWith("content")) &&
          !effectiveLogoUrl.contains("diveagar") &&
          !effectiveLogoUrl.contains("github") &&
          !effectiveLogoUrl.contains("unsplash")
        ) {
          AsyncImage(
            model = effectiveLogoUrl,
            contentDescription = "RoamingIQ Logo",
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.roamingiq_logo_asset),
            contentDescription = "RoamingIQ Mountain Peak Logo",
            modifier = Modifier.fillMaxSize()
          )
        }
      }
    }

    if (showWordmark) {
      Spacer(modifier = Modifier.height(10.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          "Roaming",
          fontWeight = FontWeight.ExtraBold,
          fontSize = textSize,
          color = Color.White
        )
        Text(
          "IQ",
          fontWeight = FontWeight.ExtraBold,
          fontSize = textSize,
          color = primaryColor
        )
      }
      if (showTagline) {
        Text(
          text = branding.tagline.ifBlank { "Plan • Book • Explore" },
          fontSize = 12.sp,
          color = RoamingCream.copy(alpha = 0.82f)
        )
      }
    }
  }
}
