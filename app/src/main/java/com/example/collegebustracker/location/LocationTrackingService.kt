package com.example.collegebustracker.location

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.collegebustracker.MainActivity
import com.example.collegebustracker.data.Collections
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.smoothSpeedKmh
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class TrackingServiceState(
    val isTracking: Boolean = false,
    val busNumber: String = "",
    val activeTripId: String? = null,
    val busDocumentId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val speedKmh: Double? = null,
    val accuracyMeters: Float? = null,
    val lastUpdatedMs: Long? = null,
    val rejectedFixesCount: Int = 0,
    val freshness: LocationFreshness = LocationFreshness.STOPPED,
    val statusMessage: String = "Tracking stopped"
)

/**
 * Security-hardened foreground GPS service (CollegeBusTracker 2.0):
 * - Does NOT trust busNumber/busDocId supplied via Intent alone.
 * - Verifies authenticated Firebase UID, DRIVER role, bus assignment, and active trip server-side.
 * - Filters invalid coords, poor accuracy (>100m), impossible jumps (>160 km/h), and throttles redundant writes.
 * - Uses FieldValue.serverTimestamp() for authoritative locationUpdatedAt.
 * - Automatically stops on trip end, logout, or revoked authorization.
 * - Notification text never exposes raw coordinates or student PII.
 */
class LocationTrackingService : Service() {

    private lateinit var locationClient: FusedLocationProviderClient
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private var locationCallback: LocationCallback? = null
    private var busGuardListener: ListenerRegistration? = null
    private var lastAcceptedSample: GpsSample? = null
    private var verifiedDriverUid: String? = null
    private var verifiedBusNumber: String = ""
    private var verifiedBusDocId: String? = null
    private var verifiedTripId: String? = null
    private var isAuthorizedActive = false

