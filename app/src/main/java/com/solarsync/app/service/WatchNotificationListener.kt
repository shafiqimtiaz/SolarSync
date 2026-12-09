package com.solarsync.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Forwards notifications from the user-selected apps to the watch as alerts. */
@AndroidEntryPoint
class WatchNotificationListener : NotificationListenerService() {

    @Inject lateinit var repository: SensorRepository
    @Inject lateinit var settings: SettingsRepository

    private var lastText: String? = null
    private var lastTextTime = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!settings.forwardNotifications.value) return
        val pkg = sbn.packageName
        if (pkg == packageName || pkg !in settings.forwardedApps.value) return
        val n = sbn.notification
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        val text = when {
            title.isNotBlank() && body.isNotBlank() -> "$title: $body"
            else -> title.ifBlank { body }
        }
        if (text.isBlank()) return

        val key = "$pkg|$text"
        val now = System.currentTimeMillis()
        if (key == lastText && now - lastTextTime < DUPLICATE_WINDOW_MS) return
        lastText = key
        lastTextTime = now

        repository.sendAlert(alertTypeFor(pkg, n.category), text)
    }

    companion object {
        private const val DUPLICATE_WINDOW_MS = 5_000L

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
