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
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.collegebustracker.data.BusInfo
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.DEFAULT_BUS_NUMBER
import com.example.collegebustracker.data.DEFAULT_ROUTE_STOPS
import com.example.collegebustracker.data.IssueReportItem
import com.example.collegebustracker.data.SosAlertItem
import com.example.collegebustracker.data.StudentAssignment
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.data.buildAttendanceCsv
import com.example.collegebustracker.data.extractTimestampMillis
import com.example.collegebustracker.data.formatRelativeTime
import com.example.collegebustracker.data.formatTimestamp
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isLocationStale
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.openInGoogleMaps
import com.example.collegebustracker.data.shareCsvText
import com.example.collegebustracker.data.todayDateKey
import com.example.collegebustracker.data.tripStatusDisplay
import com.example.collegebustracker.ui.components.AppColors
import com.example.collegebustracker.ui.components.BackToDashboardButton
import com.example.collegebustracker.ui.components.DashboardButton
import com.example.collegebustracker.ui.components.GradientScreenContainer
import com.example.collegebustracker.ui.components.InfoCard
import com.example.collegebustracker.ui.components.PrimaryActionButton
import com.example.collegebustracker.ui.components.StatusPill
import com.example.collegebustracker.ui.components.SummaryStatCard
import com.example.collegebustracker.ui.components.TopBarWithLogout
import com.google.firebase.firestore.FirebaseFirestore

private enum class AdminScreen {
    HOME,
    BUSES,
    ATTENDANCE,
    ROUTES,
    SOS_ALERTS,
    ISSUES
}

@Composable
fun AdminHomeScreen(
    session: UserSession,
    onLogout: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(AdminScreen.HOME) }

    when (currentScreen) {
        AdminScreen.BUSES -> {
            AdminBusesScreen(onBack = { currentScreen = AdminScreen.HOME })
            return
        }
        AdminScreen.ATTENDANCE -> {
            AdminAttendanceScreen(onBack = { currentScreen = AdminScreen.HOME })
            return
        }
        AdminScreen.ROUTES -> {
            AdminRoutesScreen(onBack = { currentScreen = AdminScreen.HOME })
            return
        }
        AdminScreen.SOS_ALERTS -> {
            AdminSosAlertsScreen(onBack = { currentScreen = AdminScreen.HOME })
            return
        }
        AdminScreen.ISSUES -> {
            AdminIssuesScreen(onBack = { currentScreen = AdminScreen.HOME })
            return
        }
        AdminScreen.HOME -> Unit
    }

    var busCount by remember { mutableIntStateOf(0) }
    var activeSosCount by remember { mutableIntStateOf(0) }
    var totalStudents by remember { mutableIntStateOf(0) }
    var boardedStudents by remember { mutableIntStateOf(0) }
    var openIssuesCount by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val db = FirebaseFirestore.getInstance()
        val l1 = db.collection(Collections.BUSES).addSnapshotListener { s, _ ->
            busCount = s?.size() ?: 0
        }
        val l2 = db.collection(Collections.SOS_ALERTS).addSnapshotListener { s, _ ->
            activeSosCount = s?.documents?.count { it.getString("status") == "ACTIVE" } ?: 0
        }
        val l3 = db.collection(Collections.STUDENT_ASSIGNMENTS).addSnapshotListener { s, _ ->
            totalStudents = s?.size() ?: 0
            boardedStudents = s?.documents?.count { it.getString("boardingStatus") == "BOARDED" } ?: 0
        }
        val l4 = db.collection(Collections.ISSUES).addSnapshotListener { s, _ ->
            openIssuesCount = s?.documents?.count { it.getString("status") == "OPEN" } ?: 0
        }
        onDispose {
            l1.remove()
            l2.remove()
            l3.remove()
            l4.remove()
        }
    }

    GradientScreenContainer(
        colors = listOf(Color(0xFF102A43), Color(0xFF1E3A8A), AppColors.IndigoLight)
    ) {
        TopBarWithLogout(
            badge = "🛡️ COLLEGE ADMIN",
            onLogout = onLogout
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Admin Command Center",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Signed in as ${session.fullName}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryStatCard("Buses", busCount.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard(
                "Active SOS",
                activeSosCount.toString(),
                if (activeSosCount > 0) AppColors.Red else AppColors.Green,
                Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryStatCard(
                "Boarded",
                "$boardedStudents / $totalStudents",
                AppColors.Green,
                Modifier.weight(1f)
            )
            SummaryStatCard(
                "Open Issues",
                openIssuesCount.toString(),
                if (openIssuesCount > 0) AppColors.Orange else AppColors.Slate,
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        DashboardButton(
            icon = "🚌",
            title = "Buses & Live Fleet",
            subtitle = "View buses, locations & add a new bus",
            color = AppColors.Navy,
            onClick = { currentScreen = AdminScreen.BUSES }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "👥",
            title = "Students & Attendance",
            subtitle = "Manage assignments, boarding & demo reset",
            color = AppColors.Purple,
            onClick = { currentScreen = AdminScreen.ATTENDANCE }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🗺️",
            title = "Manage Routes",
            subtitle = "Edit ordered stops live in Firestore",
            color = AppColors.Indigo,
            onClick = { currentScreen = AdminScreen.ROUTES }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "🚨",
            title = "SOS Alerts",
            subtitle = if (activeSosCount > 0) "$activeSosCount alert(s) waiting for action!" else "Acknowledge & resolve emergency alerts",
            color = if (activeSosCount > 0) AppColors.Red else Color(0xFF8E0000),
            onClick = { currentScreen = AdminScreen.SOS_ALERTS }
        )
        Spacer(modifier = Modifier.height(12.dp))

        DashboardButton(
            icon = "📝",
            title = "Reported Issues",
            subtitle = if (openIssuesCount > 0) "$openIssuesCount open student report(s)" else "Review student feedback & issues",
            color = AppColors.Orange,
            onClick = { currentScreen = AdminScreen.ISSUES }
        )

        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = "College Bus Tracker • Admin Panel",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.Slate
        )
    }
}

