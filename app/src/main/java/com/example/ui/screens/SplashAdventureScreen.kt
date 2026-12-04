package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SplashAdventureScreen(
  onSplashFinished: (Screen) -> Unit
) {
  val context = LocalContext.current
  val branding by RoamingRepository.brandingFlow.collectAsState()
  val primaryOrange = RoamingOrange

  var startAnimation by remember { mutableStateOf(false) }

  val alphaAnim by animateFloatAsState(
    targetValue = if (startAnimation) 1f else 0f,
    animationSpec = tween(durationMillis = 850),
    label = "splash_alpha"
  )

  val scaleAnim by animateFloatAsState(
    targetValue = if (startAnimation) 1f else 0.92f,
    animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
    label = "splash_scale"
  )

  val progressAnim by animateFloatAsState(
    targetValue = if (startAnimation) 1f else 0.12f,
    animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
    label = "splash_progress"
  )

  LaunchedEffect(Unit) {
    startAnimation = true
    val startedAt = System.currentTimeMillis()
    com.example.data.BackendClient.warmUpHealthAsync(RoamingRepository.activeEnvironment)
    val restored = RoamingRepository.restoreSessionBackend()
    val elapsed = System.currentTimeMillis() - startedAt
    if (elapsed < 1600L) {
      delay(1600L - elapsed)
    }
    val prefs = context.getSharedPreferences("roamingiq_ui_prefs", Context.MODE_PRIVATE)
    val hasSeenOnboarding = prefs.getBoolean("onboarding_completed", false)
    val role = restored.getOrNull()?.uppercase()
    val targetScreen = when {
      role == "ADMIN" || role == "SUPERADMIN" -> Screen.ADMIN
      role == "OPERATOR" && !RoamingRepository.currentOperatorId.isNullOrBlank() -> Screen.OPERATOR
      role == "CUSTOMER" || role == "TRAVELER" -> Screen.HOME
      !hasSeenOnboarding -> Screen.ONBOARDING
      else -> Screen.LOGIN
    }
    onSplashFinished(targetScreen)
  }

  Surface(
    modifier = Modifier
      .fillMaxSize()
      .testTag("splash_screen"),
    color = RoamingNavy
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      // Heritage Archway Splash Artwork (Option 4) or Admin Override
      if (branding.enableSplashBackground &&
        branding.splashBackgroundUrl.isNotBlank() &&
        (branding.splashBackgroundUrl.startsWith("http") || branding.splashBackgroundUrl.startsWith("content"))
      ) {
        val scale = when (branding.splashBackgroundFitMode.lowercase()) {
          "contain" -> ContentScale.Fit
          "fill" -> ContentScale.FillBounds
          else -> ContentScale.Crop
        }
        AsyncImage(
          model = branding.splashBackgroundUrl,
          contentDescription = "Splash Background",
          contentScale = scale,
          modifier = Modifier.fillMaxSize()
        )
      } else {
        Image(
          painter = painterResource(id = R.drawable.img_splash_heritage),
          contentDescription = "RoamingIQ Heritage Sunrise Backdrop",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      }

      // Midnight Navy atmospheric scrim for high typographic contrast
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                RoamingNavy.copy(alpha = 0.88f),
                RoamingNavy.copy(alpha = 0.35f),
                RoamingNavy.copy(alpha = 0.88f)
              )
            )
          )
      )

      Column(
        modifier = Modifier
          .fillMaxSize()
          .systemBarsPadding()
          .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        // Upper Logo Lockup + Pill Tagline
        Column(
          modifier = Modifier
            .padding(top = 40.dp)
            .scale(scaleAnim)
            .alpha(alphaAnim),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          RoamingIqLogo(
            size = 94.dp,
            showWordmark = true,
            showTagline = false,
            textSize = 34.sp,
            customLogoUrl = branding.splashLogoUrl
          )

          Spacer(modifier = Modifier.height(14.dp))

          Surface(
            shape = RoundedCornerShape(24.dp),
            color = primaryOrange.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, primaryOrange.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("splash_tagline_pill")
          ) {
            Text(
              text = branding.tagline.ifBlank { "Plan • Book • Explore" },
              style = MaterialTheme.typography.labelLarge,
              color = RoamingCream,
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
            )
          }
        }

        // Bottom Capsule Progress Pill (Splash Option 4)
        Column(
          modifier = Modifier
            .padding(bottom = 36.dp)
            .alpha(alphaAnim),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Box(
            modifier = Modifier
              .width(216.dp)
              .height(8.dp)
              .clip(RoundedCornerShape(99.dp))
              .background(RoamingCream.copy(alpha = 0.28f))
          ) {
            Box(
              modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progressAnim.coerceIn(0.08f, 1f))
                .clip(RoundedCornerShape(99.dp))
                .background(primaryOrange)
            )
          }

          Text(
            text = "Preparing your travel workspace...",
            style = MaterialTheme.typography.bodySmall,
            color = RoamingCream.copy(alpha = 0.88f)
          )
        }
      }
    }
  }
}
