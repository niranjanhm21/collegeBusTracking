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
import androidx.compose.material3.FilterChipDefaults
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
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.DEFAULT_ROUTE_STOPS
import com.example.collegebustracker.data.OVERSPEED_LIMIT_KMH
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.StudentResponseItem
import com.example.collegebustracker.data.TRIP_STATUS_OPTIONS
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.data.buildStudentQrPayload
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.findBusDocumentAndUpdate
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isLocationStale
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.mergeStudentResponses
import com.example.collegebustracker.data.parseStudentQrPayload
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.location.LocationTrackingService
import com.example.collegebustracker.ui.components.AppColors
import com.example.collegebustracker.ui.components.BackToDashboardButton
import com.example.collegebustracker.ui.components.DashboardButton
import com.example.collegebustracker.ui.components.GradientScreenContainer
import com.example.collegebustracker.ui.components.InfoCard
import com.example.collegebustracker.ui.components.PrimaryActionButton
import com.example.collegebustracker.ui.components.StatusPill
import com.example.collegebustracker.ui.components.SummaryStatCard
import com.example.collegebustracker.ui.components.TopBarWithLogout
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private enum class DriverScreen {
    HOME,
    LIVE_LOCATION,
    BOARDING,
    MESSAGES,
    ROUTE,
    TRIP_STATUS,
    SOS
}

