package com.solarsync.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.solarsync.app.ble.LsProtocol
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
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Forwards notifications from the user-selected apps to the watch as alerts.
 * Hardened against odd notifications (missing extras, huge texts) and floods: duplicates are dropped and
 * the rest go through a small queue that sends at most one alert every 2 seconds.
 */
@AndroidEntryPoint
class WatchNotificationListener : NotificationListenerService() {

    @Inject lateinit var repository: SensorRepository
    @Inject lateinit var settings: SettingsRepository

    private val duplicates = AlertDuplicateFilter(DUPLICATE_WINDOW_MS)

    /** Newest alerts win when a burst overflows the queue. */
    private val queue = Channel<Alert>(capacity = QUEUE_CAPACITY, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Alert forwarding failed", e) }
    )

    private class Alert(val type: Int, val text: String)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (alert in queue) {
                repository.sendAlert(alert.type, alert.text) // false (watch not connected) just drops it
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

    private fun forward(sbn: StatusBarNotification) {
        if (!settings.forwardNotifications.value) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg !in settings.forwardedApps.value) return
        val n = sbn.notification ?: return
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

    companion object {
        private const val TAG = "WatchNotificationListener"
        private const val DUPLICATE_WINDOW_MS = 5_000L
        private const val MIN_ALERT_INTERVAL_MS = 2_000L
        private const val QUEUE_CAPACITY = 5
        private const val MAX_PART_CHARS = 300

        fun alertTypeFor(packageName: String, category: String?): Int {
            if (category == Notification.CATEGORY_CALL) return 0x00
            return when (packageName) {
                "com.whatsapp" -> 0x07
                "com.facebook.orca" -> 0x09
                "com.facebook.katana" -> 0x05
                "com.instagram.android" -> 0x0D
                "com.twitter.android", "com.x.android" -> 0x06
                "com.skype.raider" -> 0x08
                "jp.naver.line.android" -> 0x0B
                "com.linkedin.android" -> 0x0C
                "com.viber.voip" -> 0x0E
                "com.snapchat.android" -> 0x11
                "com.google.android.gm" -> 0x13
                "com.google.android.youtube" -> 0x17
                "com.tencent.mm" -> 0x02
                else -> 0x04
            }
        }
    }
}
