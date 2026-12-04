package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object CsvExportHelper {

  private fun escapeCsv(value: String): String {
    val sanitized = value.replace("\r", " ").replace("\n", " ")
    return if (sanitized.contains(",") || sanitized.contains("\"") || sanitized.contains(";")) {
      "\"" + sanitized.replace("\"", "\"\"") + "\""
    } else {
      sanitized
    }
  }

  private fun saveAndShareCsv(context: Context, filename: String, csvData: String) {
    try {
      val exportDir = File(context.cacheDir, "exports")
      if (!exportDir.exists()) exportDir.mkdirs()

      val file = File(exportDir, filename)
      file.writeText(csvData)

      val uri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
      )

      val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "RoamingIQ Export: $filename")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }

      context.startActivity(Intent.createChooser(shareIntent, "Share or Save $filename"))
      Toast.makeText(context, "Exported $filename successfully!", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
      Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_LONG).show()
    }
  }

  fun exportBookingsCsv(context: Context, bookings: List<BookingRecord>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_bookings_$today.csv"
    val sb = StringBuilder()

    sb.append("Booking ID,Reference,Item Title,Category,Guest Name,User ID,Operator ID,Date,Amount (INR),Status,Payment Mode,Admin Notes,Cancellation Reason\n")

    bookings.forEach { b ->
      val row = listOf(
        escapeCsv(b.bookingId),
        escapeCsv(b.referenceNumber),
        escapeCsv(b.itemTitle),
        escapeCsv(b.category),
        escapeCsv(b.guestName),
        escapeCsv(b.userId),
        escapeCsv(b.operatorId),
        escapeCsv(b.date),
        b.amountPaidInr.toString(),
        escapeCsv(b.status),
        escapeCsv(b.paymentMode),
        escapeCsv(b.adminNotes),
        escapeCsv(b.cancellationReason)
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportSupportThreadsCsv(context: Context, conversations: List<SupportConversation>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_support_conversations_$today.csv"
    val sb = StringBuilder()

    sb.append("Thread ID,Customer ID,Subject,Status,Total Messages,Internal Notes,Last Message\n")

    conversations.forEach { conv ->
      val lastMsg = conv.messages.lastOrNull()?.text ?: "No messages"
      val row = listOf(
        escapeCsv(conv.conversationId),
        escapeCsv(conv.userId),
        escapeCsv(conv.subject),
        escapeCsv(conv.status),
        conv.messages.size.toString(),
        escapeCsv(conv.internalAdminNote),
        escapeCsv(lastMsg)
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportOperatorsCsv(context: Context, operators: List<OperatorProfile>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_operators_$today.csv"
    val sb = StringBuilder()

    sb.append("Operator ID,Business Name,Category,Contact Lead,Email,Mobile,City,State,GSTIN,Status,Commission Rate (%)\n")

    operators.forEach { op ->
      val row = listOf(
        escapeCsv(op.operatorId),
        escapeCsv(op.businessName),
        escapeCsv(op.category),
        escapeCsv(op.contactName),
        escapeCsv(op.contactEmail),
        escapeCsv(op.mobileNumber),
        escapeCsv(op.city),
        escapeCsv(op.state),
        escapeCsv(op.gstin),
        escapeCsv(op.status),
        op.commissionPercentage.toString()
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportPropertiesCsv(context: Context, stays: List<StayItem>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_properties_$today.csv"
    val sb = StringBuilder()

    sb.append("Property ID,Name,Category,Location,City,Operator ID,Nightly Price (INR),Rating,Rooms Count,Status\n")

    stays.forEach { stay ->
      val row = listOf(
        escapeCsv(stay.id),
        escapeCsv(stay.name),
        escapeCsv(stay.category),
        escapeCsv(stay.location),
        escapeCsv(stay.city),
        escapeCsv(stay.assignedOperatorId),
        stay.pricePerNightInr.toString(),
        stay.rating.toString(),
        stay.rooms.size.toString(),
        escapeCsv(stay.publicationStatus)
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportBusesCsv(context: Context, buses: List<BusItem>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_private_buses_$today.csv"
    val sb = StringBuilder()

    sb.append("Schedule ID,Route ID,Operator Name,Bus Type,Origin,Destination,Departure,Arrival,Duration,Min Fare (INR),Max Fare (INR),Capacity,Data Source,Verification Status,Is Active,Booking Mode,Last Updated\n")

    buses.forEach { b ->
      val row = listOf(
        escapeCsv(b.id),
        escapeCsv(b.routeId),
        escapeCsv(b.operatorName),
        escapeCsv(b.busType),
        escapeCsv(b.origin),
        escapeCsv(b.destination),
        escapeCsv(b.departureTime),
        escapeCsv(b.arrivalTime),
        escapeCsv(b.duration),
        b.minFareInr.toString(),
        b.maxFareInr.toString(),
        escapeCsv(b.typicalCapacity),
        escapeCsv(b.dataSource),
        escapeCsv(b.verificationStatus),
        b.isActive.toString(),
        escapeCsv(b.bookingMode),
        escapeCsv(b.lastUpdated)
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportDestinationsCsv(context: Context, destinations: List<Destination>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_destinations_$today.csv"
    val sb = StringBuilder()

    sb.append("Destination ID,Name,State,Tagline,Best Time to Visit,Attractions Count,Daily Budget (INR),Category\n")

    destinations.forEach { d ->
      val row = listOf(
        escapeCsv(d.id),
        escapeCsv(d.name),
        escapeCsv(d.state),
        escapeCsv(d.tagline),
        escapeCsv(d.bestTimeToVisit),
        d.attractions.size.toString(),
        d.sampleBudgetPerDay.toString(),
        escapeCsv(d.category)
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportPackagesCsv(context: Context, packages: List<TravelPackage>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_packages_$today.csv"
    val sb = StringBuilder()

    sb.append("Package ID,Title,Destination,Duration (Days),Price (INR),Category,Organizer,Max Group Size\n")

    packages.forEach { p ->
      val row = listOf(
        escapeCsv(p.id),
        escapeCsv(p.title),
        escapeCsv(p.destination),
        p.durationDays.toString(),
        p.priceInr.toString(),
        escapeCsv(p.category),
        escapeCsv(p.organizer),
        p.maxGroupSize.toString()
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }

  fun exportAuditLogsCsv(context: Context, auditLogs: List<AuditLogEntry>) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val filename = "roamingiq_audit_logs_$today.csv"
    val sb = StringBuilder()

    sb.append("Log ID,Action,Actor ID,Timestamp,Details\n")

    auditLogs.forEach { log ->
      val row = listOf(
        escapeCsv(log.logId),
        escapeCsv(log.action),
        escapeCsv(log.actorId),
        escapeCsv(log.timestamp),
        escapeCsv(log.details)
      )
      sb.append(row.joinToString(",")).append("\n")
    }

    saveAndShareCsv(context, filename, sb.toString())
  }
}
