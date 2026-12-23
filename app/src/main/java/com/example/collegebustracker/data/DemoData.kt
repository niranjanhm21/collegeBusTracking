package com.example.collegebustracker.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val DEFAULT_BUS_NUMBER = "BUS001"
const val STALE_LOCATION_THRESHOLD_MS = 2 * 60 * 1000L
const val OVERSPEED_LIMIT_KMH = 45.0
const val APPROACHING_STOP_KM = 0.5
const val ARRIVING_NOW_KM = 0.15

val DEFAULT_ROUTE_STOPS = listOf(
    "College Main Gate",
    "Stop 1 - Main Road",
    "Stop 2 - Village Junction",
    "Stop 3 - Bus Stand",
    "Stop 4 - Market",
    "Stop 5 - Final Pickup Point"
)

data class StopCoordinate(val latitude: Double, val longitude: Double)

// Sample demo stop coordinates (used for Haversine ETA when Firestore stops don't include coordinates yet)
val DEFAULT_STOP_COORDINATES: Map<String, StopCoordinate> = mapOf(
    "college main gate" to StopCoordinate(19.0760, 72.8777),
    "main road" to StopCoordinate(19.0825, 72.8810),
    "village junction" to StopCoordinate(19.0890, 72.8860),
    "bus stand" to StopCoordinate(19.0940, 72.8910),
    "market" to StopCoordinate(19.0990, 72.8960),
    "final pickup point" to StopCoordinate(19.1045, 72.9010)
)

val TRIP_STATUS_OPTIONS = listOf(
    TripStatusOption("READY", "🟢", "Ready to Start", "Bus is ready at starting point"),
    TripStatusOption("STARTED", "🚌", "Left Starting Point", "Bus has started its route"),
    TripStatusOption("FIRST_STUDENT_PICKED", "👤", "Picked First Student", "Pickup is underway"),
    TripStatusOption("RUNNING_LATE", "⏰", "Running Late", "Expect a slight delay"),
    TripStatusOption("ROUTE_COMPLETED", "🏁", "Route Completed", "All stops covered"),
    TripStatusOption("REACHED_COLLEGE", "🏫", "Reached College", "Trip completed safely")
)

data class TripStatusOption(
    val code: String,
    val icon: String,
    val label: String,
    val description: String
)

data class UserSession(
    val uid: String,
    val email: String,
    val role: String,
    val fullName: String,
    val studentId: String,
    val busNumber: String,
    val pickupStop: String,
    val hasBusNumberInProfile: Boolean = true,
    val hasStudentIdInProfile: Boolean = true
)

data class BusInfo(
    val documentId: String,
    val busNumber: String,
    val driverName: String,
    val status: String,
    val driverStatus: String,
    val latitude: Double?,
    val longitude: Double?,
    val speedKmh: Double? = null,
    val locationTracking: Boolean,
    val locationUpdatedAtMs: Long?
)

data class StudentAssignment(
    val documentId: String,
    val studentId: String,
    val studentName: String,
    val busNumber: String,
    val pickupStop: String,
    val response: String,
    val boardingStatus: String
)

data class StudentResponseItem(
    val documentId: String,
    val studentName: String,
    val studentId: String,
    val pickupStop: String = "",
    val status: String,
    val busNumber: String,
    val updatedAtMs: Long?
)

data class SosAlertItem(
    val documentId: String,
    val busNumber: String,
    val alertType: String,
    val message: String,
    val status: String,
    val createdAtMs: Long?,
    val latitude: Double?,
    val longitude: Double?
)

data class IssueReportItem(
    val documentId: String,
    val studentUid: String,
    val studentName: String,
    val busNumber: String,
    val category: String,
    val description: String,
    val status: String,
    val createdAtMs: Long?
)

data class QrPassData(
    val busNumber: String,
    val studentId: String,
    val dateKey: String
)

object Collections {
    const val USERS = "users"
    const val BUSES = "buses"
    const val STUDENT_ASSIGNMENTS = "studentAssignments"
    const val STUDENT_STATUS = "studentStatus"
    const val STUDENT_BOARDING = "studentBoarding"
    const val DRIVER_STATUS = "driverStatus"
    const val SOS_ALERTS = "sosAlerts"
    const val ROUTES = "routes"
    const val ISSUES = "issues"
}

fun extractTimestampMillis(value: Any?): Long? = when (value) {
    is Timestamp -> value.toDate().time
    is Long -> value
    is Int -> value.toLong()
    is Double -> value.toLong()
    is Date -> value.time
    else -> null
}

fun isLocationStale(updatedAtMs: Long?, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (updatedAtMs == null || updatedAtMs <= 0L) return true
    return (nowMs - updatedAtMs) > STALE_LOCATION_THRESHOLD_MS
}

