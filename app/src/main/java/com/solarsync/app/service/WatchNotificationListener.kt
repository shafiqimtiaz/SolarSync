package com.solarsync.app.service

import android.app.Notification
import android.graphics.Bitmap
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import com.solarsync.app.ble.LsProtocol
import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.domain.MAPS_PACKAGE
import com.solarsync.app.domain.MapsStatus
import com.solarsync.app.domain.TurnTimer
import com.solarsync.app.domain.arrowSide
import com.solarsync.app.domain.isInQuietHours
import com.solarsync.app.domain.nextTurn
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import java.time.LocalTime
import javax.inject.Inject

/**
 * Forwards notifications from the user-selected apps to the watch as alerts.
 * Hardened against odd notifications (missing extras, huge texts) and floods: duplicates are dropped and
 * the rest go through a small queue that sends at most one alert every 2 seconds.
 * While Google Maps navigates, each turn is sent once, shortly before it.
 */
@AndroidEntryPoint
class WatchNotificationListener : NotificationListenerService() {

    @Inject lateinit var repository: SensorRepository
    @Inject lateinit var settings: SettingsRepository

    private val duplicates = AlertDuplicateFilter(DUPLICATE_WINDOW_MS)

    /** Newest alerts win when a burst overflows the queue. */
    private val queue = Channel<Alert>(capacity = QUEUE_CAPACITY, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** The next turn skips the queue, and a newer one replaces it: a late direction is a wrong one. */
    private val turns = Channel<Alert>(Channel.CONFLATED)
    private val turnTimer = TurnTimer()

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Alert forwarding failed", e) }
    )

    private class Alert(val type: Int, val text: String)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            while (true) {
                select {
                    turns.onReceive { alert ->
                        val sent = repository.sendAlert(alert.type, alert.text)
                        settings.mapsStatus.update { it?.copy(lastSent = if (sent) alert.text else "Watch not connected") }
                    }
                    queue.onReceive { repository.sendAlert(it.type, it.text) } // false (watch not connected) just drops it
                }
                delay(MIN_ALERT_INTERVAL_MS)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        queue.close()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
            forward(sbn ?: return)
        } catch (e: Exception) {
            Log.w(TAG, "Ignoring notification that could not be read", e)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName == MAPS_PACKAGE && sbn.isOngoing) turnTimer.reset()
    }

    private fun forward(sbn: StatusBarNotification) {
        if (!settings.forwardNotifications.value) return
        if (settings.quietHoursEnabled.value &&
            isInQuietHours(LocalTime.now().toSecondOfDay() / 60, settings.quietStartMin.value, settings.quietEndMin.value)
        ) {
            if (sbn.packageName == MAPS_PACKAGE) settings.mapsStatus.value = MapsStatus("Quiet hours are on", "not read")
            return
        }
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg !in settings.forwardedApps.value) return
        val n = sbn.notification ?: return
        if (pkg == MAPS_PACKAGE && sbn.isOngoing) return forwardTurn(n)
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.take(MAX_PART_CHARS)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.take(MAX_PART_CHARS)?.toString().orEmpty()
        val text = when {
            title.isNotBlank() && body.isNotBlank() -> "$title: $body"
            else -> title.ifBlank { body }
        }.take(LsProtocol.MAX_ALERT_CHARS)
        if (text.isBlank()) return

        if (duplicates.isDuplicate("$pkg|$text", System.currentTimeMillis())) return
        queue.trySend(Alert(alertTypeFor(pkg, n.category), text))
    }

    /** Maps updates this one notification all the way; its title is the distance, its text the street, its icon the arrow. */
    @Suppress("DEPRECATION") // Bundle.get: the type of each field is not known.
    private fun forwardTurn(n: Notification) {
        val extras = n.extras ?: return
        val arrow = runCatching { n.getLargeIcon()?.loadDrawable(this)?.toBitmap(config = Bitmap.Config.ARGB_8888) }.getOrNull()
        val side = arrow?.let { arrowSide(IntArray(it.width * it.height).also { px -> it.getPixels(px, 0, it.width, 0, 0, it.width, it.height) }, it.width) }
        val turn = nextTurn(
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            side,
            extras.getCharSequence(SHORT_CRITICAL_TEXT)?.toString().orEmpty(),
            n.category == Notification.CATEGORY_NAVIGATION
        )
        val fields = extras.keySet().sorted().mapNotNull { key -> (extras.get(key) as? CharSequence)?.let { "${key.removePrefix("android.")}: $it" } }
        settings.mapsStatus.update {
            MapsStatus(turn?.alert ?: "No direction found", (fields + "arrow: ${side ?: if (arrow == null) "none" else "no side"}" + "category: ${n.category}").joinToString("\n"), it?.lastSent)
        }
        if (turn == null) return
        if (turnTimer.isDue(turn, SystemClock.elapsedRealtime())) {
            turns.trySend(Alert(alertTypeFor(MAPS_PACKAGE, n.category), turn.alert.take(LsProtocol.MAX_ALERT_CHARS)))
        }
    }

    companion object {
        /** Notification.EXTRA_SHORT_CRITICAL_TEXT, from Android 16. */
        private const val SHORT_CRITICAL_TEXT = "android.shortCriticalText"
        private const val TAG = "WatchNotificationListener"
        private const val DUPLICATE_WINDOW_MS = 5_000L
        private const val MIN_ALERT_INTERVAL_MS = 2_000L
        private const val QUEUE_CAPACITY = 5
        private const val MAX_PART_CHARS = 300

        /** LS05-1 notification types ([Ls05Protocol.notificationTypeFor]). Unknown apps are
         *  generic (4). The manager translates to LS02 types on an LS02 watch. */
        fun alertTypeFor(packageName: String, category: String?): Int =
            Ls05Protocol.notificationTypeFor(packageName, category == Notification.CATEGORY_CALL)
    }
}
