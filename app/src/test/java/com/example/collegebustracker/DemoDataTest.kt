package com.example.collegebustracker

import com.example.collegebustracker.data.STALE_LOCATION_THRESHOLD_MS
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.StudentResponseItem
import com.example.collegebustracker.data.TRIP_STATUS_OPTIONS
import com.example.collegebustracker.data.buildAttendanceCsv
import com.example.collegebustracker.data.buildStudentQrPayload
import com.example.collegebustracker.data.calculateDistanceKm
import com.example.collegebustracker.data.estimateEtaMinutesRange
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.formatDistance
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isApproachingStop
import com.example.collegebustracker.data.isLocationStale
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.lookupDemoStopCoordinate
import com.example.collegebustracker.data.mergeStudentResponses
import com.example.collegebustracker.data.normalizeResponseStatus
import com.example.collegebustracker.data.parseStudentQrPayload
import com.example.collegebustracker.data.smoothSpeedKmh
import com.example.collegebustracker.data.tripStatusDisplay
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
    fun extractTimestampMillis_handlesAllSupportedTypes() {
        val now = 1_700_000_000_000L
        assertEquals(now, extractTimestampMillis(now))
        assertEquals(42L, extractTimestampMillis(42))
        assertEquals(1234L, extractTimestampMillis(1234.9))
        assertEquals(now, extractTimestampMillis(Date(now)))
        assertEquals(now, extractTimestampMillis(Timestamp(Date(now))))
        assertNull(extractTimestampMillis(null))
        assertNull(extractTimestampMillis("not-a-timestamp"))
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
        assertEquals("CUSTOM_HOLD", unknown.code)
        assertEquals("CUSTOM HOLD", unknown.label)
    }

    @Test
    fun normalizeResponseStatus_handlesVariants() {
        assertEquals("COMING", normalizeResponseStatus("coming"))
        assertEquals("COMING", normalizeResponseStatus("  COMING "))
        assertEquals("NOT_COMING", normalizeResponseStatus("NOT_COMING"))
        assertEquals("NOT_COMING", normalizeResponseStatus("Not Coming"))
        assertEquals("NO_RESPONSE", normalizeResponseStatus("NO RESPONSE"))
        assertEquals("NO_RESPONSE", normalizeResponseStatus(""))
        assertEquals("NO_RESPONSE", normalizeResponseStatus(null))
    }

    @Test
    fun mergeStudentResponses_showsAllAssignedStudentsAndOverlaysLiveStatus() {
        val assignments = listOf(
            StudentAssignment("doc1", "STU001", "Student One", "BUS001", " Village Junction ", "NO RESPONSE", "WAITING"),
            StudentAssignment("doc2", "STU002", "Student Two", "BUS001", "Main Road", "NO RESPONSE", "WAITING"),
            StudentAssignment("doc3", "STU003", "Student Three", "BUS001", "Bus Stand", "COMING", "BOARDED")
        )
        val live = listOf(
            StudentResponseItem(
                documentId = "uid-stu-1",
                studentName = "Student One",
                studentId = "stu001",
                status = "NOT_COMING",
                busNumber = "BUS001",
                updatedAtMs = 999_000L
            )
        )

        val merged = mergeStudentResponses(assignments, live, "BUS001")
        assertEquals(3, merged.size)
        assertEquals("STU003", merged[0].studentId)
        assertEquals("COMING", merged[0].status)
        assertEquals("STU001", merged[1].studentId)
        assertEquals("NOT_COMING", merged[1].status)
        assertEquals(999_000L, merged[1].updatedAtMs)
        assertEquals("Village Junction", merged[1].pickupStop)
        assertEquals("STU002", merged[2].studentId)
        assertEquals("NO_RESPONSE", merged[2].status)
    }

    @Test
    fun mergeStudentResponses_matchesByNameFallbackAndKeepsUnknownLiveStudent() {
        val assignments = listOf(
            StudentAssignment("doc1", "STU001", "Student One", "BUS001", "Village Junction", "COMING", "WAITING")
        )
        val live = listOf(
            StudentResponseItem("uid-1", "student one", "ABCDEF", "", "NOT_COMING", "BUS001", 123L),
            StudentResponseItem("uid-9", "Guest Student", "STU099", "", "COMING", "BUS001", 456L)
        )

        val merged = mergeStudentResponses(assignments, live, "BUS001")
        assertEquals(2, merged.size)
        assertEquals("STU099", merged[0].studentId)
        assertEquals("COMING", merged[0].status)
        assertEquals("STU001", merged[1].studentId)
        assertEquals("NOT_COMING", merged[1].status)
        assertEquals(123L, merged[1].updatedAtMs)
    }

    @Test
    fun friendlyFirestoreError_explainsPermissionDeniedClearly() {
        val msg = friendlyFirestoreError(
            RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions."),
            "Save failed"
        )
        assertTrue(msg.contains("users/{uid}"))
        assertTrue(msg.contains("busNumber"))

        val generic = friendlyFirestoreError(RuntimeException("Network timeout"), "Save failed")
        assertEquals("Save failed: Network timeout", generic)
        assertEquals("Fallback", friendlyFirestoreError(null, "Fallback"))
    }

    @Test
    fun haversineDistance_andEta_workAccurately() {
        assertEquals(0.0, calculateDistanceKm(19.0760, 72.8777, 19.0760, 72.8777), 0.0001)
        val dist = calculateDistanceKm(19.0760, 72.8777, 19.0890, 72.8860)
        assertTrue("Expected ~1.69 km, got $dist", dist in 1.5..1.9)

        assertEquals("Arriving now", estimateEtaMinutesRange(0.10, 20.0))
        val eta = estimateEtaMinutesRange(2.5, 25.0)
        assertTrue("ETA should end with min: $eta", eta.endsWith("min"))
        assertEquals("Over 3 hrs", estimateEtaMinutesRange(100.0, 20.0))

        assertEquals("450 m", formatDistance(0.45))
        assertEquals("2.3 km", formatDistance(2.34))
        assertTrue(isApproachingStop(0.5))
        assertFalse(isApproachingStop(0.51))
        assertFalse(isApproachingStop(null))
        assertNotNull(lookupDemoStopCoordinate("Village Junction"))
        assertNull(lookupDemoStopCoordinate(""))
    }

    @Test
    fun speedSmoothing_andOverspeedCheck_behaveSafely() {
        assertEquals(0.0, smoothSpeedKmh(0.1f, null), 0.01) // deadzone noise filter
        assertEquals(36.0, smoothSpeedKmh(10.0f, null), 0.01) // 10 m/s = 36 km/h
        assertEquals(36.0 * 0.6 + 54.0 * 0.4, smoothSpeedKmh(15.0f, 36.0), 0.01)
        assertFalse(isOverspeed(null))
        assertFalse(isOverspeed(45.0))
        assertTrue(isOverspeed(45.1))
    }

    @Test
    fun qrPayload_roundTripAndValidation() {
        val payload = buildStudentQrPayload("bus001", "stu001", "2026-12-23")
        assertEquals("CBT|BUS001|STU001|2026-12-23", payload)

        val parsed = parseStudentQrPayload(payload)
        assertNotNull(parsed)
        assertEquals("BUS001", parsed!!.busNumber)
        assertEquals("STU001", parsed.studentId)
        assertEquals("2026-12-23", parsed.dateKey)

        assertNull(parseStudentQrPayload(""))
        assertNull(parseStudentQrPayload("INVALID|BUS001|STU001|2026-12-23"))
        assertNull(parseStudentQrPayload("CBT|BUS001|STU001"))
        assertNull(parseStudentQrPayload("CBT||STU001|2026-12-23"))
    }

    @Test
    fun buildAttendanceCsv_escapesSpecialCharacters() {
        val students = listOf(
            StudentAssignment("1", "STU002", "Doe, \"Jane\"", "BUS001", " Main Road ", "NOT_COMING", "ABSENT"),
            StudentAssignment("2", "STU001", "Student One", "BUS001", "Village Junction", "COMING", "BOARDED")
        )
        val csv = buildAttendanceCsv(students).trimEnd()
        val lines = csv.lines()
        assertEquals("Student ID,Name,Bus,Pickup Stop,Response,Boarding Status", lines[0])
        assertEquals("STU001,Student One,BUS001,Village Junction,COMING,BOARDED", lines[1])
        assertEquals("STU002,\"Doe, \"\"Jane\"\"\",BUS001,Main Road,NOT_COMING,ABSENT", lines[2])
    }
}
