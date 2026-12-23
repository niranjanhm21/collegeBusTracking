package com.example.collegebustracker

import com.example.collegebustracker.data.STALE_LOCATION_THRESHOLD_MS
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.StudentResponseItem
import com.example.collegebustracker.data.TRIP_STATUS_OPTIONS
import com.example.collegebustracker.data.buildAttendanceCsv
import com.example.collegebustracker.data.calculateDistanceKm
import com.example.collegebustracker.data.estimateEtaMinutesRange
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.findMatchingStopWithCoordinates
import com.example.collegebustracker.data.formatDistance
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isApproachingStop
import com.example.collegebustracker.data.isLocationStale
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.mergeStudentResponses
import com.example.collegebustracker.data.normalizeResponseStatus
import com.example.collegebustracker.data.smoothSpeedKmh
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.domain.RouteStop
import com.example.collegebustracker.domain.parseRouteStops
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class DemoDataTest {

    @Test
    fun extractTimestampMillis_handlesSupportedTypes() {
        val now = 1_700_000_000_000L
        assertEquals(now, extractTimestampMillis(now))
        assertEquals(42L, extractTimestampMillis(42))
        assertEquals(1234L, extractTimestampMillis(1234.9))
        assertEquals(now, extractTimestampMillis(Date(now)))
        assertEquals(now, extractTimestampMillis(Timestamp(Date(now))))
        assertNull(extractTimestampMillis(null))
        assertNull(extractTimestampMillis("invalid"))
    }

    @Test
    fun isLocationStale_respectsThreshold() {
        val now = 1_000_000L
        assertTrue(isLocationStale(null, now))
        assertTrue(isLocationStale(0L, now))
        assertFalse(isLocationStale(now - 5_000L, now))
        assertFalse(isLocationStale(now - STALE_LOCATION_THRESHOLD_MS, now))
        assertTrue(isLocationStale(now - STALE_LOCATION_THRESHOLD_MS - 1L, now))
    }

    @Test
    fun formatRelativeTime_formatsRangesCleanly() {
        val now = 10_000_000L
        assertEquals("Not updated yet", formatRelativeTime(null, now))
        assertEquals("Just now", formatRelativeTime(now - 5_000L, now))
        assertEquals("30s ago", formatRelativeTime(now - 30_000L, now))
        assertEquals("5m ago", formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("2h ago", formatRelativeTime(now - 2 * 3_600_000L, now))
    }

    @Test
    fun tripStatusDisplay_resolvesKnownAndFallbackCodes() {
        TRIP_STATUS_OPTIONS.forEach { expected ->
            val actual = tripStatusDisplay(expected.code.lowercase())
            assertEquals(expected.code, actual.code)
            assertEquals(expected.label, actual.label)
        }
        val unknown = tripStatusDisplay("CUSTOM_HOLD")
        assertEquals("CUSTOM HOLD", unknown.label)
    }

    @Test
    fun normalizeResponseStatus_handlesVariants() {
        assertEquals("COMING", normalizeResponseStatus("coming"))
        assertEquals("NOT_COMING", normalizeResponseStatus("Not Coming"))
        assertEquals("NO_RESPONSE", normalizeResponseStatus("NO RESPONSE"))
        assertEquals("NO_RESPONSE", normalizeResponseStatus(null))
    }

    @Test
    fun mergeStudentResponses_mergesAllAssignedStudents() {
        val assignments = listOf(
            StudentAssignment("d1", "STU001", "Student One", "BUS001", " Village Junction ", "NO RESPONSE", "WAITING"),
            StudentAssignment("d2", "STU002", "Student Two", "BUS001", "Main Road", "NO RESPONSE", "WAITING"),
            StudentAssignment("d3", "STU003", "Student Three", "BUS001", "Bus Stand", "COMING", "BOARDED")
        )
        val live = listOf(
            StudentResponseItem("uid1", "Student One", "stu001", status = "NOT_COMING", busNumber = "BUS001", updatedAtMs = 5000L)
        )
        val merged = mergeStudentResponses(assignments, live, "BUS001")
        assertEquals(3, merged.size)
        assertEquals("STU003", merged[0].studentId)
        assertEquals("STU001", merged[1].studentId)
        assertEquals("NOT_COMING", merged[1].status)
        assertEquals("Village Junction", merged[1].pickupStop)
        assertEquals("STU002", merged[2].studentId)
        assertEquals("NO_RESPONSE", merged[2].status)
    }

    @Test
    fun parseRouteStops_supportsLegacyAndStructuredWithoutFabricatingCoords() {
        val legacy = parseRouteStops(listOf("Gate", " Main Road "))
        assertEquals(2, legacy.size)
        assertFalse(legacy[0].hasValidCoordinates)

        val structured = parseRouteStops(
            listOf(
                mapOf("name" to "Campus Gate", "order" to 2, "latitude" to 12.9716, "longitude" to 77.5946),
                mapOf("name" to "Bad Stop", "order" to 1, "latitude" to 999.0, "longitude" to 77.0)
            )
        )
        assertEquals("Bad Stop", structured[0].name)
        assertFalse(structured[0].hasValidCoordinates)
        assertEquals("Campus Gate", structured[1].name)
        assertTrue(structured[1].hasValidCoordinates)

        assertNull(findMatchingStopWithCoordinates(structured, "Bad Stop"))
        assertNotNull(findMatchingStopWithCoordinates(structured, "Campus Gate"))
        assertNull(findMatchingStopWithCoordinates(structured, "Unknown Stop"))
    }

    @Test
    fun eta_returnsNullWhenLocationIsStaleOrInvalid() {
        assertNull(estimateEtaMinutesRange(2.0, 25.0, isFreshLocation = false))
        assertNull(estimateEtaMinutesRange(-1.0, 25.0, isFreshLocation = true))
        assertEquals("Arriving now", estimateEtaMinutesRange(0.10, 20.0, isFreshLocation = true))
        val eta = estimateEtaMinutesRange(2.5, 25.0, isFreshLocation = true)
        assertNotNull(eta)
        assertTrue(eta!!.endsWith("min"))
    }

    @Test
    fun distance_speed_and_csv_behaveSafely() {
        assertEquals(0.0, calculateDistanceKm(12.97, 77.59, 12.97, 77.59), 0.0001)
        assertEquals("450 m", formatDistance(0.45))
        assertEquals("2.3 km", formatDistance(2.34))
        assertTrue(isApproachingStop(0.5))
        assertFalse(isApproachingStop(0.51))

        assertEquals(0.0, smoothSpeedKmh(0.2f, null), 0.01)
        assertEquals(36.0, smoothSpeedKmh(10.0f, null), 0.01)
        assertFalse(isOverspeed(45.0))
        assertTrue(isOverspeed(45.1))

        val students = listOf(
            StudentAssignment("1", "STU002", "Doe, \"Jane\"", "BUS001", " Main Road ", "NOT_COMING", "ABSENT"),
            StudentAssignment("2", "STU001", "Student One", "BUS001", "Village Junction", "COMING", "BOARDED")
        )
        val lines = buildAttendanceCsv(students).trimEnd().lines()
        assertEquals("Student ID,Name,Bus,Pickup Stop,Response,Boarding Status", lines[0])
        assertEquals("STU002,\"Doe, \"\"Jane\"\"\",BUS001,Main Road,NOT_COMING,ABSENT", lines[2])
    }

    @Test
    fun friendlyFirestoreError_neverLeaksInternalExceptionText() {
        val perm = friendlyFirestoreError(RuntimeException("PERMISSION_DENIED: internal rule path /users/xyz"))
        assertFalse(perm.contains("/users/xyz"))
        assertTrue(perm.contains("Access denied"))

        val offline = friendlyFirestoreError(RuntimeException("UNAVAILABLE: UnknownHostException"))
        assertTrue(offline.contains("offline"))

        assertEquals("Safe fallback", friendlyFirestoreError(RuntimeException("Secret stack trace"), "Safe fallback"))
    }
}
