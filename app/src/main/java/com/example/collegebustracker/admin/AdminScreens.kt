package com.example.collegebustracker.admin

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.collegebustracker.data.BusInfo
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.IssueReportItem
import com.example.collegebustracker.data.SosAlertItem
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.data.buildAttendanceCsv
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.formatTimestamp
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isLocationStale
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.openInGoogleMaps
import com.example.collegebustracker.data.shareCsvText
import com.example.collegebustracker.data.todayDateKey
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.data.repository.AdminRepository
import com.example.collegebustracker.domain.AuditLogEntry
import com.example.collegebustracker.domain.RouteStop
import com.example.collegebustracker.domain.parseRouteStops
import com.example.collegebustracker.location.GpsValidator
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

private enum class AdminScreen {
    HOME,
    BUSES,
    ATTENDANCE,
    ROUTES,
    SOS_ALERTS,
    ISSUES,
    AUDIT_LOGS
}

@Composable
fun AdminHomeScreen(
    session: UserSession,
    onLogout: () -> Unit
) {
    val repo = remember { AdminRepository() }
    var currentScreen by remember { mutableStateOf(AdminScreen.HOME) }

    when (currentScreen) {
        AdminScreen.BUSES -> { AdminBusesScreen(onBack = { currentScreen = AdminScreen.HOME }); return }
        AdminScreen.ATTENDANCE -> { AdminAttendanceScreen(onBack = { currentScreen = AdminScreen.HOME }); return }
        AdminScreen.ROUTES -> { AdminRoutesScreen(onBack = { currentScreen = AdminScreen.HOME }); return }
        AdminScreen.SOS_ALERTS -> { AdminSosAlertsScreen(onBack = { currentScreen = AdminScreen.HOME }); return }
        AdminScreen.ISSUES -> { AdminIssuesScreen(onBack = { currentScreen = AdminScreen.HOME }); return }
        AdminScreen.AUDIT_LOGS -> { AdminAuditLogsScreen(onBack = { currentScreen = AdminScreen.HOME }); return }
        AdminScreen.HOME -> Unit
    }

    var busCount by remember { mutableIntStateOf(0) }
    var activeSosCount by remember { mutableIntStateOf(0) }
    var totalStudents by remember { mutableIntStateOf(0) }
    var boardedStudents by remember { mutableIntStateOf(0) }
    var openIssuesCount by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val l1 = repo.observeBuses(onResult = { busCount = it.size }, onError = { })
        val l2 = repo.observeSosAlerts(onResult = { list -> activeSosCount = list.count { it.status == "ACTIVE" } }, onError = { })
        val l3 = repo.observeAssignments(
            onResult = { list ->
                totalStudents = list.size
                boardedStudents = list.count { it.boardingStatus == "BOARDED" }
            },
            onError = { }
        )
        val l4 = repo.observeIssues(onResult = { list -> openIssuesCount = list.count { it.status == "OPEN" } }, onError = { })
        onDispose { l1.remove(); l2.remove(); l3.remove(); l4.remove() }
    }

    AppScreenContainer(
        title = "Admin Command Center",
        subtitle = "Signed in as ${session.fullName}",
        badge = "ADMIN",
        onLogout = onLogout
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryStatCard("Buses", busCount.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Active SOS", activeSosCount.toString(), if (activeSosCount > 0) AppColors.Red else AppColors.Green, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryStatCard("Boarded", "$boardedStudents / $totalStudents", AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Open Issues", openIssuesCount.toString(), if (openIssuesCount > 0) AppColors.Amber else AppColors.Slate, Modifier.weight(1f))
        }

        SectionHeader("Fleet & Routing")
        ActionRowCard("Buses & Live Fleet", "Monitor status, speed & add buses", accentColor = AppColors.Blue) {
            currentScreen = AdminScreen.BUSES
        }
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard("Manage Routes", "Configure stops with validated GPS coordinates", accentColor = AppColors.Teal) {
            currentScreen = AdminScreen.ROUTES
        }
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard("Students & Attendance", "Assignments, filters, Reset Day & CSV export", accentColor = AppColors.Purple) {
            currentScreen = AdminScreen.ATTENDANCE
        }

        SectionHeader("Safety & Governance")
        ActionRowCard(
            "SOS Alerts",
            "Private emergency queue (Acknowledge → Resolve)",
            tag = if (activeSosCount > 0) "$activeSosCount" else null,
            accentColor = AppColors.Red
        ) { currentScreen = AdminScreen.SOS_ALERTS }
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard(
            "Reported Issues",
            "Review and resolve student transport issues",
            tag = if (openIssuesCount > 0) "$openIssuesCount" else null,
            accentColor = AppColors.Amber
        ) { currentScreen = AdminScreen.ISSUES }
        Spacer(modifier = Modifier.height(10.dp))
        ActionRowCard("Audit Logs", "Immutable backend security & boarding trail", accentColor = AppColors.Slate) {
            currentScreen = AdminScreen.AUDIT_LOGS
        }
    }
}

