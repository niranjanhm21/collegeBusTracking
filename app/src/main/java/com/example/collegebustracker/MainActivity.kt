package com.example.collegebustracker

import android.os.Bundle
import android.os.Looper

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp


import com.example.collegebustracker.ui.theme.CollegeBusTrackerTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            CollegeBusTrackerTheme {
                LoginScreen()
            }
        }
    }
}


@Composable
fun LoginScreen() {

    var loggedInRole by remember { mutableStateOf<String?>(null) }

    if (loggedInRole == "STUDENT") {
        StudentHomeScreen()
        return
    }

    if (loggedInRole == "DRIVER") {
        DriverHomeScreen()
        return
    }

    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0D47A1),
                        Color(0xFF1976D2),
                        Color(0xFF64B5F6)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 60.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Bus illustration
            Text(
                text = "🚌",
                style = MaterialTheme.typography.displayLarge
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "COLLEGE BUS",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Text(
                text = "TRACKER",
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFFFFD54F)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Safer Rides • Brighter Tomorrows",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(30.dp))

            // Login Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = Color.White,
                        shape = RoundedCornerShape(28.dp)
                    )
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    text = "Welcome Back! 👋",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFF0D47A1)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Sign in to continue your journey",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Email
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                    },
                    label = {
                        Text("Email")
                    },
                    placeholder = {
                        Text("Enter your email")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Password
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                    },
                    label = {
                        Text("Password")
                    },
                    placeholder = {
                        Text("Enter your password")
                    },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        TextButton(
                            onClick = {
                                passwordVisible = !passwordVisible
                            }
                        ) {
                            Text(
                                text = if (passwordVisible) {
                                    "HIDE"
                                } else {
                                    "SHOW"
                                },
                                color = Color(0xFF1565C0)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Login button
                Button(
                    onClick = {

                        if (email.isBlank() || password.isBlank()) {

                            message = "Please enter email and password"

                        } else {

                            message = "Logging in..."

                            auth.signInWithEmailAndPassword(
                                email.trim(),
                                password
                            )
                                .addOnSuccessListener { result ->

                                    val uid = result.user?.uid

                                    if (uid != null) {

                                        db.collection("users")
                                            .document(uid)
                                            .get()
                                            .addOnSuccessListener { document ->

                                                if (document.exists()) {

                                                    val role =
                                                        document.getString("role")

                                                    if (role != null) {

                                                        loggedInRole = role

                                                    } else {

                                                        message =
                                                            "User role not found"
                                                    }

                                                } else {

                                                    message =
                                                        "User profile not found"
                                                }
                                            }
                                            .addOnFailureListener { error ->

                                                message =
                                                    "Failed to get user role: ${error.message}"
                                            }

                                    } else {

                                        message = "User ID not found"
                                    }
                                }
                                .addOnFailureListener { error ->

                                    message =
                                        "Login failed: ${error.message}"
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0D47A1)
                    )
                ) {
                    Text(
                        text = "LOGIN  →",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (message.isNotEmpty()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFC62828)
                    )
                }
            }

            Spacer(modifier = Modifier.height(25.dp))

            Text(
                text = "🎓 College Transportation System",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Students • Drivers • College Admin",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White
            )
        }
    }
}


/* ================================================= */
/*                 STUDENT HOME SCREEN               */
/* ================================================= */

@Composable
fun StudentHomeScreen() {
    var showMessagesScreen by remember { mutableStateOf(false) }
    var showTrackingScreen by remember {
        mutableStateOf(false)
    }

    if (showTrackingScreen) {
        TrackMyBusScreen(
            onBack = {
                showTrackingScreen = false
            }
        )
        return
    }
    if (showMessagesScreen) {
        StudentMessagesScreen(
            onBack = {
                showMessagesScreen = false
            }
        )
        return
    }

    val scrollState = rememberScrollState()


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1565C0),
                        Color(0xFF42A5F5),
                        Color(0xFFE3F2FD)
                    )
                )
            )
    ) {


        Column(

            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 80.dp,
                    bottom = 30.dp
                ),

            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {


            /* HEADER */

            Text(
                text = "Good Morning! 👋",

                style =
                    MaterialTheme.typography.titleLarge,

                color = Color.White
            )


            Spacer(
                modifier = Modifier.height(6.dp)
            )


            Text(
                text = "Have a safe journey today!",

                style =
                    MaterialTheme.typography.bodyLarge,

                color = Color.White
            )


            Spacer(
                modifier = Modifier.height(18.dp)
            )


            Text(
                text = "🚌  My Bus",

                style =
                    MaterialTheme.typography.headlineLarge,

                color = Color.White
            )


            Spacer(
                modifier = Modifier.height(8.dp)
            )


            Text(
                text = "Your Bus Dashboard",

                style =
                    MaterialTheme.typography.titleLarge,

                color = Color.White
            )


            Spacer(
                modifier = Modifier.height(24.dp)
            )


            /* TRACK MY BUS */

            DashboardButton(
                icon = "📍",
                title = "Track My Bus",
                subtitle = "Live location and ETA",
                color = Color(0xFF0D47A1),

                onClick = {
                    showTrackingScreen = true
                }
            )

            Spacer(
                modifier = Modifier.height(14.dp)
            )
            DashboardButton(
                icon = "💬",
                title = "Messages & My Response",
                subtitle = "Send updates and manage your bus response",
                color = Color(0xFF3949AB),
                onClick = {
                    showMessagesScreen = true
                }
            )

            Spacer(modifier = Modifier.height(14.dp))


            /* BUS STATUS */

            DashboardButton(
                icon = "🕐",
                title = "Bus Status",
                subtitle = "Check today's bus status",
                color = Color(0xFF00897B),

                onClick = {
                    // Bus status will be added later
                }
            )


            Spacer(
                modifier = Modifier.height(14.dp)
            )


            /* VIEW ROUTE */

            DashboardButton(
                icon = "🗺️",
                title = "View Route",
                subtitle = "See all stops and route",
                color = Color(0xFF6A1B9A),

                onClick = {
                    // Route will be added later
                }
            )


            Spacer(
                modifier = Modifier.height(14.dp)
            )


            /* NOTIFICATIONS */

            DashboardButton(
                icon = "🔔",
                title = "Notifications",
                subtitle = "Latest updates and alerts",
                color = Color(0xFFEF6C00),

                onClick = {
                    // Notifications will be added later
                }
            )


            Spacer(
                modifier = Modifier.height(14.dp)
            )


            /* REPORT ISSUE */

            DashboardButton(
                icon = "⚠️",
                title = "Report an Issue",
                subtitle = "Let us know if there's a problem",
                color = Color(0xFFC62828),

                onClick = {
                    // Report issue will be added later
                }
            )


            Spacer(
                modifier = Modifier.height(30.dp)
            )


            /* FOOTER */

            Text(
                text = "College Bus Tracker",

                style =
                    MaterialTheme.typography.bodyMedium,

                color = Color.White
            )


            Spacer(
                modifier = Modifier.height(4.dp)
            )


            Text(
                text = "Safer Rides • Brighter Tomorrows",

                style =
                    MaterialTheme.typography.bodySmall,

                color = Color.White
            )
        }
    }
}


