package com.example.collegebustracker.data.repository

import com.example.collegebustracker.data.BusInfo
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.IssueReportItem
import com.example.collegebustracker.data.SosAlertItem
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.StudentResponseItem
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.domain.AuditLogEntry
import com.example.collegebustracker.domain.BusNotice
import com.example.collegebustracker.domain.RouteStop
import com.example.collegebustracker.domain.TripInfo
import com.example.collegebustracker.domain.parseRouteStops
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * Bounded, bus-scoped Firestore repositories (Phase 6 architecture).
 * Every listener applies explicit scoping and .limit() to prevent unbounded scans.
 */
class BusRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeBus(
        busNumber: String,
        onResult: (BusInfo?) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return db.collection(Collections.BUSES)
            .whereEqualTo("busNumber", busNumber)
            .limit(1)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val doc = snap?.documents?.firstOrNull()
                onResult(
                    doc?.let {
                        BusInfo(
                            documentId = it.id,
                            busNumber = it.getString("busNumber") ?: busNumber,
                            driverName = it.getString("driverName") ?: "Assigned Driver",
                            status = it.getString("status") ?: "active",
                            driverStatus = it.getString("driverStatus") ?: "READY",
                            latitude = it.getDouble("latitude"),
                            longitude = it.getDouble("longitude"),
                            speedKmh = it.getDouble("speedKmh"),
                            locationTracking = it.getBoolean("locationTracking") ?: false,
                            locationUpdatedAtMs = extractTimestampMillis(it.get("locationUpdatedAt"))
                        )
                    }
                )
            }
    }

    fun observeActiveTrip(
        busNumber: String,
        onResult: (TripInfo?) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return db.collection("trips")
            .whereEqualTo("busNumber", busNumber)
            .whereEqualTo("status", "ACTIVE")
            .limit(1)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val doc = snap?.documents?.firstOrNull()
                onResult(
                    doc?.let {
                        TripInfo(
                            tripId = it.id,
                            busNumber = it.getString("busNumber") ?: busNumber,
                            driverUid = it.getString("driverUid") ?: "",
                            status = it.getString("status") ?: "ACTIVE",
                            startedAtMs = extractTimestampMillis(it.get("startedAt")),
                            endedAtMs = extractTimestampMillis(it.get("endedAt"))
                        )
                    }
                )
            }
    }

    fun observeRoute(
        busNumber: String,
        onResult: (routeName: String, stops: List<RouteStop>) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return db.collection(Collections.ROUTES)
            .document(busNumber)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                if (doc != null && doc.exists()) {
                    val name = doc.getString("routeName") ?: "Assigned Route"
                    onResult(name, parseRouteStops(doc.get("stops")))
                } else {
                    onResult("Assigned Route", emptyList())
                }
            }
    }

    fun observeBusNotices(
        busNumber: String,
        limit: Long = 20,
        onResult: (List<BusNotice>) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return db.collection("busNotices")
            .whereEqualTo("busNumber", busNumber)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.map { doc ->
                    BusNotice(
                        documentId = doc.id,
                        busNumber = doc.getString("busNumber") ?: busNumber,
                        severity = doc.getString("severity") ?: "INFO",
                        message = doc.getString("message") ?: "",
                        createdAtMs = extractTimestampMillis(doc.get("createdAt"))
                    )
                }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
                onResult(items)
            }
    }

    fun publishBusNotice(
        busNumber: String,
        severity: String,
        message: String,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        db.collection("busNotices")
            .add(
                mapOf(
                    "busNumber" to busNumber,
                    "severity" to severity,
                    "message" to message.trim(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }
}

class AdminRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeBuses(limit: Long = 50, onResult: (List<BusInfo>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration {
        return db.collection(Collections.BUSES)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        BusInfo(
                            documentId = doc.id,
                            busNumber = doc.getString("busNumber") ?: doc.id,
                            driverName = doc.getString("driverName") ?: "Unassigned",
                            status = doc.getString("status") ?: "active",
                            driverStatus = doc.getString("driverStatus") ?: "READY",
                            latitude = doc.getDouble("latitude"),
                            longitude = doc.getDouble("longitude"),
                            speedKmh = doc.getDouble("speedKmh"),
                            locationTracking = doc.getBoolean("locationTracking") ?: false,
                            locationUpdatedAtMs = extractTimestampMillis(doc.get("locationUpdatedAt"))
                        )
                    }?.sortedBy { it.busNumber } ?: emptyList()
                )
            }
    }

    fun observeAssignments(limit: Long = 100, onResult: (List<StudentAssignment>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration {
        return db.collection(Collections.STUDENT_ASSIGNMENTS)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        StudentAssignment(
                            documentId = doc.id,
                            studentId = doc.getString("studentId") ?: doc.id,
                            studentName = doc.getString("studentName") ?: "Student",
                            busNumber = doc.getString("busNumber") ?: "",
                            pickupStop = (doc.getString("pickupStop") ?: "").trim(),
                            response = doc.getString("response") ?: "NO RESPONSE",
                            boardingStatus = doc.getString("boardingStatus") ?: "WAITING"
                        )
                    }?.sortedBy { it.studentId } ?: emptyList()
                )
            }
    }

    fun observeSosAlerts(limit: Long = 50, onResult: (List<SosAlertItem>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration {
        return db.collection(Collections.SOS_ALERTS)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        SosAlertItem(
                            documentId = doc.id,
                            busNumber = doc.getString("busNumber") ?: "",
                            alertType = doc.getString("alertType") ?: "Emergency",
                            message = doc.getString("message") ?: "",
                            status = doc.getString("status") ?: "ACTIVE",
                            createdAtMs = extractTimestampMillis(doc.get("createdAt")),
                            latitude = doc.getDouble("latitude"),
                            longitude = doc.getDouble("longitude")
                        )
                    }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
                )
            }
    }

    fun observeIssues(limit: Long = 50, onResult: (List<IssueReportItem>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration {
        return db.collection(Collections.ISSUES)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        IssueReportItem(
                            documentId = doc.id,
                            studentUid = doc.getString("studentUid") ?: "",
                            studentName = doc.getString("studentName") ?: "Student",
                            busNumber = doc.getString("busNumber") ?: "",
                            category = doc.getString("category") ?: "General",
                            description = doc.getString("description") ?: "",
                            status = doc.getString("status") ?: "OPEN",
                            createdAtMs = extractTimestampMillis(doc.get("createdAt"))
                        )
                    }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
                )
            }
    }

    fun observeAuditLogs(limit: Long = 40, onResult: (List<AuditLogEntry>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration {
        return db.collection("auditLogs")
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        AuditLogEntry(
                            documentId = doc.id,
                            action = doc.getString("action") ?: "ACTION",
                            actorRole = doc.getString("actorRole") ?: "",
                            busNumber = doc.getString("busNumber") ?: "",
                            targetId = doc.getString("targetId") ?: "",
                            outcome = doc.getString("outcome") ?: "SUCCESS",
                            createdAtMs = extractTimestampMillis(doc.get("createdAt"))
                        )
                    }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
                )
            }
    }
}

class AttendanceRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeBusAssignments(
        busNumber: String,
        limit: Long = 100,
        onResult: (List<StudentAssignment>) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return db.collection(Collections.STUDENT_ASSIGNMENTS)
            .whereEqualTo("busNumber", busNumber)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        StudentAssignment(
                            documentId = doc.id,
                            studentId = doc.getString("studentId") ?: doc.id,
                            studentName = doc.getString("studentName") ?: "Student",
                            busNumber = doc.getString("busNumber") ?: busNumber,
                            pickupStop = (doc.getString("pickupStop") ?: "Unknown Stop").trim().ifEmpty { "Unknown Stop" },
                            response = doc.getString("response") ?: "NO RESPONSE",
                            boardingStatus = doc.getString("boardingStatus") ?: "WAITING"
                        )
                    }?.sortedWith(compareBy({ it.pickupStop }, { it.studentId })) ?: emptyList()
                )
            }
    }

    fun observeStudentResponses(
        busNumber: String,
        limit: Long = 100,
        onResult: (List<StudentResponseItem>) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return db.collection(Collections.STUDENT_STATUS)
            .whereEqualTo("busNumber", busNumber)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                onResult(
                    snap?.documents?.map { doc ->
                        StudentResponseItem(
                            documentId = doc.id,
                            studentName = doc.getString("studentName") ?: "Student",
                            studentId = doc.getString("studentId") ?: doc.id.take(6),
                            status = doc.getString("status") ?: "NO_RESPONSE",
                            busNumber = doc.getString("busNumber") ?: busNumber,
                            updatedAtMs = extractTimestampMillis(doc.get("updatedAt"))
                        )
                    } ?: emptyList()
                )
            }
    }
}
