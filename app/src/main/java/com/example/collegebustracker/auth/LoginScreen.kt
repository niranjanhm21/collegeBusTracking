package com.example.collegebustracker.auth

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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.DEFAULT_BUS_NUMBER
import com.example.collegebustracker.data.UserSession
import com.example.collegebustracker.ui.components.AppColors
import com.google.firebase.auth.FirebaseAuth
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
    userRef.get(Source.SERVER)
        .addOnFailureListener {
            // Fall back to cache only if offline/server unreachable
            userRef.get(Source.CACHE)
                .addOnSuccessListener { cachedDoc ->
                    if (!cachedDoc.exists()) {
                        onError("User profile not found in database.")
                        return@addOnSuccessListener
                    }
                    val role = cachedDoc.getString("role")?.trim()?.uppercase(Locale.getDefault())
                    if (role !in listOf("STUDENT", "DRIVER", "ADMIN")) {
                        onError("Invalid or missing user role: ${role ?: "none"}.")
                        return@addOnSuccessListener
                    }
                    val rawBus = cachedDoc.getString("busNumber")?.trim().orEmpty()
                    val rawStu = cachedDoc.getString("studentId")?.trim().orEmpty()
                    onSuccess(
                        UserSession(
                            uid = uid,
                            email = cachedDoc.getString("email") ?: fallbackEmail,
                            role = role!!,
                            fullName = cachedDoc.getString("fullName")
                                ?: cachedDoc.getString("name")
                                ?: fallbackEmail.substringBefore("@").replaceFirstChar { it.uppercase() },
                            studentId = rawStu.ifEmpty { uid.take(6).uppercase(Locale.getDefault()) },
                            busNumber = rawBus.ifEmpty { DEFAULT_BUS_NUMBER },
                            pickupStop = cachedDoc.getString("pickupStop") ?: "Assigned Pickup Stop",
                            hasBusNumberInProfile = rawBus.isNotEmpty(),
                            hasStudentIdInProfile = rawStu.isNotEmpty()
                        )
                    )
                }
                .addOnFailureListener { error ->
                    onError("Failed to load profile: ${error.message ?: "Unknown error"}")
                }
        }
        .addOnSuccessListener { doc ->
            if (!doc.exists()) {
                onError("User profile not found in database.")
                return@addOnSuccessListener
            }

            val role = doc.getString("role")?.trim()?.uppercase(Locale.getDefault())
            if (role !in listOf("STUDENT", "DRIVER", "ADMIN")) {
                onError("Invalid or missing user role: ${role ?: "none"}.")
                return@addOnSuccessListener
            }

            val rawBusNumber = doc.getString("busNumber")?.trim().orEmpty()
            val rawStudentId = doc.getString("studentId")?.trim().orEmpty()

            val session = UserSession(
                uid = uid,
                email = doc.getString("email") ?: fallbackEmail,
                role = role!!,
                fullName = doc.getString("fullName")
                    ?: doc.getString("name")
                    ?: fallbackEmail.substringBefore("@").replaceFirstChar { it.uppercase() },
                studentId = rawStudentId.ifEmpty { uid.take(6).uppercase(Locale.getDefault()) },
                busNumber = rawBusNumber.ifEmpty { DEFAULT_BUS_NUMBER },
                pickupStop = doc.getString("pickupStop") ?: "Assigned Pickup Stop",
                hasBusNumberInProfile = rawBusNumber.isNotEmpty(),
                hasStudentIdInProfile = rawStudentId.isNotEmpty()
            )
            onSuccess(session)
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        AppColors.Navy,
                        AppColors.Blue,
                        Color(0xFF64B5F6)
                    )
                )
            )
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
            Text(
                text = "🚌",
                style = MaterialTheme.typography.displayLarge
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "COLLEGE BUS",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Text(
                text = "TRACKER",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFFD54F)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Safer Rides • Brighter Tomorrows",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f)
            )

            Spacer(modifier = Modifier.height(28.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = Color.White,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Welcome Back! 👋",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Navy
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Sign in to continue your journey",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            if (message.isNotEmpty()) message = ""
                        },
                        label = { Text("Email") },
                        placeholder = { Text("Enter your email") },
                        singleLine = true,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            if (message.isNotEmpty()) message = ""
                        },
                        label = { Text("Password") },
                        placeholder = { Text("Enter your password") },
                        singleLine = true,
                        enabled = !isLoading,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(
                                    text = if (passwordVisible) "HIDE" else "SHOW",
                                    color = Color(0xFF1565C0),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Button(
                        onClick = {
                            if (email.isBlank() || password.isBlank()) {
                                message = "Please enter both email and password."
                                return@Button
                            }
                            isLoading = true
                            message = ""
                            auth.signInWithEmailAndPassword(email.trim(), password)
                                .addOnSuccessListener { result ->
                                    val uid = result.user?.uid
                                    if (uid == null) {
                                        isLoading = false
                                        message = "User ID not found."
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
                                .addOnFailureListener { error ->
                                    isLoading = false
                                    message = "Login failed: ${error.message ?: "Check credentials"}"
                                }
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Navy)
                    ) {
                        if (isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Text(text = "Signing in...", color = Color.White)
                            }
                        } else {
                            Text(
                                text = "LOGIN  →",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    }

                    if (message.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Red
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "🎓 College Transportation System",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Students • Drivers • College Admin",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}
