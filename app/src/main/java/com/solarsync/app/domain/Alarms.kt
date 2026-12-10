package com.solarsync.app.domain

import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.Ls05Protocol
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ALARM_DAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/** The earliest enabled alarm that rings after [now], or null if none is enabled or none has a day chosen. */
fun nextAlarm(slots: List<AlarmSlot>, now: LocalDateTime): LocalDateTime? =
    slots.asSequence()
        .filter { it.enabled && (it.repeatMask and Ls05Protocol.ALARM_EVERY_DAY) != 0 }
        .mapNotNull { slot ->
            val days = Ls05Protocol.alarmDays(slot.repeatMask)
            (0L..7L)
                .map { now.toLocalDate().plusDays(it).atTime(slot.hour, slot.minute) }
                .firstOrNull { it.isAfter(now) && it.dayOfWeek in days }
        }
        .minOrNull()

/** "Tue 07:30". */
fun nextAlarmText(next: LocalDateTime, clock: DateTimeFormatter): String =
    "${ALARM_DAY.format(next)} ${clock.format(next)}"