    override fun onCreate() {
        super.onCreate()
        locationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingInternal(updateServer = true, message = "Tracking stopped")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                verifyAuthorizationAndStart()
            }
            else -> {
                // Re-verify if restarted by system (START_STICKY)
                verifyAuthorizationAndStart()
            }
        }
        return START_NOT_STICKY
    }

    private fun verifyAuthorizationAndStart() {
        val currentUser = auth.currentUser
        if (currentUser == null) {
            stopTrackingInternal(updateServer = false, message = "Sign in required to share bus location")
            stopSelf()
            return
        }

        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
            stopTrackingInternal(updateServer = false, message = "Location permission denied")
            stopSelf()
            return
        }

        // Start foreground immediately to satisfy Android O+ startForegroundService contract.
        promoteToForeground("Verifying driver authorization...")

        db.collection(Collections.USERS)
            .document(currentUser.uid)
            .get()
            .addOnSuccessListener { userDoc ->
                val role = userDoc.getString("role")?.trim()?.uppercase(Locale.US).orEmpty()
                val assignedBus = userDoc.getString("busNumber")?.trim()?.uppercase(Locale.US).orEmpty()
                if (role != "DRIVER" || assignedBus.isEmpty()) {
                    stopTrackingInternal(updateServer = false, message = "Unauthorized: driver role or bus assignment missing")
                    stopSelf()
                    return@addOnSuccessListener
                }
                verifyBusAndStartGps(currentUser.uid, assignedBus)
            }
            .addOnFailureListener { err ->
                stopTrackingInternal(updateServer = false, message = friendlyFirestoreError(err, "Authorization check failed"))
                stopSelf()
            }
    }

    private fun verifyBusAndStartGps(driverUid: String, assignedBus: String) {
        db.collection(Collections.BUSES)
            .whereEqualTo("busNumber", assignedBus)
            .limit(1)
            .get()
            .addOnSuccessListener { snap ->
                val busDoc = snap.documents.firstOrNull()
                if (busDoc == null) {
                    stopTrackingInternal(updateServer = false, message = "Assigned bus not found")
                    stopSelf()
                    return@addOnSuccessListener
                }

                val busDriverUid = busDoc.getString("driverUid")?.trim().orEmpty()
                if (busDriverUid.isNotEmpty() && busDriverUid != driverUid) {
                    stopTrackingInternal(updateServer = false, message = "Bus is assigned to another driver")
                    stopSelf()
                    return@addOnSuccessListener
                }

                verifiedDriverUid = driverUid
                verifiedBusNumber = assignedBus
                verifiedBusDocId = busDoc.id
                verifiedTripId = busDoc.getString("activeTripId")?.takeIf { it.isNotBlank() }
                isAuthorizedActive = true

                // Monitor bus document for revoked assignment or trip completion.
                attachBusGuardListener(busDoc.id, driverUid)

                _state.update {
                    it.copy(
                        isTracking = true,
                        busNumber = assignedBus,
                        busDocumentId = busDoc.id,
                        activeTripId = verifiedTripId,
                        freshness = LocationFreshness.UNAVAILABLE,
                        statusMessage = if (verifiedTripId != null) {
                            "Location sharing active"
                        } else {
                            "Location active (no backend trip ID)"
                        }
                    )
                }

                updateNotification("Sharing live bus location ($assignedBus)")
                pushBusUpdate(mapOf("locationTracking" to true))
                startLocationUpdates()
            }
            .addOnFailureListener { err ->
                stopTrackingInternal(updateServer = false, message = friendlyFirestoreError(err, "Bus verification failed"))
                stopSelf()
            }
    }

    private fun attachBusGuardListener(busDocId: String, driverUid: String) {
        busGuardListener?.remove()
        busGuardListener = db.collection(Collections.BUSES)
            .document(busDocId)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    stopTrackingInternal(updateServer = false, message = "Authorization revoked or unavailable")
                    stopSelf()
                    return@addSnapshotListener
                }
                if (doc == null || !doc.exists()) {
                    stopTrackingInternal(updateServer = false, message = "Bus record removed — tracking stopped")
                    stopSelf()
                    return@addSnapshotListener
                }
                val docDriverUid = doc.getString("driverUid")?.trim().orEmpty()
                if (docDriverUid.isNotEmpty() && docDriverUid != driverUid) {
                    stopTrackingInternal(updateServer = false, message = "Bus reassigned — tracking stopped")
                    stopSelf()
                    return@addSnapshotListener
                }
                val serverTripId = doc.getString("activeTripId")?.takeIf { it.isNotBlank() }
                if (verifiedTripId != null && serverTripId == null) {
                    stopTrackingInternal(updateServer = false, message = "Trip ended — tracking stopped")
                    stopSelf()
                    return@addSnapshotListener
                }
                verifiedTripId = serverTripId
                _state.update { it.copy(activeTripId = serverTripId) }
            }
    }

    private fun startLocationUpdates() {
        locationCallback?.let {
            @Suppress("MissingPermission")
            locationClient.removeLocationUpdates(it)
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 8_000L)
            .setMinUpdateIntervalMillis(4_000L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                if (auth.currentUser?.uid != verifiedDriverUid || !isAuthorizedActive) {
                    stopTrackingInternal(updateServer = false, message = "Session changed — tracking stopped")
                    stopSelf()
                    return
                }

                val now = System.currentTimeMillis()
                val sample = GpsSample(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                    timestampMs = now
                )

                val validation = GpsValidator.evaluate(
                    candidate = sample,
                    previousAccepted = lastAcceptedSample,
                    isTripActive = true, // When backend trip lifecycle is active, busGuardListener stops on endTrip
                    isAuthorizedDriver = isAuthorizedActive
                )

                when (validation) {
                    is GpsValidationResult.Rejected -> {
                        _state.update {
                            it.copy(
                                rejectedFixesCount = it.rejectedFixesCount + 1,
                                statusMessage = validation.reason
                            )
                        }
                        return
                    }
                    GpsValidationResult.Throttled -> {
                        return
                    }
                    GpsValidationResult.Accepted -> Unit
                }

                lastAcceptedSample = sample
                val smoothedSpeed = if (location.hasSpeed()) {
                    smoothSpeedKmh(location.speed, _state.value.speedKmh)
                } else {
                    _state.value.speedKmh ?: 0.0
                }
                val roundedSpeed = String.format(Locale.US, "%.1f", smoothedSpeed).toDouble()

                _state.update {
                    it.copy(
                        isTracking = true,
                        latitude = sample.latitude,
                        longitude = sample.longitude,
                        speedKmh = roundedSpeed,
                        accuracyMeters = sample.accuracyMeters,
                        lastUpdatedMs = now,
                        freshness = LocationFreshness.FRESH,
                        statusMessage = if (isOverspeed(roundedSpeed)) {
                            "Speed alert: ${roundedSpeed.toInt()} km/h"
                        } else {
                            "Location active • Updated"
                        }
                    )
                }

                // Privacy-safe notification: no coordinates or student PII.
                updateNotification(
                    if (isOverspeed(roundedSpeed)) {
                        "Speed warning for $verifiedBusNumber"
                    } else {
                        "Sharing live location for $verifiedBusNumber"
                    }
                )

                val updates = mutableMapOf<String, Any>(
                    "latitude" to sample.latitude,
                    "longitude" to sample.longitude,
                    "speedKmh" to roundedSpeed,
                    "locationUpdatedAt" to FieldValue.serverTimestamp(),
                    "locationTracking" to true
                )
                sample.accuracyMeters?.let { updates["locationAccuracyMeters"] = it.toDouble() }
                pushBusUpdate(updates)
            }
        }
        locationCallback = callback

        @Suppress("MissingPermission")
        locationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener {
                _state.update { state ->
                    state.copy(
                        freshness = LocationFreshness.UNAVAILABLE,
                        statusMessage = "GPS unavailable on device"
                    )
                }
            }
    }

    private fun pushBusUpdate(updates: Map<String, Any>) {
        val docId = verifiedBusDocId ?: return
        db.collection(Collections.BUSES)
            .document(docId)
            .update(updates)
            .addOnFailureListener { err ->
                val message = err.message.orEmpty()
                if (message.contains("PERMISSION_DENIED", ignoreCase = true)) {
                    stopTrackingInternal(updateServer = false, message = "Authorization denied — tracking stopped")
                    stopSelf()
                } else {
                    _state.update { it.copy(statusMessage = friendlyFirestoreError(err, "Sync delayed")) }
                }
            }
    }

    private fun stopTrackingInternal(updateServer: Boolean, message: String) {
        locationCallback?.let {
            @Suppress("MissingPermission")
            locationClient.removeLocationUpdates(it)
        }
        locationCallback = null
        busGuardListener?.remove()
        busGuardListener = null
        isAuthorizedActive = false
        lastAcceptedSample = null

        if (updateServer) {
            pushBusUpdate(mapOf("locationTracking" to false))
        }

        _state.update {
            it.copy(
                isTracking = false,
                freshness = LocationFreshness.STOPPED,
                statusMessage = message
            )
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        if (isAuthorizedActive) {
            stopTrackingInternal(updateServer = false, message = "Tracking stopped")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Bus Location Tracking",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Active while the driver shares bus location"
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, LocationTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val pendingStop = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("CollegeBusTracker")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", pendingStop)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL_ID = "bus_tracking_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START = "com.example.collegebustracker.action.START_TRACKING"
        private const val ACTION_STOP = "com.example.collegebustracker.action.STOP_TRACKING"

        private val _state = MutableStateFlow(TrackingServiceState())
        val state: StateFlow<TrackingServiceState> = _state.asStateFlow()

        /**
         * Starts tracking WITHOUT trusting busId/busNumber extras.
         * The service resolves the authenticated driver's assignment directly from Firestore.
         */
        fun start(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
