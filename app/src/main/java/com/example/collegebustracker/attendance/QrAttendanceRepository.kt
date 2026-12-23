package com.example.collegebustracker.attendance

import com.example.collegebustracker.domain.QrPassResponse
import com.example.collegebustracker.domain.QrRedemptionResult
import com.example.collegebustracker.domain.TripInfo
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException

/**
 * Client gateway to trusted Firebase Cloud Functions (asia-south1).
 *
 * Security notes:
 * - No signing secrets exist in the Android APK.
 * - QR tokens are CSPRNG strings issued and atomically redeemed server-side.
 * - Manual text entry goes through the exact same backend verification and CANNOT bypass rules.
 */
class QrAttendanceRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("asia-south1")
) {
    fun requestBoardingPass(
        onSuccess: (QrPassResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        functions.getHttpsCallable("issueQrBoardingPass")
            .call()
            .addOnSuccessListener { result ->
                val map = result.data as? Map<*, *>
                val token = map?.get("token") as? String
                val expiresAtMs = (map?.get("expiresAtMs") as? Number)?.toLong() ?: 0L
                val ttlSeconds = (map?.get("ttlSeconds") as? Number)?.toInt() ?: 120
                val busNumber = map?.get("busNumber") as? String ?: ""
                val tripId = map?.get("tripId") as? String ?: ""
                if (token.isNullOrBlank() || expiresAtMs <= 0L) {
                    onError("Unable to issue boarding pass. Please try again.")
                    return@addOnSuccessListener
                }
                onSuccess(QrPassResponse(token, expiresAtMs, ttlSeconds, busNumber, tripId))
            }
            .addOnFailureListener { err ->
                onError(mapFunctionsError(err, "Could not generate boarding pass"))
            }
    }

    fun redeemBoardingPass(
        rawToken: String,
        onSuccess: (QrRedemptionResult) -> Unit,
        onError: (String, Boolean) -> Unit // (message, isExpired)
    ) {
        val cleaned = rawToken.trim()
        if (cleaned.isEmpty()) {
            onError("No QR token scanned.", false)
            return
        }
        functions.getHttpsCallable("redeemQrBoardingPass")
            .call(mapOf("token" to cleaned))
            .addOnSuccessListener { result ->
                val map = result.data as? Map<*, *>
                onSuccess(
                    QrRedemptionResult(
                        studentId = map?.get("studentId") as? String ?: "",
                        studentName = map?.get("studentName") as? String ?: "Student",
                        busNumber = map?.get("busNumber") as? String ?: "",
                        tripId = map?.get("tripId") as? String ?: "",
                        status = map?.get("status") as? String ?: "BOARDED",
                        verificationMethod = map?.get("verificationMethod") as? String ?: "QR_BACKEND"
                    )
                )
            }
            .addOnFailureListener { err ->
                val expired = (err as? FirebaseFunctionsException)?.code == FirebaseFunctionsException.Code.DEADLINE_EXCEEDED
                onError(mapFunctionsError(err, "Boarding pass rejected"), expired)
            }
    }

    fun startTrip(
        busNumber: String,
        onSuccess: (TripInfo) -> Unit,
        onError: (String) -> Unit
    ) {
        functions.getHttpsCallable("startTrip")
            .call(mapOf("busNumber" to busNumber))
            .addOnSuccessListener { result ->
                val map = result.data as? Map<*, *>
                val tripId = map?.get("tripId") as? String ?: ""
                onSuccess(
                    TripInfo(
                        tripId = tripId,
                        busNumber = map?.get("busNumber") as? String ?: busNumber,
                        driverUid = "",
                        status = "ACTIVE",
                        startedAtMs = System.currentTimeMillis(),
                        endedAtMs = null
                    )
                )
            }
            .addOnFailureListener { err ->
                onError(mapFunctionsError(err, "Unable to start trip"))
            }
    }

    fun endTrip(
        tripId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        functions.getHttpsCallable("endTrip")
            .call(mapOf("tripId" to tripId))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { err ->
                onError(mapFunctionsError(err, "Unable to end trip"))
            }
    }

    private fun mapFunctionsError(error: Exception, fallback: String): String {
        val fe = error as? FirebaseFunctionsException
        return when (fe?.code) {
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> "Please sign in again to continue."
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> fe.message ?: "You are not authorized for this action."
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> "This boarding pass has expired. Ask the student to refresh."
            FirebaseFunctionsException.Code.ALREADY_EXISTS -> fe.message ?: "This pass has already been redeemed."
            FirebaseFunctionsException.Code.FAILED_PRECONDITION -> fe.message ?: "Action requires an active trip."
            FirebaseFunctionsException.Code.INVALID_ARGUMENT -> fe.message ?: "Invalid boarding pass format."
            FirebaseFunctionsException.Code.NOT_FOUND -> fe.message ?: "Pass not recognized or unavailable."
            FirebaseFunctionsException.Code.UNAVAILABLE -> "Backend service unavailable. Ensure Cloud Functions are deployed and you are online."
            else -> fe?.message?.takeIf { it.isNotBlank() } ?: fallback
        }
    }
}
