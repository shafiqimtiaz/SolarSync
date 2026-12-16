package com.solarsync.app.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.solarsync.app.MainActivity
import com.solarsync.app.R
import com.solarsync.app.domain.SleepDecoder
import com.solarsync.app.domain.batteryDaysLeft
import com.solarsync.app.domain.batteryDrainPerHour
import com.solarsync.app.domain.bodyClock
import com.solarsync.app.domain.inBedtimeWindow
import com.solarsync.app.domain.needsCharge
import com.solarsync.app.domain.weeklyRecap
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Bedtime, weekly recap and charge notifications from this phone. Each fires at most once a day. */
@Singleton
class PhoneReminders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SensorRepository,
    private val settings: SettingsRepository
) {
    private val notifications get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    suspend fun tick(now: LocalDateTime = LocalDateTime.now()) {
        val today = now.toLocalDate()
        val day = today.toString()
        val minute = now.hour * 60 + now.minute
        val nowMs = System.currentTimeMillis()

        if (settings.bedtimeReminder.value && settings.lastFired(BEDTIME) != day) {
            val nights = SleepDecoder.decodeNights(repository.sleepFramesSince(nowMs - 15 * DAY_MS).first())
            val clock = bodyClock(nights, today, settings.sleepGoalMin.value)
            if (clock != null && inBedtimeWindow(minute, clock.suggestedBedtimeMin)) {
                post(BEDTIME, day, BEDTIME_ID, "Bedtime soon", "Bed by ${hm(clock.suggestedBedtimeMin)}")
            }
        }

        if (settings.weeklyRecap.value && now.dayOfWeek == DayOfWeek.MONDAY && now.hour >= RECAP_HOUR &&
            settings.lastFired(RECAP) != day
        ) {
            // The recap covers the week up to yesterday, Monday to Sunday.
            val sunday = today.minusDays(1)
            val summaries = repository.getDailySummaries(14).first()
            val nights = SleepDecoder.decodeNights(repository.sleepFramesSince(nowMs - 9 * DAY_MS).first())
            val lines = weeklyRecap(summaries, nights, sunday)
            if (lines != null) {
                post(RECAP, day, RECAP_ID, "Your week", lines.joinToString(" · "))
            } else {
                settings.markFired(RECAP, day)
            }
        }

        if (settings.chargeReminder.value && now.hour in CHARGE_HOURS && settings.lastFired(CHARGE) != day) {
            val history = repository.getBatteryHistory(nowMs - 14 * DAY_MS, Long.MAX_VALUE).first()
            val percent = repository.batteryLevel.value ?: history.maxByOrNull { it.timestamp }?.percent
            if (needsCharge(batteryDaysLeft(percent, batteryDrainPerHour(history)))) {
                post(CHARGE, day, CHARGE_ID, "Charge your watch", "Battery $percent%, under 2 days left")
            }
        }
    }

    private fun post(kind: String, day: String, id: Int, title: String, text: String) {
        settings.markFired(kind, day)
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE
        )
        try {
            notifications.notify(
                id,
                NotificationCompat.Builder(context, WatchConnectionService.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_stat_watch)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications not allowed", e)
        }
    }

    private fun hm(minutes: Int) = java.time.LocalTime.of(minutes / 60, minutes % 60)
        .format(DateTimeFormatter.ofPattern(if (settings.is24h.value) "HH:mm" else "h:mm a"))

    private companion object {
        const val TAG = "PhoneReminders"
        const val BEDTIME = "bedtime"
        const val RECAP = "recap"
        const val CHARGE = "charge"
        const val BEDTIME_ID = 20
        const val RECAP_ID = 21
        const val CHARGE_ID = 22
        const val RECAP_HOUR = 9
        val CHARGE_HOURS = 18..21
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
