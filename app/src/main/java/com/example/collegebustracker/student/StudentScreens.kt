package com.example.collegebustracker.student

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.collegebustracker.data.BusInfo
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.DEFAULT_ROUTE_STOPS
import com.example.collegebustracker.data.IssueReportItem
import com.example.collegebustracker.data.OVERSPEED_LIMIT_KMH
import com.example.collegebustracker.data.SosAlertItem
import com.example.collegebustracker.data.TRIP_STATUS_OPTIONS
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.data.buildStudentQrPayload
import com.example.collegebustracker.data.calculateDistanceKm
import com.example.collegebustracker.data.estimateEtaMinutesRange
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.formatDistance
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.formatTimestamp
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isApproachingStop
import com.example.collegebustracker.data.isLocationStale
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.lookupDemoStopCoordinate
import com.example.collegebustracker.data.openInGoogleMaps
import com.example.collegebustracker.data.todayDateKey
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.util.generateQrBitmap
import com.example.collegebustracker.ui.components.AppColors
import com.example.collegebustracker.ui.components.BackToDashboardButton
import com.example.collegebustracker.ui.components.DashboardButton
import com.example.collegebustracker.ui.components.GradientScreenContainer
import com.example.collegebustracker.ui.components.InfoCard
import com.example.collegebustracker.ui.components.PrimaryActionButton
import com.example.collegebustracker.ui.components.StatusPill
import com.example.collegebustracker.ui.components.TopBarWithLogout
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private enum class StudentScreen {
    HOME,
    TRACK_BUS,
    QR_PASS,
    MESSAGES,
    BUS_STATUS,
    ROUTE,
    NOTIFICATIONS,
    REPORT_ISSUE
}

