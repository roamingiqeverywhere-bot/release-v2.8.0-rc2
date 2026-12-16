package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPackageOperationsSection(
    packages: List<TravelPackage>,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var packageId by remember { mutableStateOf("") }
    var departure by remember { mutableStateOf("") }
    var services by remember { mutableStateOf<List<BackendPackageServiceDto>>(emptyList()) }
    var readiness by remember { mutableStateOf<BackendPackageReadinessResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf("BUS") }
    var supplier by remember { mutableStateOf("") }
    var serviceName by remember { mutableStateOf("") }
    var serviceDate by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    fun refresh() {
        if (packageId.isBlank() || departure.isBlank()) return
        scope.launch {
            loading = true
            error = null
            RoamingRepository.fetchPackageOperationsServices(packageId, departure)
                .onSuccess { services = it.services }
                .onFailure { error = it.message }
            RoamingRepository.fetchPackageOperationsReadiness(packageId)
                .onSuccess { readiness = it }
                .onFailure { if (error == null) error = it.message }
            loading = false
        }
    }

    LaunchedEffect(packages) {
        if (packageId.isBlank() && packages.isNotEmpty()) packageId = packages.first().id
    }

    // This section is hosted inside AdminPortalScreen's LazyColumn item.
    // Use a regular Column here: a nested, unbounded LazyColumn crashes on tab entry.
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Package supplier & departure operations", style = MaterialTheme.typography.titleLarge)
        Text("Manage supplier assignments and verify readiness. Customer booking and payment remain disabled by default.")

        var packageMenuExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = packageMenuExpanded,
            onExpandedChange = { packageMenuExpanded = it }
        ) {
            OutlinedTextField(
                value = packages.firstOrNull { it.id == packageId }?.title ?: packageId,
                onValueChange = {},
                readOnly = true,
                label = { Text("Package") },
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = packageMenuExpanded,
                onDismissRequest = { packageMenuExpanded = false }
            ) {
                packages.forEach { p ->
                    DropdownMenuItem(
                        text = { Text(p.title) },
                        onClick = {
                            packageId = p.id
                            packageMenuExpanded = false
                            services = emptyList()
                            readiness = null
                            error = null
                            refresh()
                        }
                    )
                }
            }
        }

        OutlinedTextField(
            value = departure,
            onValueChange = { departure = it },
            label = { Text("Departure date (YYYY-MM-DD)") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { refresh() },
            enabled = departure.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && packageId.isNotBlank() && !loading
        ) {
            Text(if (loading) "Loading…" else "Load departure")
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            Text(
                "HTTP 503 indicates migration 20261214_package_operations.sql may not yet be applied to the production database. No placeholder data is displayed.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        readiness?.let { r ->
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Readiness", style = MaterialTheme.typography.titleMedium)
                    Text("Customer booking: ${if (r.customer_booking_enabled) "ENABLED" else "DISABLED"}")
                    Text("Payments: ${if (r.payment_enabled) "ENABLED" else "DISABLED"}")
                    r.departures.forEach { (date, group) ->
                        Text("$date — ${group["confirmed_service_count"] ?: 0}/${group["service_count"] ?: 0} confirmed · ready=${group["ready"] ?: false}")
                    }
                }
            }
        }

        Text("Add supplier assignment", style = MaterialTheme.typography.titleMedium)
        var serviceTypeExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = serviceTypeExpanded,
            onExpandedChange = { serviceTypeExpanded = it }
        ) {
            OutlinedTextField(
                value = type,
                onValueChange = {},
                label = { Text("Service type") },
                readOnly = true,
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = serviceTypeExpanded,
                onDismissRequest = { serviceTypeExpanded = false }
            ) {
                listOf("BUS", "TRAIN", "FLIGHT", "STAY", "LOCAL_TRANSPORT", "ACTIVITY", "EVENT").forEach { serviceType ->
                    DropdownMenuItem(
                        text = { Text(serviceType) },
                        onClick = {
                            type = serviceType
                            serviceTypeExpanded = false
                        }
                    )
                }
            }
        }

        OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier / operator") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(serviceName, { serviceName = it }, label = { Text("Service / booking reference") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(serviceDate, { serviceDate = it }, label = { Text("Service date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes / evidence summary") }, modifier = Modifier.fillMaxWidth())

        Button(
            enabled = departure.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && packageId.isNotBlank(),
            onClick = {
                scope.launch {
                    RoamingRepository.createPackageOperationsService(
                        packageId,
                        BackendPackageServiceRequest(
                            departure, type, supplier, serviceName,
                            service_date = serviceDate,
                            notes = notes
                        )
                    ).onSuccess {
                        onMessage("Supplier assignment saved")
                        supplier = ""
                        serviceName = ""
                        serviceDate = ""
                        notes = ""
                        refresh()
                    }.onFailure {
                        onMessage(it.message ?: "Save failed")
                    }
                }
            }
        ) {
            Text("Save assignment")
        }

        Text("Current assignments", style = MaterialTheme.typography.titleMedium)
        if (services.isEmpty()) {
            Text("No assignments recorded for this departure.")
        } else {
            services.forEach { svc ->
                Card {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${svc.service_type} — ${svc.service_name}")
                        Text("Supplier: ${svc.supplier_name}")
                        Text("${svc.availability_status} · ${svc.confirmation_status}")
                        TextButton(
                            onClick = {
                                scope.launch {
                                    RoamingRepository.updatePackageOperationsService(
                                        svc.id,
                                        mapOf("availability_status" to "AVAILABLE", "confirmation_status" to "CONFIRMED")
                                    ).onSuccess {
                                        onMessage("Marked confirmed; verify supplier evidence first.")
                                        refresh()
                                    }.onFailure {
                                        onMessage(it.message ?: "Update failed")
                                    }
                                }
                            }
                        ) {
                            Text("Mark confirmed")
                        }
                    }
                }
            }
        }

        Text("Booking and payment switches are intentionally not exposed here. Keep both disabled until supplier confirmations and operational review are complete.")
    }
}
