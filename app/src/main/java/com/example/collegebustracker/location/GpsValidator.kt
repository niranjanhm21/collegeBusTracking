package com.example.collegebustracker.location

import com.example.collegebustracker.data.calculateDistanceKm

const val MAX_ACCEPTABLE_ACCURACY_METERS = 100.0f
const val MAX_IMPOSSIBLE_JUMP_SPEED_KMH = 160.0
const val MIN_WRITE_DISTANCE_METERS = 12.0
const val MIN_WRITE_INTERVAL_MS = 20_000L
const val FRESH_LOCATION_MS = 60_000L
const val DELAYED_LOCATION_MS = 120_000L

enum class LocationFreshness {
    FRESH,
    DELAYED,
    STALE,
    UNAVAILABLE,
    STOPPED
}

data class GpsSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val timestampMs: Long
)

sealed class GpsValidationResult {
    data object Accepted : GpsValidationResult()
    data class Rejected(val reason: String) : GpsValidationResult()
    data object Throttled : GpsValidationResult()
}

/**
 * Pure, testable GPS validation & write-throttling rules.
 * Rejects invalid coords, low-accuracy fixes, and physically impossible jumps.
 */
object GpsValidator {

    fun isValidCoordinate(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (latitude.isNaN() || longitude.isNaN() || latitude.isInfinite() || longitude.isInfinite()) return false
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    fun evaluate(
        candidate: GpsSample,
        previousAccepted: GpsSample?,
        isTripActive: Boolean,
        isAuthorizedDriver: Boolean
    ): GpsValidationResult {
        if (!isAuthorizedDriver) {
            return GpsValidationResult.Rejected("Driver authorization is invalid")
        }
        if (!isTripActive) {
            return GpsValidationResult.Rejected("No active trip")
        }
        if (!isValidCoordinate(candidate.latitude, candidate.longitude)) {
            return GpsValidationResult.Rejected("Invalid GPS coordinates")
        }
        if (candidate.accuracyMeters != null && candidate.accuracyMeters > MAX_ACCEPTABLE_ACCURACY_METERS) {
            return GpsValidationResult.Rejected("Low GPS accuracy (±${candidate.accuracyMeters.toInt()}m)")
        }

        if (previousAccepted != null) {
            val dtMs = (candidate.timestampMs - previousAccepted.timestampMs).coerceAtLeast(1L)
            val distKm = calculateDistanceKm(
                previousAccepted.latitude,
                previousAccepted.longitude,
                candidate.latitude,
                candidate.longitude
            )
            val impliedSpeedKmh = distKm / (dtMs / 3_600_000.0)
            if (impliedSpeedKmh > MAX_IMPOSSIBLE_JUMP_SPEED_KMH && distKm > 0.2) {
                return GpsValidationResult.Rejected("Suspicious GPS jump rejected")
            }

            val distMeters = distKm * 1000.0
            if (distMeters < MIN_WRITE_DISTANCE_METERS && dtMs < MIN_WRITE_INTERVAL_MS) {
                return GpsValidationResult.Throttled
            }
        }
        return GpsValidationResult.Accepted
    }

    fun classifyFreshness(
        isTracking: Boolean,
        hasCoordinates: Boolean,
        updatedAtMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): LocationFreshness {
        if (!hasCoordinates || updatedAtMs == null || updatedAtMs <= 0L) {
            return if (isTracking) LocationFreshness.UNAVAILABLE else LocationFreshness.STOPPED
        }
        val ageMs = (nowMs - updatedAtMs).coerceAtLeast(0L)
        return when {
            !isTracking && ageMs > DELAYED_LOCATION_MS -> LocationFreshness.STOPPED
            ageMs <= FRESH_LOCATION_MS -> LocationFreshness.FRESH
            ageMs <= DELAYED_LOCATION_MS -> LocationFreshness.DELAYED
            else -> LocationFreshness.STALE
        }
    }
}
