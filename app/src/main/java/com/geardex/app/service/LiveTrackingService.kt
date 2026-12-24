package com.geardex.app.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.geardex.app.MainActivity
import com.geardex.app.R
import com.geardex.app.data.remote.routes.RoutesRepository
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Optional foreground location service (Phase 3 group live rides).
 * Only runs when the user explicitly toggles "Share live position".
 */
@AndroidEntryPoint
class LiveTrackingService : Service() {

    @Inject
    lateinit var routesRepository: RoutesRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private var sessionCode: String? = null
    private var lastPingMs = 0L

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            val code = sessionCode ?: return
            val now = System.currentTimeMillis()
            if (now - lastPingMs < 4000L) return
            lastPingMs = now

            scope.launch {
                routesRepository.pingLivePosition(
                    sessionCode = code,
                    lat = loc.latitude,
                    lng = loc.longitude,
                    heading = if (loc.hasBearing()) loc.bearing.toInt() else null,
                    speedKmh = if (loc.hasSpeed()) (loc.speed * 3.6) else null,
                    accuracyM = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        ensureChannel()
    }

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                sessionCode = intent.getStringExtra(EXTRA_SESSION_CODE)
                startForeground(NOTIFICATION_ID, buildNotification())
                val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
                    .setMinUpdateIntervalMillis(4000L)
                    .build()
                runCatching {
                    fusedClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_nav_routes)
        .setContentTitle(getString(R.string.routes_live_notif_title))
        .setContentText(getString(R.string.routes_live_notif_body))
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.routes_live_notif_title),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    override fun onDestroy() {
        runCatching { fusedClient.removeLocationUpdates(callback) }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.geardex.app.action.START_LIVE_TRACKING"
        const val ACTION_STOP = "com.geardex.app.action.STOP_LIVE_TRACKING"
        const val EXTRA_SESSION_CODE = "session_code"
        private const val CHANNEL_ID = "geardex_live_tracking"
        private const val NOTIFICATION_ID = 4201
    }
}