fun formatRelativeTime(updatedAtMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
    if (updatedAtMs == null || updatedAtMs <= 0L) return "Not updated yet"
    val diffSec = ((nowMs - updatedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 10 -> "Just now"
        diffSec < 60 -> "${diffSec}s ago"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86_400 -> "${diffSec / 3600}h ago"
        else -> SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(updatedAtMs))
    }
}

fun formatTimestamp(ms: Long?): String {
    if (ms == null || ms <= 0L) return "Unknown time"
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(ms))
}

fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
}

fun tripStatusDisplay(code: String?): TripStatusOption {
    val normalized = code?.uppercase(Locale.getDefault()) ?: "READY"
    return TRIP_STATUS_OPTIONS.firstOrNull { it.code == normalized }
        ?: TripStatusOption(normalized, "🚌", normalized.replace("_", " "), "Latest trip status")
}

// =====================================================
// Smart Distance, ETA & Safety Speed Utilities
// =====================================================

fun lookupDemoStopCoordinate(stopName: String?): StopCoordinate? {
    if (stopName.isNullOrBlank()) return null
    val normalized = stopName.trim().lowercase(Locale.getDefault())
    DEFAULT_STOP_COORDINATES.entries.firstOrNull { normalized.contains(it.key) }?.let {
        return it.value
    }
    return DEFAULT_STOP_COORDINATES["village junction"]
}

fun calculateDistanceKm(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double
): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val rLat1 = Math.toRadians(lat1)
    val rLat2 = Math.toRadians(lat2)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    return earthRadiusKm * c
}

fun isApproachingStop(distanceKm: Double?, thresholdKm: Double = APPROACHING_STOP_KM): Boolean {
    return distanceKm != null && distanceKm >= 0.0 && distanceKm <= thresholdKm
}

fun estimateEtaMinutesRange(distanceKm: Double, speedKmh: Double? = null): String {
    if (distanceKm <= ARRIVING_NOW_KM) return "Arriving now"
    val effectiveSpeed = when {
        speedKmh != null && speedKmh >= 12.0 -> speedKmh.coerceAtMost(55.0)
        else -> 25.0 // sensible campus route average when stationary/unknown
    }
    val rawMinutes = (distanceKm / effectiveSpeed) * 60.0
    val low = (rawMinutes * 0.85).roundToInt().coerceAtLeast(1)
    val high = (rawMinutes * 1.25).roundToInt().coerceAtLeast(low + 1)
    return if (high > 180) "Over 3 hrs" else "$low–$high min"
}

fun formatDistance(distanceKm: Double): String {
    return if (distanceKm < 1.0) {
        "${(distanceKm * 1000).roundToInt()} m"
    } else {
        "${"%.1f".format(Locale.US, distanceKm)} km"
    }
}

fun smoothSpeedKmh(rawSpeedMs: Float, previousSpeedKmh: Double? = null): Double {
    val currentKmh = (rawSpeedMs.toDouble() * 3.6).coerceIn(0.0, 140.0)
    val filtered = if (currentKmh < 1.0) 0.0 else currentKmh
    return if (previousSpeedKmh == null) {
        filtered
    } else {
        (previousSpeedKmh * 0.6) + (filtered * 0.4)
    }.coerceIn(0.0, 140.0)
}

fun isOverspeed(speedKmh: Double?, limitKmh: Double = OVERSPEED_LIMIT_KMH): Boolean {
    return speedKmh != null && speedKmh > limitKmh
}

// =====================================================
// Student Response Merge
// =====================================================

fun mergeStudentResponses(
    assignments: List<StudentAssignment>,
    liveStatuses: List<StudentResponseItem>,
    busNumber: String
): List<StudentResponseItem> {
    val merged = linkedMapOf<String, StudentResponseItem>()

    assignments.sortedBy { it.studentId }.forEach { assignment ->
        val normalizedStatus = normalizeResponseStatus(assignment.response)
        merged[assignment.studentId] = StudentResponseItem(
            documentId = assignment.documentId,
            studentName = assignment.studentName,
            studentId = assignment.studentId,
            pickupStop = assignment.pickupStop.trim(),
            status = normalizedStatus,
            busNumber = assignment.busNumber,
            updatedAtMs = null
        )
    }

    liveStatuses.forEach { live ->
        val normalizedStatus = normalizeResponseStatus(live.status)
        val matchedKey = merged.keys.firstOrNull {
            it.equals(live.studentId, ignoreCase = true)
        } ?: merged.entries.firstOrNull {
            it.value.studentName.equals(live.studentName, ignoreCase = true)
        }?.key

        if (matchedKey != null) {
            val existing = merged[matchedKey]!!
            merged[matchedKey] = existing.copy(
                status = if (normalizedStatus != "NO_RESPONSE") normalizedStatus else existing.status,
                updatedAtMs = live.updatedAtMs ?: existing.updatedAtMs
            )
        } else {
            merged[live.documentId] = live.copy(
                busNumber = live.busNumber.ifBlank { busNumber },
                status = normalizedStatus
            )
        }
    }

    return merged.values.sortedWith(
        compareBy<StudentResponseItem> {
            when (it.status) {
                "COMING" -> 0
                "NOT_COMING" -> 1
                else -> 2
            }
        }.thenBy { it.studentId }
    )
}

