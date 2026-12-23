package com.example.collegebustracker.attendance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.collegebustracker.domain.QrScanUiState
import com.example.collegebustracker.ui.components.AppColors
import com.example.collegebustracker.ui.components.InfoCard
import com.example.collegebustracker.ui.components.StatusPill
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * Real CameraX + ML Kit QR Boarding Scanner.
 * Submits scanned tokens directly to trusted Firebase Cloud Functions backend.
 * Manual entry is available ONLY as a recovery path and NEVER bypasses backend verification.
 */
@Composable
fun QrScannerScreen(
    busNumber: String,
    activeTripId: String?,
    onBack: () -> Unit,
    onVerified: (studentName: String, studentId: String) -> Unit
) {
    val context = LocalContext.current
    val repository = remember { QrAttendanceRepository() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var scanState by remember { mutableStateOf(if (hasCameraPermission) QrScanUiState.SCANNING else QrScanUiState.READY) }
    var statusText by remember { mutableStateOf("Align the student's QR pass inside the frame.") }
    var manualToken by remember { mutableStateOf("") }
    var showManualFallback by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        scanState = if (granted) QrScanUiState.SCANNING else QrScanUiState.READY
        if (!granted) {
            statusText = "Camera permission denied. Enable it in Settings or use backend-verified manual entry."
        }
    }

    fun submitToken(token: String) {
        if (scanState == QrScanUiState.VALIDATING) return
        scanState = QrScanUiState.VALIDATING
        statusText = "Validating pass with secure backend..."
        repository.redeemBoardingPass(
            rawToken = token,
            onSuccess = { res ->
                scanState = QrScanUiState.ACCEPTED
                statusText = "${res.studentName} (${res.studentId}) verified and marked BOARDED."
                onVerified(res.studentName, res.studentId)
            },
            onError = { message, isExpired ->
                scanState = if (isExpired) QrScanUiState.EXPIRED else QrScanUiState.REJECTED
                statusText = message
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "QR Boarding Scanner",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (activeTripId != null) "$busNumber • Active Trip" else "$busNumber • Start a trip first",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val (label, bg, fg) = when (scanState) {
                QrScanUiState.READY -> Triple("READY", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                QrScanUiState.SCANNING -> Triple("SCANNING", AppColors.LightBlue, AppColors.Navy)
                QrScanUiState.VALIDATING -> Triple("VALIDATING", AppColors.AmberLight, AppColors.Amber)
                QrScanUiState.ACCEPTED -> Triple("ACCEPTED", AppColors.GreenLight, AppColors.Green)
                QrScanUiState.REJECTED -> Triple("REJECTED", AppColors.RedLight, AppColors.Red)
                QrScanUiState.EXPIRED -> Triple("EXPIRED", AppColors.RedLight, AppColors.Red)
            }
            StatusPill(text = label, backgroundColor = bg, contentColor = fg)
        }

        if (activeTripId == null) {
            InfoCard(containerColor = AppColors.AmberLight) {
                Text(
                    text = "No active trip found. Start a trip before redeeming QR boarding passes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Amber
                )
            }
        }

        if (hasCameraPermission && scanState == QrScanUiState.SCANNING) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                CameraPreviewBarcodeAnalyzer(
                    onQrDetected = { raw -> submitToken(raw) }
                )
                Box(
                    modifier = Modifier
                        .size(180.dp)
                        .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                )
            }
        } else if (!hasCameraPermission) {
            InfoCard {
                Text(
                    text = "Camera Access Required",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "CameraX + ML Kit scans temporary QR passes securely without saving photos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Camera")
                }
            }
        } else {
            InfoCard(
                containerColor = when (scanState) {
                    QrScanUiState.ACCEPTED -> AppColors.GreenLight
                    QrScanUiState.REJECTED, QrScanUiState.EXPIRED -> AppColors.RedLight
                    else -> MaterialTheme.colorScheme.surface
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (scanState == QrScanUiState.VALIDATING) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        color = when (scanState) {
                            QrScanUiState.ACCEPTED -> AppColors.Green
                            QrScanUiState.REJECTED, QrScanUiState.EXPIRED -> AppColors.Red
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (scanState != QrScanUiState.VALIDATING && hasCameraPermission) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = {
                            scanState = QrScanUiState.SCANNING
                            statusText = "Align the student's QR pass inside the frame."
                        }) {
                            Text("Scan Next Student")
                        }
                    }
                }
            }
        }

        if (scanState == QrScanUiState.SCANNING) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OutlinedButton(
            onClick = { showManualFallback = !showManualFallback },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (showManualFallback) "Hide Manual Token Recovery" else "Manual Token Recovery (Backend-Verified)")
        }

        if (showManualFallback) {
            InfoCard {
                Text(
                    text = "Only temporary backend-issued tokens (CBT2.…) are accepted. Manual entry never bypasses validation.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualToken,
                    onValueChange = { manualToken = it },
                    label = { Text("Paste Temporary Token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        submitToken(manualToken)
                        manualToken = ""
                    },
                    enabled = manualToken.isNotBlank() && scanState != QrScanUiState.VALIDATING,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Validate Token on Backend")
                }
            }
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Back to Boarding")
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraPreviewBarcodeAnalyzer(
    onQrDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    var dispatched by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
            barcodeScanner.close()
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage != null && !dispatched) {
                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        barcodeScanner.process(image)
                            .addOnSuccessListener { barcodes ->
                                val raw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                if (raw != null && !dispatched) {
                                    dispatched = true
                                    onQrDetected(raw)
                                }
                            }
                            .addOnCompleteListener { imageProxy.close() }
                    } else {
                        imageProxy.close()
                    }
                }
                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                } catch (_: Exception) {
                    // Safely ignore camera bind failures on emulators without camera hardware
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .background(Color.Black)
    )
}
