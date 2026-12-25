package com.solarsync.app.service

import com.solarsync.app.ble.AckState
import com.solarsync.app.ble.WatchSetting
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.solarsync.app.MainActivity
import com.solarsync.app.R
import com.solarsync.app.automation.MacroPad
import com.solarsync.app.automation.PhoneAlerts
import com.solarsync.app.automation.RuleRunner
import com.solarsync.app.ble.HaylouConnectionManager.ConnectionState
import com.solarsync.app.ble.SensorData.WatchAction
import com.solarsync.app.ble.hasBluetoothConnectPermission
import com.solarsync.app.domain.HOUR_MS
import com.solarsync.app.health.HealthSyncManager
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.NumberFormat
import java.time.LocalTime
import javax.inject.Inject

/**
 * Keeps the process alive while the watch is connected and reacts to the watch on the phone side.
 * It owns no connection state: that lives in the singleton HaylouConnectionManager / SensorRepository.
 */
@AndroidEntryPoint
class WatchConnectionService : Service() {

    @Inject lateinit var repository: SensorRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var macroPad: MacroPad
    @Inject lateinit var ruleRunner: RuleRunner
    @Inject lateinit var healthSync: HealthSyncManager
    @Inject lateinit var reminders: PhoneReminders
    @Inject lateinit var alerts: PhoneAlerts

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Service job failed", e) }
    )

    @Volatile private var player: MediaPlayer? = null
    private var findPhoneJob: Job? = null
    private var connectedSince = 0L
    private var lastInactivityReminder = 0L

    private val camerasInUse = mutableSetOf<String>()
    private val cameraCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) { camerasInUse -= cameraId }
        override fun onCameraUnavailable(cameraId: String) { camerasInUse += cameraId }
    }

    private val notificationManager get() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        if (!startInForeground()) return
        getSystemService(CameraManager::class.java).registerAvailabilityCallback(cameraCallback, null)

        scope.launch {
            combine(repository.connectionState, repository.batteryLevel, repository.todaySteps) { state, battery, steps ->
                Triple(state, battery, steps)
            }.collect { (state, battery, steps) ->
                try {
                    notificationManager.notify(NOTIFICATION_ID, buildNotification(state, battery, steps))
                } catch (e: SecurityException) {
                    Log.w(TAG, "Cannot update notification", e) // POST_NOTIFICATIONS revoked: keep running silently
                }
            }
        }
        scope.launch {
            repository.connectionState.collect { state ->
                if (state is ConnectionState.Connected) {
                    if (connectedSince == 0L) connectedSince = System.currentTimeMillis()
                } else {
                    connectedSince = 0L
                }
            }
        }
        scope.launch { repository.watchActions.collect { handleWatchAction(it.kind) } }
        scope.launch {
            while (isActive) {
                delay(INACTIVITY_CHECK_MS)
                checkInactivity()
                try {
                    reminders.tick()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Reminders failed", e)
                }
            }
        }
        scope.launch { runWeatherUpdates() }
        scope.launch { runHealthConnectSync() }
        scope.launch { runRules() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                repository.disconnect() // also stops this service
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_FIND_PHONE -> stopFindPhone()
            null -> repository.autoConnectIfNeeded() // restarted by the system after the process was killed
        }
        if (!startInForeground()) return START_NOT_STICKY
        return START_STICKY
    }

    override fun onDestroy() {
        getSystemService(CameraManager::class.java).unregisterAvailabilityCallback(cameraCallback)
        stopFindPhone()
        scope.cancel()
        super.onDestroy()
    }

    // ---- Foreground notification ----

    /** Returns false (after asking the system to stop this service) when foreground start is not possible. */
    private fun startInForeground(): Boolean {
        // Android 14+ refuses a connectedDevice foreground service without a Bluetooth runtime permission.
        if (!hasBluetoothConnectPermission(this)) {
            Log.w(TAG, "No Bluetooth permission; stopping instead of starting in foreground")
            stopSelf()
            return false
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID,
                buildNotification(repository.connectionState.value, repository.batteryLevel.value, repository.todaySteps.value),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            )
            return true
        } catch (e: Exception) {
            // SecurityException (permission), ForegroundServiceStartNotAllowedException (API 31+, background start)
            Log.w(TAG, "Cannot start in foreground (${e.javaClass.simpleName})", e)
            stopSelf()
            return false
        }
    }

    private fun buildNotification(state: ConnectionState, battery: Int?, steps: Int): Notification {
        val title = when (state) {
            is ConnectionState.Connected -> "Connected to Haylou Solar"
            is ConnectionState.ConnectedUnknownProtocol -> "Connected (unknown protocol)"
            is ConnectionState.Connecting -> "Connecting…"
            is ConnectionState.Reconnecting -> "Reconnecting…"
            is ConnectionState.BluetoothOff -> "Bluetooth is off"
            is ConnectionState.Error -> state.message
            else -> "Not connected"
        }
        val parts = listOfNotNull(
            battery?.let { "Battery $it%" },
            "${NumberFormat.getIntegerInstance().format(steps)} steps today"
        )
        return NotificationCompat.Builder(this, CHANNEL_CONNECTION)
            .setSmallIcon(R.drawable.ic_stat_watch)
            .setContentTitle(title)
            .setContentText(parts.joinToString(" · "))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .addAction(0, "Disconnect", servicePendingIntent(ACTION_DISCONNECT, 1))
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int) = PendingIntent.getService(
        this, requestCode,
        Intent(this, WatchConnectionService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun createChannels() {
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_CONNECTION, "Watch connection", NotificationManager.IMPORTANCE_LOW)
        )
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_FIND_PHONE, "Find my phone", NotificationManager.IMPORTANCE_HIGH)
        )
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    // ---- Watch actions ----

    private fun handleWatchAction(kind: WatchAction.Kind) {
        when (kind) {
            WatchAction.Kind.FIND_PHONE -> startFindPhone()
            WatchAction.Kind.STOP_FIND_PHONE -> stopFindPhone()
            WatchAction.Kind.PLAY_PAUSE -> if (!pressShutter()) mediaOrMacro(kind, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            WatchAction.Kind.NEXT -> mediaOrMacro(kind, KeyEvent.KEYCODE_MEDIA_NEXT)
            WatchAction.Kind.PREVIOUS -> mediaOrMacro(kind, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            WatchAction.Kind.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            WatchAction.Kind.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            WatchAction.Kind.CAMERA_SHUTTER -> pressShutter()
            // Ending a call needs a dangerous permission (ANSWER_PHONE_CALLS); not supported.
            WatchAction.Kind.HANG_UP -> Log.i(TAG, "Watch asked to hang up the call (ignored)")
        }
    }

    /** Takes a photo when a camera app is in front. Returns false when the press was not for a camera. */
    private fun pressShutter(): Boolean {
        val shutter = CameraShutterService.running.value
        if (shutter == null) {
            // Without the service the app in front is unknown, so say what to turn on and let the press go on:
            // the camera may be in use by a call.
            if (camerasInUse.isNotEmpty()) alerts.shutterOff()
            return false
        }
        return when (shutter.press()) {
            CameraShutterService.Press.TAPPED -> true
            CameraShutterService.Press.NO_CAMERA_IN_FRONT -> false
            CameraShutterService.Press.NO_SHUTTER_FOUND -> {
                alerts.info("No photo taken", "SolarSync couldn't press the shutter in this camera app")
                true
            }
        }
    }

    /** A macro takes the press only when no player is active, so music control keeps working. */
    private fun mediaOrMacro(kind: WatchAction.Kind, keyCode: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!audio.isMusicActive && macroPad.handle(kind)) return
        sendMediaKey(keyCode)
    }

    private fun adjustVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun sendMediaKey(keyCode: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun startFindPhone() {
        stopFindPhone()
        try {
            notificationManager.notify(
                FIND_PHONE_NOTIFICATION_ID,
                NotificationCompat.Builder(this, CHANNEL_FIND_PHONE)
                    .setSmallIcon(R.drawable.ic_stat_watch)
                    .setContentTitle("Your watch is looking for this phone")
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setOngoing(true)
                    .addAction(0, "Stop", servicePendingIntent(ACTION_STOP_FIND_PHONE, 2))
                    .build()
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot show find-phone notification", e)
        }
        findPhoneJob = scope.launch {
            val self = coroutineContext[Job]
            try {
                // Looking up the default ringtone queries the media provider: keep it off the main thread.
                val candidates = withContext(Dispatchers.IO) { alarmCandidates() }
                for (uri in candidates) {
                    if (playAlarm(uri)) break
                }
                delay(FIND_PHONE_MAX_MS)
            } finally {
                // A restarted alarm has already replaced this job; only the current job cleans up after itself.
                if (findPhoneJob === self) {
                    findPhoneJob = null
                    releasePlayer()
                    notificationManager.cancel(FIND_PHONE_NOTIFICATION_ID)
                }
            }
        }
    }

    /** Alarm sound first, then the notification and ringtone sounds when the device has no default alarm. */
    private fun alarmCandidates(): List<Uri> = listOfNotNull(
        runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM) }.getOrNull(),
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION) }.getOrNull(),
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    ).distinct()

    /** Prepares and starts [uri] in a loop. Returns false (and releases the player) if it cannot be played. */
    private suspend fun playAlarm(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val p = MediaPlayer()
        player = p // published first so stopFindPhone() can release it even while it is still preparing
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            p.setDataSource(this@WatchConnectionService, uri)
            p.isLooping = true
            p.prepare()
            p.start()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Cannot play $uri", e)
            runCatching { p.release() }
            if (player === p) player = null
            false
        }
    }

    private fun releasePlayer() {
        val p = player ?: return
        player = null
        try { p.stop() } catch (_: IllegalStateException) { }
        p.release()
    }

    private fun stopFindPhone() {
        findPhoneJob?.cancel()
        findPhoneJob = null
        releasePlayer()
        notificationManager.cancel(FIND_PHONE_NOTIFICATION_ID)
    }

    // ---- Inactivity reminder ----

    private suspend fun checkInactivity() {
        // One move reminder: the watch's own when it confirmed the setting, otherwise this phone's.
        val reminder = settings.sedentary.value
        if (!reminder.enabled || repository.settingAcks.value[WatchSetting.SEDENTARY] == AckState.CONFIRMED) return
        val now = System.currentTimeMillis()
        val still = reminder.intervalMin.coerceAtLeast(15) * 60_000L
        // Connected for the whole stretch, so a gap in minute data really means no steps (not just no phone nearby).
        if (connectedSince == 0L || now - connectedSince < still) return
        val minute = LocalTime.now().let { it.hour * 60 + it.minute }
        if (minute < reminder.startMin || minute >= reminder.endMin) return
        if (reminder.skipLunch && minute in 12 * 60 until 13 * 60) return
        if (now - lastInactivityReminder < maxOf(still, HOUR_MS)) return
        if (!repository.hasMinuteStepsToday()) return
        if (repository.movingMinutesSince(now - still) > 0) return

        lastInactivityReminder = now
        val text = "You've been still for a while — a short walk helps."
        notificationManager.notify(
            INACTIVITY_NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle("Time to move")
                .setContentText(text)
                .setAutoCancel(true)
                .build()
        )
        repository.sendAlert(ALERT_TYPE_MESSAGE, text)
    }

    // ---- Local rules ----

    private suspend fun runRules() {
        while (true) {
            try {
                ruleRunner.tick()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Rule tick failed", e)
            }
            delay(RULE_TICK_MS)
        }
    }

    // ---- Weather ----

    private suspend fun runWeatherUpdates() {
        val inputs = combine(
            repository.isConnected,
            settings.weatherEnabled,
            settings.weatherCity
        ) { connected, enabled, city -> if (connected && enabled) city else null }
        inputs.collectLatest { city ->
            if (city == null) return@collectLatest
            while (true) {
                val sent = repository.updateWeather(city)
                delay(if (sent) WEATHER_INTERVAL_MS else WEATHER_RETRY_MS)
            }
        }
    }

    // ---- Health Connect ----

    /** Writes to Health Connect shortly after each watch sync, once it is turned on and allowed. */
    @OptIn(FlowPreview::class)
    private suspend fun runHealthConnectSync() {
        settings.lastSyncMs.filter { it > 0 }.debounce(HEALTH_SYNC_DEBOUNCE_MS).collect {
            try {
                val status = healthSync.status()
                if (status.enabled && status.granted) healthSync.sync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Health Connect sync failed", e)
            }
        }
    }

    companion object {
        private const val TAG = "WatchConnectionService"
        const val ACTION_DISCONNECT = "com.solarsync.app.action.DISCONNECT"
        const val ACTION_STOP_FIND_PHONE = "com.solarsync.app.action.STOP_FIND_PHONE"

        private const val CHANNEL_CONNECTION = "watch_connection"
        private const val CHANNEL_FIND_PHONE = "find_phone"
        const val CHANNEL_REMINDERS = "reminders"
        private const val NOTIFICATION_ID = 1
        private const val FIND_PHONE_NOTIFICATION_ID = 2
        private const val INACTIVITY_NOTIFICATION_ID = 3

        private const val ALERT_TYPE_MESSAGE = 0x04
        private const val INACTIVITY_CHECK_MS = 5L * 60 * 1000
        private const val RULE_TICK_MS = 15_000L
        private const val FIND_PHONE_MAX_MS = 30_000L
        private const val WEATHER_INTERVAL_MS = 2L * HOUR_MS
        private const val WEATHER_RETRY_MS = 15L * 60 * 1000
        private const val HEALTH_SYNC_DEBOUNCE_MS = 30_000L

        /**
         * Start the keep-alive service (no-op without Bluetooth permission).
         * From the background, Android 12+ may refuse with ForegroundServiceStartNotAllowedException: that is
         * logged and skipped, and the next app open (MainActivity -> autoConnectIfNeeded) tries again.
         */
        fun start(context: Context) {
            if (!hasBluetoothConnectPermission(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, WatchConnectionService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Cannot start service from here (${e.javaClass.simpleName}); will retry on next app open", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WatchConnectionService::class.java))
        }
    }
}
