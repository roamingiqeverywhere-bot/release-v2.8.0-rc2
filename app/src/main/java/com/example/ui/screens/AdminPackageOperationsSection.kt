package com.example.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPackageOperationsSection(packages:List<TravelPackage>,onMessage:(String)->Unit) {
 val scope=rememberCoroutineScope()
 var packageId by remember { mutableStateOf("") }; var departure by remember { mutableStateOf("") }
 var services by remember { mutableStateOf<List<BackendPackageServiceDto>>(emptyList()) }
 var readiness by remember { mutableStateOf<BackendPackageReadinessResponse?>(null) }
 var error by remember { mutableStateOf<String?>(null) }; var loading by remember { mutableStateOf(false) }
 var type by remember { mutableStateOf("BUS") }; var supplier by remember { mutableStateOf("") }
 var serviceName by remember { mutableStateOf("") }; var serviceDate by remember { mutableStateOf("") }; var notes by remember { mutableStateOf("") }
 fun refresh(){ if(packageId.isBlank()||departure.isBlank()) return; scope.launch {
  loading=true; error=null
  RoamingRepository.fetchPackageOperationsServices(packageId,departure).onSuccess{services=it.services}.onFailure{error=it.message}
  RoamingRepository.fetchPackageOperationsReadiness(packageId).onSuccess{readiness=it}.onFailure{if(error==null)error=it.message}
  loading=false
 }}
 LaunchedEffect(packages){ if(packageId.isBlank()&&packages.isNotEmpty())packageId=packages.first().id }
 LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.fillMaxWidth()){
  item { Text("Package supplier & departure operations",style=MaterialTheme.typography.titleLarge); Text("Manage supplier assignments and verify readiness. Customer booking and payment remain disabled by default.") }
  item {
   var expanded by remember{mutableStateOf(false)}
   ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
    OutlinedTextField(value=packages.firstOrNull{it.id==packageId}?.title?:packageId,onValueChange={},readOnly=true,label={Text("Package")},modifier=Modifier.menuAnchor().fillMaxWidth())
    ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){packages.forEach{p->DropdownMenuItem(text={Text(p.title)},onClick={packageId=p.id;expanded=false;services=emptyList();refresh()})}}
   }
  }
  item { OutlinedTextField(departure,{departure=it},label={Text("Departure date (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth()); Button(onClick={refresh()},enabled=departure.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))){Text(if(loading)"Loading…" else "Load departure")} }
  if(error!=null)item{Text(error!!,color=MaterialTheme.colorScheme.error);Text("HTTP 503 indicates migration 20261214_package_operations.sql is not yet applied to the existing production database. No placeholder data is displayed.",style=MaterialTheme.typography.bodySmall)}
  readiness?.let{r->item{Card{Column(Modifier.padding(12.dp)){Text("Readiness");Text("Customer booking: ${if(r.customer_booking_enabled)"ENABLED" else "DISABLED"}");Text("Payments: ${if(r.payment_enabled)"ENABLED" else "DISABLED"}");r.departures.forEach{(d,g)->Text("$d — ${g["confirmed_service_count"]?:0}/${g["service_count"]?:0} confirmed · ready=${g["ready"]?:false}")}}}}}
  item {
   Text("Add supplier assignment",style=MaterialTheme.typography.titleMedium)
   var ex by remember{mutableStateOf(false)}
   ExposedDropdownMenuBox(expanded=ex,onExpandedChange={ex=it}){OutlinedTextField(type,{},{},label={Text("Service type")},readOnly=true,modifier=Modifier.menuAnchor().fillMaxWidth());ExposedDropdownMenu(expanded=ex,onDismissRequest={ex=false}){listOf("BUS","TRAIN","FLIGHT","STAY","LOCAL_TRANSPORT","ACTIVITY","EVENT").forEach{DropdownMenuItem(text={Text(it)},onClick={type=it;ex=false})}}}
   OutlinedTextField(supplier,{supplier=it},label={Text("Supplier / operator")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(serviceName,{serviceName=it},label={Text("Service / booking reference")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(serviceDate,{serviceDate=it},label={Text("Service date (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(notes,{notes=it},label={Text("Notes / evidence summary")},modifier=Modifier.fillMaxWidth())
   Button(enabled=departure.matches(Regex("\\d{4}-\\d{2}-\\d{2}")),onClick={scope.launch{
    RoamingRepository.createPackageOperationsService(packageId,BackendPackageServiceRequest(departure,type,supplier,serviceName,service_date=serviceDate,notes=notes))
     .onSuccess{onMessage("Supplier assignment saved");supplier="";serviceName="";serviceDate="";notes="";refresh()}
     .onFailure{onMessage(it.message?:"Save failed")}
   }}){Text("Save assignment")}
  }
  item{Text("Current assignments",style=MaterialTheme.typography.titleMedium);if(services.isEmpty())Text("No assignments recorded for this departure.")}
  items(services.size){i->val svc=services[i];item{}}
  items(services.size){i->val svc=services[i];Card{Column(Modifier.padding(12.dp)){Text("${svc.service_type} — ${svc.service_name}");Text("Supplier: ${svc.supplier_name}");Text("${svc.availability_status} · ${svc.confirmation_status}");TextButton(onClick={scope.launch{RoamingRepository.updatePackageOperationsService(svc.id,mapOf("availability_status" to "AVAILABLE","confirmation_status" to "CONFIRMED")).onSuccess{onMessage("Marked confirmed; verify supplier evidence first.");refresh()}.onFailure{onMessage(it.message?:"Update failed")}}}){Text("Mark confirmed")}}}}
  item{Text("Booking and payment switches are intentionally not exposed here. Keep both disabled until supplier confirmations and operational review are complete.")}
 }
}
