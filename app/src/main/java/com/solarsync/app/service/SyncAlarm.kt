package com.solarsync.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backup for the sync loop inside the service: one alarm per sync interval wakes [SyncAlarmReceiver], which
 * syncs or reconnects even if Android ended the process. Exact (idle-proof) when the user allows exact alarms,
 * otherwise inexact but still allowed while idle. One-shot: the receiver schedules the next one.
 */
@Singleton
class SyncAlarm @Inject constructor(@ApplicationContext private val context: Context) {

    private val alarmManager get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun pendingIntent() = PendingIntent.getBroadcast(
        context, REQUEST_CODE, Intent(context, SyncAlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun schedule(intervalMin: Int) {
        val triggerAt = SystemClock.elapsedRealtime() + intervalMin.coerceAtLeast(1) * 60_000L
        val pi = pendingIntent()
        try {
            val am = alarmManager
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            // Exact alarm permission revoked between the check and the call.
            Log.w(TAG, "Exact alarm refused; using an inexact one", e)
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } catch (e2: Exception) {
                Log.w(TAG, "Cannot schedule the sync alarm", e2)
            }
        }
    }

    fun cancel() {
        try {
            alarmManager.cancel(pendingIntent())
        } catch (e: Exception) {
            Log.w(TAG, "Cannot cancel the sync alarm", e)
        }
    }

    private companion object {
        const val TAG = "SyncAlarm"
        const val REQUEST_CODE = 10
    }
}
