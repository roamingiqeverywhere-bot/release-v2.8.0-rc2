package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private data class OnboardingSlide(
  val badge: String,
  val title: String,
  val description: String,
  val icon: ImageVector,
  val accent: Color,
  val drawableRes: Int
)

@Composable
fun OnboardingScreen(
  onFinish: () -> Unit
) {
  val slides = listOf(
    OnboardingSlide(
      badge = "DISCOVER INDIA",
      title = "Curated Destinations, Handpicked Stays & Local Trails",
      description = "Explore authentic coastal havens, misty mountain passes, and heritage forts tailored for modern travelers.",
      icon = Icons.Default.Explore,
      accent = RoamingOrange,
      drawableRes = R.drawable.img_splash_heritage
    ),
    OnboardingSlide(
      badge = "AI TRIP PLANNER",
      title = "Smart Day-Wise Itineraries Built Around Your Mood",
      description = "Pick your destination, dates, travelers, and budget—RoamingIQ generates grounded plans with verified logistics.",
      icon = Icons.Default.AutoAwesome,
      accent = VerifiedTeal,
      drawableRes = R.drawable.img_login_hiker_banner
    ),
    OnboardingSlide(
      badge = "BOOK & SPLIT EXPENSES",
      title = "Seamless Packages, PayPur Checkout & Live Expense Donut",
      description = "Manage confirmed vouchers, unlock curated guides, and split every group trip cost effortlessly in one place.",
      icon = Icons.Default.AccountBalanceWallet,
      accent = RoamingOrange,
      drawableRes = R.drawable.img_splash_heritage
    )
  )

  val pagerState = rememberPagerState(pageCount = { slides.size })
  val scope = rememberCoroutineScope()

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(RoamingNavy)
      .testTag("onboarding_screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .systemBarsPadding()
        .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // Top Bar: Brand + Skip
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Image(
            painter = painterResource(id = R.drawable.roamingiq_logo_asset),
            contentDescription = "RoamingIQ Logo",
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(10.dp))
          )
          Text(
            text = "Roaming",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
          )
          Text(
            text = "IQ",
            style = MaterialTheme.typography.titleLarge,
            color = RoamingOrange
          )
        }

        TextButton(
          onClick = onFinish,
          modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("onboarding_skip_button")
        ) {
          Text(
            text = "Skip",
            style = MaterialTheme.typography.labelLarge,
            color = TextMuted
          )
        }
      }

      // Pager Content
      HorizontalPager(
        state = pagerState,
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      ) { page ->
        val slide = slides[page]
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(310.dp)
              .clip(RoundedCornerShape(28.dp))
              .border(1.dp, RoamingBorder, RoundedCornerShape(28.dp))
          ) {
            Image(
              painter = painterResource(id = slide.drawableRes),
              contentDescription = slide.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(
                      Color.Transparent,
                      RoamingNavy.copy(alpha = 0.25f),
                      RoamingNavy.copy(alpha = 0.88f)
                    )
                  )
                )
            )
            Surface(
              shape = CircleShape,
              color = RoamingCard.copy(alpha = 0.92f),
              border = BorderStroke(1.dp, slide.accent.copy(alpha = 0.65f)),
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp)
                .size(64.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = slide.icon,
                  contentDescription = null,
                  tint = slide.accent,
                  modifier = Modifier.size(32.dp)
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(24.dp))

          Surface(
            shape = RoundedCornerShape(20.dp),
            color = slide.accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, slide.accent.copy(alpha = 0.45f))
          ) {
            Text(
              text = slide.badge,
              style = MaterialTheme.typography.labelMedium,
              color = slide.accent,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = slide.title,
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
          )

          Spacer(modifier = Modifier.height(10.dp))

          Text(
            text = slide.description,
            style = MaterialTheme.typography.bodyLarge,
            color = TextMuted,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
          )
        }
      }

      // Indicators + Primary CTA
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          repeat(slides.size) { idx ->
            val isActive = pagerState.currentPage == idx
            val width by animateDpAsState(targetValue = if (isActive) 28.dp else 8.dp, label = "dot_w")
            val dotColor by animateColorAsState(
              targetValue = if (isActive) RoamingOrange else RoamingBorder,
              label = "dot_color"
            )
            Box(
              modifier = Modifier
                .height(8.dp)
                .width(width)
                .clip(CircleShape)
                .background(dotColor)
            )
          }
        }

        val isLastPage = pagerState.currentPage == slides.lastIndex
        RoamingPrimaryButton(
          text = if (isLastPage) "Get Started" else "Continue",
          onClick = {
            if (isLastPage) {
              onFinish()
            } else {
              scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            }
          },
          icon = Icons.AutoMirrored.Filled.ArrowForward,
          modifier = Modifier.testTag("onboarding_next_button")
        )
      }
    }
  }
}