@Composable
private fun AdminBusesScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val repo = remember { AdminRepository() }
    val context = LocalContext.current
    var buses by remember { mutableStateOf<List<BusInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showAdd by remember { mutableStateOf(false) }
    var newBusNumber by remember { mutableStateOf("") }
    var newDriverName by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = repo.observeBuses(
            onResult = { loading = false; buses = it },
            onError = { loading = false; isError = true; feedback = friendlyFirestoreError(it, "Unable to load fleet") }
        )
        onDispose { listener.remove() }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Bus") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newBusNumber, { newBusNumber = it.uppercase() }, label = { Text("Bus Number") }, singleLine = true)
                    OutlinedTextField(newDriverName, { newDriverName = it }, label = { Text("Driver Name") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val b = newBusNumber.trim()
                    if (b.isNotEmpty()) {
                        db.collection(Collections.BUSES).document(b)
                            .set(
                                mapOf(
                                    "busNumber" to b,
                                    "driverName" to newDriverName.trim().ifEmpty { "Unassigned" },
                                    "status" to "active",
                                    "driverStatus" to "READY",
                                    "locationTracking" to false
                                )
                            )
                            .addOnSuccessListener { isError = false; feedback = "Added $b."; newBusNumber = ""; newDriverName = ""; showAdd = false }
                            .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Failed to add bus"); showAdd = false }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }

    AppScreenContainer(title = "Buses & Live Fleet", subtitle = "Bounded fleet monitor (up to 50 buses)", onBack = onBack) {
        PrimaryActionButton("+ Add New Bus") { showAdd = true }
        Spacer(modifier = Modifier.height(10.dp))
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(10.dp))
        when {
            loading -> LoadingCard("Loading fleet...")
            buses.isEmpty() -> EmptyStateCard("No buses configured", "Add a bus to start managing routes and assignments.")
            else -> buses.forEach { bus ->
                val option = tripStatusDisplay(bus.driverStatus)
                val stale = isLocationStale(bus.locationUpdatedAtMs)
                val overspeed = isOverspeed(bus.speedKmh)
                InfoCard(containerColor = if (overspeed) AppColors.RedLight else MaterialTheme.colorScheme.surface) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bus.busNumber, style = MaterialTheme.typography.titleMedium)
                            Text("Driver: ${bus.driverName} • ${option.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            bus.speedKmh?.let { spd ->
                                Text(
                                    if (overspeed) "Overspeed: ${spd.toInt()} km/h" else "Speed: ${spd.toInt()} km/h",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overspeed) AppColors.Red else AppColors.Green
                                )
                            }
                        }
                        StatusPill(
                            if (bus.locationTracking && !stale) "LIVE" else "OFFLINE",
                            if (bus.locationTracking && !stale) AppColors.GreenLight else AppColors.AmberLight,
                            if (bus.locationTracking && !stale) AppColors.Green else AppColors.Amber
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Last update: ${formatRelativeTime(bus.locationUpdatedAtMs)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (GpsValidator.isValidCoordinate(bus.latitude, bus.longitude)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { openInGoogleMaps(context, bus.latitude!!, bus.longitude!!, bus.busNumber) }) {
                            Text("Open in Maps")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun AdminAttendanceScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val repo = remember { AdminRepository() }
    val context = LocalContext.current
    var students by remember { mutableStateOf<List<StudentAssignment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showAdd by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }
    var selectedBus by remember { mutableStateOf("ALL") }
    var sId by remember { mutableStateOf("") }
    var sName by remember { mutableStateOf("") }
    var bNum by remember { mutableStateOf("") }
    var pStop by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = repo.observeAssignments(
            onResult = { loading = false; students = it },
            onError = { loading = false; isError = true; feedback = friendlyFirestoreError(it, "Unable to load assignments") }
        )
        onDispose { listener.remove() }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Assign Student") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(sId, { sId = it.uppercase() }, label = { Text("Student ID") }, singleLine = true)
                    OutlinedTextField(sName, { sName = it }, label = { Text("Student Name") }, singleLine = true)
                    OutlinedTextField(bNum, { bNum = it.uppercase() }, label = { Text("Bus Number") }, singleLine = true)
                    OutlinedTextField(pStop, { pStop = it }, label = { Text("Pickup Stop") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = sId.trim()
                    val name = sName.trim()
                    val bus = bNum.trim()
                    if (id.isNotEmpty() && name.isNotEmpty() && bus.isNotEmpty()) {
                        db.collection(Collections.STUDENT_ASSIGNMENTS).document(id)
                            .set(
                                mapOf(
                                    "studentId" to id,
                                    "studentName" to name,
                                    "busNumber" to bus,
                                    "pickupStop" to pStop.trim(),
                                    "response" to "NO RESPONSE",
                                    "boardingStatus" to "WAITING"
                                )
                            )
                            .addOnSuccessListener { isError = false; feedback = "Assigned $name."; sId = ""; sName = ""; showAdd = false }
                            .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Assign failed"); showAdd = false }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Attendance?") },
            text = { Text("Sets all ${students.size} students back to WAITING and clears daily responses.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    val batch = db.batch()
                    students.forEach { s ->
                        batch.update(
                            db.collection(Collections.STUDENT_ASSIGNMENTS).document(s.documentId),
                            mapOf("boardingStatus" to "WAITING", "response" to "NO RESPONSE")
                        )
                    }
                    batch.commit()
                        .addOnSuccessListener { isError = false; feedback = "Attendance reset to WAITING." }
                        .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Reset failed") }
                }) { Text("Reset All", color = AppColors.Red) }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } }
        )
    }

    val boarded = students.count { it.boardingStatus == "BOARDED" }
    val absent = students.count { it.boardingStatus == "ABSENT" }
    val busNumbers = remember(students) { students.map { it.busNumber }.distinct().sorted() }
    val filtered = remember(students, search, filter, selectedBus) {
        students.filter { s ->
            val mb = selectedBus == "ALL" || s.busNumber == selectedBus
            val mf = when (filter) {
                "BOARDED" -> s.boardingStatus == "BOARDED"
                "ABSENT" -> s.boardingStatus == "ABSENT"
                "WAITING" -> s.boardingStatus != "BOARDED" && s.boardingStatus != "ABSENT"
                else -> true
            }
            val q = search.trim().lowercase()
            mb && mf && (q.isEmpty() || s.studentName.lowercase().contains(q) || s.studentId.lowercase().contains(q) || s.pickupStop.lowercase().contains(q))
        }
    }

    AppScreenContainer(title = "Students & Attendance", subtitle = "Bounded roster with search, filters & CSV export", onBack = onBack) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStatCard("Total", students.size.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Boarded", boarded.toString(), AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Waiting", (students.size - boarded - absent).toString(), AppColors.Amber, Modifier.weight(1f))
            SummaryStatCard("Absent", absent.toString(), AppColors.Red, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showAdd = true }, modifier = Modifier.weight(1f)) { Text("+ Assign Student") }
            OutlinedButton(onClick = { showResetConfirm = true }, modifier = Modifier.weight(1f)) { Text("Reset Day") }
        }
        Spacer(modifier = Modifier.height(8.dp))
        PrimaryActionButton(
            text = "Export Attendance CSV",
            color = AppColors.Navy,
            enabled = students.isNotEmpty(),
            onClick = { shareCsvText(context, "CollegeBusTracker Attendance (${todayDateKey()})", buildAttendanceCsv(filtered)) }
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(search, { search = it }, label = { Text("Search name, ID, or stop") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All", "WAITING" to "Waiting", "BOARDED" to "Boarded", "ABSENT" to "Absent").forEach { (k, label) ->
                FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) })
            }
        }
        if (busNumbers.size > 1) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedBus == "ALL", onClick = { selectedBus = "ALL" }, label = { Text("All Buses") })
                busNumbers.forEach { b -> FilterChip(selected = selectedBus == b, onClick = { selectedBus = b }, label = { Text(b) }) }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(10.dp))
        when {
            loading -> LoadingCard("Loading students...")
            filtered.isEmpty() -> EmptyStateCard("No matching students", "Assign a student or adjust your filter.")
            else -> filtered.forEach { s ->
                InfoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${s.studentName} (${s.studentId})", style = MaterialTheme.typography.titleMedium)
                            Text("${s.busNumber} • ${s.pickupStop} • ${s.response}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val (bg, fg) = when (s.boardingStatus) {
                            "BOARDED" -> AppColors.GreenLight to AppColors.Green
                            "ABSENT" -> AppColors.RedLight to AppColors.Red
                            else -> AppColors.AmberLight to AppColors.Amber
                        }
                        StatusPill(s.boardingStatus, bg, fg)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun AdminRoutesScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var busNumber by remember { mutableStateOf("") }
    var routeName by remember { mutableStateOf("") }
    var stopName by remember { mutableStateOf("") }
    var stopLat by remember { mutableStateOf("") }
    var stopLng by remember { mutableStateOf("") }
    val stops = remember { mutableStateListOf<RouteStop>() }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(busNumber) {
        if (busNumber.isBlank()) {
            onDispose { }
        } else {
            val listener = db.collection(Collections.ROUTES).document(busNumber.trim().uppercase())
                .addSnapshotListener { doc, _ ->
                    if (doc != null && doc.exists()) {
                        routeName = doc.getString("routeName") ?: ""
                        val parsed = parseRouteStops(doc.get("stops"))
                        stops.clear()
                        stops.addAll(parsed)
                    }
                }
            onDispose { listener.remove() }
        }
    }

    AppScreenContainer(title = "Manage Routes", subtitle = "Define stops with optional validated GPS coordinates", onBack = onBack) {
        InfoCard {
            OutlinedTextField(busNumber, { busNumber = it.uppercase() }, label = { Text("Bus Number (e.g. BUS001)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(routeName, { routeName = it }, label = { Text("Route Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(stopName, { stopName = it }, label = { Text("Stop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(stopLat, { stopLat = it }, label = { Text("Latitude (opt)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(stopLng, { stopLng = it }, label = { Text("Longitude (opt)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val lat = stopLat.toDoubleOrNull()
                    val lng = stopLng.toDoubleOrNull()
                    if (stopName.isBlank()) {
                        isError = true; feedback = "Stop name is required."; return@OutlinedButton
                    }
                    if ((lat != null || lng != null) && !GpsValidator.isValidCoordinate(lat, lng)) {
                        isError = true; feedback = "Coordinates must be valid latitude (-90..90) and longitude (-180..180)."; return@OutlinedButton
                    }
                    stops.add(RouteStop(stopName.trim(), stops.size + 1, lat, lng))
                    stopName = ""; stopLat = ""; stopLng = ""
                    isError = false; feedback = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Add Stop") }
        }
        Spacer(modifier = Modifier.height(10.dp))
        stops.forEachIndexed { index, stop ->
            InfoCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${index + 1}. ${stop.name}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (stop.hasValidCoordinates) "Lat ${stop.latitude}, Lng ${stop.longitude}" else "No coordinates set",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { stops.removeAt(index) }) { Text("Remove", color = AppColors.Red) }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        PrimaryActionButton("Save Route to Firestore", enabled = busNumber.isNotBlank() && stops.isNotEmpty()) {
            val b = busNumber.trim().uppercase()
            val serialized = stops.mapIndexed { idx, s ->
                buildMap<String, Any> {
                    put("name", s.name)
                    put("order", idx + 1)
                    if (s.hasValidCoordinates) {
                        put("latitude", s.latitude!!)
                        put("longitude", s.longitude!!)
                    }
                }
            }
            db.collection(Collections.ROUTES).document(b)
                .set(
                    mapOf(
                        "busNumber" to b,
                        "routeName" to routeName.trim(),
                        "stops" to serialized,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnSuccessListener { isError = false; feedback = "Route saved for $b." }
                .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Failed to save route") }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FeedbackBanner(feedback, isError)
    }
}

@Composable
private fun AdminSosAlertsScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val repo = remember { AdminRepository() }
    val context = LocalContext.current
    var alerts by remember { mutableStateOf<List<SosAlertItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = repo.observeSosAlerts(
            onResult = { loading = false; alerts = it },
            onError = { loading = false; isError = true; feedback = friendlyFirestoreError(it, "Unable to load alerts") }
        )
        onDispose { listener.remove() }
    }

    AppScreenContainer(title = "SOS Alerts", subtitle = "Private admin queue (Acknowledge → Resolve)", onBack = onBack) {
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(10.dp))
        when {
            loading -> LoadingCard("Loading SOS alerts...")
            alerts.isEmpty() -> EmptyStateCard("No SOS alerts", "Emergency alerts sent by drivers appear here.")
            else -> alerts.forEach { alert ->
                InfoCard(containerColor = if (alert.status == "ACTIVE") AppColors.RedLight else MaterialTheme.colorScheme.surface) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${alert.busNumber} • ${alert.alertType}", style = MaterialTheme.typography.titleMedium)
                        val (bg, fg) = when (alert.status) {
                            "ACTIVE" -> AppColors.Red to Color.White
                            "ACKNOWLEDGED" -> AppColors.AmberLight to AppColors.Amber
                            else -> AppColors.GreenLight to AppColors.Green
                        }
                        StatusPill(alert.status, bg, fg)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(alert.message, style = MaterialTheme.typography.bodyMedium)
                    Text(formatTimestamp(alert.createdAtMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (alert.status == "ACTIVE") {
                            Button(
                                onClick = {
                                    db.collection(Collections.SOS_ALERTS).document(alert.documentId)
                                        .update(mapOf("status" to "ACKNOWLEDGED", "acknowledgedAt" to FieldValue.serverTimestamp()))
                                        .addOnSuccessListener { isError = false; feedback = "Alert acknowledged." }
                                        .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Failed to update alert") }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Amber)
                            ) { Text("Acknowledge", color = Color.White) }
                        }
                        if (alert.status != "RESOLVED") {
                            Button(
                                onClick = {
                                    db.collection(Collections.SOS_ALERTS).document(alert.documentId)
                                        .update(mapOf("status" to "RESOLVED", "resolvedAt" to FieldValue.serverTimestamp()))
                                        .addOnSuccessListener { isError = false; feedback = "Alert resolved." }
                                        .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Failed to resolve alert") }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green)
                            ) { Text("Resolve", color = Color.White) }
                        }
                    }
                    if (GpsValidator.isValidCoordinate(alert.latitude, alert.longitude)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { openInGoogleMaps(context, alert.latitude!!, alert.longitude!!, "SOS ${alert.busNumber}") }) {
                            Text("View Alert Location")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun AdminIssuesScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val repo = remember { AdminRepository() }
    var issues by remember { mutableStateOf<List<IssueReportItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = repo.observeIssues(
            onResult = { loading = false; issues = it },
            onError = { loading = false; isError = true; feedback = friendlyFirestoreError(it, "Unable to load issues") }
        )
        onDispose { listener.remove() }
    }

    AppScreenContainer(title = "Reported Issues", subtitle = "Student transport feedback & resolution", onBack = onBack) {
        FeedbackBanner(feedback, isError)
        Spacer(modifier = Modifier.height(10.dp))
        when {
            loading -> LoadingCard("Loading issues...")
            issues.isEmpty() -> EmptyStateCard("No issues reported", "Student issue submissions will appear here.")
            else -> issues.forEach { issue ->
                InfoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${issue.category} • ${issue.busNumber}", style = MaterialTheme.typography.titleMedium)
                        val (bg, fg) = when (issue.status) {
                            "RESOLVED" -> AppColors.GreenLight to AppColors.Green
                            "REVIEWED" -> AppColors.LightBlue to AppColors.Navy
                            else -> AppColors.AmberLight to AppColors.Amber
                        }
                        StatusPill(issue.status, bg, fg)
                    }
                    Text("${issue.studentName} • ${formatTimestamp(issue.createdAtMs)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(issue.description, style = MaterialTheme.typography.bodyMedium)
                    if (issue.status != "RESOLVED") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (issue.status == "OPEN") {
                                OutlinedButton(
                                    onClick = {
                                        db.collection(Collections.ISSUES).document(issue.documentId)
                                            .update("status", "REVIEWED")
                                            .addOnSuccessListener { isError = false; feedback = "Marked reviewed." }
                                            .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Failed to update issue") }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Mark Reviewed") }
                            }
                            Button(
                                onClick = {
                                    db.collection(Collections.ISSUES).document(issue.documentId)
                                        .update("status", "RESOLVED")
                                        .addOnSuccessListener { isError = false; feedback = "Issue resolved." }
                                        .addOnFailureListener { e -> isError = true; feedback = friendlyFirestoreError(e, "Failed to resolve issue") }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green)
                            ) { Text("Resolve", color = Color.White) }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun AdminAuditLogsScreen(onBack: () -> Unit) {
    val repo = remember { AdminRepository() }
    var logs by remember { mutableStateOf<List<AuditLogEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = repo.observeAuditLogs(
            onResult = { loading = false; logs = it },
            onError = { loading = false; errorMessage = friendlyFirestoreError(it, "Unable to load audit logs") }
        )
        onDispose { listener.remove() }
    }

    AppScreenContainer(title = "Audit Logs", subtitle = "Append-only backend security events", onBack = onBack) {
        when {
            loading -> LoadingCard("Loading audit trail...")
            errorMessage != null -> FeedbackBanner(errorMessage!!, isError = true)
            logs.isEmpty() -> EmptyStateCard("No audit entries yet", "Audit events are recorded by Cloud Functions on trips, QR passes, and role changes.")
            else -> logs.forEach { entry ->
                InfoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.action, style = MaterialTheme.typography.titleSmall)
                        StatusPill(
                            entry.outcome,
                            if (entry.outcome == "SUCCESS") AppColors.GreenLight else AppColors.RedLight,
                            if (entry.outcome == "SUCCESS") AppColors.Green else AppColors.Red
                        )
                    }
                    Text(
                        "${entry.actorRole}${if (entry.busNumber.isNotBlank()) " • ${entry.busNumber}" else ""}${if (entry.targetId.isNotBlank()) " • ${entry.targetId}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(formatTimestamp(entry.createdAtMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
