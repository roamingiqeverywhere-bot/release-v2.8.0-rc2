package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BackendAiConfig
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAiConfigurationSection(onMessage: (String) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(BackendAiConfig()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var primaryExpanded by remember { mutableStateOf(false) }
    var fallbackExpanded by remember { mutableStateOf(false) }
    var loadedCredentials by remember { mutableStateOf<com.example.data.BackendAiCredentials?>(null) }

    LaunchedEffect(Unit) {
        RoamingRepository.fetchAdminAiConfigFromBackend()
            .onSuccess { config = it; loadedCredentials = it.credentials }
            .onFailure { onMessage(it.message ?: "Could not load AI settings") }
        loading = false
    }

    @Composable
    fun providerPicker(label: String, value: String, expanded: Boolean, onExpanded: (Boolean) -> Unit, onSelect: (String) -> Unit) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = onExpanded) {
            OutlinedTextField(
                value = value.replaceFirstChar { it.uppercase() },
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { onExpanded(false) }) {
                listOf("openai", "gemini", "local").forEach { option ->
                    DropdownMenuItem(text = { Text(option.replaceFirstChar { it.uppercase() }) }, onClick = {
                        onSelect(option); onExpanded(false)
                    })
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.Psychology, contentDescription = null, tint = PrimaryTeal)
            Column {
                Text("AI Configuration", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Control the customer travel assistant and provider routing.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = DarkNavyCard)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Provider credentials", fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("OpenAI: ${if (loadedCredentials?.openai_configured == true) "Configured" else "Not configured"}", color = TextSecondary)
                Text("Gemini: ${if (loadedCredentials?.gemini_configured == true) "Configured" else "Not configured"}", color = TextSecondary)
                Text("API keys are managed in server environment / Secret Manager. They are never displayed or saved from this screen.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Enable customer AI", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Turn off to use the local grounded fallback only.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = config.enabled, onCheckedChange = { config = config.copy(enabled = it) })
        }
        providerPicker("Primary provider", config.primary_provider, primaryExpanded, { primaryExpanded = it }) { config = config.copy(primary_provider = it) }
        providerPicker("Fallback provider", config.fallback_provider, fallbackExpanded, { fallbackExpanded = it }) { config = config.copy(fallback_provider = it) }
        OutlinedTextField(config.openai_model, { config = config.copy(openai_model = it) }, label = { Text("OpenAI model") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(config.gemini_model, { config = config.copy(gemini_model = it) }, label = { Text("Gemini model") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Text("Temperature: ${"%.2f".format(config.temperature)}", color = TextPrimary)
        Slider(value = config.temperature.toFloat(), onValueChange = { config = config.copy(temperature = it.toDouble()) }, valueRange = 0f..1f)
        OutlinedTextField(config.max_output_tokens.toString(), { it.toIntOrNull()?.let { v -> config = config.copy(max_output_tokens = v) } }, label = { Text("Maximum output tokens (128–8192)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(config.daily_limit_per_user.toString(), { it.toIntOrNull()?.let { v -> config = config.copy(daily_limit_per_user = v) } }, label = { Text("Daily requests per user (1–200)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(config.system_instructions, { config = config.copy(system_instructions = it) }, label = { Text("System instructions") }, modifier = Modifier.fillMaxWidth(), minLines = 5)
        HorizontalDivider()
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Allow AI package drafts", color = TextPrimary)
                Text("AI can prepare drafts, not publish directly.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = config.allow_ai_package_drafts, onCheckedChange = { config = config.copy(allow_ai_package_drafts = it) })
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Require admin approval to publish", color = TextPrimary)
                Text("Keep enabled to prevent unreviewed package changes.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = config.require_admin_approval_for_publish, onCheckedChange = { config = config.copy(require_admin_approval_for_publish = it) })
        }
        Button(
            onClick = {
                scope.launch {
                    saving = true
                    RoamingRepository.saveAdminAiConfigToBackend(config)
                        .onSuccess { config = it; loadedCredentials = it.credentials; onMessage("AI configuration saved") }
                        .onFailure { onMessage(it.message ?: "Failed to save AI configuration") }
                    saving = false
                }
            },
            enabled = !loading && !saving && config.max_output_tokens in 128..8192 && config.daily_limit_per_user in 1..200 && config.system_instructions.length <= 12000,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (saving) "Saving…" else "Save AI Configuration") }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
