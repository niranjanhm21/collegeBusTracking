package com.example.collegebustracker.domain

import com.example.collegebustracker.location.GpsValidator

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data object Empty : UiState<Nothing>
    data class Error(val message: String, val isPermissionDenied: Boolean = false) : UiState<Nothing>
}

data class RouteStop(
    val name: String,
    val order: Int,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val hasValidCoordinates: Boolean
        get() = GpsValidator.isValidCoordinate(latitude, longitude)
}

data class TripInfo(
    val tripId: String,
    val busNumber: String,
    val driverUid: String,
    val status: String,
    val startedAtMs: Long?,
    val endedAtMs: Long?
) {
    val isActive: Boolean get() = status == "ACTIVE"
}

data class BusNotice(
    val documentId: String,
    val busNumber: String,
    val severity: String,
    val message: String,
    val createdAtMs: Long?
)

data class AuditLogEntry(
    val documentId: String,
    val action: String,
    val actorRole: String,
    val busNumber: String,
    val targetId: String,
    val outcome: String,
    val createdAtMs: Long?
)

data class QrPassResponse(
    val token: String,
    val expiresAtMs: Long,
    val ttlSeconds: Int,
    val busNumber: String,
    val tripId: String
)

data class QrRedemptionResult(
    val studentId: String,
    val studentName: String,
    val busNumber: String,
    val tripId: String,
    val status: String,
    val verificationMethod: String
)

enum class QrScanUiState {
    READY,
    SCANNING,
    VALIDATING,
    ACCEPTED,
    REJECTED,
    EXPIRED
}

/**
 * Parses Firestore route stops safely supporting both legacy String lists
 * and v2 stop maps ({ name, order, latitude?, longitude? }).
 * NEVER assigns fabricated default coordinates to unknown stops.
 */
fun parseRouteStops(raw: Any?): List<RouteStop> {
    val list = raw as? List<*> ?: return emptyList()
    return list.mapIndexedNotNull { idx, entry ->
        when (entry) {
            is String -> entry.trim().takeIf { it.isNotEmpty() }?.let {
                RouteStop(name = it, order = idx + 1)
            }
            is Map<*, *> -> {
                val name = (entry["name"] as? String)?.trim().orEmpty()
                if (name.isEmpty()) return@mapIndexedNotNull null
                val order = (entry["order"] as? Number)?.toInt() ?: (idx + 1)
                val lat = (entry["latitude"] as? Number)?.toDouble()
                val lng = (entry["longitude"] as? Number)?.toDouble()
                val valid = GpsValidator.isValidCoordinate(lat, lng)
                RouteStop(
                    name = name,
                    order = order,
                    latitude = if (valid) lat else null,
                    longitude = if (valid) lng else null
                )
            }
            else -> null
        }
    }.sortedBy { it.order }
}
