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
import com.example.collegebustracker.data.DEFAULT_BUS_NUMBER
import com.example.collegebustracker.data.friendlyFirestoreError
import com.example.collegebustracker.data.isOverspeed
import com.example.collegebustracker.data.smoothSpeedKmh
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class TrackingServiceState(
    val isTracking: Boolean = false,
    val busNumber: String = DEFAULT_BUS_NUMBER,
    val busDocumentId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val speedKmh: Double? = null,
    val accuracyMeters: Float? = null,
    val lastUpdatedMs: Long? = null,
    val statusMessage: String = "Live tracking OFF"
)

class LocationTrackingService : Service() {

    private lateinit var locationClient: FusedLocationProviderClient
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private var locationCallback: LocationCallback? = null
    private var activeBusNumber: String = DEFAULT_BUS_NUMBER
    private var activeBusDocId: String? = null

    override fun onCreate() {
        super.onCreate()
        locationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingInternal(updateServer = true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val busNumber = intent.getStringExtra(EXTRA_BUS_NUMBER) ?: DEFAULT_BUS_NUMBER
                val busDocId = intent.getStringExtra(EXTRA_BUS_DOC_ID)
                activeBusNumber = busNumber
                activeBusDocId = busDocId
                startTrackingInternal()
            }
        }
        return START_STICKY
    }

    private fun startTrackingInternal() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
            _state.update {
                it.copy(
                    isTracking = false,
                    statusMessage = "Location permission required"
                )
            }
            stopSelf()
            return
        }

        val notification = buildNotification("Starting live GPS for $activeBusNumber...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        _state.update {
            it.copy(
                isTracking = true,
                busNumber = activeBusNumber,
                busDocumentId = activeBusDocId,
                statusMessage = "🟢 Background GPS active"
            )
        }

        // Set locationTracking = true on Firestore bus doc (resolve docId if needed)
        resolveBusDocAndUpdate(mapOf("locationTracking" to true))

        // Avoid duplicate callbacks if restarted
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
                val now = System.currentTimeMillis()
                val prevSpeed = _state.value.speedKmh
                val smoothedSpeed = if (location.hasSpeed()) {
                    smoothSpeedKmh(location.speed, prevSpeed)
                } else {
                    prevSpeed ?: 0.0
                }
                val roundedSpeed = String.format(Locale.US, "%.1f", smoothedSpeed).toDouble()

                _state.update {
                    it.copy(
                        isTracking = true,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        speedKmh = roundedSpeed,
                        accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                        lastUpdatedMs = now,
                        statusMessage = if (isOverspeed(roundedSpeed)) {
                            "⚠️ Speed warning: ${roundedSpeed.toInt()} km/h"
                        } else {
                            "🟢 Live GPS updated (${roundedSpeed.toInt()} km/h)"
                        }
                    )
                }

                updateNotification(
                    if (isOverspeed(roundedSpeed)) {
                        "BUS $activeBusNumber • Overspeed ${roundedSpeed.toInt()} km/h!"
                    } else {
                        "Sharing live GPS for $activeBusNumber • ${roundedSpeed.toInt()} km/h"
                    }
                )

                resolveBusDocAndUpdate(
                    mapOf(
                        "latitude" to location.latitude,
                        "longitude" to location.longitude,
                        "speedKmh" to roundedSpeed,
                        "locationUpdatedAt" to now,
                        "locationTracking" to true
                    )
                )
            }
        }
        locationCallback = callback

        @Suppress("MissingPermission")
        locationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { err ->
                _state.update {
                    it.copy(statusMessage = "GPS error: ${err.message ?: "unavailable"}")
                }
            }
    }

    private fun resolveBusDocAndUpdate(updates: Map<String, Any>) {
        val docId = activeBusDocId
        if (!docId.isNullOrBlank()) {
            db.collection(Collections.BUSES)
                .document(docId)
                .update(updates)
                .addOnFailureListener { err ->
                    _state.update {
                        it.copy(statusMessage = friendlyFirestoreError(err, "GPS sync failed"))
                    }
                }
        } else {
            db.collection(Collections.BUSES)
                .whereEqualTo("busNumber", activeBusNumber)
                .limit(1)
                .get()
                .addOnSuccessListener { snap ->
                    if (!snap.isEmpty) {
                        activeBusDocId = snap.documents[0].id
                        _state.update { it.copy(busDocumentId = activeBusDocId) }
                        snap.documents[0].reference
                            .update(updates)
                            .addOnFailureListener { err ->
                                _state.update {
                                    it.copy(statusMessage = friendlyFirestoreError(err, "GPS sync failed"))
                                }
                            }
                    }
                }
                .addOnFailureListener { err ->
                    _state.update {
                        it.copy(statusMessage = friendlyFirestoreError(err, "Bus lookup failed"))
                    }
                }
        }
    }

    private fun stopTrackingInternal(updateServer: Boolean) {
        locationCallback?.let {
            @Suppress("MissingPermission")
            locationClient.removeLocationUpdates(it)
        }
        locationCallback = null

        _state.update {
            it.copy(
                isTracking = false,
                statusMessage = "Live tracking stopped"
            )
        }

        if (updateServer) {
            resolveBusDocAndUpdate(mapOf("locationTracking" to false))
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        if (_state.value.isTracking) {
            stopTrackingInternal(updateServer = false)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live Bus Tracking",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows when the driver is actively sharing bus GPS location"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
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
            .setContentTitle("CollegeBusTracker • $activeBusNumber")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", pendingStop)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL_ID = "bus_tracking_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START = "com.example.collegebustracker.action.START_TRACKING"
        private const val ACTION_STOP = "com.example.collegebustracker.action.STOP_TRACKING"
        private const val EXTRA_BUS_NUMBER = "extra_bus_number"
        private const val EXTRA_BUS_DOC_ID = "extra_bus_doc_id"

        private val _state = MutableStateFlow(TrackingServiceState())
        val state: StateFlow<TrackingServiceState> = _state.asStateFlow()

        fun start(context: Context, busNumber: String, busDocumentId: String?) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_BUS_NUMBER, busNumber)
                putExtra(EXTRA_BUS_DOC_ID, busDocumentId)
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
