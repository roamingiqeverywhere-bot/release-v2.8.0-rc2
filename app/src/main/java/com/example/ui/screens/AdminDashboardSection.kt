package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BackendAdminReportsResponse
import com.example.data.BookingRecord
import com.example.data.RoamingRepository
import com.example.ui.theme.*

fun LazyListScope.adminDashboardSection(
  platformCommission: Int,
  dashboardReports: BackendAdminReportsResponse? = null,
  onNavigateToPackages: () -> Unit,
  onNavigateToActivities: () -> Unit,
  onNavigateToSupport: () -> Unit,
  onNavigateToBookings: () -> Unit,
  onNavigateToOperatorsAndBookings: () -> Unit
) {
  val activePackagesCount = dashboardReports?.total_packages_count ?: RoamingRepository.packages.size
  val activeActivitiesCount = dashboardReports?.total_activities_count ?: RoamingRepository.activities.size
  val totalBookingsCount = dashboardReports?.total_bookings_count ?: RoamingRepository.bookings.size
  val confirmedRevenueInr = dashboardReports?.verified_ledger_credits_inr ?: RoamingRepository.bookings.filter {
    it.status.equals("Confirmed", ignoreCase = true) || it.status.equals("PAID", ignoreCase = true)
  }.sumOf { it.amountPaidInr }
  val commissionEarnedInr = dashboardReports?.estimated_platform_revenue_inr ?: ((confirmedRevenueInr * platformCommission) / 100)
  val dbEngineLabel = "SQLITE / POSTGRES ADAPTER"

  // Top KPI Metric Cards
  item {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard("Active Packages", "$activePackagesCount", valueColor = ElectricOrange, modifier = Modifier.weight(1f))
        MetricCard("Curated Activities", "$activeActivitiesCount", valueColor = PrimaryTeal, modifier = Modifier.weight(1f))
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard("Total Bookings", "$totalBookingsCount", modifier = Modifier.weight(1f))
        MetricCard("Settled Revenue", "₹$confirmedRevenueInr", valueColor = StatusGreen, modifier = Modifier.weight(1f))
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard("Platform Commission ($platformCommission%)", "₹$commissionEarnedInr", valueColor = PrimaryTeal, modifier = Modifier.weight(1f))
        MetricCard("Pending UPI Queue", "${dashboardReports?.pending_upi_reconciliation_count ?: RoamingRepository.directUpiTransactions.count { it.status == "PENDING_VERIFICATION" }}", valueColor = AccentGold, modifier = Modifier.weight(1f))
      }
    }
  }

  // Quick Action Shortcuts Bar
  item {
    Card(
      shape = RoundedCornerShape(14.dp),
      colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
      border = BorderStroke(1.dp, CardBorder)
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Quick Operations", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Button(
            onClick = onNavigateToPackages,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Package", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
          }

          Button(
            onClick = onNavigateToActivities,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Activity", fontSize = 12.sp, color = DarkNavyBg, fontWeight = FontWeight.Bold)
          }

          OutlinedButton(
            onClick = onNavigateToSupport,
            border = BorderStroke(1.dp, TealAccent),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.SupportAgent, contentDescription = null, tint = TealAccent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Support", fontSize = 12.sp, color = TealAccent)
          }
        }

        Button(
          onClick = onNavigateToOperatorsAndBookings,
          colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_goto_operators_bookings_button")
        ) {
          Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(8.dp))
          Text("System Operators & Recent Booking Logs", fontSize = 12.5.sp, color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  // Platform Infrastructure Health
  item {
    Card(
      shape = RoundedCornerShape(14.dp),
      colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
      border = BorderStroke(1.dp, CardBorder)
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Platform Infrastructure Status", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(StatusGreen))
            Text("Authoritative Backend DB", fontSize = 12.sp, color = TextPrimary)
          }
          Text(dbEngineLabel, fontSize = 11.5.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(PrimaryTeal))
            Text("PayPur Payment Gateway", fontSize = 12.sp, color = TextPrimary)
          }
          Text("Primary Gateway (Legacy 410)", fontSize = 11.5.sp, color = PrimaryTeal, fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(PrimaryTeal))
            Text("Legacy Firestore Bridge", fontSize = 12.sp, color = TextPrimary)
          }
          Text("Read-Only Compatibility", fontSize = 11.5.sp, color = PrimaryTeal, fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  // Recent Bookings Overview Header
  item {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text("Recent Reservations", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
      TextButton(onClick = onNavigateToBookings) {
        Text("View All (${RoamingRepository.bookings.size}) →", color = PrimaryTeal, fontSize = 12.sp)
      }
    }
  }

  // Top 4 Recent Bookings
  val recentBookings = RoamingRepository.bookings.take(4)
  items(recentBookings, key = { "dash_${it.bookingId}" }) { b ->
    Card(
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
      border = BorderStroke(1.dp, CardBorder),
      modifier = Modifier
        .fillMaxWidth()
        .clickable { onNavigateToBookings() }
        .testTag("dash_booking_${b.bookingId}")
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(b.itemTitle, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary, maxLines = 1)
          Text("${b.guestName} • ${b.datesSubtitle}", fontSize = 11.sp, color = TextSecondary)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("₹${b.amountPaidInr}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (b.status == "Confirmed") StatusGreen.copy(alpha = 0.2f) else AccentGold.copy(alpha = 0.2f)
          ) {
            Text(
              b.status,
              color = if (b.status == "Confirmed") StatusGreen else AccentGold,
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
      }
    }
  }
}
