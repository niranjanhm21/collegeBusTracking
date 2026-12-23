package com.example.collegebustracker.student

import android.content.Intent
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.net.toUri
import com.example.collegebustracker.attendance.QrAttendanceRepository
import com.example.collegebustracker.data.BusInfo
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.IssueReportItem
import com.example.collegebustracker.data.OVERSPEED_LIMIT_KMH
import com.example.collegebustracker.data.TRIP_STATUS_OPTIONS
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.data.calculateDistanceKm
import com.example.collegebustracker.data.estimateEtaMinutesRange
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.findMatchingStopWithCoordinates
import com.example.collegebustracker.data.formatDistance
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.formatTimestamp
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isApproachingStop
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.openInGoogleMaps
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.data.repository.BusRepository
import com.example.collegebustracker.domain.BusNotice
import com.example.collegebustracker.domain.QrPassResponse
import com.example.collegebustracker.domain.RouteStop
import com.example.collegebustracker.location.GpsValidator
import com.example.collegebustracker.location.LocationFreshness
import com.example.collegebustracker.ui.components.ActionRowCard
import com.example.collegebustracker.ui.components.AppColors
import com.example.collegebustracker.ui.components.AppScreenContainer
import com.example.collegebustracker.ui.components.EmptyStateCard
import com.example.collegebustracker.ui.components.FeedbackBanner
import com.example.collegebustracker.ui.components.InfoCard
import com.example.collegebustracker.ui.components.LoadingCard
import com.example.collegebustracker.ui.components.PrimaryActionButton
import com.example.collegebustracker.ui.components.SectionHeader
import com.example.collegebustracker.ui.components.StatusPill
import com.example.collegebustracker.util.generateQrBitmap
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
    val context = LocalContext.current
    val busRepo = remember { BusRepository() }
    var currentScreen by remember { mutableStateOf(StudentScreen.HOME) }
    var showEmergencyConfirm by remember { mutableStateOf(false) }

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
    var noticeCount by remember { mutableIntStateOf(0) }

    DisposableEffect(session.busNumber) {
        val db = FirebaseFirestore.getInstance()
        val statusListener = db.collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    liveTripStatus = doc.getString("status") ?: "READY"
                }
            }
        val noticeListener = busRepo.observeBusNotices(
            busNumber = session.busNumber,
            onResult = { notices -> noticeCount = notices.size },
            onError = { }
        )
        onDispose {
            statusListener.remove()
            noticeListener.remove()
        }
    }

    if (showEmergencyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmergencyConfirm = false },
            title = { Text("Emergency Assistance") },
            text = { Text("This opens your phone dialer with 112. This app does not automatically dispatch emergency services.") },
            confirmButton = {
                TextButton(onClick = {
                    showEmergencyConfirm = false
                    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:112".toUri()))
                }) { Text("Open Dialer", color = AppColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val statusOption = tripStatusDisplay(liveTripStatus)

    AppScreenContainer(
        title = "Hello, ${session.fullName}",
        subtitle = "Assigned bus: ${session.busNumber}${if (session.pickupStop.isNotBlank()) " • ${session.pickupStop}" else ""}",
        badge = "STUDENT • ${session.busNumber}",
        onLogout = onLogout
    ) {
        InfoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.busNumber,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusOption.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = statusOption.label.uppercase(),
                    backgroundColor = if (statusOption.code == "RUNNING_LATE") AppColors.AmberLight else AppColors.LightBlue,
                    contentColor = if (statusOption.code == "RUNNING_LATE") AppColors.Amber else AppColors.Navy
                )
            }
        }

        SectionHeader("Transit")
        ActionRowCard(
            title = "Live Tracking & ETA",
            subtitle = "Bus location freshness, distance & Maps link",
            accentColor = AppColors.Blue,
            onClick = { currentScreen = StudentScreen.TRACK_BUS }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Boarding Pass (QR)",
            subtitle = "Short-lived backend-verified boarding token",
            accentColor = AppColors.Teal,
            onClick = { currentScreen = StudentScreen.QR_PASS }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Travel Response",
            subtitle = "Confirm whether you are boarding today",
            accentColor = AppColors.Purple,
            onClick = { currentScreen = StudentScreen.MESSAGES }
        )

        SectionHeader("Route & Updates")
        ActionRowCard(
            title = "Trip Timeline",
            subtitle = "Current progress of ${session.busNumber}",
            accentColor = AppColors.Teal,
            onClick = { currentScreen = StudentScreen.BUS_STATUS }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Route & Stops",
            subtitle = "View ordered stops and pickup point",
            accentColor = AppColors.Navy,
            onClick = { currentScreen = StudentScreen.ROUTE }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Bus Notices",
            subtitle = "Delay notices and issue status updates",
            tag = if (noticeCount > 0) "$noticeCount" else null,
            accentColor = AppColors.Amber,
            onClick = { currentScreen = StudentScreen.NOTIFICATIONS }
        )

        SectionHeader("Support & Safety")
        ActionRowCard(
            title = "Report an Issue",
            subtitle = "Send a transport issue report to Admin",
            accentColor = AppColors.Red,
            onClick = { currentScreen = StudentScreen.REPORT_ISSUE }
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = { showEmergencyConfirm = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Emergency Dialer (112)", color = AppColors.Red)
        }
    }
}

