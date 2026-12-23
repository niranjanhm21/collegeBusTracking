package com.example.collegebustracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.collegebustracker.admin.AdminHomeScreen
import com.example.collegebustracker.auth.LoginScreen
import com.example.collegebustracker.auth.loadUserSession
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.driver.DriverHomeScreen
import com.example.collegebustracker.location.LocationTrackingService
import com.example.collegebustracker.security.AppCheckInitializer
import com.example.collegebustracker.student.StudentHomeScreen
import com.example.collegebustracker.ui.theme.CollegeBusTrackerTheme
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCheckInitializer.initialize(applicationContext)
        enableEdgeToEdge()
        setContent {
            CollegeBusTrackerTheme {
                CollegeBusTrackerApp()
            }
        }
    }
}

@Composable
fun CollegeBusTrackerApp() {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    var session by remember { mutableStateOf<UserSession?>(null) }
    var checkingSession by remember { mutableStateOf(auth.currentUser != null) }

    LaunchedEffect(Unit) {
        val currentUser = auth.currentUser
        if (currentUser != null) {
            loadUserSession(
                uid = currentUser.uid,
                fallbackEmail = currentUser.email ?: "",
                onSuccess = { loaded ->
                    session = loaded
                    checkingSession = false
                },
                onError = {
                    auth.signOut()
                    session = null
                    checkingSession = false
                }
            )
        } else {
            checkingSession = false
        }
    }

    val handleLogout: () -> Unit = {
        if (LocationTrackingService.state.value.isTracking) {
            LocationTrackingService.stop(context)
        }
        auth.signOut()
        session = null
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when {
            checkingSession -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Verifying session...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            session == null -> LoginScreen(onSignedIn = { session = it })
            session!!.role == "STUDENT" -> StudentHomeScreen(session = session!!, onLogout = handleLogout)
            session!!.role == "DRIVER" -> DriverHomeScreen(session = session!!, onLogout = handleLogout)
            session!!.role == "ADMIN" -> AdminHomeScreen(session = session!!, onLogout = handleLogout)
            else -> LoginScreen(onSignedIn = { session = it })
        }
    }
}