@Composable
private fun AdminBusesScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current
    var buses by remember { mutableStateOf<List<BusInfo>>(emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newBusNumber by remember { mutableStateOf("") }
    var newDriverName by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val listener = db.collection(Collections.BUSES)
            .addSnapshotListener { snap, _ ->
                buses = snap?.documents?.map { doc ->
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
            }
        onDispose { listener.remove() }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add New Bus") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newBusNumber,
                        onValueChange = { newBusNumber = it.uppercase() },
                        label = { Text("Bus Number (e.g. BUS002)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newDriverName,
                        onValueChange = { newDriverName = it },
                        label = { Text("Driver Name") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val bNum = newBusNumber.trim()
                        val dName = newDriverName.trim().ifEmpty { "Driver" }
                        if (bNum.isNotEmpty()) {
                            db.collection(Collections.BUSES).document(bNum)
                                .set(
                                    mapOf(
                                        "busNumber" to bNum,
                                        "driverName" to dName,
                                        "status" to "active",
                                        "driverStatus" to "READY",
                                        "locationTracking" to false
                                    )
                                )
                                .addOnSuccessListener {
                                    feedback = "Added $bNum ✓"
                                    newBusNumber = ""
                                    newDriverName = ""
                                    showAddDialog = false
                                }
                                .addOnFailureListener { err ->
                                    feedback = friendlyFirestoreError(err, "Failed to add bus")
                                    showAddDialog = false
                                }
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    GradientScreenContainer(colors = listOf(Color(0xFF102A43), AppColors.Navy, AppColors.LightBlue)) {
        Text(
            text = "🚌 Buses & Live Fleet",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(14.dp))

        PrimaryActionButton(
            text = "+ Add New Bus",
            color = AppColors.Green,
            onClick = { showAddDialog = true }
        )

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(feedback, AppColors.GreenLight, AppColors.Green)
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (buses.isEmpty()) {
            InfoCard { Text("No buses found in Firestore.", color = Color.Gray) }
        } else {
            buses.forEach { bus ->
                val option = tripStatusDisplay(bus.driverStatus)
                val stale = isLocationStale(bus.locationUpdatedAtMs)
                val overspeed = isOverspeed(bus.speedKmh)
                InfoCard(containerColor = if (overspeed) AppColors.RedLight else Color.White) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🚌 ${bus.busNumber}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = AppColors.Navy
                            )
                            Text("Driver: ${bus.driverName}", color = Color.DarkGray)
                            Text(
                                text = "${option.icon} ${option.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Indigo
                            )
                            bus.speedKmh?.let { spd ->
                                Text(
                                    text = if (overspeed) "⚠️ Overspeed: ${spd.toInt()} km/h" else "Speed: ${spd.toInt()} km/h",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overspeed) AppColors.Red else AppColors.Green,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        StatusPill(
                            text = if (bus.locationTracking && !stale) "LIVE" else "OFFLINE",
                            backgroundColor = if (bus.locationTracking && !stale) AppColors.GreenLight else AppColors.AmberLight,
                            contentColor = if (bus.locationTracking && !stale) AppColors.Green else AppColors.Amber
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Last update: ${formatRelativeTime(bus.locationUpdatedAtMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    if (bus.latitude != null && bus.longitude != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { openInGoogleMaps(context, bus.latitude, bus.longitude, bus.busNumber) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Open in Google Maps")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
private fun AdminAttendanceScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current
    var students by remember { mutableStateOf<List<StudentAssignment>>(emptyList()) }
    var showAddStudent by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var selectedBus by remember { mutableStateOf("ALL") }
    var studentId by remember { mutableStateOf("") }
    var studentName by remember { mutableStateOf("") }
    var busNumber by remember { mutableStateOf(DEFAULT_BUS_NUMBER) }
    var pickupStop by remember { mutableStateOf("Village Junction") }
    var feedback by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val listener = db.collection(Collections.STUDENT_ASSIGNMENTS)
            .addSnapshotListener { snap, _ ->
                students = snap?.documents?.map { doc ->
                    StudentAssignment(
                        documentId = doc.id,
                        studentId = doc.getString("studentId") ?: doc.id,
                        studentName = doc.getString("studentName") ?: "Student",
                        busNumber = doc.getString("busNumber") ?: DEFAULT_BUS_NUMBER,
                        pickupStop = (doc.getString("pickupStop") ?: "Stop").trim().ifEmpty { "Stop" },
                        response = doc.getString("response") ?: "NO RESPONSE",
                        boardingStatus = doc.getString("boardingStatus") ?: "WAITING"
                    )
                }?.sortedBy { it.studentId } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    if (showAddStudent) {
        AlertDialog(
            onDismissRequest = { showAddStudent = false },
            title = { Text("Assign Student to Bus") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = studentId,
                        onValueChange = { studentId = it.uppercase() },
                        label = { Text("Student ID (e.g. STU004)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = studentName,
                        onValueChange = { studentName = it },
                        label = { Text("Student Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = busNumber,
                        onValueChange = { busNumber = it.uppercase() },
                        label = { Text("Bus Number") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pickupStop,
                        onValueChange = { pickupStop = it },
                        label = { Text("Pickup Stop") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val sId = studentId.trim()
                        val sName = studentName.trim()
                        if (sId.isNotEmpty() && sName.isNotEmpty()) {
                            db.collection(Collections.STUDENT_ASSIGNMENTS)
                                .document(sId)
                                .set(
                                    mapOf(
                                        "studentId" to sId,
                                        "studentName" to sName,
                                        "busNumber" to busNumber.trim().ifEmpty { DEFAULT_BUS_NUMBER },
                                        "pickupStop" to pickupStop.trim().ifEmpty { "Main Road" },
                                        "response" to "NO RESPONSE",
                                        "boardingStatus" to "WAITING"
                                    )
                                )
                                .addOnSuccessListener {
                                    feedback = "Added $sName ($sId) ✓"
                                    studentId = ""
                                    studentName = ""
                                    showAddStudent = false
                                }
                                .addOnFailureListener { err ->
                                    feedback = friendlyFirestoreError(err, "Failed to assign student")
                                    showAddStudent = false
                                }
                        }
                    }
                ) { Text("Assign") }
            },
            dismissButton = {
                TextButton(onClick = { showAddStudent = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Attendance for New Day?") },
            text = { Text("This sets all ${students.size} students back to WAITING and clears today's Coming/Not Coming responses.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        val batch = db.batch()
                        students.forEach { s ->
                            batch.update(
                                db.collection(Collections.STUDENT_ASSIGNMENTS).document(s.documentId),
                                mapOf("boardingStatus" to "WAITING", "response" to "NO RESPONSE")
                            )
                        }
                        batch.commit()
                            .addOnSuccessListener {
                                feedback = "Demo reset: all students set to WAITING ✓"
                            }
                            .addOnFailureListener { err ->
                                feedback = friendlyFirestoreError(err, "Reset failed")
                            }
                    }
                ) { Text("Reset All", color = AppColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val boarded = students.count { it.boardingStatus == "BOARDED" }
    val absent = students.count { it.boardingStatus == "ABSENT" }
    val waiting = students.size - boarded - absent
    val busNumbers = remember(students) { students.map { it.busNumber }.distinct().sorted() }
    val filteredStudents = remember(students, searchQuery, selectedFilter, selectedBus) {
        students.filter { s ->
            val matchBus = selectedBus == "ALL" || s.busNumber == selectedBus
            val matchFilter = when (selectedFilter) {
                "BOARDED" -> s.boardingStatus == "BOARDED"
                "ABSENT" -> s.boardingStatus == "ABSENT"
                "WAITING" -> s.boardingStatus != "BOARDED" && s.boardingStatus != "ABSENT"
                else -> true
            }
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                s.studentName.lowercase().contains(q) ||
                s.studentId.lowercase().contains(q) ||
                s.pickupStop.lowercase().contains(q)
            matchBus && matchFilter && matchQuery
        }
    }

    GradientScreenContainer(colors = listOf(AppColors.Purple, Color(0xFF7B1FA2), Color(0xFFF3E5F5))) {
        Text(
            text = "👥 Students & Attendance",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryStatCard("Total", students.size.toString(), AppColors.Navy, Modifier.weight(1f))
            SummaryStatCard("Boarded", boarded.toString(), AppColors.Green, Modifier.weight(1f))
            SummaryStatCard("Waiting", waiting.toString(), AppColors.Amber, Modifier.weight(1f))
            SummaryStatCard("Absent", absent.toString(), AppColors.Red, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showAddStudent = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("+ Add Student", color = Color.White)
            }
            Button(
                onClick = { showResetConfirm = true },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Amber),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Reset Day", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PrimaryActionButton(
            text = "📤 Export Attendance CSV",
            color = AppColors.Navy,
            enabled = students.isNotEmpty(),
            onClick = {
                val csv = buildAttendanceCsv(filteredStudents.ifEmpty { students })
                shareCsvText(
                    context = context,
                    title = "CollegeBusTracker Attendance (${todayDateKey()})",
                    csvContent = csv
                )
            }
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
            if (busNumbers.size > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedBus == "ALL",
                        onClick = { selectedBus = "ALL" },
                        label = { Text("All Buses") }
                    )
                    busNumbers.forEach { b ->
                        FilterChip(
                            selected = selectedBus == b,
                            onClick = { selectedBus = b },
                            label = { Text(b) }
                        )
                    }
                }
            }
        }

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(feedback, AppColors.GreenLight, AppColors.Green)
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (filteredStudents.isEmpty()) {
            InfoCard { Text("No students match your filter.", color = Color.Gray) }
        } else {
            filteredStudents.forEach { student ->
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${student.studentName} (${student.studentId})",
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Navy
                        )
                        Text(
                            text = "${student.busNumber} • ${student.pickupStop}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray
                        )
                        Text(
                            text = "Response: ${student.response}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    val (bg, fg) = when (student.boardingStatus) {
                        "BOARDED" -> AppColors.GreenLight to AppColors.Green
                        "ABSENT" -> AppColors.RedLight to AppColors.Red
                        else -> AppColors.AmberLight to AppColors.Amber
                    }
                    StatusPill(student.boardingStatus, bg, fg)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
private fun AdminRoutesScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var busNumber by remember { mutableStateOf(DEFAULT_BUS_NUMBER) }
    var routeName by remember { mutableStateOf("Main College Route") }
    var newStopText by remember { mutableStateOf("") }
    val stops = remember { mutableStateListOf<String>().apply { addAll(DEFAULT_ROUTE_STOPS) } }
    var feedback by remember { mutableStateOf("") }

    DisposableEffect(busNumber) {
        val listener = db.collection(Collections.ROUTES)
            .document(busNumber)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    routeName = doc.getString("routeName") ?: "Main College Route"
                    val firestoreStops = (doc.get("stops") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                    if (!firestoreStops.isNullOrEmpty()) {
                        stops.clear()
                        stops.addAll(firestoreStops)
                    }
                }
            }
        onDispose { listener.remove() }
    }

    GradientScreenContainer(colors = listOf(AppColors.IndigoDark, AppColors.Indigo, AppColors.IndigoLight)) {
        Text(
            text = "🗺️ Manage Route Stops",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Changes sync live to Student & Driver apps",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f)
        )

        Spacer(modifier = Modifier.height(18.dp))

        InfoCard {
            OutlinedTextField(
                value = routeName,
                onValueChange = { routeName = it },
                label = { Text("Route Name ($busNumber)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newStopText,
                    onValueChange = { newStopText = it },
                    label = { Text("New stop name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        if (newStopText.isNotBlank()) {
                            stops.add(newStopText.trim())
                            newStopText = ""
                        }
                    },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Add")
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        stops.forEachIndexed { index, stop ->
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stop ${index + 1}", style = MaterialTheme.typography.labelSmall, color = AppColors.Indigo)
                        Text(stop, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    }
                    TextButton(onClick = { if (stops.size > 1) stops.removeAt(index) }) {
                        Text("Remove", color = AppColors.Red)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Spacer(modifier = Modifier.height(10.dp))

        PrimaryActionButton(
            text = "Save Route to Firestore",
            color = AppColors.Green,
            onClick = {
                db.collection(Collections.ROUTES)
                    .document(busNumber)
                    .set(
                        mapOf(
                            "busNumber" to busNumber,
                            "routeName" to routeName.trim(),
                            "stops" to stops.toList(),
                            "updatedAt" to System.currentTimeMillis()
                        )
                    )
                    .addOnSuccessListener { feedback = "Route saved! Live on Student & Driver apps ✓" }
                    .addOnFailureListener { e -> feedback = friendlyFirestoreError(e, "Failed to save route") }
            }
        )

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(feedback, AppColors.GreenLight, AppColors.Green)
        }

        Spacer(modifier = Modifier.height(18.dp))
        BackToDashboardButton(color = AppColors.IndigoDark, onClick = onBack)
    }
}

@Composable
private fun AdminSosAlertsScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current
    var alerts by remember { mutableStateOf<List<SosAlertItem>>(emptyList()) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = db.collection(Collections.SOS_ALERTS)
            .addSnapshotListener { snap, _ ->
                alerts = snap?.documents?.map { doc ->
                    SosAlertItem(
                        documentId = doc.id,
                        busNumber = doc.getString("busNumber") ?: DEFAULT_BUS_NUMBER,
                        alertType = doc.getString("alertType") ?: "Emergency",
                        message = doc.getString("message") ?: "",
                        status = doc.getString("status") ?: "ACTIVE",
                        createdAtMs = extractTimestampMillis(doc.get("createdAt")),
                        latitude = doc.getDouble("latitude"),
                        longitude = doc.getDouble("longitude")
                    )
                }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    GradientScreenContainer(colors = listOf(AppColors.RedDark, AppColors.Red, AppColors.RedLight)) {
        Text(
            text = "🚨 SOS Alerts",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Acknowledge and resolve driver emergencies",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )

        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            InfoCard(containerColor = if (isError) AppColors.RedLight else AppColors.GreenLight) {
                Text(
                    text = feedback,
                    color = if (isError) AppColors.Red else AppColors.Green,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (alerts.isEmpty()) {
            InfoCard { Text("No SOS alerts recorded.", color = Color.Gray) }
        } else {
            alerts.forEach { alert ->
                val isActive = alert.status == "ACTIVE"
                val isAck = alert.status == "ACKNOWLEDGED"
                InfoCard(containerColor = if (isActive) AppColors.RedLight else Color.White) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🚌 ${alert.busNumber} • ${alert.alertType}",
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) AppColors.RedDark else AppColors.Navy
                        )
                        val (bg, fg) = when (alert.status) {
                            "ACTIVE" -> AppColors.Red to Color.White
                            "ACKNOWLEDGED" -> AppColors.AmberLight to AppColors.Amber
                            else -> AppColors.GreenLight to AppColors.Green
                        }
                        StatusPill(alert.status, bg, fg)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(alert.message, color = Color.DarkGray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatTimestamp(alert.createdAtMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isActive) {
                            Button(
                                onClick = {
                                    db.collection(Collections.SOS_ALERTS)
                                        .document(alert.documentId)
                                        .update(
                                            mapOf(
                                                "status" to "ACKNOWLEDGED",
                                                "acknowledgedAt" to System.currentTimeMillis()
                                            )
                                        )
                                        .addOnSuccessListener {
                                            isError = false
                                            feedback = "Alert acknowledged ✓"
                                        }
                                        .addOnFailureListener { err ->
                                            isError = true
                                            feedback = friendlyFirestoreError(err, "Failed to acknowledge alert")
                                        }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Amber),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Acknowledge", color = Color.White)
                            }
                        }
                        if (isActive || isAck) {
                            Button(
                                onClick = {
                                    db.collection(Collections.SOS_ALERTS)
                                        .document(alert.documentId)
                                        .update(
                                            mapOf(
                                                "status" to "RESOLVED",
                                                "resolvedAt" to System.currentTimeMillis()
                                            )
                                        )
                                        .addOnSuccessListener {
                                            isError = false
                                            feedback = "Alert resolved ✓"
                                        }
                                        .addOnFailureListener { err ->
                                            isError = true
                                            feedback = friendlyFirestoreError(err, "Failed to resolve alert")
                                        }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Resolve", color = Color.White)
                            }
                        }
                    }
                    if (alert.latitude != null && alert.longitude != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { openInGoogleMaps(context, alert.latitude, alert.longitude, "SOS ${alert.busNumber}") },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("View SOS Location in Maps")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}

@Composable
private fun AdminIssuesScreen(onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var issues by remember { mutableStateOf<List<IssueReportItem>>(emptyList()) }
    var feedback by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = db.collection(Collections.ISSUES)
            .addSnapshotListener { snap, _ ->
                issues = snap?.documents?.map { doc ->
                    IssueReportItem(
                        documentId = doc.id,
                        studentUid = doc.getString("studentUid") ?: "",
                        studentName = doc.getString("studentName") ?: "Student",
                        busNumber = doc.getString("busNumber") ?: DEFAULT_BUS_NUMBER,
                        category = doc.getString("category") ?: "General",
                        description = doc.getString("description") ?: "",
                        status = doc.getString("status") ?: "OPEN",
                        createdAtMs = extractTimestampMillis(doc.get("createdAt"))
                    )
                }?.sortedByDescending { it.createdAtMs ?: 0L } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    GradientScreenContainer(colors = listOf(Color(0xFFE65100), AppColors.Orange, Color(0xFFFFF3E0))) {
        Text(
            text = "📝 Student Issues",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        if (feedback.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            InfoCard(containerColor = if (isError) AppColors.RedLight else AppColors.GreenLight) {
                Text(
                    text = feedback,
                    color = if (isError) AppColors.Red else AppColors.Green,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        if (issues.isEmpty()) {
            InfoCard { Text("No student issues reported yet.", color = Color.Gray) }
        } else {
            issues.forEach { issue ->
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${issue.category} • ${issue.busNumber}",
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Navy
                        )
                        val (bg, fg) = when (issue.status) {
                            "RESOLVED" -> AppColors.GreenLight to AppColors.Green
                            "REVIEWED" -> AppColors.LightBlue to AppColors.Navy
                            else -> AppColors.AmberLight to AppColors.Amber
                        }
                        StatusPill(issue.status, bg, fg)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "From: ${issue.studentName} • ${formatTimestamp(issue.createdAtMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(issue.description, color = Color.DarkGray)

                    if (issue.status != "RESOLVED") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (issue.status == "OPEN") {
                                OutlinedButton(
                                    onClick = {
                                        db.collection(Collections.ISSUES)
                                            .document(issue.documentId)
                                            .update("status", "REVIEWED")
                                            .addOnSuccessListener {
                                                isError = false
                                                feedback = "Issue marked reviewed ✓"
                                            }
                                            .addOnFailureListener { err ->
                                                isError = true
                                                feedback = friendlyFirestoreError(err, "Failed to update issue")
                                            }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Mark Reviewed")
                                }
                            }
                            Button(
                                onClick = {
                                    db.collection(Collections.ISSUES)
                                        .document(issue.documentId)
                                        .update("status", "RESOLVED")
                                        .addOnSuccessListener {
                                            isError = false
                                            feedback = "Issue resolved ✓"
                                        }
                                        .addOnFailureListener { err ->
                                            isError = true
                                            feedback = friendlyFirestoreError(err, "Failed to resolve issue")
                                        }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Green),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Resolve", color = Color.White)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        BackToDashboardButton(color = AppColors.Slate, onClick = onBack)
    }
}
