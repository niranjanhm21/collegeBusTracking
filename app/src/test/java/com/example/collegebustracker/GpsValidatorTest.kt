package com.example.collegebustracker

import com.example.collegebustracker.location.DELAYED_LOCATION_MS
import com.example.collegebustracker.location.FRESH_LOCATION_MS
import com.example.collegebustracker.location.GpsSample
import com.example.collegebustracker.location.GpsValidationResult
import com.example.collegebustracker.location.GpsValidator
import com.example.collegebustracker.location.LocationFreshness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsValidatorTest {

    @Test
    fun isValidCoordinate_rejectsOutOfRangeAndNonFinite() {
        assertTrue(GpsValidator.isValidCoordinate(12.9716, 77.5946))
        assertFalse(GpsValidator.isValidCoordinate(null, 77.0))
        assertFalse(GpsValidator.isValidCoordinate(91.0, 77.0))
        assertFalse(GpsValidator.isValidCoordinate(12.0, -181.0))
        assertFalse(GpsValidator.isValidCoordinate(Double.NaN, 77.0))
        assertFalse(GpsValidator.isValidCoordinate(Double.POSITIVE_INFINITY, 77.0))
    }

    @Test
    fun evaluate_rejectsUnauthorizedOrInactiveTrip() {
        val sample = GpsSample(12.9716, 77.5946, 15f, 1_000_000L)
        assertTrue(GpsValidator.evaluate(sample, null, isTripActive = true, isAuthorizedDriver = false) is GpsValidationResult.Rejected)
        assertTrue(GpsValidator.evaluate(sample, null, isTripActive = false, isAuthorizedDriver = true) is GpsValidationResult.Rejected)
    }

    @Test
    fun evaluate_rejectsPoorAccuracyAndImpossibleJump() {
        val prev = GpsSample(12.9716, 77.5946, 10f, 1_000_000L)
        val poor = GpsSample(12.9720, 77.5950, 250f, 1_010_000L)
        assertTrue(GpsValidator.evaluate(poor, prev, true, true) is GpsValidationResult.Rejected)

        // ~11 km in 10 seconds -> ~3960 km/h (impossible GPS teleport)
        val jump = GpsSample(13.0716, 77.5946, 10f, 1_010_000L)
        assertTrue(GpsValidator.evaluate(jump, prev, true, true) is GpsValidationResult.Rejected)
    }

    @Test
    fun evaluate_throttlesMicroMovementAndAcceptsRealMovement() {
        val prev = GpsSample(12.9716, 77.5946, 10f, 1_000_000L)
        val tinyMove = GpsSample(12.97161, 77.59461, 10f, 1_005_000L)
        assertEquals(GpsValidationResult.Throttled, GpsValidator.evaluate(tinyMove, prev, true, true))

        val moved = GpsSample(12.9730, 77.5946, 10f, 1_025_000L)
        assertEquals(GpsValidationResult.Accepted, GpsValidator.evaluate(moved, prev, true, true))
    }

    @Test
    fun classifyFreshness_coversAllStates() {
        val now = 1_000_000L
        assertEquals(LocationFreshness.STOPPED, GpsValidator.classifyFreshness(false, false, null, now))
        assertEquals(LocationFreshness.UNAVAILABLE, GpsValidator.classifyFreshness(true, false, null, now))
        assertEquals(LocationFreshness.FRESH, GpsValidator.classifyFreshness(true, true, now - FRESH_LOCATION_MS, now))
        assertEquals(LocationFreshness.DELAYED, GpsValidator.classifyFreshness(true, true, now - DELAYED_LOCATION_MS, now))
        assertEquals(LocationFreshness.STALE, GpsValidator.classifyFreshness(true, true, now - DELAYED_LOCATION_MS - 1L, now))
        assertEquals(LocationFreshness.STOPPED, GpsValidator.classifyFreshness(false, true, now - DELAYED_LOCATION_MS - 1L, now))
    }
}
