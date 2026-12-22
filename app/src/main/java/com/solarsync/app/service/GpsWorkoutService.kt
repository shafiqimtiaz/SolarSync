package com.solarsync.app.service

import android.Manifest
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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.solarsync.app.MainActivity
import com.solarsync.app.R
import com.solarsync.app.ble.Ls05NotificationType
import com.solarsync.app.data.entity.TrackPointEntity
import com.solarsync.app.domain.KmSplitter
import com.solarsync.app.domain.NEAR_READING_MS
import com.solarsync.app.domain.Split
import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.kmAlertText
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.repository.TrackRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Records a phone-assisted outdoor workout: GPS from this phone, heart rate from the watch (stored by the
 * repository in the same time window). Only one recording runs at a time.
 */
@AndroidEntryPoint
class GpsWorkoutService : Service() {

    @Inject lateinit var repository: SensorRepository
    @Inject lateinit var tracks: TrackRepository
    @Inject lateinit var settings: SettingsRepository

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Workout job failed", e) }
    )

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            val id = workoutId ?: return
            // After a GPS gap several kilometres can finish at once; one buzz for the newest is enough.
            splitter.add(TrackPoint(location.time, location.latitude, location.longitude)).lastOrNull()?.let(::buzz)
            scope.launch {
                runCatching {
                    tracks.add(
                        TrackPointEntity(
                            workoutId = id,
                            timestamp = location.time,
                            lat = location.latitude,
                            lon = location.longitude,
                            altitude = if (location.hasAltitude()) location.altitude else null,
                            accuracy = if (location.hasAccuracy()) location.accuracy else null
                        )
                    )
                }.onFailure { Log.w(TAG, "Cannot store a track point", it) }
            }
        }
    }

    @Volatile private var workoutId: Long? = null

    /** Used on the main thread only. */
    private var splitter = KmSplitter()

    private fun buzz(split: Split) {
        if (!settings.kmAlert.value) return
        scope.launch {
            val now = System.currentTimeMillis()
            val bpm = repository.heartRatesBetween(now - NEAR_READING_MS, now).lastOrNull()?.bpm
            repository.sendAlert(Ls05NotificationType.GENERIC, kmAlertText(split, bpm))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startInForeground()) return START_NOT_STICKY
        when (intent?.action) {
            ACTION_STOP -> stopWorkout()
            ACTION_START -> beginWorkout()
            else -> {
                // Started again by the system with no command: never keep a half-recorded workout.
                stopWorkout()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopLocationUpdates()
        scope.cancel()
        super.onDestroy()
    }

    private fun beginWorkout() {
        if (workoutId != null) return
        if (!hasPreciseLocation(this)) {
            Log.w(TAG, "No location permission; stopping")
            stopSelf()
            return
        }
        splitter = KmSplitter()
        scope.launch {
            val id = runCatching { repository.startOutdoorWorkout() }.getOrNull()
            if (id == null) {
                Log.w(TAG, "Cannot create the workout row")
                stopSelf()
                return@launch
            }
            workoutId = id
            requestLocationUpdates()
        }
    }

    private fun requestLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(MIN_DISTANCE_M)
            .setWaitForAccurateLocation(false)
            .build()
        try {
            LocationServices.getFusedLocationProviderClient(this)
                .requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission was removed", e)
            stopWorkout()
        }
    }

    private fun stopLocationUpdates() {
        try {
            LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(callback)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot stop location updates", e)
        }
    }

    private fun stopWorkout() {
        stopLocationUpdates()
        val id = workoutId
        workoutId = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (id == null) {
            stopSelf()
            return
        }
        scope.launch {
            runCatching { repository.finishWorkout(id) }
                .onFailure { Log.w(TAG, "Cannot close the workout", it) }
                .also { withContextMainStop() }
        }
    }

    /** Stops the service after the end time is written. */
    private suspend fun withContextMainStop() {
        kotlinx.coroutines.withContext(Dispatchers.Main) { stopSelf() }
    }

    private fun startInForeground(): Boolean {
        if (!hasPreciseLocation(this)) return false
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Workout recording", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_watch)
            .setContentTitle("Recording your workout")
            .setContentText("GPS from this phone, heart rate from your watch")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .addAction(0, "Stop", stopPendingIntent())
            .build()
        return try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "Cannot start in the foreground (${e.javaClass.simpleName})", e)
            stopSelf()
            false
        }
    }

    private fun stopPendingIntent(): PendingIntent = PendingIntent.getService(
        this, 1,
        Intent(this, GpsWorkoutService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    companion object {
        private const val TAG = "GpsWorkoutService"
        private const val CHANNEL = "workout_recording"
        private const val NOTIFICATION_ID = 21
        private const val UPDATE_INTERVAL_MS = 3_000L
        private const val MIN_DISTANCE_M = 3f

        const val ACTION_START = "com.solarsync.app.action.START_WORKOUT"
        const val ACTION_STOP = "com.solarsync.app.action.STOP_WORKOUT"

        fun start(context: Context) {
            if (!hasPreciseLocation(context)) return
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, GpsWorkoutService::class.java).setAction(ACTION_START)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Cannot start the workout service", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(Intent(context, GpsWorkoutService::class.java).setAction(ACTION_STOP))
            } catch (e: Exception) {
                Log.w(TAG, "Cannot stop the workout service", e)
            }
        }
    }
}

/** True when this app may read a precise GPS fix. */
fun hasPreciseLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
