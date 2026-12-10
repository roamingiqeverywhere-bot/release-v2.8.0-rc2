package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.theme.*

data class ModerationReport(
  val id: String,
  val authorName: String,
  val authorHandle: String,
  val reason: String,
  val contentSnippet: String,
  var status: String = "PENDING_REVIEW"
)

fun LazyListScope.adminCommunityModerationSection(
  reports: List<ModerationReport>,
  onDismissReport: (String) -> Unit,
  onWarnAuthor: (String) -> Unit,
  onRemoveContent: (String) -> Unit
) {
  item {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Community Content Moderation", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          Text("Review flagged travel stories, comments and traveler conduct", fontSize = 11.sp, color = TextSecondary)
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = StatusRed.copy(alpha = 0.15f)
        ) {
          Text(
            "${reports.count { it.status == "PENDING_REVIEW" }} Pending",
            color = StatusRed,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
    }
  }

  if (reports.isEmpty()) {
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth().testTag("moderation_empty_state")
      ) {
        Column(
          modifier = Modifier.padding(24.dp).fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(36.dp))
          Text("All Clear — No Flagged Content", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
          Text(
            "Community stories, reviews, and comments are healthy. Any user-reported violations will appear here for review.",
            fontSize = 12.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center
          )
        }
      }
    }
  }

  items(reports, key = { it.id }) { report ->
    Card(
      shape = RoundedCornerShape(14.dp),
      colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
      border = BorderStroke(1.dp, if (report.status == "PENDING_REVIEW") AccentGold.copy(alpha = 0.4f) else CardBorder),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("moderation_${report.id}")
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = AccentGold, modifier = Modifier.size(16.dp))
            Text("${report.authorName} (${report.authorHandle})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary)
          }
          Surface(
            color = if (report.status == "PENDING_REVIEW") AccentGold.copy(alpha = 0.2f) else StatusGreen.copy(alpha = 0.2f),
            shape = RoundedCornerShape(4.dp)
          ) {
            Text(
              report.status,
              color = if (report.status == "PENDING_REVIEW") AccentGold else StatusGreen,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
        Text("Report Reason: ${report.reason}", fontSize = 12.sp, color = AccentOrange, fontWeight = FontWeight.SemiBold)
        Text("\"${report.contentSnippet}\"", fontSize = 12.5.sp, color = TextSecondary, lineHeight = 17.sp)

        if (report.status == "PENDING_REVIEW") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
          ) {
            TextButton(onClick = { onDismissReport(report.id) }) {
              Text("Dismiss", color = PrimaryTeal, fontSize = 11.sp)
            }
            Spacer(Modifier.width(4.dp))
            OutlinedButton(
              onClick = { onWarnAuthor(report.id) },
              border = BorderStroke(1.dp, AccentGold),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Text("Warn Author", color = AccentGold, fontSize = 11.sp)
            }
            Spacer(Modifier.width(4.dp))
            Button(
              onClick = { onRemoveContent(report.id) },
              colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Text("Hide Post", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}