@Composable
fun DriverHomeScreen(
    session: UserSession,
    onLogout: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current

    // Live state directly from Foreground Service — survives tab switches & backgrounding!
    val serviceState by LocationTrackingService.state.collectAsState()

    var currentScreen by remember { mutableStateOf(DriverScreen.HOME) }
    var busNumber by remember { mutableStateOf(session.busNumber) }
    var driverName by remember { mutableStateOf(session.fullName) }
    var tripStatus by remember { mutableStateOf("READY") }
    var busDocumentId by remember { mutableStateOf<String?>(null) }
    var serverLat by remember { mutableStateOf<Double?>(null) }
    var serverLng by remember { mutableStateOf<Double?>(null) }
    var serverSpeedKmh by remember { mutableStateOf<Double?>(null) }
    var serverLastUpdatedMs by remember { mutableStateOf<Long?>(null) }
    var statusBannerError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(session.busNumber) {
        val busListener = db.collection(Collections.BUSES)
            .whereEqualTo("busNumber", session.busNumber)
            .limit(1)
            .addSnapshotListener { documents, error ->
                if (error != null) {
                    statusBannerError = friendlyFirestoreError(error, "Unable to read bus")
                    return@addSnapshotListener
                }
                statusBannerError = null
                if (documents != null && !documents.isEmpty) {
                    val bus = documents.documents[0]
                    busDocumentId = bus.id
                    busNumber = bus.getString("busNumber") ?: session.busNumber
                    driverName = bus.getString("driverName") ?: session.fullName
                    bus.getString("driverStatus")?.takeIf { it.isNotBlank() }?.let { tripStatus = it }
                    bus.getDouble("latitude")?.let { serverLat = it }
                    bus.getDouble("longitude")?.let { serverLng = it }
                    bus.getDouble("speedKmh")?.let { serverSpeedKmh = it }
                    extractTimestampMillis(bus.get("locationUpdatedAt"))?.let { serverLastUpdatedMs = it }
                }
            }

        val statusListener = db.collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    doc.getString("status")?.takeIf { it.isNotBlank() }?.let { tripStatus = it }
                }
            }

        onDispose {
            busListener.remove()
            statusListener.remove()
        }
    }

    val isTracking = serviceState.isTracking && serviceState.busNumber == busNumber
    val displayLat = if (isTracking && serviceState.latitude != null) serviceState.latitude else serverLat
    val displayLng = if (isTracking && serviceState.longitude != null) serviceState.longitude else serverLng
    val displaySpeed = if (isTracking && serviceState.speedKmh != null) serviceState.speedKmh else serverSpeedKmh
    val displayUpdatedMs = if (isTracking && serviceState.lastUpdatedMs != null) serviceState.lastUpdatedMs else serverLastUpdatedMs
    val overspeed = isOverspeed(displaySpeed)

    val handleLogout: () -> Unit = {
        if (serviceState.isTracking) {
            LocationTrackingService.stop(context)
        }
        onLogout()
    }

    when (currentScreen) {
        DriverScreen.LIVE_LOCATION -> {
            DriverLiveLocationScreen(
                busNumber = busNumber,
                isTracking = isTracking,
                latitude = displayLat,
                longitude = displayLng,
                speedKmh = displaySpeed,
                accuracyMeters = if (isTracking) serviceState.accuracyMeters else null,
                lastUpdatedMs = displayUpdatedMs,
                locationStatus = if (isTracking) serviceState.statusMessage else (statusBannerError ?: serviceState.statusMessage),
                onStartTracking = {
                    LocationTrackingService.start(context, busNumber, busDocumentId)
                },
                onStopTracking = {
                    LocationTrackingService.stop(context)
                },
                onBack = { currentScreen = DriverScreen.HOME }
            )
            return
        }
        DriverScreen.BOARDING -> {
            StudentBoardingScreen(session = session, onBack = { currentScreen = DriverScreen.HOME })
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
            DriverStatusScreen(
                session = session,
                currentStatusFromParent = tripStatus,
                onStatusUpdated = { tripStatus = it },
                onBack = { currentScreen = DriverScreen.HOME }
            )
            return
        }
        DriverScreen.SOS -> {
            DriverSosScreen(
                session = session,
                latestLat = displayLat,
                latestLng = displayLng,
                onBack = { currentScreen = DriverScreen.HOME }
            )
            return
        }
        DriverScreen.HOME -> Unit
    }

    val statusOption = tripStatusDisplay(tripStatus)

    GradientScreenContainer(
        colors = listOf(AppColors.Navy, AppColors.Blue, AppColors.LightBlue)
    ) {
        TopBarWithLogout(
            badge = "🚌 DRIVER • $busNumber",
            onLogout = handleLogout
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Driver Dashboard",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Welcome, $driverName 👋",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White.copy(alpha = 0.92f)
        )

        if (!session.hasBusNumberInProfile) {
            Spacer(modifier = Modifier.height(12.dp))
            InfoCard(containerColor = AppColors.AmberLight) {
                Text(
                    text = "⚠️ Your Firestore users/{uid} profile is missing busNumber. Add busNumber = \"$busNumber\" in Firebase Console to avoid permission errors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Amber,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        InfoCard(containerColor = if (overspeed) AppColors.RedLight else Color.White) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🚌 $busNumber",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Navy
                    )
                    Text(
                        text = "${statusOption.icon} ${statusOption.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray
                    )
                    if (isTracking && displaySpeed != null) {
                        Text(
                            text = if (overspeed) "⚠️ Overspeed: ${displaySpeed.toInt()} km/h" else "Speed: ${displaySpeed.toInt()} km/h",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (overspeed) AppColors.Red else AppColors.Green,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                StatusPill(
                    text = if (isTracking) "● GPS ON" else "GPS OFF",
                    backgroundColor = if (isTracking) AppColors.GreenLight else Color(0xFFECEFF1),
                    contentColor = if (isTracking) AppColors.Green else Color(0xFF546E7A)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        DashboardButton(
            icon = "📍",
            title = "Live Location",
            subtitle = if (isTracking) "Background GPS ACTIVE • tap to view speed/coords" else "Share GPS with background foreground service",
            color = if (isTracking) AppColors.Green else AppColors.Teal,
            onClick = { currentScreen = DriverScreen.LIVE_LOCATION }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "👥",
            title = "Student Boarding",
            subtitle = "Grouped by stop • Search, filter & QR verify",
            color = AppColors.Purple,
            onClick = { currentScreen = DriverScreen.BOARDING }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "💬",
            title = "Student Messages",
            subtitle = "View all assigned students' responses",
            color = AppColors.Orange,
            onClick = { currentScreen = DriverScreen.MESSAGES }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🗺️",
            title = "Route & Stops",
            subtitle = "View today's pickup points",
            color = AppColors.Indigo,
            onClick = { currentScreen = DriverScreen.ROUTE }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "📢",
            title = "Update Trip Status",
            subtitle = "Tell students & admin what's happening",
            color = Color(0xFF00838F),
            onClick = { currentScreen = DriverScreen.TRIP_STATUS }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "⚠️",
            title = "SOS / Emergency",
            subtitle = "Send emergency alert to College Admin",
            color = AppColors.Red,
            onClick = { currentScreen = DriverScreen.SOS }
        )

        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = "Safe Driving • Safe Students",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF37474F)
        )
    }
}

@Composable
fun DriverLiveLocationScreen(
    busNumber: String,
    isTracking: Boolean,
    latitude: Double?,
    longitude: Double?,
    speedKmh: Double?,
    accuracyMeters: Float?,
    lastUpdatedMs: Long?,
    locationStatus: String,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locGranted) {
            permissionMessage = null
            onStartTracking()
        } else {
            permissionMessage = "Location permission is required to share bus GPS."
        }
    }

    val stale = isLocationStale(lastUpdatedMs)
    val overspeed = isOverspeed(speedKmh)

    GradientScreenContainer(
        colors = listOf(AppColors.TealDark, AppColors.Teal, AppColors.TealLight)
    ) {
        Text(
            text = "📍 Live Bus Location",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$busNumber • Background Foreground Service",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(22.dp))

        InfoCard(
            containerColor = when {
                overspeed -> AppColors.RedLight
                isTracking -> AppColors.GreenLight
                else -> Color.White
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = permissionMessage ?: locationStatus,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        overspeed -> AppColors.Red
                        isTracking -> AppColors.Green
                        else -> AppColors.TealDark
                    },
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = if (isTracking && !stale) "LIVE" else if (isTracking) "WAITING GPS" else "OFF",
                    backgroundColor = if (isTracking) AppColors.Green else Color(0xFFECEFF1),
                    contentColor = if (isTracking) Color.White else AppColors.Slate
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Latitude: ${latitude?.let { "%.6f".format(it) } ?: "Not available"}",
                color = Color.DarkGray
            )
            Text(
                text = "Longitude: ${longitude?.let { "%.6f".format(it) } ?: "Not available"}",
                color = Color.DarkGray
            )
            if (accuracyMeters != null) {
                Text(
                    text = "Accuracy: ±${"%.0f".format(accuracyMeters)}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Last updated: ${formatRelativeTime(lastUpdatedMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (stale) AppColors.Amber else AppColors.Green
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        InfoCard(containerColor = if (overspeed) AppColors.RedLight else Color.White) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Safety Speed Monitor",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Navy
                    )
                    Text(
                        text = "Campus limit: ${OVERSPEED_LIMIT_KMH.toInt()} km/h",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
                StatusPill(
                    text = "${speedKmh?.toInt() ?: 0} km/h",
                    backgroundColor = if (overspeed) AppColors.Red else AppColors.LightBlue,
                    contentColor = if (overspeed) Color.White else AppColors.Navy
                )
            }
            if (overspeed) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "⚠️ Slow down — speed exceeds safe campus threshold.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Red,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        PrimaryActionButton(
            text = if (isTracking) "⏹ Stop Live Tracking" else "▶ Start Live Tracking",
            color = if (isTracking) AppColors.Red else AppColors.TealDark,
            onClick = {
                if (isTracking) {
                    onStopTracking()
                } else {
                    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                    if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
                        val needed = mutableListOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            needed.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        permissionLauncher.launch(needed.toTypedArray())
                    } else {
                        onStartTracking()
                    }
                }
            }
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isTracking) {
                "Runs as an Android foreground service with a persistent notification—stays ON even if you switch tabs or minimize the app."
            } else {
                "Starts a persistent notification and syncs GPS + speed to Firestore every 4–8 seconds."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF004D40)
        )

        Spacer(modifier = Modifier.height(24.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
fun DriverRouteScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    var stops by remember { mutableStateOf(DEFAULT_ROUTE_STOPS) }
    var routeName by remember { mutableStateOf("Today's Route") }

    DisposableEffect(session.busNumber) {
        val listener = FirebaseFirestore.getInstance()
            .collection(Collections.ROUTES)
            .document(session.busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    routeName = doc.getString("routeName") ?: "Today's Route"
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
            text = "🗺️ Route & Stops",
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
            DashboardButton(
                icon = when {
                    index == 0 -> "🚌"
                    index == stops.lastIndex -> "🏫"
                    else -> "📍"
                },
                title = "Stop ${index + 1}",
                subtitle = stop,
                color = if (index == 0) AppColors.IndigoDark else AppColors.Indigo,
                onClick = { },
                showArrow = false
            )
            if (index < stops.lastIndex) {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        BackToDashboardButton(color = AppColors.IndigoDark, onClick = onBack)
    }
}

@Composable
fun DriverStatusScreen(
    session: UserSession,
    currentStatusFromParent: String,
    onStatusUpdated: (String) -> Unit,
    onBack: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var currentStatus by remember(currentStatusFromParent) { mutableStateOf(currentStatusFromParent) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    DisposableEffect(session.busNumber) {
        val listener = db.collection(Collections.DRIVER_STATUS)
            .document(session.busNumber)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    isError = true
                    feedback = friendlyFirestoreError(error, "Unable to read trip status")
                    return@addSnapshotListener
                }
                if (doc != null && doc.exists()) {
                    val serverStatus = doc.getString("status")
                    if (!serverStatus.isNullOrBlank()) {
                        currentStatus = serverStatus
                        onStatusUpdated(serverStatus)
                    }
                }
            }
        onDispose { listener.remove() }
    }

    GradientScreenContainer(
        colors = listOf(Color(0xFF006064), Color(0xFF00838F), Color(0xFFE0F7FA))
    ) {
        Text(
            text = "📢 Update Trip Status",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        val currentOption = tripStatusDisplay(currentStatus)
        Text(
            text = "Current: ${currentOption.icon} ${currentOption.label}",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White.copy(alpha = 0.92f)
        )

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            InfoCard(containerColor = if (isError) AppColors.RedLight else AppColors.GreenLight) {
                Text(
                    text = feedback,
                    color = if (isError) AppColors.Red else AppColors.Green,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        TRIP_STATUS_OPTIONS.forEach { option ->
            val selected = option.code == currentStatus
            DashboardButton(
                icon = option.icon,
                title = if (selected) "${option.label} (Active)" else option.label,
                subtitle = option.description,
                color = if (selected) AppColors.TealDark else Color(0xFF00838F),
                showArrow = !selected,
                onClick = {
                    if (isSaving) return@DashboardButton
                    isSaving = true
                    isError = false
                    feedback = "Saving ${option.label}..."
                    val now = System.currentTimeMillis()
                    db.collection(Collections.DRIVER_STATUS)
                        .document(session.busNumber)
                        .set(
                            mapOf(
                                "busNumber" to session.busNumber,
                                "status" to option.code,
                                "updatedAt" to now
                            )
                        )
                        .addOnSuccessListener {
                            currentStatus = option.code
                            onStatusUpdated(option.code)
                            findBusDocumentAndUpdate(
                                db = db,
                                busNumber = session.busNumber,
                                updates = mapOf("driverStatus" to option.code),
                                onComplete = { ok, err ->
                                    isSaving = false
                                    if (ok) {
                                        isError = false
                                        feedback = "Saved: ${option.label} ✓"
                                    } else {
                                        isError = true
                                        feedback = friendlyFirestoreError(err, "Status saved, but bus doc update failed")
                                    }
                                }
                            )
                        }
                        .addOnFailureListener { err ->
                            isSaving = false
                            isError = true
                            feedback = friendlyFirestoreError(err, "Failed to update trip status")
                        }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))
        BackToDashboardButton(color = Color(0xFF006064), onClick = onBack)
    }
}

@Composable
fun DriverSosScreen(
    session: UserSession,
    latestLat: Double?,
    latestLng: Double?,
    onBack: () -> Unit
) {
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
            title = { Text("Dial Emergency Services?") },
            text = { Text("This opens your phone dialer with 112. For college demos, do not place a real emergency call.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCallConfirm = false
                        val intent = Intent(Intent.ACTION_DIAL, "tel:112".toUri())
                        context.startActivity(intent)
                    }
                ) {
                    Text("Open Dialer", color = AppColors.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    GradientScreenContainer(
        colors = listOf(AppColors.RedDark, AppColors.Red, AppColors.RedLight)
    ) {
        Text(
            text = "⚠️ SOS / Emergency",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Alert College Admin immediately",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(22.dp))

        InfoCard {
            Text(
                text = "Alert Type",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.RedDark
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                alertTypes.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppColors.Red,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = sosMessage,
                onValueChange = {
                    sosMessage = it
                    if (feedback.isNotEmpty()) feedback = ""
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Emergency details") },
                placeholder = { Text("Example: Bus breakdown near Village Junction") },
                minLines = 3,
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            PrimaryActionButton(
                text = "🚨 SEND SOS TO COLLEGE",
                color = AppColors.RedDark,
                onClick = {
                    if (sosMessage.trim().isEmpty()) {
                        isError = true
                        feedback = "Please describe the emergency before sending."
                        return@PrimaryActionButton
                    }
                    val alertData = hashMapOf<String, Any>(
                        "busNumber" to session.busNumber,
                        "driverUid" to session.uid,
                        "alertType" to selectedType,
                        "message" to sosMessage.trim(),
                        "status" to "ACTIVE",
                        "createdAt" to System.currentTimeMillis()
                    )
                    latestLat?.let { alertData["latitude"] = it }
                    latestLng?.let { alertData["longitude"] = it }

                    db.collection(Collections.SOS_ALERTS)
                        .add(alertData)
                        .addOnSuccessListener {
                            isError = false
                            sosMessage = ""
                            feedback = "SOS sent! College Admin & students have been notified."
                        }
                        .addOnFailureListener { err ->
                            isError = true
                            feedback = friendlyFirestoreError(err, "Failed to send SOS")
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

        Spacer(modifier = Modifier.height(14.dp))

        PrimaryActionButton(
            text = "📞 Call Emergency Services (112)",
            color = Color(0xFFB71C1C),
            onClick = { showCallConfirm = true }
        )

        Spacer(modifier = Modifier.height(22.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
fun DriverMessagesScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    var assignments by remember { mutableStateOf<List<StudentAssignment>>(emptyList()) }
    var liveStatuses by remember { mutableStateOf<List<StudentResponseItem>>(emptyList()) }
    var loadingAssignments by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(session.busNumber) {
        val db = FirebaseFirestore.getInstance()
        val assignmentListener = db.collection(Collections.STUDENT_ASSIGNMENTS)
            .whereEqualTo("busNumber", session.busNumber)
            .addSnapshotListener { snap, error ->
                loadingAssignments = false
                if (error != null) {
                    errorMessage = friendlyFirestoreError(error, "Unable to load assigned students")
                    return@addSnapshotListener
                }
                errorMessage = null
                assignments = snap?.documents?.map { doc ->
                    StudentAssignment(
                        documentId = doc.id,
                        studentId = doc.getString("studentId") ?: doc.id,
                        studentName = doc.getString("studentName") ?: "Student",
                        busNumber = doc.getString("busNumber") ?: session.busNumber,
                        pickupStop = (doc.getString("pickupStop") ?: "").trim(),
                        response = doc.getString("response") ?: "NO_RESPONSE",
                        boardingStatus = doc.getString("boardingStatus") ?: "WAITING"
                    )
                } ?: emptyList()
            }

        val statusListener = db.collection(Collections.STUDENT_STATUS)
            .whereEqualTo("busNumber", session.busNumber)
            .addSnapshotListener { documents, error ->
                if (error != null) return@addSnapshotListener
                liveStatuses = documents?.documents?.map { doc ->
                    StudentResponseItem(
                        documentId = doc.id,
                        studentName = doc.getString("studentName") ?: "Student",
                        studentId = doc.getString("studentId") ?: doc.id.take(6),
                        status = doc.getString("status") ?: "NO_RESPONSE",
                        busNumber = doc.getString("busNumber") ?: session.busNumber,
                        updatedAtMs = extractTimestampMillis(doc.get("updatedAt"))
                    )
                } ?: emptyList()
            }

        onDispose {
            assignmentListener.remove()
            statusListener.remove()
        }
    }

    val mergedResponses = remember(assignments, liveStatuses, session.busNumber) {
        mergeStudentResponses(assignments, liveStatuses, session.busNumber)
    }

    val comingCount = mergedResponses.count { it.status == "COMING" }
    val notComingCount = mergedResponses.count { it.status == "NOT_COMING" }
    val waitingCount = mergedResponses.size - comingCount - notComingCount

    GradientScreenContainer(
        colors = listOf(AppColors.Navy, AppColors.Blue, AppColors.LightBlue)
    ) {
        Text(
            text = "💬 Student Responses",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${session.busNumber} • All Assigned Students",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryStatCard("Total", mergedResponses.size.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Coming", comingCount.toString(), AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Not Coming", notComingCount.toString(), AppColors.Red, Modifier.weight(1f))
            SummaryStatCard("No Reply", waitingCount.toString(), AppColors.Slate, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(18.dp))

        when {
            loadingAssignments -> InfoCard { Text("Loading responses...", color = Color.Gray) }
            errorMessage != null -> InfoCard(containerColor = AppColors.RedLight) {
                Text(errorMessage!!, color = AppColors.Red)
            }
            mergedResponses.isEmpty() -> InfoCard {
                Text("No students assigned to ${session.busNumber}.", color = Color.Gray)
            }
            else -> {
                mergedResponses.forEach { item ->
                    val cardBg = when (item.status) {
                        "COMING" -> AppColors.GreenLight
                        "NOT_COMING" -> AppColors.RedLight
                        else -> Color.White
                    }
                    val pillBg = when (item.status) {
                        "COMING" -> AppColors.Green
                        "NOT_COMING" -> AppColors.Red
                        else -> Color(0xFFECEFF1)
                    }
                    val pillFg = when (item.status) {
                        "COMING", "NOT_COMING" -> Color.White
                        else -> AppColors.Slate
                    }
                    val label = when (item.status) {
                        "COMING" -> "COMING"
                        "NOT_COMING" -> "NOT COMING"
                        else -> "NO RESPONSE"
                    }
                    InfoCard(containerColor = cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "👤 ${item.studentName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.Navy
                                )
                                val subtitleParts = buildList {
                                    add("ID: ${item.studentId}")
                                    if (item.pickupStop.isNotBlank()) add(item.pickupStop)
                                    if (item.updatedAtMs != null) add(formatRelativeTime(item.updatedAtMs))
                                }
                                Text(
                                    text = subtitleParts.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.DarkGray
                                )
                            }
                            StatusPill(
                                text = label,
                                backgroundColor = pillBg,
                                contentColor = pillFg
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        BackToDashboardButton(color = AppColors.Navy, onClick = onBack)
    }
}

@Composable
fun StudentBoardingScreen(
    session: UserSession,
    onBack: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var students by remember { mutableStateOf<List<StudentAssignment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var showQrVerifyDialog by remember { mutableStateOf(false) }
    var qrInput by remember { mutableStateOf("") }

    DisposableEffect(session.busNumber) {
        val listener = db.collection(Collections.STUDENT_ASSIGNMENTS)
            .whereEqualTo("busNumber", session.busNumber)
            .addSnapshotListener { snapshot, error ->
                loading = false
                if (error != null) {
                    isError = true
                    feedback = friendlyFirestoreError(error, "Error loading students")
                    return@addSnapshotListener
                }
                students = snapshot?.documents?.map { doc ->
                    StudentAssignment(
                        documentId = doc.id,
                        studentId = doc.getString("studentId") ?: doc.id,
                        studentName = doc.getString("studentName") ?: "Unknown Student",
                        busNumber = doc.getString("busNumber") ?: session.busNumber,
                        pickupStop = (doc.getString("pickupStop") ?: "Unknown Stop").trim().ifEmpty { "Unknown Stop" },
                        response = doc.getString("response") ?: "NO RESPONSE",
                        boardingStatus = doc.getString("boardingStatus") ?: "WAITING"
                    )
                }?.sortedWith(compareBy({ it.pickupStop }, { it.studentId })) ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    fun updateBoarding(student: StudentAssignment, newStatus: String) {
        val batch = db.batch()
        val assignmentRef = db.collection(Collections.STUDENT_ASSIGNMENTS).document(student.documentId)
        val boardingRef = db.collection(Collections.STUDENT_BOARDING).document(student.studentId)

        batch.update(assignmentRef, "boardingStatus", newStatus)
        batch.set(
            boardingRef,
            hashMapOf(
                "studentId" to student.studentId,
                "studentName" to student.studentName,
                "busNumber" to student.busNumber,
                "pickupStop" to student.pickupStop,
                "response" to student.response,
                "status" to newStatus,
                "timestamp" to FieldValue.serverTimestamp()
            )
        )

        batch.commit()
            .addOnSuccessListener {
                isError = false
                feedback = "${student.studentName} marked as $newStatus ✓"
            }
            .addOnFailureListener { err ->
                isError = true
                feedback = friendlyFirestoreError(err, "Update failed")
            }
    }

    if (showQrVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showQrVerifyDialog = false },
            title = { Text("🎫 Verify QR Boarding Pass") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter/paste a student pass code (e.g. ${buildStudentQrPayload(session.busNumber, "STU001")})",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray
                    )
                    OutlinedTextField(
                        value = qrInput,
                        onValueChange = { qrInput = it },
                        label = { Text("QR Code Payload") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (students.isNotEmpty()) {
                        Text("Quick Demo Scan:", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            students.forEach { s ->
                                FilterChip(
                                    selected = false,
                                    onClick = { qrInput = buildStudentQrPayload(s.busNumber, s.studentId) },
                                    label = { Text(s.studentId) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = parseStudentQrPayload(qrInput)
                        when {
                            parsed == null -> {
                                isError = true
                                feedback = "Invalid QR pass format."
                            }
                            !parsed.busNumber.equals(session.busNumber, ignoreCase = true) -> {
                                isError = true
                                feedback = "Wrong bus! Pass is for ${parsed.busNumber}, not ${session.busNumber}."
                            }
                            else -> {
                                val student = students.firstOrNull {
                                    it.studentId.equals(parsed.studentId, ignoreCase = true)
                                }
                                when {
                                    student == null -> {
                                        isError = true
                                        feedback = "Student ${parsed.studentId} is not assigned to ${session.busNumber}."
                                    }
                                    student.boardingStatus == "BOARDED" -> {
                                        isError = false
                                        feedback = "${student.studentName} is already marked BOARDED (duplicate scan ignored)."
                                    }
                                    else -> {
                                        updateBoarding(student, "BOARDED")
                                    }
                                }
                            }
                        }
                        qrInput = ""
                        showQrVerifyDialog = false
                    }
                ) {
                    Text("Verify & Board")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQrVerifyDialog = false }) { Text("Cancel") }
            }
        )
    }

    val boardedCount = students.count { it.boardingStatus == "BOARDED" }
    val absentCount = students.count { it.boardingStatus == "ABSENT" }
    val waitingCount = students.count { it.boardingStatus != "BOARDED" && it.boardingStatus != "ABSENT" }

    val filteredStudents = remember(students, searchQuery, selectedFilter) {
        students.filter { s ->
            val matchesFilter = when (selectedFilter) {
                "BOARDED" -> s.boardingStatus == "BOARDED"
                "ABSENT" -> s.boardingStatus == "ABSENT"
                "WAITING" -> s.boardingStatus != "BOARDED" && s.boardingStatus != "ABSENT"
                else -> true
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                s.studentName.lowercase().contains(q) ||
                s.studentId.lowercase().contains(q) ||
                s.pickupStop.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }
    val groupedByStop = remember(filteredStudents) {
        filteredStudents.groupBy { it.pickupStop }
    }

    GradientScreenContainer(
        colors = listOf(AppColors.Purple, Color(0xFF9C27B0), Color(0xFFF3E5F5))
    ) {
        Text(
            text = "👥 Student Boarding",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${session.busNumber} • Grouped by Pickup Stop",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryStatCard("Total", students.size.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Boarded", boardedCount.toString(), AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Waiting", waitingCount.toString(), AppColors.Amber, Modifier.weight(1f))
            SummaryStatCard("Absent", absentCount.toString(), AppColors.Red, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(12.dp))

        PrimaryActionButton(
            text = "🎫 Verify Student QR Pass",
            color = AppColors.TealDark,
            onClick = { showQrVerifyDialog = true }
        )

        Spacer(modifier = Modifier.height(12.dp))

        InfoCard {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search name, ID, or stop") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "All", "WAITING" to "Waiting", "BOARDED" to "Boarded", "ABSENT" to "Absent")
                    .forEach { (key, title) ->
                        FilterChip(
                            selected = selectedFilter == key,
                            onClick = { selectedFilter = key },
                            label = { Text(title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppColors.Purple,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
            }
        }

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            InfoCard(containerColor = if (isError) AppColors.RedLight else AppColors.GreenLight) {
                Text(
                    text = feedback,
                    color = if (isError) AppColors.Red else AppColors.Green,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when {
            loading -> InfoCard { Text("Loading students...", color = Color.Gray) }
            filteredStudents.isEmpty() -> InfoCard {
                Text("No students match your current filter.", color = Color.Gray)
            }
            else -> {
                groupedByStop.forEach { (stopName, stopStudents) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "📍 $stopName (${stopStudents.size})",
                            backgroundColor = Color.White.copy(alpha = 0.85f),
                            contentColor = AppColors.Purple
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    stopStudents.forEach { student ->
                        StudentBoardingCard(
                            student = student,
                            onBoarded = { updateBoarding(student, "BOARDED") },
                            onAbsent = { updateBoarding(student, "ABSENT") },
                            onReset = { updateBoarding(student, "WAITING") }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        BackToDashboardButton(color = AppColors.Purple, onClick = onBack)
    }
}

@Composable
private fun StudentBoardingCard(
    student: StudentAssignment,
    onBoarded: () -> Unit,
    onAbsent: () -> Unit,
    onReset: () -> Unit
) {
    val isBoarded = student.boardingStatus == "BOARDED"
    val isAbsent = student.boardingStatus == "ABSENT"
    val cardColor = when {
        isBoarded -> AppColors.GreenLight
        isAbsent -> AppColors.RedLight
        else -> Color.White
    }

    InfoCard(containerColor = cardColor) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "👤 ${student.studentName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Navy
                )
                Text(
                    text = "ID: ${student.studentId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray
                )
            }
            val respBg = when (student.response) {
                "COMING" -> AppColors.GreenLight
                "NOT_COMING" -> AppColors.RedLight
                else -> Color(0xFFECEFF1)
            }
            val respFg = when (student.response) {
                "COMING" -> AppColors.Green
                "NOT_COMING" -> AppColors.Red
                else -> AppColors.Slate
            }
            StatusPill(
                text = student.response.replace("_", " "),
                backgroundColor = respBg,
                contentColor = respFg
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isBoarded || isAbsent -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isBoarded) "🟢 BOARDING CONFIRMED ✓" else "🔴 MARKED ABSENT ✕",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isBoarded) AppColors.Green else AppColors.Red
                    )
                    OutlinedButton(onClick = onReset, shape = RoundedCornerShape(12.dp)) {
                        Text("Undo", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onBoarded,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("✓ BOARDED", color = Color.White)
                    }
                    Button(
                        onClick = onAbsent,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Red),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("✕ ABSENT", color = Color.White)
                    }
                }
            }
        }
    }
}