@Composable
fun TrackMyBusScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val busRepo = remember { BusRepository() }

    var busInfo by remember { mutableStateOf<BusInfo?>(null) }
    var routeStops by remember { mutableStateOf<List<RouteStop>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(session.busNumber) {
        val busListener = busRepo.observeBus(
            busNumber = session.busNumber,
            onResult = { info ->
                loading = false
                errorMessage = if (info == null) "Bus ${session.busNumber} is not available." else null
                busInfo = info
            },
            onError = { err ->
                loading = false
                errorMessage = friendlyFirestoreError(err, "Unable to load live bus location")
            }
        )
        val routeListener = busRepo.observeRoute(
            busNumber = session.busNumber,
            onResult = { _, stops -> routeStops = stops },
            onError = { }
        )
        onDispose {
            busListener.remove()
            routeListener.remove()
        }
    }

    val bus = busInfo
    val hasValidCoords = GpsValidator.isValidCoordinate(bus?.latitude, bus?.longitude)
    val freshness = GpsValidator.classifyFreshness(
        isTracking = bus?.locationTracking == true,
        hasCoordinates = hasValidCoords,
        updatedAtMs = bus?.locationUpdatedAtMs
    )
    val isFresh = freshness == LocationFreshness.FRESH || freshness == LocationFreshness.DELAYED
    val tripOption = tripStatusDisplay(bus?.driverStatus)
    val matchedStop = remember(routeStops, session.pickupStop) {
        findMatchingStopWithCoordinates(routeStops, session.pickupStop)
    }
    val distanceKm = if (hasValidCoords && matchedStop != null) {
        calculateDistanceKm(bus!!.latitude!!, bus.longitude!!, matchedStop.latitude!!, matchedStop.longitude!!)
    } else null
    val etaRange = distanceKm?.let { estimateEtaMinutesRange(it, bus?.speedKmh, isFresh) }
    val approaching = isFresh && isApproachingStop(distanceKm)
    val overspeed = isFresh && isOverspeed(bus?.speedKmh)

    AppScreenContainer(
        title = "Live Tracking",
        subtitle = "Bus ${session.busNumber} location & freshness",
        onBack = onBack
    ) {
        when {
            loading -> LoadingCard("Loading live bus data...")
            errorMessage != null -> FeedbackBanner(errorMessage!!, isError = true)
            bus != null -> {
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bus.busNumber, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Driver: ${bus.driverName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val (label, bg, fg) = when (freshness) {
                            LocationFreshness.FRESH -> Triple("FRESH", AppColors.GreenLight, AppColors.Green)
                            LocationFreshness.DELAYED -> Triple("DELAYED", AppColors.AmberLight, AppColors.Amber)
                            LocationFreshness.STALE -> Triple("STALE LOCATION", AppColors.RedLight, AppColors.Red)
                            LocationFreshness.UNAVAILABLE -> Triple("UNAVAILABLE", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                            LocationFreshness.STOPPED -> Triple("STOPPED", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(label, bg, fg)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Trip status: ${tripOption.label}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Last updated: ${formatRelativeTime(bus.locationUpdatedAtMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFresh) AppColors.Green else AppColors.Amber
                    )
                    if (freshness == LocationFreshness.STALE) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Location data is outdated and may not reflect the bus's current position. ETA is hidden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Red
                        )
                    }
                }

                if (approaching && distanceKm != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    InfoCard(containerColor = AppColors.GreenLight, borderColor = AppColors.Green.copy(alpha = 0.3f)) {
                        Text("Bus Approaching", style = MaterialTheme.typography.titleSmall, color = AppColors.Green)
                        Text(
                            "Approx. ${formatDistance(distanceKm)} from ${matchedStop?.name ?: session.pickupStop}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray
                        )
                    }
                }

                if (overspeed) {
                    Spacer(modifier = Modifier.height(12.dp))
                    InfoCard(containerColor = AppColors.RedLight, borderColor = AppColors.Red.copy(alpha = 0.3f)) {
                        Text(
                            "Speed Alert: ${bus.speedKmh?.toInt()} km/h",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppColors.Red
                        )
                        Text(
                            "Exceeds ${OVERSPEED_LIMIT_KMH.toInt()} km/h campus safety threshold.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                InfoCard {
                    Text("Estimated Arrival", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    when {
                        !isFresh -> Text(
                            "ETA unavailable until fresh GPS data is received.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        matchedStop == null -> Text(
                            "ETA unavailable — your pickup stop does not have route coordinates configured yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        etaRange != null && distanceKm != null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(etaRange, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        "${formatDistance(distanceKm)} to ${matchedStop.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                bus.speedKmh?.let { spd ->
                                    StatusPill("${spd.toInt()} km/h", AppColors.LightBlue, AppColors.Navy)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Estimate only — traffic and stops can affect arrival.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                InfoCard {
                    Text("Coordinates", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (hasValidCoords) {
                        Text(
                            "Lat ${"%.5f".format(bus.latitude)} • Lng ${"%.5f".format(bus.longitude)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        PrimaryActionButton(
                            text = "Open in Google Maps",
                            onClick = {
                                openInGoogleMaps(context, bus.latitude!!, bus.longitude!!, bus.busNumber)
                            }
                        )
                    } else {
                        Text(
                            "No valid location reported yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudentQrPassScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val qrRepo = remember { QrAttendanceRepository() }
    var passResponse by remember { mutableStateOf<QrPassResponse?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun fetchToken() {
        loading = true
        errorMessage = null
        qrRepo.requestBoardingPass(
            onSuccess = { res ->
                loading = false
                passResponse = res
            },
            onError = { err ->
                loading = false
                errorMessage = err
            }
        )
    }

    val qrBitmap = remember(passResponse?.token) {
        passResponse?.token?.let { generateQrBitmap(it, sizePx = 560) }
    }

    AppScreenContainer(
        title = "QR Boarding Pass",
        subtitle = "Short-lived, trip-bound boarding token",
        onBack = onBack
    ) {
        InfoCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusPill(
                    text = "${session.busNumber}${if (session.studentId.isNotBlank()) " • ${session.studentId}" else ""}",
                    backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )

                when {
                    loading -> LoadingCard("Requesting secure pass from backend...")
                    qrBitmap != null && passResponse != null -> {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Secure QR Boarding Pass",
                            modifier = Modifier
                                .size(220.dp)
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .padding(8.dp)
                        )
                        Text(
                            text = "Expires at ${formatTimestamp(passResponse!!.expiresAtMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Amber,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Single-use opaque token. Cannot be reused or shared across trips.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> {
                        Text(
                            text = "Request a temporary one-time QR token from the secure backend once your driver starts the trip.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                FeedbackBanner(message = errorMessage.orEmpty(), isError = true)

                PrimaryActionButton(
                    text = if (passResponse == null) "Generate Secure Pass" else "Refresh Pass",
                    enabled = !loading,
                    onClick = { fetchToken() }
                )
            }
        }
    }
}

@Composable
fun StudentMessagesScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var currentResponse by remember { mutableStateOf("NO_RESPONSE") }
    var lastUpdatedMs by remember { mutableStateOf<Long?>(null) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(session.uid) {
        val listener = db.collection(Collections.STUDENT_STATUS)
            .document(session.uid)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    isError = true
                    feedback = friendlyFirestoreError(error, "Unable to load response")
                    return@addSnapshotListener
                }
                if (doc != null && doc.exists()) {
                    currentResponse = doc.getString("status") ?: "NO_RESPONSE"
                    lastUpdatedMs = extractTimestampMillis(doc.get("updatedAt"))
                }
            }
        onDispose { listener.remove() }
    }

    fun submit(status: String, label: String) {
        val payload = hashMapOf(
            "status" to status,
            "busNumber" to session.busNumber,
            "studentUid" to session.uid,
            "studentName" to session.fullName,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (session.studentId.isNotBlank()) payload["studentId"] = session.studentId

        db.collection(Collections.STUDENT_STATUS)
            .document(session.uid)
            .set(payload)
            .addOnSuccessListener {
                isError = false
                feedback = "Response saved: $label"
                if (session.studentId.isNotBlank()) {
                    db.collection(Collections.STUDENT_ASSIGNMENTS)
                        .whereEqualTo("busNumber", session.busNumber)
                        .whereEqualTo("studentId", session.studentId)
                        .limit(1)
                        .get()
                        .addOnSuccessListener { snap ->
                            snap.documents.firstOrNull()?.reference?.update("response", status)
                        }
                }
            }
            .addOnFailureListener { err ->
                isError = true
                feedback = friendlyFirestoreError(err, "Unable to save response")
            }
    }

    AppScreenContainer(
        title = "Travel Response",
        subtitle = "Notify your driver for ${session.busNumber}",
        onBack = onBack
    ) {
        InfoCard {
            Text("Current Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            val (label, bg, fg) = when (currentResponse) {
                "COMING" -> Triple("COMING", AppColors.GreenLight, AppColors.Green)
                "NOT_COMING" -> Triple("NOT COMING", AppColors.RedLight, AppColors.Red)
                else -> Triple("NO RESPONSE", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(label, bg, fg)
            if (lastUpdatedMs != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Updated ${formatRelativeTime(lastUpdatedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(12.dp))
        PrimaryActionButton(text = "I'm Coming Today", color = AppColors.Green, onClick = { submit("COMING", "Coming") })
        Spacer(modifier = Modifier.height(10.dp))
        PrimaryActionButton(text = "Not Coming Today", color = AppColors.Red, onClick = { submit("NOT_COMING", "Not Coming") })
    }
}

@Composable
fun StudentBusStatusScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    var currentStatus by remember { mutableStateOf("READY") }
    var updatedAtMs by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(session.busNumber) {
        val listener = FirebaseFirestore.getInstance()
            .collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    currentStatus = doc.getString("status") ?: "READY"
                    updatedAtMs = extractTimestampMillis(doc.get("updatedAt"))
                }
            }
        onDispose { listener.remove() }
    }

    val currentOption = tripStatusDisplay(currentStatus)
    val currentIndex = TRIP_STATUS_OPTIONS.indexOfFirst { it.code == currentStatus }

    AppScreenContainer(
        title = "Trip Timeline",
        subtitle = "${session.busNumber} • Last updated ${formatRelativeTime(updatedAtMs)}",
        onBack = onBack
    ) {
        InfoCard {
            Text(currentOption.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(currentOption.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(12.dp))
        InfoCard {
            TRIP_STATUS_OPTIONS.forEachIndexed { index, option ->
                val isCurrent = option.code == currentStatus
                val isReached = currentIndex >= 0 && index <= currentIndex && option.code != "RUNNING_LATE"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(
                                color = when {
                                    isCurrent && option.code == "RUNNING_LATE" -> AppColors.Amber
                                    isCurrent -> MaterialTheme.colorScheme.primary
                                    isReached -> AppColors.Green
                                    else -> MaterialTheme.colorScheme.outline
                                },
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                        )
                        Text(
                            text = option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isCurrent) {
                        StatusPill("NOW", AppColors.LightBlue, AppColors.Navy)
                    }
                }
            }
        }
    }
}

@Composable
fun StudentRouteScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val busRepo = remember { BusRepository() }
    var routeName by remember { mutableStateOf("Assigned Route") }
    var stops by remember { mutableStateOf<List<RouteStop>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    DisposableEffect(session.busNumber) {
        val listener = busRepo.observeRoute(
            busNumber = session.busNumber,
            onResult = { name, list ->
                loading = false
                routeName = name
                stops = list
            },
            onError = { loading = false }
        )
        onDispose { listener.remove() }
    }

    AppScreenContainer(
        title = "Route & Stops",
        subtitle = "${session.busNumber} • $routeName",
        onBack = onBack
    ) {
        when {
            loading -> LoadingCard("Loading route stops...")
            stops.isEmpty() -> EmptyStateCard(
                "No route published yet",
                "Your transport administrator has not published stops for ${session.busNumber} yet."
            )
            else -> {
                stops.forEach { stop ->
                    val isPickup = session.pickupStop.isNotBlank() &&
                        stop.name.contains(session.pickupStop, ignoreCase = true)
                    InfoCard(
                        containerColor = if (isPickup) AppColors.LightBlue else MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Stop ${stop.order}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stop.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (stop.hasValidCoordinates) "GPS coordinates configured" else "Coordinates pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isPickup) {
                                StatusPill("YOUR STOP", AppColors.Navy, Color.White)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
fun StudentNotificationsScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val busRepo = remember { BusRepository() }
    var notices by remember { mutableStateOf<List<BusNotice>>(emptyList()) }
    var myIssues by remember { mutableStateOf<List<IssueReportItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    DisposableEffect(session.busNumber, session.uid) {
        val db = FirebaseFirestore.getInstance()
        val l1 = busRepo.observeBusNotices(
            busNumber = session.busNumber,
            onResult = {
                loading = false
                notices = it
            },
            onError = { loading = false }
        )
        val l2 = db.collection(Collections.ISSUES)
            .whereEqualTo("studentUid", session.uid)
            .limit(25)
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
        }
    }

    AppScreenContainer(
        title = "Bus Notices",
        subtitle = "Sanitized service updates for ${session.busNumber}",
        onBack = onBack
    ) {
        when {
            loading -> LoadingCard("Loading notices...")
            notices.isEmpty() && myIssues.isEmpty() -> EmptyStateCard(
                "No notices yet",
                "Service delays, trip alerts, and your issue updates will appear here."
            )
            else -> {
                if (notices.isNotEmpty()) {
                    SectionHeader("Service Notices")
                    notices.forEach { n ->
                        val (bg, fg) = when (n.severity) {
                            "ALERT" -> AppColors.RedLight to AppColors.Red
                            "WARNING" -> AppColors.AmberLight to AppColors.Amber
                            else -> AppColors.LightBlue to AppColors.Navy
                        }
                        InfoCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                StatusPill(n.severity, bg, fg)
                                Text(formatRelativeTime(n.createdAtMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(n.message, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
                if (myIssues.isNotEmpty()) {
                    SectionHeader("Your Issue Reports")
                    myIssues.forEach { issue ->
                        InfoCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(issue.category, style = MaterialTheme.typography.titleSmall)
                                StatusPill(
                                    issue.status,
                                    if (issue.status == "RESOLVED") AppColors.GreenLight else AppColors.AmberLight,
                                    if (issue.status == "RESOLVED") AppColors.Green else AppColors.Amber
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(issue.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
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

    AppScreenContainer(
        title = "Report an Issue",
        subtitle = "Submitted privately to transport administration",
        onBack = onBack
    ) {
        InfoCard {
            Text("Category", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = {
                    description = it
                    if (feedback.isNotEmpty()) feedback = ""
                },
                label = { Text("Issue details") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            PrimaryActionButton(
                text = if (isSubmitting) "Submitting..." else "Submit Report",
                enabled = !isSubmitting,
                onClick = {
                    if (description.trim().length < 5) {
                        isError = true
                        feedback = "Please enter at least 5 characters."
                        return@PrimaryActionButton
                    }
                    isSubmitting = true
                    val payload = hashMapOf(
                        "studentUid" to session.uid,
                        "studentName" to session.fullName,
                        "busNumber" to session.busNumber,
                        "category" to selectedCategory,
                        "description" to description.trim(),
                        "status" to "OPEN",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    if (session.studentId.isNotBlank()) payload["studentId"] = session.studentId
                    db.collection(Collections.ISSUES)
                        .add(payload)
                        .addOnSuccessListener {
                            isSubmitting = false
                            isError = false
                            description = ""
                            feedback = "Issue submitted successfully."
                        }
                        .addOnFailureListener { err ->
                            isSubmitting = false
                            isError = true
                            feedback = friendlyFirestoreError(err, "Unable to submit issue")
                        }
                }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        FeedbackBanner(feedback, isError)
    }
}