@Composable
fun StudentHomeScreen(
    session: UserSession,
    onLogout: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(StudentScreen.HOME) }

    when (currentScreen) {
        StudentScreen.TRACK_BUS -> {
            TrackMyBusScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.QR_PASS -> {
            StudentQrPassScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.MESSAGES -> {
            StudentMessagesScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.BUS_STATUS -> {
            StudentBusStatusScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.ROUTE -> {
            StudentRouteScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.NOTIFICATIONS -> {
            StudentNotificationsScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.REPORT_ISSUE -> {
            StudentReportIssueScreen(session = session, onBack = { currentScreen = StudentScreen.HOME })
            return
        }
        StudentScreen.HOME -> Unit
    }

    var liveTripStatus by remember { mutableStateOf("READY") }
    var activeAlertCount by remember { mutableIntStateOf(0) }

    DisposableEffect(session.busNumber) {
        val db = FirebaseFirestore.getInstance()
        val statusListener = db.collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    liveTripStatus = doc.getString("status") ?: "READY"
                }
            }
        val alertListener = db.collection(Collections.SOS_ALERTS)
            .whereEqualTo("busNumber", session.busNumber)
            .addSnapshotListener { snapshot, _ ->
                activeAlertCount = snapshot?.documents?.count {
                    it.getString("status") == "ACTIVE"
                } ?: 0
            }
        onDispose {
            statusListener.remove()
            alertListener.remove()
        }
    }

    val statusOption = tripStatusDisplay(liveTripStatus)

    GradientScreenContainer(
        colors = listOf(Color(0xFF1565C0), Color(0xFF42A5F5), AppColors.LightBlue)
    ) {
        TopBarWithLogout(
            badge = "🎓 STUDENT • ${session.busNumber}",
            onLogout = onLogout
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Hello, ${session.fullName}! 👋",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Have a safe journey today",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.92f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (!session.hasBusNumberInProfile) {
            InfoCard(containerColor = AppColors.AmberLight) {
                Text(
                    text = "⚠️ Your Firestore users/{uid} profile is missing busNumber. Add busNumber = \"${session.busNumber}\" in Firebase Console to avoid permission errors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Amber,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        InfoCard(
            containerColor = if (activeAlertCount > 0) AppColors.RedLight else Color.White.copy(alpha = 0.96f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Assigned Bus: ${session.busNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Navy
                    )
                    Text(
                        text = "${statusOption.icon} ${statusOption.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeAlertCount > 0) AppColors.Red else Color.DarkGray
                    )
                }
                if (activeAlertCount > 0) {
                    StatusPill(
                        text = "🚨 $activeAlertCount Alert",
                        backgroundColor = AppColors.Red,
                        contentColor = Color.White
                    )
                } else {
                    StatusPill(
                        text = "On Schedule",
                        backgroundColor = AppColors.GreenLight,
                        contentColor = AppColors.Green
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        DashboardButton(
            icon = "📍",
            title = "Track My Bus",
            subtitle = "Live ETA, distance, speed & Google Maps link",
            color = AppColors.Navy,
            onClick = { currentScreen = StudentScreen.TRACK_BUS }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🎫",
            title = "My QR Boarding Pass",
            subtitle = "Show digital pass (${session.studentId}) when boarding",
            color = Color(0xFF00695C),
            onClick = { currentScreen = StudentScreen.QR_PASS }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "💬",
            title = "Messages & My Response",
            subtitle = "Tell driver if you are Coming / Not Coming",
            color = AppColors.Indigo,
            onClick = { currentScreen = StudentScreen.MESSAGES }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🕐",
            title = "Bus Status",
            subtitle = "Live trip timeline & updates",
            color = AppColors.Teal,
            onClick = { currentScreen = StudentScreen.BUS_STATUS }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🗺️",
            title = "View Route",
            subtitle = "See ordered stops for ${session.busNumber}",
            color = AppColors.Purple,
            onClick = { currentScreen = StudentScreen.ROUTE }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🔔",
            title = "Notifications",
            subtitle = if (activeAlertCount > 0) "$activeAlertCount active emergency alert(s)" else "Latest updates and alerts",
            color = AppColors.Orange,
            onClick = { currentScreen = StudentScreen.NOTIFICATIONS }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "⚠️",
            title = "Report an Issue",
            subtitle = "Report delays, safety or bus issues",
            color = AppColors.Red,
            onClick = { currentScreen = StudentScreen.REPORT_ISSUE }
        )

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "College Bus Tracker",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF0D47A1),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "Safer Rides • Brighter Tomorrows",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF37474F)
        )
    }
}

@Composable
fun TrackMyBusScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var busInfo by remember { mutableStateOf<BusInfo?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    DisposableEffect(session.busNumber) {
        val listener = FirebaseFirestore.getInstance()
            .collection(Collections.BUSES)
            .whereEqualTo("busNumber", session.busNumber)
            .limit(1)
            .addSnapshotListener { documents, error ->
                loading = false
                if (error != null) {
                    errorMessage = "Unable to load bus location: ${error.message}"
                    return@addSnapshotListener
                }
                if (documents != null && !documents.isEmpty) {
                    val doc = documents.documents[0]
                    errorMessage = null
                    busInfo = BusInfo(
                        documentId = doc.id,
                        busNumber = doc.getString("busNumber") ?: session.busNumber,
                        driverName = doc.getString("driverName") ?: "Assigned Driver",
                        status = doc.getString("status") ?: "active",
                        driverStatus = doc.getString("driverStatus") ?: "READY",
                        latitude = doc.getDouble("latitude"),
                        longitude = doc.getDouble("longitude"),
                        speedKmh = doc.getDouble("speedKmh"),
                        locationTracking = doc.getBoolean("locationTracking") ?: false,
                        locationUpdatedAtMs = extractTimestampMillis(doc.get("locationUpdatedAt"))
                    )
                } else {
                    busInfo = null
                    errorMessage = "Bus ${session.busNumber} not found."
                }
            }
        onDispose { listener.remove() }
    }

    val bus = busInfo
    val stale = bus == null || isLocationStale(bus.locationUpdatedAtMs)
    val hasCoords = bus?.latitude != null && bus.longitude != null
    val tripOption = tripStatusDisplay(bus?.driverStatus)
    val stopCoord = remember(session.pickupStop) { lookupDemoStopCoordinate(session.pickupStop) }
    val distanceKm = if (hasCoords && stopCoord != null) {
        calculateDistanceKm(bus!!.latitude!!, bus.longitude!!, stopCoord.latitude, stopCoord.longitude)
    } else null
    val approaching = isApproachingStop(distanceKm)
    val overspeed = isOverspeed(bus?.speedKmh)

    GradientScreenContainer(
        colors = listOf(Color(0xFF1565C0), Color(0xFF42A5F5), AppColors.LightBlue)
    ) {
        Text(
            text = "📍 Track My Bus",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Real-time location & arrival status",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(22.dp))

        when {
            loading -> {
                InfoCard {
                    Text("Loading bus location...", color = Color.Gray)
                }
            }
            errorMessage != null -> {
                InfoCard(containerColor = AppColors.RedLight) {
                    Text(errorMessage!!, color = AppColors.Red, fontWeight = FontWeight.Medium)
                }
            }
            bus != null -> {
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "🚌 ${bus.busNumber}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = AppColors.Navy
                            )
                            Text(
                                text = "Driver: ${bus.driverName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.DarkGray
                            )
                        }
                        StatusPill(
                            text = if (bus.locationTracking && !stale) "● LIVE" else "STALE / OFF",
                            backgroundColor = if (bus.locationTracking && !stale) AppColors.GreenLight else AppColors.AmberLight,
                            contentColor = if (bus.locationTracking && !stale) AppColors.Green else AppColors.Amber
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    StatusPill(
                        text = "${tripOption.icon} ${tripOption.label}",
                        backgroundColor = AppColors.LightBlue,
                        contentColor = AppColors.Navy
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Last updated: ${formatRelativeTime(bus.locationUpdatedAtMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (stale) AppColors.Amber else AppColors.Green,
                        fontWeight = FontWeight.Medium
                    )
                    if (stale && bus.locationTracking) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Location has not updated recently. Check back shortly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (approaching && !stale) {
                    InfoCard(containerColor = AppColors.GreenLight) {
                        Text(
                            text = "🚌 Bus Approaching Your Stop!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Green
                        )
                        Text(
                            text = "Your bus is within ${formatDistance(distanceKm!!)} of ${session.pickupStop}. Head to your pickup point.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                if (overspeed) {
                    InfoCard(containerColor = AppColors.RedLight) {
                        Text(
                            text = "⚠️ Speed Alert: ${bus?.speedKmh?.toInt()} km/h",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Red
                        )
                        Text(
                            text = "Reported speed exceeds the ${OVERSPEED_LIMIT_KMH.toInt()} km/h campus safety limit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                if (distanceKm != null) {
                    InfoCard {
                        Text(
                            text = "Estimated Arrival (ETA)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.Navy
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = estimateEtaMinutesRange(distanceKm, bus?.speedKmh),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (approaching) AppColors.Green else AppColors.Navy
                                )
                                Text(
                                    text = "${formatDistance(distanceKm)} away • to ${session.pickupStop}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.DarkGray
                                )
                            }
                            bus?.speedKmh?.let { spd ->
                                StatusPill(
                                    text = "${spd.toInt()} km/h",
                                    backgroundColor = if (overspeed) AppColors.RedLight else AppColors.LightBlue,
                                    contentColor = if (overspeed) AppColors.Red else AppColors.Navy
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Estimate based on GPS distance & demo stop coordinates.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                InfoCard {
                    Text(
                        text = "GPS Coordinates",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.Navy
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (hasCoords) {
                        Text(
                            text = "Latitude: ${"%.6f".format(bus.latitude)}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Longitude: ${"%.6f".format(bus.longitude)}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        PrimaryActionButton(
                            text = "🗺️ Open in Google Maps",
                            color = AppColors.Green,
                            onClick = {
                                openInGoogleMaps(
                                    context = context,
                                    latitude = bus.latitude!!,
                                    longitude = bus.longitude!!,
                                    label = "${bus.busNumber} (${bus.driverName})"
                                )
                            }
                        )
                    } else {
                        Text(
                            text = "Location coordinates not shared yet. Ask the driver to start live tracking.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
fun StudentMessagesScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var currentResponse by remember { mutableStateOf("Loading...") }
    var lastUpdatedMs by remember { mutableStateOf<Long?>(null) }
    var responseMessage by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(session.uid) {
        val listener = db.collection(Collections.STUDENT_STATUS)
            .document(session.uid)
            .addSnapshotListener { document, error ->
                if (error != null) {
                    currentResponse = "Unable to load response"
                    return@addSnapshotListener
                }
                if (document != null && document.exists()) {
                    currentResponse = document.getString("status") ?: "NO_RESPONSE"
                    lastUpdatedMs = extractTimestampMillis(document.get("updatedAt"))
                } else {
                    currentResponse = "NO_RESPONSE"
                    lastUpdatedMs = null
                }
            }
        onDispose { listener.remove() }
    }

    fun submitResponse(status: String, readableLabel: String) {
        val payload = hashMapOf(
            "status" to status,
            "busNumber" to session.busNumber,
            "studentUid" to session.uid,
            "studentId" to session.studentId,
            "studentName" to session.fullName,
            "updatedAt" to System.currentTimeMillis()
        )
        db.collection(Collections.STUDENT_STATUS)
            .document(session.uid)
            .set(payload)
            .addOnSuccessListener {
                isError = false
                responseMessage = "Recorded: $readableLabel"
                // Also sync to studentAssignments if a matching studentId exists
                db.collection(Collections.STUDENT_ASSIGNMENTS)
                    .whereEqualTo("busNumber", session.busNumber)
                    .whereEqualTo("studentId", session.studentId)
                    .get()
                    .addOnSuccessListener { snap ->
                        snap.documents.forEach { doc ->
                            doc.reference.update("response", status)
                        }
                    }
            }
            .addOnFailureListener { e ->
                isError = true
                responseMessage = friendlyFirestoreError(e, "Failed to save response")
            }
    }

    GradientScreenContainer(
        colors = listOf(Color(0xFF1565C0), Color(0xFF42A5F5), AppColors.LightBlue)
    ) {
        Text(
            text = "💬 My Travel Response",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Let the driver know if you're boarding ${session.busNumber}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(22.dp))

        InfoCard {
            Text(
                text = "Current Response",
                style = MaterialTheme.typography.labelMedium,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(6.dp))
            val (label, bg, fg) = when (currentResponse) {
                "COMING" -> Triple("🟢 Coming", AppColors.GreenLight, AppColors.Green)
                "NOT_COMING" -> Triple("🔴 Not Coming", AppColors.RedLight, AppColors.Red)
                else -> Triple("⚪ No Response Yet", Color(0xFFECEFF1), Color(0xFF455A64))
            }
            StatusPill(text = label, backgroundColor = bg, contentColor = fg)
            if (lastUpdatedMs != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Updated ${formatRelativeTime(lastUpdatedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
        }

        if (responseMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            InfoCard(containerColor = if (isError) AppColors.RedLight else AppColors.GreenLight) {
                Text(
                    text = responseMessage,
                    color = if (isError) AppColors.Red else AppColors.Green,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        DashboardButton(
            icon = "🟢",
            title = "I'm Coming",
            subtitle = "Tell the driver you will board today",
            color = AppColors.Green,
            onClick = { submitResponse("COMING", "I'm Coming") }
        )

        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🔴",
            title = "Not Coming",
            subtitle = "Tell the driver not to wait for you",
            color = AppColors.Red,
            onClick = { submitResponse("NOT_COMING", "Not Coming") }
        )

        Spacer(modifier = Modifier.height(26.dp))
        BackToDashboardButton(color = AppColors.Navy, onClick = onBack)
    }
}

@Composable
fun StudentBusStatusScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    var currentStatus by remember { mutableStateOf("READY") }
    var updatedAtMs by remember { mutableStateOf<Long?>(null) }
    var driverName by remember { mutableStateOf("Assigned Driver") }

    DisposableEffect(session.busNumber) {
        val db = FirebaseFirestore.getInstance()
        val statusListener = db.collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    currentStatus = doc.getString("status") ?: "READY"
                    updatedAtMs = extractTimestampMillis(doc.get("updatedAt"))
                }
            }
        val busListener = db.collection(Collections.BUSES)
            .whereEqualTo("busNumber", session.busNumber)
            .limit(1)
            .addSnapshotListener { snap, _ ->
                if (snap != null && !snap.isEmpty) {
                    driverName = snap.documents[0].getString("driverName") ?: "Assigned Driver"
                }
            }
        onDispose {
            statusListener.remove()
            busListener.remove()
        }
    }

    val currentOption = tripStatusDisplay(currentStatus)
    val currentIndex = TRIP_STATUS_OPTIONS.indexOfFirst { it.code == currentStatus }

    GradientScreenContainer(
        colors = listOf(Color(0xFF006064), AppColors.Teal, AppColors.TealLight)
    ) {
        Text(
            text = "🕐 Bus Status",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${session.busNumber} • $driverName",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(20.dp))

        InfoCard {
            Text(
                text = "${currentOption.icon} ${currentOption.label}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = AppColors.TealDark
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = currentOption.description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.DarkGray
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Last updated: ${formatRelativeTime(updatedAtMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        InfoCard {
            Text(
                text = "Trip Timeline",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppColors.Navy
            )
            Spacer(modifier = Modifier.height(12.dp))
            TRIP_STATUS_OPTIONS.forEachIndexed { index, option ->
                val isCurrent = option.code == currentStatus
                val isReached = currentIndex >= 0 && index <= currentIndex && option.code != "RUNNING_LATE"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(
                                color = when {
                                    isCurrent && option.code == "RUNNING_LATE" -> AppColors.Amber
                                    isCurrent -> AppColors.Teal
                                    isReached -> AppColors.Green
                                    else -> Color.LightGray
                                },
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${option.icon} ${option.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) AppColors.TealDark else Color.DarkGray
                        )
                        Text(
                            text = option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    if (isCurrent) {
                        StatusPill(
                            text = "NOW",
                            backgroundColor = if (option.code == "RUNNING_LATE") AppColors.AmberLight else AppColors.TealLight,
                            contentColor = if (option.code == "RUNNING_LATE") AppColors.Amber else AppColors.TealDark
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        BackToDashboardButton(color = AppColors.TealDark, onClick = onBack)
    }
}

@Composable
fun StudentRouteScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    var stops by remember { mutableStateOf(DEFAULT_ROUTE_STOPS) }
    var routeName by remember { mutableStateOf("Daily College Route") }

    DisposableEffect(session.busNumber) {
        val listener = FirebaseFirestore.getInstance()
            .collection(Collections.ROUTES)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    routeName = doc.getString("routeName") ?: "Daily College Route"
                    val firestoreStops = (doc.get("stops") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                    if (!firestoreStops.isNullOrEmpty()) {
                        stops = firestoreStops
                    }
                }
            }
        onDispose { listener.remove() }
    }

    GradientScreenContainer(
        colors = listOf(AppColors.IndigoDark, AppColors.Indigo, AppColors.IndigoLight)
    ) {
        Text(
            text = "🗺️ Bus Route & Stops",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${session.busNumber} • $routeName",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(20.dp))

        stops.forEachIndexed { index, stop ->
            val isPickup = session.pickupStop.isNotBlank() &&
                stop.contains(session.pickupStop, ignoreCase = true)
            InfoCard(
                containerColor = if (isPickup) AppColors.AmberLight else Color.White
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            index == 0 -> "🚌"
                            index == stops.lastIndex -> "🏫"
                            else -> "📍"
                        },
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Stop ${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppColors.Indigo
                        )
                        Text(
                            text = stop,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.Black
                        )
                    }
                    if (isPickup) {
                        StatusPill(
                            text = "Your Stop",
                            backgroundColor = AppColors.Amber,
                            contentColor = Color.White
                        )
                    }
                }
            }
            if (index < stops.lastIndex) {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        BackToDashboardButton(color = AppColors.IndigoDark, onClick = onBack)
    }
}

@Composable
fun StudentNotificationsScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    var tripStatus by remember { mutableStateOf("READY") }
    var tripUpdatedAt by remember { mutableStateOf<Long?>(null) }
    var alerts by remember { mutableStateOf<List<SosAlertItem>>(emptyList()) }
    var myIssues by remember { mutableStateOf<List<IssueReportItem>>(emptyList()) }

    DisposableEffect(session.busNumber, session.uid) {
        val db = FirebaseFirestore.getInstance()
        val l1 = db.collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    tripStatus = doc.getString("status") ?: "READY"
                    tripUpdatedAt = extractTimestampMillis(doc.get("updatedAt"))
                }
            }
        val l2 = db.collection(Collections.SOS_ALERTS)
            .whereEqualTo("busNumber", session.busNumber)
            .addSnapshotListener { snap, _ ->
                alerts = snap?.documents?.map { doc ->
                    SosAlertItem(
                        documentId = doc.id,
                        busNumber = doc.getString("busNumber") ?: session.busNumber,
                        alertType = doc.getString("alertType") ?: "Emergency",
                        message = doc.getString("message") ?: "Emergency alert",
                        status = doc.getString("status") ?: "ACTIVE",
                        createdAtMs = extractTimestampMillis(doc.get("createdAt")),
                        latitude = doc.getDouble("latitude"),
                        longitude = doc.getDouble("longitude")
                    )
                }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
            }
        val l3 = db.collection(Collections.ISSUES)
            .whereEqualTo("studentUid", session.uid)
            .addSnapshotListener { snap, _ ->
                myIssues = snap?.documents?.map { doc ->
                    IssueReportItem(
                        documentId = doc.id,
                        studentUid = doc.getString("studentUid") ?: "",
                        studentName = doc.getString("studentName") ?: "",
                        busNumber = doc.getString("busNumber") ?: session.busNumber,
                        category = doc.getString("category") ?: "General",
                        description = doc.getString("description") ?: "",
                        status = doc.getString("status") ?: "OPEN",
                        createdAtMs = extractTimestampMillis(doc.get("createdAt"))
                    )
                }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
            }
        onDispose {
            l1.remove()
            l2.remove()
            l3.remove()
        }
    }

    val statusOption = tripStatusDisplay(tripStatus)

    GradientScreenContainer(
        colors = listOf(Color(0xFFE65100), AppColors.Orange, Color(0xFFFFF3E0))
    ) {
        Text(
            text = "🔔 Notifications & Alerts",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Live updates for ${session.busNumber}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(20.dp))

        InfoCard {
            Text(
                text = "${statusOption.icon} Trip Update: ${statusOption.label}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppColors.Navy
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(statusOption.description, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatRelativeTime(tripUpdatedAt),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )
        }

        if (alerts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Bus Alerts",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            alerts.take(5).forEach { alert ->
                val isActive = alert.status == "ACTIVE"
                InfoCard(containerColor = if (isActive) AppColors.RedLight else Color.White) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🚨 ${alert.alertType}",
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) AppColors.Red else AppColors.Slate
                        )
                        StatusPill(
                            text = alert.status,
                            backgroundColor = if (isActive) AppColors.Red else AppColors.GreenLight,
                            contentColor = if (isActive) Color.White else AppColors.Green
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(alert.message, color = Color.DarkGray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatTimestamp(alert.createdAtMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        if (myIssues.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Your Reported Issues",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AppColors.Slate,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            myIssues.take(5).forEach { issue ->
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(issue.category, fontWeight = FontWeight.Bold, color = AppColors.Navy)
                        StatusPill(
                            text = issue.status,
                            backgroundColor = if (issue.status == "RESOLVED") AppColors.GreenLight else AppColors.AmberLight,
                            contentColor = if (issue.status == "RESOLVED") AppColors.Green else AppColors.Amber
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(issue.description, color = Color.DarkGray)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
fun StudentReportIssueScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val categories = listOf("Delay", "Safety", "Cleanliness", "Route Change", "Other")
    var selectedCategory by remember { mutableStateOf("Delay") }
    var description by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    GradientScreenContainer(
        colors = listOf(AppColors.RedDark, AppColors.Red, AppColors.RedLight)
    ) {
        Text(
            text = "⚠️ Report an Issue",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Send feedback directly to College Admin",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(22.dp))

        InfoCard {
            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Navy
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppColors.Navy,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = description,
                onValueChange = {
                    description = it
                    if (feedback.isNotEmpty()) feedback = ""
                },
                label = { Text("Describe the issue") },
                placeholder = { Text("Example: Bus arrived 20 minutes late at Main Road") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))

            PrimaryActionButton(
                text = if (isSubmitting) "Submitting..." else "Submit Issue Report",
                color = AppColors.Red,
                enabled = !isSubmitting,
                onClick = {
                    if (description.trim().length < 5) {
                        isError = true
                        feedback = "Please enter at least a short description."
                        return@PrimaryActionButton
                    }
                    isSubmitting = true
                    db.collection(Collections.ISSUES)
                        .add(
                            hashMapOf(
                                "studentUid" to session.uid,
                                "studentName" to session.fullName,
                                "studentId" to session.studentId,
                                "busNumber" to session.busNumber,
                                "category" to selectedCategory,
                                "description" to description.trim(),
                                "status" to "OPEN",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .addOnSuccessListener {
                            isSubmitting = false
                            isError = false
                            description = ""
                            feedback = "Issue submitted! College Admin can now review it."
                        }
                        .addOnFailureListener { err ->
                            isSubmitting = false
                            isError = true
                            feedback = friendlyFirestoreError(err, "Failed to submit issue")
                        }
                }
            )
        }

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            InfoCard(containerColor = if (isError) AppColors.RedLight else AppColors.GreenLight) {
                Text(
                    text = feedback,
                    color = if (isError) AppColors.Red else AppColors.Green,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
fun StudentQrPassScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val dateKey = remember { todayDateKey() }
    val qrPayload = remember(session.busNumber, session.studentId, dateKey) {
        buildStudentQrPayload(session.busNumber, session.studentId, dateKey)
    }
    val qrBitmap = remember(qrPayload) {
        generateQrBitmap(qrPayload, sizePx = 560)
    }

    GradientScreenContainer(
        colors = listOf(AppColors.TealDark, AppColors.Teal, AppColors.TealLight)
    ) {
        Text(
            text = "🎫 QR Boarding Pass",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Valid for today ($dateKey)",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(22.dp))

        InfoCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StatusPill(
                    text = "${session.busNumber} • ${session.studentId}",
                    backgroundColor = AppColors.LightBlue,
                    contentColor = AppColors.Navy
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "Student QR Boarding Pass",
                        modifier = Modifier
                            .size(220.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    )
                } else {
                    Text("Unable to generate QR code", color = AppColors.Red)
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = session.fullName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Navy
                )
                Text(
                    text = "Pickup: ${session.pickupStop}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.DarkGray
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Code: $qrPayload",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Privacy-safe pass: contains only bus ID, student ID, and today's date (no passwords or private info).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        BackToDashboardButton(color = AppColors.TealDark, onClick = onBack)
    }
}
