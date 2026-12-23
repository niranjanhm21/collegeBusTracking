package com.example.collegebustracker.driver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.collegebustracker.attendance.QrAttendanceRepository
import com.example.collegebustracker.attendance.QrScannerScreen
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.OVERSPEED_LIMIT_KMH
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.StudentResponseItem
import com.example.collegebustracker.data.TRIP_STATUS_OPTIONS
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.findBusDocumentAndUpdate
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.mergeStudentResponses
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.data.repository.AttendanceRepository
import com.example.collegebustracker.data.repository.BusRepository
import com.example.collegebustracker.domain.RouteStop
import com.example.collegebustracker.domain.TripInfo
import com.example.collegebustracker.location.LocationFreshness
import com.example.collegebustracker.location.LocationTrackingService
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
import com.example.collegebustracker.ui.components.SummaryStatCard
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private enum class DriverScreen {
    HOME,
    LIVE_LOCATION,
    BOARDING,
    QR_SCANNER,
    MESSAGES,
    ROUTE,
    TRIP_STATUS,
    SOS,
    PUBLISH_NOTICE
}

@Composable
fun DriverHomeScreen(
    session: UserSession,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val busRepo = remember { BusRepository() }
    val qrRepo = remember { QrAttendanceRepository() }
    val serviceState by LocationTrackingService.state.collectAsState()

    var currentScreen by remember { mutableStateOf(DriverScreen.HOME) }
    var activeTrip by remember { mutableStateOf<TripInfo?>(null) }
    var tripStatus by remember { mutableStateOf("READY") }
    var driverLat by remember { mutableStateOf<Double?>(null) }
    var driverLng by remember { mutableStateOf<Double?>(null) }
    var driverSpeed by remember { mutableStateOf<Double?>(null) }
    var driverUpdatedMs by remember { mutableStateOf<Long?>(null) }
    var tripFeedback by remember { mutableStateOf("") }
    var tripError by remember { mutableStateOf(false) }
    var showEndTripConfirm by remember { mutableStateOf(false) }

    DisposableEffect(session.busNumber) {
        val busListener = busRepo.observeBus(
            busNumber = session.busNumber,
            onResult = { info ->
                if (info != null) {
                    tripStatus = info.driverStatus
                    driverLat = info.latitude
                    driverLng = info.longitude
                    driverSpeed = info.speedKmh
                    driverUpdatedMs = info.locationUpdatedAtMs
                }
            },
            onError = { }
        )
        val tripListener = busRepo.observeActiveTrip(
            busNumber = session.busNumber,
            onResult = { activeTrip = it },
            onError = { }
        )
        onDispose {
            busListener.remove()
            tripListener.remove()
        }
    }

    val isTracking = serviceState.isTracking
    val displayLat = if (isTracking && serviceState.latitude != null) serviceState.latitude else driverLat
    val displayLng = if (isTracking && serviceState.longitude != null) serviceState.longitude else driverLng
    val displaySpeed = if (isTracking && serviceState.speedKmh != null) serviceState.speedKmh else driverSpeed
    val displayUpdatedMs = if (isTracking && serviceState.lastUpdatedMs != null) serviceState.lastUpdatedMs else driverUpdatedMs
    val overspeed = isOverspeed(displaySpeed)

    val handleLogout: () -> Unit = {
        if (serviceState.isTracking) LocationTrackingService.stop(context)
        onLogout()
    }

    when (currentScreen) {
        DriverScreen.LIVE_LOCATION -> {
            DriverLiveLocationScreen(
                busNumber = session.busNumber,
                isTracking = isTracking,
                latitude = displayLat,
                longitude = displayLng,
                speedKmh = displaySpeed,
                accuracyMeters = serviceState.accuracyMeters,
                rejectedFixes = serviceState.rejectedFixesCount,
                freshness = serviceState.freshness,
                lastUpdatedMs = displayUpdatedMs,
                statusMessage = serviceState.statusMessage,
                onStart = { LocationTrackingService.start(context) },
                onStop = { LocationTrackingService.stop(context) },
                onBack = { currentScreen = DriverScreen.HOME }
            )
            return
        }
        DriverScreen.BOARDING -> {
            StudentBoardingScreen(
                session = session,
                onOpenScanner = { currentScreen = DriverScreen.QR_SCANNER },
                onBack = { currentScreen = DriverScreen.HOME }
            )
            return
        }
        DriverScreen.QR_SCANNER -> {
            AppScreenContainer(
                title = "Camera QR Scanner",
                subtitle = "Backend-verified boarding redemption",
                onBack = { currentScreen = DriverScreen.BOARDING }
            ) {
                QrScannerScreen(
                    busNumber = session.busNumber,
                    activeTripId = activeTrip?.tripId,
                    onBack = { currentScreen = DriverScreen.BOARDING },
                    onVerified = { _, _ -> }
                )
            }
            return
        }
        DriverScreen.MESSAGES -> {
            DriverMessagesScreen(session = session, onBack = { currentScreen = DriverScreen.HOME })
            return
        }
        DriverScreen.ROUTE -> {
            DriverRouteScreen(session = session, onBack = { currentScreen = DriverScreen.HOME })
            return
        }
        DriverScreen.TRIP_STATUS -> {
            DriverStatusScreen(session = session, initialStatus = tripStatus, onBack = { currentScreen = DriverScreen.HOME })
            return
        }
        DriverScreen.SOS -> {
            DriverSosScreen(session = session, latestLat = displayLat, latestLng = displayLng, onBack = { currentScreen = DriverScreen.HOME })
            return
        }
        DriverScreen.PUBLISH_NOTICE -> {
            PublishNoticeScreen(session = session, onBack = { currentScreen = DriverScreen.HOME })
            return
        }
        DriverScreen.HOME -> Unit
    }

    if (showEndTripConfirm && activeTrip != null) {
        AlertDialog(
            onDismissRequest = { showEndTripConfirm = false },
            title = { Text("End Active Trip?") },
            text = { Text("This marks the trip COMPLETED and stops live GPS sharing.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = activeTrip!!.tripId
                    showEndTripConfirm = false
                    qrRepo.endTrip(
                        tripId = id,
                        onSuccess = {
                            LocationTrackingService.stop(context)
                            tripError = false
                            tripFeedback = "Trip ended successfully."
                        },
                        onError = { err ->
                            tripError = true
                            tripFeedback = err
                        }
                    )
                }) { Text("End Trip", color = AppColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showEndTripConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val statusOption = tripStatusDisplay(tripStatus)

    AppScreenContainer(
        title = "Driver Console",
        subtitle = "Welcome, ${session.fullName}",
        badge = "DRIVER • ${session.busNumber}",
        onLogout = handleLogout
    ) {
        InfoCard(containerColor = if (overspeed) AppColors.RedLight else MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.busNumber, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${statusOption.label}${if (activeTrip != null) " • Active Trip" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isTracking && displaySpeed != null) {
                        Text(
                            text = if (overspeed) "Speed alert: ${displaySpeed.toInt()} km/h" else "Speed: ${displaySpeed.toInt()} km/h",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (overspeed) AppColors.Red else AppColors.Green,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                StatusPill(
                    text = if (isTracking) "GPS ON" else "GPS OFF",
                    backgroundColor = if (isTracking) AppColors.GreenLight else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isTracking) AppColors.Green else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (activeTrip == null) {
                    Button(
                        onClick = {
                            qrRepo.startTrip(
                                busNumber = session.busNumber,
                                onSuccess = {
                                    tripError = false
                                    tripFeedback = "Trip started via secure backend."
                                },
                                onError = { err ->
                                    tripError = true
                                    tripFeedback = err
                                }
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Start Trip") }
                } else {
                    Button(
                        onClick = { showEndTripConfirm = true },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Red),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("End Trip", color = Color.White) }
                }
                OutlinedButton(
                    onClick = { currentScreen = DriverScreen.LIVE_LOCATION },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(if (isTracking) "GPS Status" else "Start GPS") }
            }
        }

        if (tripFeedback.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            FeedbackBanner(tripFeedback, tripError)
        }

        SectionHeader("Operations")
        ActionRowCard(
            title = "Live Location & Safety",
            subtitle = if (isTracking) "Foreground GPS active" else "Share bus GPS securely",
            tag = if (isTracking) "LIVE" else null,
            accentColor = if (isTracking) AppColors.Green else AppColors.Blue,
            onClick = { currentScreen = DriverScreen.LIVE_LOCATION }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Student Boarding",
            subtitle = "Stop-grouped roster, search, filters & QR scanner",
            accentColor = AppColors.Purple,
            onClick = { currentScreen = DriverScreen.BOARDING }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Camera QR Scanner",
            subtitle = "Scan backend-issued temporary student passes",
            accentColor = AppColors.Teal,
            onClick = { currentScreen = DriverScreen.QR_SCANNER }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Student Responses",
            subtitle = "All assigned students' Coming / Not Coming status",
            accentColor = AppColors.Amber,
            onClick = { currentScreen = DriverScreen.MESSAGES }
        )

        SectionHeader("Trip Controls & Safety")
        ActionRowCard(
            title = "Update Trip Status",
            subtitle = statusOption.label,
            accentColor = AppColors.Teal,
            onClick = { currentScreen = DriverScreen.TRIP_STATUS }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Route & Stops",
            subtitle = "View published pickup stops",
            accentColor = AppColors.Navy,
            onClick = { currentScreen = DriverScreen.ROUTE }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "Publish Bus Notice",
            subtitle = "Send a public delay/info notice to students",
            accentColor = AppColors.Blue,
            onClick = { currentScreen = DriverScreen.PUBLISH_NOTICE }
        )
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            title = "SOS / Emergency",
            subtitle = "Alert Admin privately (never shared with students)",
            accentColor = AppColors.Red,
            onClick = { currentScreen = DriverScreen.SOS }
        )
    }
}

@Composable
private fun DriverLiveLocationScreen(
    busNumber: String,
    isTracking: Boolean,
    latitude: Double?,
    longitude: Double?,
    speedKmh: Double?,
    accuracyMeters: Float?,
    rejectedFixes: Int,
    freshness: LocationFreshness,
    lastUpdatedMs: Long?,
    statusMessage: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var permError by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val ok = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            permError = ""
            onStart()
        } else {
            permError = "Location permission denied. Enable it in device settings to share bus GPS."
        }
    }

    val overspeed = isOverspeed(speedKmh)

    AppScreenContainer(
        title = "Live Location",
        subtitle = "$busNumber • Verified foreground service",
        onBack = onBack
    ) {
        InfoCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(statusMessage, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                StatusPill(
                    text = freshness.name,
                    backgroundColor = if (freshness == LocationFreshness.FRESH) AppColors.GreenLight else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (freshness == LocationFreshness.FRESH) AppColors.Green else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                "Lat: ${latitude?.let { "%.5f".format(it) } ?: "—"}  •  Lng: ${longitude?.let { "%.5f".format(it) } ?: "—"}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Accuracy: ${accuracyMeters?.let { "±${it.toInt()}m" } ?: "—"}  •  Filtered fixes: $rejectedFixes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Last updated: ${formatRelativeTime(lastUpdatedMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        InfoCard(containerColor = if (overspeed) AppColors.RedLight else MaterialTheme.colorScheme.surface) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Speed Monitor", style = MaterialTheme.typography.titleSmall)
                    Text("Limit: ${OVERSPEED_LIMIT_KMH.toInt()} km/h", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    text = "${speedKmh?.toInt() ?: 0} km/h",
                    backgroundColor = if (overspeed) AppColors.Red else AppColors.LightBlue,
                    contentColor = if (overspeed) Color.White else AppColors.Navy
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        FeedbackBanner(permError, isError = true)
        Spacer(modifier = Modifier.height(12.dp))

        PrimaryActionButton(
            text = if (isTracking) "Stop Location Sharing" else "Start Location Sharing",
            color = if (isTracking) AppColors.Red else MaterialTheme.colorScheme.primary,
            onClick = {
                if (isTracking) {
                    onStop()
                } else {
                    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                    if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
                        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        launcher.launch(perms.toTypedArray())
                    } else {
                        onStart()
                    }
                }
            }
        )
    }
}

@Composable
private fun DriverRouteScreen(session: UserSession, onBack: () -> Unit) {
    val busRepo = remember { BusRepository() }
    var routeName by remember { mutableStateOf("Assigned Route") }
    var stops by remember { mutableStateOf<List<RouteStop>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    DisposableEffect(session.busNumber) {
        val listener = busRepo.observeRoute(
            busNumber = session.busNumber,
            onResult = { name, list -> loading = false; routeName = name; stops = list },
            onError = { loading = false }
        )
        onDispose { listener.remove() }
    }

    AppScreenContainer(title = "Route & Stops", subtitle = "${session.busNumber} • $routeName", onBack = onBack) {
        when {
            loading -> LoadingCard("Loading route...")
            stops.isEmpty() -> EmptyStateCard("No route published", "Admin has not published stops for ${session.busNumber} yet.")
            else -> stops.forEach { stop ->
                InfoCard {
                    Text("Stop ${stop.order}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stop.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (stop.hasValidCoordinates) "Lat ${"%.5f".format(stop.latitude)}, Lng ${"%.5f".format(stop.longitude)}" else "No coordinates set",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun DriverStatusScreen(session: UserSession, initialStatus: String, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var currentStatus by remember(initialStatus) { mutableStateOf(initialStatus) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(session.busNumber) {
        val listener = db.collection(Collections.DRIVER_STATUS).document(session.busNumber)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    isError = true
                    feedback = friendlyFirestoreError(error, "Unable to read trip status")
                    return@addSnapshotListener
                }
                doc?.getString("status")?.takeIf { it.isNotBlank() }?.let { currentStatus = it }
            }
        onDispose { listener.remove() }
    }

    AppScreenContainer(title = "Update Trip Status", subtitle = "Visible to assigned students & admin", onBack = onBack) {
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(10.dp))
        TRIP_STATUS_OPTIONS.forEach { option ->
            val selected = option.code == currentStatus
            ActionRowCard(
                title = option.label,
                subtitle = option.description,
                tag = if (selected) "ACTIVE" else null,
                accentColor = if (selected) AppColors.Green else MaterialTheme.colorScheme.primary,
                onClick = {
                    db.collection(Collections.DRIVER_STATUS).document(session.busNumber)
                        .set(
                            mapOf(
                                "busNumber" to session.busNumber,
                                "status" to option.code,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .addOnSuccessListener {
                            currentStatus = option.code
                            findBusDocumentAndUpdate(db, session.busNumber, mapOf("driverStatus" to option.code)) { ok, err ->
                                isError = !ok
                                feedback = if (ok) "Status updated to ${option.label}." else friendlyFirestoreError(err, "Bus sync failed")
                            }
                        }
                        .addOnFailureListener { err ->
                            isError = true
                            feedback = friendlyFirestoreError(err, "Unable to update status")
                        }
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PublishNoticeScreen(session: UserSession, onBack: () -> Unit) {
    val busRepo = remember { BusRepository() }
    var severity by remember { mutableStateOf("INFO") }
    var message by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    AppScreenContainer(title = "Publish Bus Notice", subtitle = "Non-sensitive update for students on ${session.busNumber}", onBack = onBack) {
        InfoCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("INFO", "WARNING", "ALERT").forEach { sev ->
                    FilterChip(selected = severity == sev, onClick = { severity = sev }, label = { Text(sev) })
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Notice (no private/medical details)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryActionButton("Publish Notice") {
                if (message.trim().length < 5) {
                    isError = true
                    feedback = "Enter a brief notice message."
                    return@PrimaryActionButton
                }
                busRepo.publishBusNotice(
                    busNumber = session.busNumber,
                    severity = severity,
                    message = message,
                    onSuccess = {
                        isError = false
                        message = ""
                        feedback = "Notice published to students."
                    },
                    onError = { err ->
                        isError = true
                        feedback = friendlyFirestoreError(err, "Unable to publish notice")
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FeedbackBanner(feedback, isError)
    }
}

@Composable
private fun DriverSosScreen(session: UserSession, latestLat: Double?, latestLng: Double?, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current
    val alertTypes = listOf("Breakdown", "Medical", "Traffic / Delay", "Safety")
    var selectedType by remember { mutableStateOf("Breakdown") }
    var sosMessage by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var showCallConfirm by remember { mutableStateOf(false) }

    if (showCallConfirm) {
        AlertDialog(
            onDismissRequest = { showCallConfirm = false },
            title = { Text("Open Emergency Dialer?") },
            text = { Text("Opens 112 in your phone dialer. Do not place real emergency calls during testing.") },
            confirmButton = {
                TextButton(onClick = {
                    showCallConfirm = false
                    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:112".toUri()))
                }) { Text("Open Dialer", color = AppColors.Red) }
            },
            dismissButton = { TextButton(onClick = { showCallConfirm = false }) { Text("Cancel") } }
        )
    }

    AppScreenContainer(title = "SOS Alert", subtitle = "Visible only to Transport Admin (private)", onBack = onBack) {
        InfoCard {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                alertTypes.forEach { t -> FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(t) }) }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = sosMessage,
                onValueChange = { sosMessage = it },
                label = { Text("Emergency details") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryActionButton("Send Private SOS to Admin", color = AppColors.Red) {
                if (sosMessage.trim().isEmpty()) {
                    isError = true
                    feedback = "Describe the emergency before sending."
                    return@PrimaryActionButton
                }
                val payload = hashMapOf<String, Any>(
                    "busNumber" to session.busNumber,
                    "driverUid" to session.uid,
                    "alertType" to selectedType,
                    "message" to sosMessage.trim(),
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp()
                )
                latestLat?.let { payload["latitude"] = it }
                latestLng?.let { payload["longitude"] = it }
                db.collection(Collections.SOS_ALERTS).add(payload)
                    .addOnSuccessListener {
                        isError = false
                        sosMessage = ""
                        feedback = "Private SOS sent to Transport Admin."
                    }
                    .addOnFailureListener { err ->
                        isError = true
                        feedback = friendlyFirestoreError(err, "Failed to send SOS")
                    }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = { showCallConfirm = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("Call Emergency Services (112)", color = AppColors.Red)
        }
    }
}

@Composable
private fun DriverMessagesScreen(session: UserSession, onBack: () -> Unit) {
    val repo = remember { AttendanceRepository() }
    var assignments by remember { mutableStateOf<List<StudentAssignment>>(emptyList()) }
    var liveStatuses by remember { mutableStateOf<List<StudentResponseItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(session.busNumber) {
        val l1 = repo.observeBusAssignments(
            busNumber = session.busNumber,
            onResult = { loading = false; errorMessage = null; assignments = it },
            onError = { loading = false; errorMessage = friendlyFirestoreError(it, "Unable to load students") }
        )
        val l2 = repo.observeStudentResponses(
            busNumber = session.busNumber,
            onResult = { liveStatuses = it },
            onError = { }
        )
        onDispose { l1.remove(); l2.remove() }
    }

    val merged = remember(assignments, liveStatuses, session.busNumber) {
        mergeStudentResponses(assignments, liveStatuses, session.busNumber)
    }
    val coming = merged.count { it.status == "COMING" }
    val notComing = merged.count { it.status == "NOT_COMING" }

    AppScreenContainer(title = "Student Responses", subtitle = "${session.busNumber} • Assigned roster & live replies", onBack = onBack) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStatCard("Total", merged.size.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Coming", coming.toString(), AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Not Coming", notComing.toString(), AppColors.Red, Modifier.weight(1f))
            SummaryStatCard("No Reply", (merged.size - coming - notComing).toString(), AppColors.Slate, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        when {
            loading -> LoadingCard("Loading student responses...")
            errorMessage != null -> FeedbackBanner(errorMessage!!, isError = true)
            merged.isEmpty() -> EmptyStateCard("No students assigned", "No students are assigned to ${session.busNumber}.")
            else -> merged.forEach { item ->
                val (bg, fg, label) = when (item.status) {
                    "COMING" -> Triple(AppColors.GreenLight, AppColors.Green, "COMING")
                    "NOT_COMING" -> Triple(AppColors.RedLight, AppColors.Red, "NOT COMING")
                    else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, "NO REPLY")
                }
                InfoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.studentName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${item.studentId}${if (item.pickupStop.isNotBlank()) " • ${item.pickupStop}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(label, bg, fg)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun StudentBoardingScreen(session: UserSession, onOpenScanner: () -> Unit, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val repo = remember { AttendanceRepository() }
    var students by remember { mutableStateOf<List<StudentAssignment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }

    DisposableEffect(session.busNumber) {
        val listener = repo.observeBusAssignments(
            busNumber = session.busNumber,
            onResult = { loading = false; students = it },
            onError = { loading = false; isError = true; feedback = friendlyFirestoreError(it, "Unable to load roster") }
        )
        onDispose { listener.remove() }
    }

    fun updateManual(student: StudentAssignment, status: String) {
        val batch = db.batch()
        batch.update(db.collection(Collections.STUDENT_ASSIGNMENTS).document(student.documentId), "boardingStatus", status)
        batch.set(
            db.collection(Collections.STUDENT_BOARDING).document(student.studentId),
            hashMapOf(
                "studentId" to student.studentId,
                "studentName" to student.studentName,
                "busNumber" to student.busNumber,
                "pickupStop" to student.pickupStop,
                "response" to student.response,
                "status" to status,
                "verificationMethod" to "MANUAL",
                "verifiedByUid" to session.uid,
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit()
            .addOnSuccessListener { isError = false; feedback = "${student.studentName} marked $status." }
            .addOnFailureListener { err -> isError = true; feedback = friendlyFirestoreError(err, "Update failed") }
    }

    val boarded = students.count { it.boardingStatus == "BOARDED" }
    val absent = students.count { it.boardingStatus == "ABSENT" }
    val filtered = remember(students, search, filter) {
        students.filter { s ->
            val mf = when (filter) {
                "BOARDED" -> s.boardingStatus == "BOARDED"
                "ABSENT" -> s.boardingStatus == "ABSENT"
                "WAITING" -> s.boardingStatus != "BOARDED" && s.boardingStatus != "ABSENT"
                else -> true
            }
            val q = search.trim().lowercase()
            mf && (q.isEmpty() || s.studentName.lowercase().contains(q) || s.studentId.lowercase().contains(q) || s.pickupStop.lowercase().contains(q))
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.pickupStop } }

    AppScreenContainer(title = "Student Boarding", subtitle = "${session.busNumber} • Grouped by pickup stop", onBack = onBack) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStatCard("Total", students.size.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Boarded", boarded.toString(), AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Waiting", (students.size - boarded - absent).toString(), AppColors.Amber, Modifier.weight(1f))
            SummaryStatCard("Absent", absent.toString(), AppColors.Red, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        PrimaryActionButton("Scan Secure QR Pass (Camera)", onClick = onOpenScanner)
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search student or stop") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All", "WAITING" to "Waiting", "BOARDED" to "Boarded", "ABSENT" to "Absent").forEach { (k, label) ->
                FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) })
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(8.dp))
        when {
            loading -> LoadingCard("Loading roster...")
            filtered.isEmpty() -> EmptyStateCard("No matching students", "Adjust your search or status filter.")
            else -> grouped.forEach { (stop, list) ->
                SectionHeader("$stop (${list.size})")
                list.forEach { s ->
                    val isBoarded = s.boardingStatus == "BOARDED"
                    val isAbsent = s.boardingStatus == "ABSENT"
                    InfoCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.studentName, style = MaterialTheme.typography.titleMedium)
                                Text(s.studentId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                s.boardingStatus,
                                when {
                                    isBoarded -> AppColors.GreenLight
                                    isAbsent -> AppColors.RedLight
                                    else -> AppColors.AmberLight
                                },
                                when {
                                    isBoarded -> AppColors.Green
                                    isAbsent -> AppColors.Red
                                    else -> AppColors.Amber
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (isBoarded || isAbsent) {
                            OutlinedButton(onClick = { updateManual(s, "WAITING") }, modifier = Modifier.fillMaxWidth()) {
                                Text("Reset to Waiting")
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { updateManual(s, "BOARDED") },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green)
                                ) { Text("Boarded", color = Color.White) }
                                Button(
                                    onClick = { updateManual(s, "ABSENT") },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Red)
                                ) { Text("Absent", color = Color.White) }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}