fun normalizeResponseStatus(raw: String?): String {
    return when (raw?.trim()?.uppercase(Locale.getDefault())) {
        "COMING" -> "COMING"
        "NOT_COMING", "NOT COMING" -> "NOT_COMING"
        else -> "NO_RESPONSE"
    }
}

// =====================================================
// QR Boarding Pass Payload (Non-Sensitive Demo Token)
// =====================================================

fun buildStudentQrPayload(
    busNumber: String,
    studentId: String,
    dateKey: String = todayDateKey()
): String {
    return "CBT|${busNumber.trim().uppercase(Locale.US)}|${studentId.trim().uppercase(Locale.US)}|${dateKey.trim()}"
}

fun parseStudentQrPayload(raw: String?): QrPassData? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.trim().split("|")
    if (parts.size != 4 || parts[0] != "CBT") return null
    val busNumber = parts[1].trim()
    val studentId = parts[2].trim()
    val dateKey = parts[3].trim()
    if (busNumber.isEmpty() || studentId.isEmpty() || dateKey.isEmpty()) return null
    return QrPassData(busNumber = busNumber, studentId = studentId, dateKey = dateKey)
}

// =====================================================
// Attendance CSV Export (RFC 4180 Safe)
// =====================================================

private fun escapeCsvField(value: String): String {
    val clean = value.trim()
    return if (clean.contains(',') || clean.contains('"') || clean.contains('\n') || clean.contains('\r')) {
        "\"${clean.replace("\"", "\"\"")}\""
    } else {
        clean
    }
}

fun buildAttendanceCsv(students: List<StudentAssignment>): String {
    val sb = StringBuilder()
    sb.appendLine("Student ID,Name,Bus,Pickup Stop,Response,Boarding Status")
    students.sortedWith(compareBy({ it.busNumber }, { it.studentId })).forEach { s ->
        sb.appendLine(
            listOf(
                escapeCsvField(s.studentId),
                escapeCsvField(s.studentName),
                escapeCsvField(s.busNumber),
                escapeCsvField(s.pickupStop),
                escapeCsvField(s.response),
                escapeCsvField(s.boardingStatus)
            ).joinToString(",")
        )
    }
    return sb.toString()
}

fun shareCsvText(context: Context, title: String, csvContent: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, csvContent)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Export Attendance CSV"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app available to share CSV", Toast.LENGTH_SHORT).show()
    }
}

// =====================================================
// Error Formatting & Firestore / Maps Helpers
// =====================================================

fun friendlyFirestoreError(error: Exception?, fallback: String = "Operation failed"): String {
    val msg = error?.message ?: return fallback
    return if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
        "Permission denied by Firestore rules. Ensure your users/{uid} profile has busNumber (e.g. BUS001) and matching role."
    } else {
        "$fallback: $msg"
    }
}

fun openInGoogleMaps(
    context: Context,
    latitude: Double,
    longitude: Double,
    label: String = "College Bus"
) {
    val encodedLabel = android.net.Uri.encode(label)
    val geoUri = "geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)".toUri()
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
    try {
        context.startActivity(geoIntent)
    } catch (_: ActivityNotFoundException) {
        val webUri = "https://www.google.com/maps/search/?api=1&query=$latitude,$longitude".toUri()
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No maps app or browser available", Toast.LENGTH_SHORT).show()
        }
    }
}

fun findBusDocumentAndUpdate(
    db: FirebaseFirestore,
    busNumber: String,
    updates: Map<String, Any>,
    onComplete: (Boolean, Exception?) -> Unit = { _, _ -> }
) {
    db.collection(Collections.BUSES)
        .whereEqualTo("busNumber", busNumber)
        .limit(1)
        .get()
        .addOnSuccessListener { snapshot ->
            if (!snapshot.isEmpty) {
                snapshot.documents[0].reference
                    .update(updates)
                    .addOnSuccessListener { onComplete(true, null) }
                    .addOnFailureListener { err -> onComplete(false, err) }
            } else {
                onComplete(false, IllegalStateException("Bus $busNumber not found"))
            }
        }
        .addOnFailureListener { err -> onComplete(false, err) }
}
