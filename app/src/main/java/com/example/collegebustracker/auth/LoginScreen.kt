package com.example.collegebustracker.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.ui.components.AppColors
import com.example.collegebustracker.ui.components.FeedbackBanner
import com.example.collegebustracker.ui.components.StatusPill
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.util.Locale

fun loadUserSession(
    uid: String,
    fallbackEmail: String,
    onSuccess: (UserSession) -> Unit,
    onError: (String) -> Unit
) {
    val db = FirebaseFirestore.getInstance()
    val userRef = db.collection(Collections.USERS).document(uid)

    fun parseSnapshot(doc: DocumentSnapshot) {
        if (!doc.exists()) {
            onError("Your account profile is not configured. Contact your transport administrator.")
            return
        }
        val role = doc.getString("role")?.trim()?.uppercase(Locale.US)
        if (role !in listOf("STUDENT", "DRIVER", "ADMIN")) {
            onError("Account role is invalid or missing. Contact your transport administrator.")
            return
        }
        val rawBus = doc.getString("busNumber")?.trim()?.uppercase(Locale.US).orEmpty()
        val rawStudentId = doc.getString("studentId")?.trim()?.uppercase(Locale.US).orEmpty()
        if ((role == "STUDENT" || role == "DRIVER") && rawBus.isEmpty()) {
            onError("No bus assignment found on your profile. Contact your transport administrator.")
            return
        }
        onSuccess(
            UserSession(
                uid = uid,
                email = doc.getString("email") ?: fallbackEmail,
                role = role!!,
                fullName = doc.getString("fullName")
                    ?: doc.getString("name")
                    ?: fallbackEmail.substringBefore("@").replaceFirstChar { it.uppercase() },
                studentId = rawStudentId,
                busNumber = rawBus,
                pickupStop = doc.getString("pickupStop")?.trim().orEmpty(),
                hasBusNumberInProfile = rawBus.isNotEmpty(),
                hasStudentIdInProfile = rawStudentId.isNotEmpty()
            )
        )
    }

    // Fetch fresh profile from server first; fall back to local cache only if offline.
    userRef.get(Source.SERVER)
        .addOnSuccessListener { doc -> parseSnapshot(doc) }
        .addOnFailureListener {
            userRef.get(Source.CACHE)
                .addOnSuccessListener { cachedDoc -> parseSnapshot(cachedDoc) }
                .addOnFailureListener {
                    onError("Unable to verify your account. Check your internet connection.")
                }
        }
}

@Composable
fun LoginScreen(
    onSignedIn: (UserSession) -> Unit
) {
    val auth = remember { FirebaseAuth.getInstance() }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CB",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "CollegeBusTracker",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Secure campus transit management",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(
                text = "VERSION 2.0",
                backgroundColor = AppColors.LightBlue,
                contentColor = AppColors.Navy
            )

            Spacer(modifier = Modifier.height(28.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(
                            text = "Sign in",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Use your assigned college transport account",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            if (message.isNotEmpty()) message = ""
                        },
                        label = { Text("Email address") },
                        singleLine = true,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            if (message.isNotEmpty()) message = ""
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !isLoading,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(
                                    text = if (passwordVisible) "Hide" else "Show",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Button(
                        onClick = {
                            if (email.isBlank() || password.isBlank()) {
                                message = "Enter both email and password."
                                return@Button
                            }
                            isLoading = true
                            message = ""
                            auth.signInWithEmailAndPassword(email.trim(), password)
                                .addOnSuccessListener { result ->
                                    val uid = result.user?.uid
                                    if (uid == null) {
                                        isLoading = false
                                        message = "Authentication failed. Please retry."
                                        return@addOnSuccessListener
                                    }
                                    loadUserSession(
                                        uid = uid,
                                        fallbackEmail = result.user?.email ?: email.trim(),
                                        onSuccess = { session ->
                                            isLoading = false
                                            onSignedIn(session)
                                        },
                                        onError = { err ->
                                            auth.signOut()
                                            isLoading = false
                                            message = err
                                        }
                                    )
                                }
                                .addOnFailureListener {
                                    isLoading = false
                                    message = "Sign-in failed. Verify your email, password, and network connection."
                                }
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Text("Signing in...")
                            }
                        } else {
                            Text("Sign in")
                        }
                    }

                    FeedbackBanner(message = message, isError = true)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Role-based access for Students, Drivers, and Transport Administrators.\nLocation and ETA estimates depend on live device connectivity.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
