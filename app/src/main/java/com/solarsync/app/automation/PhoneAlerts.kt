package com.solarsync.app.automation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.solarsync.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small phone alerts used by rules and the macro pad. Android blocks a background app from opening the
 * camera directly (and the phone is usually locked), so the camera action posts a notification that
 * opens the camera with one tap.
 */
@Singleton
class PhoneAlerts @Inject constructor(@ApplicationContext private val context: Context) {

    private val notificationManager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** Rings with the alarm sound and shows a notification. Returns false when notifications are blocked. */
    fun ring(title: String, text: String): Boolean {
        createAlarmChannel()
        return post(
            RING_ID,
            NotificationCompat.Builder(context, CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
        )
    }

    /** Posts a tap-to-open-camera notification. */
    fun cameraReady(): Boolean {
        val open = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(
            context, CAMERA_REQUEST, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return post(
            CAMERA_ID,
            NotificationCompat.Builder(context, CHANNEL_MACRO)
                .setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle("Camera macro")
                .setContentText("Tap to open the camera")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
        )
    }

    /** Shows a plain result of a macro, so the user can see that the watch button worked. */
    fun info(title: String, text: String, open: PendingIntent? = null): Boolean = post(
        INFO_ID,
        NotificationCompat.Builder(context, CHANNEL_MACRO)
            .setSmallIcon(R.drawable.ic_stat_watch)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
    )

    /** The watch was pressed with a camera open, but the shutter service is off. */
    fun shutterOff(): Boolean = info(
        "Take photos from your watch",
        "Turn on SolarSync in Accessibility",
        PendingIntent.getActivity(
            context, SHUTTER_REQUEST, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    )

    private fun post(id: Int, builder: NotificationCompat.Builder): Boolean = try {
        createMacroChannel()
        notificationManager.notify(id, builder.build())
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "Cannot post notification", e)
        false
    }

    private fun createMacroChannel() {
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_MACRO, "Macro pad", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun createAlarmChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ALARM, "Rule alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "PhoneAlerts"
        const val CHANNEL_ALARM = "rule_alarms"
        private const val CHANNEL_MACRO = "macro_pad"
        private const val RING_ID = 11
        private const val CAMERA_ID = 12
        private const val INFO_ID = 13
        private const val CAMERA_REQUEST = 71
        private const val SHUTTER_REQUEST = 72
    }
}
