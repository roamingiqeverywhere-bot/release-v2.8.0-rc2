package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Blueprint Admin CMS Module — PostgreSQL-Fed RAG AI Knowledge Base Manager.
 * Allows Admins to create, inspect, re-index, review-tag, delete knowledge documents,
 * and test live RAG retrieval grounding directly against PostgreSQL.
 */
fun LazyListScope.adminKnowledgeManagerSection(
  documents: List<BackendKnowledgeDocumentDto>,
  isLoading: Boolean,
  ragPreview: BackendRagPreviewResponse?,
  ragQuery: String,
  onRagQueryChange: (String) -> Unit,
  onRunRagPreview: () -> Unit,
  onRefresh: () -> Unit,
  onReindexAll: () -> Unit,
  onAddDocument: (title: String, region: String, tagsCsv: String, content: String) -> Unit,
  onUpdateStatus: (docId: String, status: String) -> Unit,
  onDeleteDocument: (docId: String) -> Unit,
  onToggleEnabled: (docId: String, enabled: Boolean) -> Unit = { _, _ -> },
  onReprocessDocument: (docId: String) -> Unit = {}
) {
  item {
    var showAddForm by remember { mutableStateOf(false) }
    var docTitle by remember { mutableStateOf("") }
    var docRegion by remember { mutableStateOf("") }
    var docTags by remember { mutableStateOf("") }
    var docContent by remember { mutableStateOf("") }

    Card(
      shape = RoundedCornerShape(14.dp),
      colors = CardDefaults.cardColors(containerColor = RoamingCard),
      border = BorderStroke(1.dp, RoamingBorder),
      modifier = Modifier.fillMaxWidth().testTag("admin_knowledge_manager_card")
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = VerifiedTeal)
            Column {
              Text("PostgreSQL RAG Knowledge Base", color = TextLight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text("${documents.size} indexed travel guides • Zero-hallucination grounding", color = TextMuted, fontSize = 11.sp)
            }
          }
          IconButton(onClick = onRefresh, modifier = Modifier.testTag("admin_kb_refresh_btn")) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Knowledge Base", tint = VerifiedTeal)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { showAddForm = !showAddForm },
            colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
            modifier = Modifier.weight(1f).testTag("admin_kb_toggle_add_btn")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (showAddForm) "Close Form" else "Add Knowledge Guide", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = onReindexAll,
            border = BorderStroke(1.dp, VerifiedTeal),
            modifier = Modifier.weight(1f).testTag("admin_kb_reindex_btn")
          ) {
            Text("Rebuild Chunks & FTS", color = VerifiedTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        if (showAddForm) {
          Surface(
            color = RoamingCardSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, RoamingBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = docTitle,
                onValueChange = { docTitle = it },
                label = { Text("Guide Title (e.g., Dapoli Monsoon Ferry Rules)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_kb_title_input")
              )
              OutlinedTextField(
                value = docRegion,
                onValueChange = { docRegion = it },
                label = { Text("Destination / Region") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
              OutlinedTextField(
                value = docTags,
                onValueChange = { docTags = it },
                label = { Text("Tags (comma-separated)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
              OutlinedTextField(
                value = docContent,
                onValueChange = { docContent = it },
                label = { Text("Verified Ground-Truth Content") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("admin_kb_content_input")
              )
              Button(
                onClick = {
                  if (docTitle.isNotBlank() && docContent.isNotBlank()) {
                    onAddDocument(docTitle, docRegion, docTags, docContent)
                    docTitle = ""
                    docRegion = ""
                    docTags = ""
                    docContent = ""
                    showAddForm = false
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VerifiedTeal),
                modifier = Modifier.fillMaxWidth().testTag("admin_kb_save_btn")
              ) {
                Text("Save & Chunk Into PostgreSQL", color = RoamingNavy, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        // Live RAG Retrieval Grounding Test
        HorizontalDivider(color = RoamingBorder)
        Text("Test Live RAG Retrieval", color = TextLight, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = ragQuery,
            onValueChange = onRagQueryChange,
            label = { Text("Ask a destination query (e.g., Dapoli beaches)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("admin_kb_rag_query_input")
          )
          Button(
            onClick = onRunRagPreview,
            colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
            modifier = Modifier.testTag("admin_kb_rag_test_btn")
          ) {
            Icon(Icons.Default.Search, contentDescription = "Test RAG")
          }
        }
        if (ragPreview != null) {
          Surface(
            color = if (ragPreview.grounded) StatusGreen.copy(alpha = 0.12f) else AccentGold.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                if (ragPreview.grounded) "GROUNDED (${ragPreview.citations.size} verified citations matched)"
                else "NO VERIFIED MATCH — AI will disclose empty catalog instead of hallucinating.",
                color = if (ragPreview.grounded) StatusGreen else AccentGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
              )
              ragPreview.citations.forEach { c ->
                Text("• ${c.title} [${c.region.ifBlank { "General" }}] (${c.review_status})", color = TextLight, fontSize = 11.sp)
              }
            }
          }
        }
      }
    }
  }

  if (isLoading) {
    item {
      Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = VerifiedTeal)
      }
    }
  } else if (documents.isEmpty()) {
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = RoamingCard),
        border = BorderStroke(1.dp, RoamingBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          "No knowledge base guides stored yet. Add verified destination guides above to power grounded AI trip answers.",
          color = TextMuted,
          fontSize = 12.sp,
          modifier = Modifier.padding(14.dp)
        )
      }
    }
  } else {
    items(documents, key = { it.id }) { doc ->
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = RoamingCard),
        border = BorderStroke(1.dp, RoamingBorder),
        modifier = Modifier.fillMaxWidth().testTag("admin_kb_doc_${doc.id}")
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(doc.title, color = TextLight, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(
                "${doc.region?.ifBlank { "General" } ?: "General"} • ${doc.category} • v${doc.version} • ${doc.chunk_count} chunks • ${doc.review_status}",
                color = if (doc.is_enabled) VerifiedTeal else TextMuted,
                fontSize = 11.sp
              )
            }
            Switch(
              checked = doc.is_enabled,
              onCheckedChange = { enabled -> onToggleEnabled(doc.id, enabled) },
              modifier = Modifier.testTag("admin_kb_toggle_${doc.id}")
            )
            IconButton(
              onClick = { onReprocessDocument(doc.id) },
              modifier = Modifier.testTag("admin_kb_reprocess_${doc.id}")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "Reprocess Guide", tint = VerifiedTeal)
            }
            IconButton(
              onClick = { onDeleteDocument(doc.id) },
              modifier = Modifier.testTag("admin_kb_delete_${doc.id}")
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Delete Guide", tint = StatusRed)
            }
          }
          Text(doc.content.take(160), color = TextMuted, fontSize = 11.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("VERIFIED", "UNDER_REVIEW", "FLAGGED").forEach { st ->
              FilterChip(
                selected = doc.review_status.equals(st, ignoreCase = true),
                onClick = { onUpdateStatus(doc.id, st) },
                label = { Text(st, fontSize = 10.sp) }
              )
            }
          }
        }
      }
    }
  }
}