/* ================================================= */
/*                 DASHBOARD BUTTON                  */
/* ================================================= */

@Composable
fun DashboardButton(
    icon: String,
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit
) {

    Button(

        onClick = onClick,

        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp),

        shape =
            RoundedCornerShape(20.dp),

        colors =
            ButtonDefaults.buttonColors(
                containerColor = color
            )
    ) {


        Row(

            modifier = Modifier.fillMaxWidth(),

            verticalAlignment =
                Alignment.CenterVertically
        ) {


            /* ICON */

            Text(
                text = icon,

                style =
                    MaterialTheme.typography.headlineSmall
            )


            Spacer(
                modifier = Modifier.width(14.dp)
            )


            /* TEXT */

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = title,

                    style =
                        MaterialTheme.typography.titleMedium,

                    color = Color.White
                )


                Text(
                    text = subtitle,

                    style =
                        MaterialTheme.typography.bodySmall,

                    color = Color.White
                )
            }


            /* ARROW */

            Text(
                text = "›",

                style =
                    MaterialTheme.typography.headlineMedium,

                color = Color.White
            )
        }
    }
}
@Composable
fun TrackMyBusScreen(
    onBack: () -> Unit
) {

    var busNumber by remember {
        mutableStateOf("Loading...")
    }

    var driverName by remember {
        mutableStateOf("Loading...")
    }

    var latitude by remember {
        mutableStateOf("Loading...")
    }

    var longitude by remember {
        mutableStateOf("Loading...")
    }

    var status by remember {
        mutableStateOf("Loading...")
    }

    LaunchedEffect(Unit) {

        FirebaseFirestore.getInstance()
            .collection("buses")
            .whereEqualTo("busNumber", "BUS001")
            .addSnapshotListener { documents, error ->

                if (error != null) {
                    status = "Error: ${error.message}"
                    return@addSnapshotListener
                }

                if (documents != null && !documents.isEmpty) {

                    val bus = documents.documents[0]

                    busNumber =
                        bus.getString("busNumber") ?: "Unknown"

                    driverName =
                        bus.getString("driverName") ?: "Unknown"

                    latitude =
                        bus.getDouble("latitude")?.toString()
                            ?: "Unknown"

                    longitude =
                        bus.getDouble("longitude")?.toString()
                            ?: "Unknown"

                    status =
                        bus.getString("status") ?: "Unknown"

                } else {

                    status = "Bus not found"
                }
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1565C0),
                        Color(0xFF42A5F5),
                        Color(0xFFE3F2FD)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 80.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "🚌 Track My Bus",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Text(
                text = "Live bus information",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )

            Spacer(
                modifier = Modifier.height(30.dp)
            )

            DashboardButton(
                icon = "🚌",
                title = "BUS001",
                subtitle = "Your assigned bus",
                color = Color(0xFF0D47A1),
                onClick = {
                    // Bus information will be loaded here
                }
            )

            Spacer(
                modifier = Modifier.height(20.dp)
            )

            Text(
                text = "🟢  Status: $status",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )

            Spacer(
                modifier = Modifier.height(20.dp)
            )

            Text(
                text = "📍 Current Location",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    text = "🚌 Bus: $busNumber",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                Text(
                    text = "👨‍✈️ Driver: $driverName",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                Text(
                    text = "📍 Latitude: $latitude",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )

                Spacer(
                    modifier = Modifier.height(4.dp)
                )

                Text(
                    text = "📍 Longitude: $longitude",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }

            Spacer(
                modifier = Modifier.height(30.dp)
            )

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF37474F)
                )
            ) {
                Text(
                    text = "← Back to Dashboard",
                    color = Color.White
                )
            }
        }
    }
}
@Composable
fun StudentMessagesScreen(
    onBack: () -> Unit
) {
    var currentResponse by remember { mutableStateOf("Loading...") }
    var responseMessage by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid

        if (uid != null) {
            FirebaseFirestore.getInstance()
                .collection("studentStatus")
                .document(uid)
                .addSnapshotListener { document, error ->
                    if (error != null) {
                        currentResponse = "Unable to load response"
                        return@addSnapshotListener
                    }

                    if (document != null && document.exists()) {
                        currentResponse =
                            document.getString("status") ?: "No response"
                    } else {
                        currentResponse = "No response yet"
                    }
                }
        } else {
            currentResponse = "Not logged in"
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1565C0),
                        Color(0xFF42A5F5),
                        Color(0xFFE3F2FD)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "💬 Messages & My Response",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Communicate with your bus team",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )
            Text(
                text = "Current response: $currentResponse",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            if (responseMessage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = responseMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Spacer(modifier = Modifier.height(30.dp))

            DashboardButton(
                icon = "🟢",
                title = "I'm Coming",
                subtitle = "Tell the driver you will board",
                color = Color(0xFF2E7D32),
                onClick = {
                    FirebaseFirestore.getInstance()
                        .collection("studentStatus")
                        .document(
                            FirebaseAuth.getInstance().currentUser?.uid ?: "unknown"
                        )
                        .set(
                            mapOf(
                                "status" to "COMING",
                                "busNumber" to "BUS001"
                            )
                        )
                    responseMessage = "✅ Your response has been recorded: I'm Coming"
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            DashboardButton(
                icon = "🔴",
                title = "Not Coming",
                subtitle = "Tell the driver you won't board",
                color = Color(0xFFC62828),
                onClick = {
                    FirebaseFirestore.getInstance()
                        .collection("studentStatus")
                        .document(
                            FirebaseAuth.getInstance().currentUser?.uid ?: "unknown"
                        )
                        .set(
                            mapOf(
                                "status" to "NOT_COMING",
                                "busNumber" to "BUS001"
                            )
                        )
                    responseMessage = "✅ Your response has been recorded: Not Coming"
                }
            )

            Spacer(modifier = Modifier.height(30.dp))

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0D47A1)
                )
            ) {
                Text(
                    text = "← Back to Dashboard",
                    color = Color.White
                )
            }
        }
    }
}
@Composable
fun DriverHomeScreen() {

    var busNumber by remember { mutableStateOf("Loading...") }
    var driverName by remember { mutableStateOf("Loading...") }
    var busStatus by remember { mutableStateOf("Loading...") }

    var showDriverMessagesScreen by remember { mutableStateOf(false) }
    var showStudentBoardingScreen by remember { mutableStateOf(false) }
    var showLiveLocationScreen by remember { mutableStateOf(false) }
    var showRouteScreen by remember { mutableStateOf(false) }
    var showDriverStatusScreen by remember { mutableStateOf(false) }
    var showSosScreen by remember { mutableStateOf(false) }

    // -----------------------------
    // SCREEN NAVIGATION
    // -----------------------------

    if (showStudentBoardingScreen) {
        StudentBoardingScreen(
            onBack = {
                showStudentBoardingScreen = false
            }
        )
        return
    }

    if (showDriverMessagesScreen) {
        DriverMessagesScreen(
            onBack = {
                showDriverMessagesScreen = false
            }
        )
        return
    }

    if (showLiveLocationScreen) {
        DriverLiveLocationScreen(
            onBack = {
                showLiveLocationScreen = false
            }
        )
        return
    }

    if (showRouteScreen) {
        DriverRouteScreen(
            onBack = {
                showRouteScreen = false
            }
        )
        return
    }

    if (showDriverStatusScreen) {
        DriverStatusScreen(
            onBack = {
                showDriverStatusScreen = false
            }
        )
        return
    }

    if (showSosScreen) {
        DriverSosScreen(
            onBack = {
                showSosScreen = false
            }
        )
        return
    }

    // -----------------------------
    // BUS INFORMATION
    // -----------------------------

    LaunchedEffect(Unit) {

        FirebaseFirestore.getInstance()
            .collection("buses")
            .whereEqualTo("busNumber", "BUS001")
            .addSnapshotListener { documents, error ->

                if (error != null) {
                    busStatus = "Connection error"
                    return@addSnapshotListener
                }

                if (documents != null && !documents.isEmpty) {

                    val bus = documents.documents[0]

                    busNumber =
                        bus.getString("busNumber") ?: "Unknown"

                    driverName =
                        bus.getString("driverName") ?: "Unknown"

                    busStatus =
                        bus.getString("status") ?: "Unknown"

                } else {

                    busStatus = "Bus not found"
                }
            }
    }

    // -----------------------------
    // DRIVER DASHBOARD UI
    // -----------------------------

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0D47A1),
                        Color(0xFF1976D2),
                        Color(0xFFE3F2FD)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "🚌 Driver Dashboard",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Welcome, Driver 👋",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(25.dp))

            // BUS INFORMATION

            DashboardButton(
                icon = "🚌",
                title = busNumber,
                subtitle = "Driver: $driverName\nStatus: $busStatus",
                color = Color(0xFF0D47A1),
                onClick = { }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // LIVE LOCATION

            DashboardButton(
                icon = "📍",
                title = "Live Location",
                subtitle = "Share your current bus location",
                color = Color(0xFF00897B),
                onClick = {
                    showLiveLocationScreen = true
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // STUDENT BOARDING

            DashboardButton(
                icon = "👥",
                title = "Student Boarding",
                subtitle = "View students and mark boarding",
                color = Color(0xFF6A1B9A),
                onClick = {
                    showStudentBoardingScreen = true
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // STUDENT MESSAGES

            DashboardButton(
                icon = "💬",
                title = "Student Messages",
                subtitle = "View Coming / Not Coming responses",
                color = Color(0xFFEF6C00),
                onClick = {
                    showDriverMessagesScreen = true
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // ROUTE

            DashboardButton(
                icon = "🗺️",
                title = "Route & Stops",
                subtitle = "View today's pickup points",
                color = Color(0xFF3949AB),
                onClick = {
                    showRouteScreen = true
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // DRIVER STATUS

            DashboardButton(
                icon = "📢",
                title = "Update Trip Status",
                subtitle = "Tell college what is happening",
                color = Color(0xFF00838F),
                onClick = {
                    showDriverStatusScreen = true
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // SOS

            DashboardButton(
                icon = "⚠️",
                title = "SOS / Emergency",
                subtitle = "Send emergency alert to college",
                color = Color(0xFFC62828),
                onClick = {
                    showSosScreen = true
                }
            )

            Spacer(modifier = Modifier.height(30.dp))

            Text(
                text = "College Bus Tracker",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Safe Driving • Safe Students",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White
            )
        }
    }
}

@Composable
fun DriverLiveLocationScreen(
    onBack: () -> Unit
) {

    var latitude by remember {
        mutableStateOf("Not available")
    }

    var longitude by remember {
        mutableStateOf("Not available")
    }

    var locationStatus by remember {
        mutableStateOf("Live tracking OFF")
    }

    var isTracking by remember {
        mutableStateOf(false)
    }

    var busDocumentId by remember {
        mutableStateOf<String?>(null)
    }

    val context =
        androidx.compose.ui.platform.LocalContext.current

    val locationClient =
        remember {
            LocationServices
                .getFusedLocationProviderClient(context)
        }

    // =====================================================
    // FIRESTORE LISTENER
    // This keeps the screen updated whenever BUS001 changes
    // =====================================================

    LaunchedEffect(Unit) {

        FirebaseFirestore
            .getInstance()
            .collection("buses")
            .whereEqualTo(
                "busNumber",
                "BUS001"
            )
            .addSnapshotListener { documents, error ->

                if (error != null) {

                    locationStatus =
                        "Firestore connection error"

                    return@addSnapshotListener
                }

                if (
                    documents != null &&
                    !documents.isEmpty
                ) {

                    val bus =
                        documents.documents[0]

                    // Save document ID
                    busDocumentId =
                        bus.id

                    // Read latest Firestore location
                    val firestoreLatitude =
                        bus.getDouble("latitude")

                    val firestoreLongitude =
                        bus.getDouble("longitude")

                    if (firestoreLatitude != null) {

                        latitude =
                            firestoreLatitude.toString()
                    }

                    if (firestoreLongitude != null) {

                        longitude =
                            firestoreLongitude.toString()
                    }

                    // Read tracking status
                    val tracking =
                        bus.getBoolean(
                            "locationTracking"
                        ) ?: false

                    if (tracking) {

                        locationStatus =
                            "🟢 Live tracking active"

                    } else if (!isTracking) {

                        locationStatus =
                            "Live tracking OFF"
                    }
                }
            }
    }

    // =====================================================
    // LOCATION PERMISSION
    // =====================================================

    val locationPermissionLauncher =
        androidx.activity.compose
            .rememberLauncherForActivityResult(
                contract =
                    ActivityResultContracts
                        .RequestMultiplePermissions()
            ) { permissions ->

                val fineGranted =
                    permissions[
                        Manifest.permission
                            .ACCESS_FINE_LOCATION
                    ] == true

                val coarseGranted =
                    permissions[
                        Manifest.permission
                            .ACCESS_COARSE_LOCATION
                    ] == true

                if (
                    fineGranted ||
                    coarseGranted
                ) {

                    locationStatus =
                        "Permission granted ✓"

                } else {

                    locationStatus =
                        "Location permission denied"
                }
            }

    // =====================================================
    // AUTOMATIC LOCATION TRACKING
    // =====================================================

    DisposableEffect(isTracking) {

        if (!isTracking) {

            onDispose { }

        } else {

            val finePermission =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission
                        .ACCESS_FINE_LOCATION
                )

            val coarsePermission =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission
                        .ACCESS_COARSE_LOCATION
                )

            val permissionGranted =
                finePermission ==
                        PackageManager.PERMISSION_GRANTED ||
                        coarsePermission ==
                        PackageManager.PERMISSION_GRANTED

            if (!permissionGranted) {

                locationStatus =
                    "Location permission required"

                onDispose { }

            } else {

                locationStatus =
                    "🟢 Live tracking active"

                // -----------------------------------------
                // GPS REQUEST
                // -----------------------------------------

                val locationRequest =
                    LocationRequest.Builder(
                        Priority.PRIORITY_HIGH_ACCURACY,
                        10_000L
                    )
                        .setMinUpdateIntervalMillis(
                            5_000L
                        )
                        .build()

                // -----------------------------------------
                // GPS CALLBACK
                // -----------------------------------------

                val locationCallback =
                    object : LocationCallback() {

                        override fun onLocationResult(
                            result: LocationResult
                        ) {

                            val location =
                                result.lastLocation
                                    ?: return

                            val newLatitude =
                                location.latitude

                            val newLongitude =
                                location.longitude

                            // ---------------------------------
                            // UPDATE LOCAL SCREEN IMMEDIATELY
                            // ---------------------------------

                            latitude =
                                newLatitude.toString()

                            longitude =
                                newLongitude.toString()

                            locationStatus =
                                "🟢 Location updated ✓"

                            // ---------------------------------
                            // UPDATE FIRESTORE
                            // ---------------------------------

                            val documentId =
                                busDocumentId

                            if (
                                documentId != null
                            ) {

                                FirebaseFirestore
                                    .getInstance()
                                    .collection("buses")
                                    .document(documentId)
                                    .update(
                                        mapOf(

                                            "latitude" to
                                                    newLatitude,

                                            "longitude" to
                                                    newLongitude,

                                            "locationUpdatedAt" to
                                                    System.currentTimeMillis(),

                                            "locationTracking" to
                                                    true
                                        )
                                    )
                            }
                        }
                    }

                // -----------------------------------------
                // START GPS
                // -----------------------------------------

                @Suppress("MissingPermission")
                locationClient
                    .requestLocationUpdates(
                        locationRequest,
                        locationCallback,
                        Looper.getMainLooper()
                    )

                // -----------------------------------------
                // STOP GPS WHEN SCREEN LEAVES
                // -----------------------------------------

                onDispose {

                    @Suppress("MissingPermission")
                    locationClient
                        .removeLocationUpdates(
                            locationCallback
                        )
                }
            }
        }
    }

    // =====================================================
    // USER INTERFACE
    // =====================================================

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF004D40),
                            Color(0xFF00897B),
                            Color(0xFFE0F2F1)
                        )
                    )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(
                    rememberScrollState()
                )
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),

            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {

            // =================================================
            // TITLE
            // =================================================

            Text(
                text = "📍 Live Bus Location",

                style =
                    MaterialTheme.typography
                        .headlineMedium,

                color = Color.White
            )

            Spacer(
                modifier =
                    Modifier.height(10.dp)
            )

            Text(
                text = "BUS001",

                style =
                    MaterialTheme.typography
                        .titleLarge,

                color = Color.White
            )

            Spacer(
                modifier =
                    Modifier.height(25.dp)
            )

            // =================================================
            // LOCATION STATUS
            // =================================================

            DashboardButton(

                icon =
                    if (isTracking)
                        "🟢"
                    else
                        "📡",

                title =
                    locationStatus,

                subtitle =
                    if (isTracking)
                        "GPS location is updating automatically"
                    else
                        "Automatic tracking is currently OFF",

                color =
                    if (isTracking)
                        Color(0xFF2E7D32)
                    else
                        Color(0xFF00695C),

                onClick = { }
            )

            Spacer(
                modifier =
                    Modifier.height(15.dp)
            )

            // =================================================
            // LATITUDE
            // =================================================

            DashboardButton(

                icon = "🌐",

                title = "Latitude",

                subtitle = latitude,

                color =
                    Color(0xFF00796B),

                onClick = { }
            )

            Spacer(
                modifier =
                    Modifier.height(12.dp)
            )

            // =================================================
            // LONGITUDE
            // =================================================

            DashboardButton(

                icon = "🌐",

                title = "Longitude",

                subtitle = longitude,

                color =
                    Color(0xFF00897B),

                onClick = { }
            )

            Spacer(
                modifier =
                    Modifier.height(25.dp)
            )

            // =================================================
            // START / STOP BUTTON
            // =================================================

            Button(

                onClick = {

                    if (isTracking) {

                        // -------------------------------------
                        // STOP TRACKING
                        // -------------------------------------

                        isTracking =
                            false

                        locationStatus =
                            "🔴 Live tracking stopped"

                        busDocumentId?.let { documentId ->

                            FirebaseFirestore
                                .getInstance()
                                .collection("buses")
                                .document(documentId)
                                .update(
                                    "locationTracking",
                                    false
                                )
                        }

                    } else {

                        // -------------------------------------
                        // CHECK PERMISSION
                        // -------------------------------------

                        val finePermission =
                            ContextCompat
                                .checkSelfPermission(
                                    context,
                                    Manifest.permission
                                        .ACCESS_FINE_LOCATION
                                )

                        val coarsePermission =
                            ContextCompat
                                .checkSelfPermission(
                                    context,
                                    Manifest.permission
                                        .ACCESS_COARSE_LOCATION
                                )

                        val permissionGranted =
                            finePermission ==
                                    PackageManager
                                        .PERMISSION_GRANTED ||
                                    coarsePermission ==
                                    PackageManager
                                        .PERMISSION_GRANTED

                        if (!permissionGranted) {

                            locationStatus =
                                "Requesting location permission..."

                            locationPermissionLauncher
                                .launch(
                                    arrayOf(

                                        Manifest.permission
                                            .ACCESS_FINE_LOCATION,

                                        Manifest.permission
                                            .ACCESS_COARSE_LOCATION
                                    )
                                )

                        } else {

                            // ---------------------------------
                            // START TRACKING
                            // ---------------------------------

                            isTracking =
                                true

                            locationStatus =
                                "🟢 Starting live tracking..."
                        }
                    }
                },

                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp),

                shape =
                    RoundedCornerShape(18.dp),

                colors =
                    ButtonDefaults.buttonColors(

                        containerColor =
                            if (isTracking)
                                Color(0xFFC62828)
                            else
                                Color(0xFF00695C)
                    )
            ) {

                Text(

                    text =
                        if (isTracking)
                            "⏹ Stop Live Tracking"
                        else
                            "▶ Start Live Tracking",

                    color = Color.White
                )
            }

            Spacer(
                modifier =
                    Modifier.height(15.dp)
            )

            Text(

                text =
                    if (isTracking)
                        "GPS automatically updates every few seconds."
                    else
                        "Start tracking when the bus begins its trip.",

                style =
                    MaterialTheme.typography.bodySmall,

                color = Color.White
            )

            Spacer(
                modifier =
                    Modifier.height(25.dp)
            )

            // =================================================
            // BACK
            // =================================================

            Button(

                onClick = {

                    // Stop tracking
                    isTracking =
                        false

                    busDocumentId?.let { documentId ->

                        FirebaseFirestore
                            .getInstance()
                            .collection("buses")
                            .document(documentId)
                            .update(
                                "locationTracking",
                                false
                            )
                    }

                    onBack()
                },

                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(55.dp),

                shape =
                    RoundedCornerShape(18.dp),

                colors =
                    ButtonDefaults.buttonColors(
                        containerColor =
                            Color(0xFF004D40)
                    )
            ) {

                Text(
                    text =
                        "← Back to Dashboard",

                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun DriverRouteScreen(
    onBack: () -> Unit
) {

    val stops = listOf(
        "College Main Gate",
        "Stop 1 - Main Road",
        "Stop 2 - Village Junction",
        "Stop 3 - Bus Stand",
        "Stop 4 - Market",
        "Stop 5 - Final Pickup Point"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A237E),
                        Color(0xFF3949AB),
                        Color(0xFFE8EAF6)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "🗺️ Route & Stops",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "BUS001 • Today's Route",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(25.dp))

            stops.forEachIndexed { index, stop ->

                DashboardButton(
                    icon = if (index == 0) "🚌" else "📍",
                    title = "Stop ${index + 1}",
                    subtitle = stop,
                    color = if (index == 0) {
                        Color(0xFF1A237E)
                    } else {
                        Color(0xFF3949AB)
                    },
                    onClick = { }
                )

                if (index < stops.lastIndex) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            Spacer(modifier = Modifier.height(25.dp))

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1A237E)
                )
            ) {

                Text(
                    text = "← Back to Dashboard",
                    color = Color.White
                )
            }
        }
    }
}
@Composable
fun DriverStatusScreen(
    onBack: () -> Unit
) {

    var currentStatus by remember {
        mutableStateOf("READY")
    }

    val statuses = listOf(
        "READY" to "🟢 Ready to Start",
        "STARTED" to "🚌 Left Starting Point",
        "FIRST_STUDENT_PICKED" to "👤 Picked First Student",
        "RUNNING_LATE" to "⏰ Running Late",
        "ROUTE_COMPLETED" to "🏁 Route Completed",
        "REACHED_COLLEGE" to "🏫 Reached College"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF006064),
                        Color(0xFF00838F),
                        Color(0xFFE0F7FA)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "📢 Trip Status",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Current: $currentStatus",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(25.dp))

            statuses.forEach { (statusCode, displayText) ->

                DashboardButton(
                    icon = displayText.substringBefore(" "),
                    title = displayText.substringAfter(" "),
                    subtitle = "Send status to college",
                    color = if (statusCode == currentStatus) {
                        Color(0xFF004D40)
                    } else {
                        Color(0xFF00838F)
                    },
                    onClick = {

                        currentStatus = statusCode

                        FirebaseFirestore
                            .getInstance()
                            .collection("driverStatus")
                            .document("BUS001")
                            .set(
                                mapOf(
                                    "busNumber" to "BUS001",
                                    "status" to statusCode,
                                    "updatedAt" to System.currentTimeMillis()
                                )
                            )

                        FirebaseFirestore
                            .getInstance()
                            .collection("buses")
                            .whereEqualTo(
                                "busNumber",
                                "BUS001"
                            )
                            .get()
                            .addOnSuccessListener { documents ->

                                if (!documents.isEmpty) {

                                    documents.documents[0]
                                        .reference
                                        .update(
                                            "driverStatus",
                                            statusCode
                                        )
                                }
                            }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))
            }

            Spacer(modifier = Modifier.height(15.dp))

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF006064)
                )
            ) {

                Text(
                    text = "← Back to Dashboard",
                    color = Color.White
                )
            }
        }
    }
}
@Composable
fun DriverSosScreen(
    onBack: () -> Unit
) {

    var sosMessage by remember {
        mutableStateOf("")
    }

    var sosSent by remember {
        mutableStateOf(false)
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF8E0000),
                        Color(0xFFC62828),
                        Color(0xFFFFEBEE)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "⚠️ SOS / Emergency",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Use only during an actual emergency",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(25.dp))

            OutlinedTextField(
                value = sosMessage,
                onValueChange = {
                    sosMessage = it
                },
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text("Emergency details")
                },
                placeholder = {
                    Text("Example: Bus breakdown / medical emergency")
                },
                minLines = 4
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {

                    FirebaseFirestore
                        .getInstance()
                        .collection("sosAlerts")
                        .add(
                            mapOf(
                                "busNumber" to "BUS001",
                                "message" to sosMessage,
                                "status" to "ACTIVE",
                                "createdAt" to System.currentTimeMillis()
                            )
                        )

                    sosSent = true
                    sosMessage = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF8E0000)
                )
            ) {

                Text(
                    text = "🚨 SEND SOS TO COLLEGE",
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(15.dp))

            if (sosSent) {

                DashboardButton(
                    icon = "✅",
                    title = "SOS Sent",
                    subtitle = "College has been notified through the system.",
                    color = Color(0xFF2E7D32),
                    onClick = { }
                )

                Spacer(modifier = Modifier.height(15.dp))
            }

            Button(
                onClick = {

                    val intent = Intent(
                        Intent.ACTION_DIAL,
                        Uri.parse("tel:112")
                    )

                    context.startActivity(intent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFB71C1C)
                )
            ) {

                Text(
                    text = "📞 Call Emergency Services",
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(25.dp))

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF8E0000)
                )
            ) {

                Text(
                    text = "← Back to Dashboard",
                    color = Color.White
                )
            }
        }
    }
}
@Composable
fun DriverMessagesScreen(
    onBack: () -> Unit
) {
    var studentResponse by remember { mutableStateOf("Loading...") }

    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance()
            .collection("studentStatus")
            .whereEqualTo("busNumber", "BUS001")
            .addSnapshotListener { documents, error ->

                if (error != null) {
                    studentResponse = "Unable to load student responses"
                    return@addSnapshotListener
                }

                if (documents != null && !documents.isEmpty) {

                    val responses = documents.documents.joinToString("\n\n") { document ->
                        val status = document.getString("status") ?: "No response"
                        "👤 Student: ${document.id}\n📌 Response: $status"
                    }

                    studentResponse = responses

                } else {
                    studentResponse = "No student responses yet"
                }
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0D47A1),
                        Color(0xFF1976D2),
                        Color(0xFFE3F2FD)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 70.dp,
                    bottom = 30.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "💬 Student Messages",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Today's student response",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(30.dp))

            DashboardButton(
                icon = "👤",
                title = "Student Response",
                subtitle = studentResponse,
                color = Color(0xFF3949AB),
                onClick = { }
            )

            Spacer(modifier = Modifier.height(30.dp))

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0D47A1)
                )
            ) {
                Text(
                    text = "← Back to Dashboard",
                    color = Color.White
                )
            }
        }
    }
}
@Composable
fun StudentBoardingScreen(
    onBack: () -> Unit
) {
    val db = FirebaseFirestore.getInstance()

    var students by remember {
        mutableStateOf<List<Map<String, Any>>>(emptyList())
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var message by remember {
        mutableStateOf("")
    }

    DisposableEffect(Unit) {

        val listener = db.collection("studentAssignments")
            .whereEqualTo("busNumber", "BUS001")
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    message = "Error loading students"
                    loading = false
                    return@addSnapshotListener
                }

                if (snapshot != null) {

                    students = snapshot.documents.map { document ->

                        val data = document.data?.toMutableMap()
                            ?: mutableMapOf()

                        data["documentId"] = document.id

                        data
                    }

                    loading = false
                }
            }

        onDispose {
            listener.remove()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F8FF))
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {

        // -------------------------
        // HEADER
        // -------------------------

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            TextButton(
                onClick = onBack
            ) {
                Text(
                    text = "← Back",
                    color = Color(0xFF1565C0)
                )
            }

            Spacer(
                modifier = Modifier.width(8.dp)
            )

            Column {

                Text(
                    text = "Student Boarding",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFF0D47A1)
                )

                Text(
                    text = "BUS001 • Today's Boarding",
                    color = Color.Gray
                )
            }
        }

        Spacer(
            modifier = Modifier.height(20.dp)
        )

        // -------------------------
        // SUMMARY
        // -------------------------

        val boardedCount = students.count {
            it["boardingStatus"] == "BOARDED"
        }

        val absentCount = students.count {
            it["boardingStatus"] == "ABSENT"
        }

        val waitingCount = students.count {
            it["boardingStatus"] != "BOARDED" &&
                    it["boardingStatus"] != "ABSENT"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            BoardingSummaryCard(
                title = "Total",
                value = students.size.toString(),
                modifier = Modifier.weight(1f)
            )

            BoardingSummaryCard(
                title = "Boarded",
                value = boardedCount.toString(),
                modifier = Modifier.weight(1f)
            )

            BoardingSummaryCard(
                title = "Waiting",
                value = waitingCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(
            modifier = Modifier.height(20.dp)
        )

        if (message.isNotEmpty()) {

            Text(
                text = message,
                color = Color(0xFF2E7D32),
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        // -------------------------
        // STUDENT LIST
        // -------------------------

        if (loading) {

            Text(
                text = "Loading students...",
                color = Color.Gray
            )

        } else if (students.isEmpty()) {

            Text(
                text = "No students assigned to BUS001.",
                color = Color.Gray
            )

        } else {

            students.forEach { student ->

                StudentBoardingCard(
                    student = student,

                    // -------------------------
                    // BOARDED
                    // -------------------------

                    onBoarded = {

                        val documentId =
                            student["documentId"] as? String

                        val studentId =
                            student["studentId"] as? String
                                ?: ""

                        val studentName =
                            student["studentName"] as? String
                                ?: "Unknown Student"

                        val busNumber =
                            student["busNumber"] as? String
                                ?: "BUS001"

                        val pickupStop =
                            student["pickupStop"] as? String
                                ?: "Unknown Stop"

                        val response =
                            student["response"] as? String
                                ?: "NO RESPONSE"

                        if (documentId != null) {

                            // 1. Update assignment
                            db.collection("studentAssignments")
                                .document(documentId)
                                .update(
                                    "boardingStatus",
                                    "BOARDED"
                                )
                                .addOnSuccessListener {

                                    // 2. Save boarding record
                                    val boardingData =
                                        hashMapOf(
                                            "studentId" to studentId,
                                            "studentName" to studentName,
                                            "busNumber" to busNumber,
                                            "pickupStop" to pickupStop,
                                            "response" to response,
                                            "status" to "BOARDED",
                                            "timestamp" to
                                                    com.google.firebase.firestore.FieldValue
                                                        .serverTimestamp()
                                        )

                                    db.collection("studentBoarding")
                                        .document(studentId)
                                        .set(boardingData)
                                        .addOnSuccessListener {

                                            message =
                                                "$studentName marked as BOARDED ✓"
                                        }
                                        .addOnFailureListener {

                                            message =
                                                "Boarding saved, but record failed"
                                        }
                                }
                                .addOnFailureListener {

                                    message =
                                        "Failed to mark student as BOARDED"
                                }
                        }
                    },

                    // -------------------------
                    // ABSENT
                    // -------------------------

                    onAbsent = {

                        val documentId =
                            student["documentId"] as? String

                        val studentId =
                            student["studentId"] as? String
                                ?: ""

                        val studentName =
                            student["studentName"] as? String
                                ?: "Unknown Student"

                        val busNumber =
                            student["busNumber"] as? String
                                ?: "BUS001"

                        val pickupStop =
                            student["pickupStop"] as? String
                                ?: "Unknown Stop"

                        val response =
                            student["response"] as? String
                                ?: "NO RESPONSE"

                        if (documentId != null) {

                            // 1. Update assignment
                            db.collection("studentAssignments")
                                .document(documentId)
                                .update(
                                    "boardingStatus",
                                    "ABSENT"
                                )
                                .addOnSuccessListener {

                                    // 2. Save boarding record
                                    val boardingData =
                                        hashMapOf(
                                            "studentId" to studentId,
                                            "studentName" to studentName,
                                            "busNumber" to busNumber,
                                            "pickupStop" to pickupStop,
                                            "response" to response,
                                            "status" to "ABSENT",
                                            "timestamp" to
                                                    com.google.firebase.firestore.FieldValue
                                                        .serverTimestamp()
                                        )

                                    db.collection("studentBoarding")
                                        .document(studentId)
                                        .set(boardingData)
                                        .addOnSuccessListener {

                                            message =
                                                "$studentName marked as ABSENT"
                                        }
                                        .addOnFailureListener {

                                            message =
                                                "Absence saved, but record failed"
                                        }
                                }
                                .addOnFailureListener {

                                    message =
                                        "Failed to mark student as ABSENT"
                                }
                        }
                    }
                )

                Spacer(
                    modifier = Modifier.height(14.dp)
                )
            }
        }
    }
}
@Composable
fun BoardingSummaryCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {

    Column(
        modifier = modifier
            .background(
                Color.White,
                RoundedCornerShape(16.dp)
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = Color(0xFF1565C0)
        )

        Spacer(
            modifier = Modifier.height(4.dp)
        )

        Text(
            text = title,
            color = Color.Gray
        )
    }
}
@Composable
fun StudentBoardingCard(
    student: Map<String, Any>,
    onBoarded: () -> Unit,
    onAbsent: () -> Unit
) {

    val studentName =
        student["studentName"] as? String
            ?: "Unknown Student"

    val studentId =
        student["studentId"] as? String
            ?: "Unknown ID"

    val pickupStop =
        student["pickupStop"] as? String
            ?: "Unknown Stop"

    val response =
        student["response"] as? String
            ?: "NO RESPONSE"

    val boardingStatus =
        student["boardingStatus"] as? String
            ?: "WAITING"

    val isBoarded =
        boardingStatus == "BOARDED"

    val isAbsent =
        boardingStatus == "ABSENT"

    val cardColor = when {

        isBoarded ->
            Color(0xFFE8F5E9)

        isAbsent ->
            Color(0xFFFFEBEE)

        else ->
            Color.White
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                cardColor,
                RoundedCornerShape(20.dp)
            )
            .padding(18.dp)
    ) {

        // -------------------------
        // STUDENT NAME
        // -------------------------

        Text(
            text = "👤 $studentName",
            style = MaterialTheme.typography.titleLarge,
            color = Color(0xFF0D47A1)
        )

        Spacer(
            modifier = Modifier.height(6.dp)
        )

        Text(
            text = "Student ID: $studentId",
            color = Color.DarkGray
        )

        Spacer(
            modifier = Modifier.height(4.dp)
        )

        Text(
            text = "📍 Pickup: $pickupStop",
            color = Color.DarkGray
        )

        Spacer(
            modifier = Modifier.height(12.dp)
        )

        // -------------------------
        // RESPONSE
        // -------------------------

        val responseText = when (response) {

            "COMING" ->
                "🟢 Student Response: COMING"

            "NOT_COMING" ->
                "🔴 Student Response: NOT COMING"

            else ->
                "⚪ Student Response: NO RESPONSE"
        }

        Text(
            text = responseText,
            color = Color(0xFF424242)
        )

        Spacer(
            modifier = Modifier.height(12.dp)
        )

        // -------------------------
        // BOARDING STATUS
        // -------------------------

        when {

            isBoarded -> {

                Text(
                    text = "🟢 BOARDING CONFIRMED ✓",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF2E7D32)
                )
            }

            isAbsent -> {

                Text(
                    text = "🔴 ABSENT ✕",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFC62828)
                )
            }

            else -> {

                Text(
                    text = "🟡 WAITING FOR BOARDING",
                    color = Color(0xFFF57C00)
                )

                Spacer(
                    modifier = Modifier.height(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(10.dp)
                ) {

                    Button(
                        onClick = onBoarded,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor =
                                Color(0xFF2E7D32)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {

                        Text(
                            text = "✓ BOARDED"
                        )
                    }

                    Button(
                        onClick = onAbsent,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor =
                                Color(0xFFC62828)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {

                        Text(
                            text = "✕ ABSENT"
                        )
                    }
                }
            }
        }
    }
}