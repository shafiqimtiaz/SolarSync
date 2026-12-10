package com.solarsync.app.domain

import com.solarsync.app.ble.AlarmSlot
import com.solarsync.app.ble.Ls05Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class AlarmsTest {

    // 2026-12-09 is a Wednesday.
    private val wednesdayNoon = LocalDateTime.of(2026, 12, 9, 12, 0)
    private val daily = Ls05Protocol.ALARM_EVERY_DAY
    private fun slot(n: Int, hour: Int, minute: Int, mask: Int = daily, enabled: Boolean = true) =
        AlarmSlot(n, mask, hour, minute, enabled)

    @Test fun maskHelpersAssumeMondayIsBitZero() {
        assertEquals(0x01, Ls05Protocol.alarmDayBit(DayOfWeek.MONDAY))
        assertEquals(0x40, Ls05Protocol.alarmDayBit(DayOfWeek.SUNDAY))
        assertEquals(0x7F, Ls05Protocol.alarmMask(DayOfWeek.entries.toSet()))
        assertEquals(0x15, Ls05Protocol.alarmMask(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)))
        assertEquals(0, Ls05Protocol.alarmMask(emptySet()))
    }

    @Test fun maskRoundTrips() {
        for (mask in 0..0x7F) assertEquals(mask, Ls05Protocol.alarmMask(Ls05Protocol.alarmDays(mask)))
        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), Ls05Protocol.alarmDays(0x60))
        assertEquals(DayOfWeek.entries.toSet(), Ls05Protocol.alarmDays(Ls05Protocol.ALARM_EVERY_DAY))
    }

    @Test fun noEnabledAlarmGivesNull() {
        assertNull(nextAlarm(emptyList(), wednesdayNoon))
        assertNull(nextAlarm(listOf(slot(1, 13, 0, enabled = false)), wednesdayNoon))
        assertNull(nextAlarm(listOf(slot(1, 13, 0, mask = 0)), wednesdayNoon))
    }

    @Test fun laterTodayWins() {
        assertEquals(LocalDateTime.of(2026, 12, 9, 13, 0), nextAlarm(listOf(slot(1, 13, 0)), wednesdayNoon))
    }

    @Test fun anAlarmAtTheCurrentMinuteRingsTomorrow() {
        assertEquals(LocalDateTime.of(2026, 12, 10, 12, 0), nextAlarm(listOf(slot(1, 12, 0)), wednesdayNoon))
    }

    @Test fun earliestSlotWins() {
        val slots = listOf(slot(1, 7, 30), slot(2, 18, 0), slot(3, 6, 0, enabled = false))
        assertEquals(LocalDateTime.of(2026, 12, 9, 18, 0), nextAlarm(slots, wednesdayNoon))
    }

    @Test fun skipsToTheNextChosenDay() {
        val mondayOnly = slot(1, 7, 30, mask = Ls05Protocol.alarmDayBit(DayOfWeek.MONDAY))
        assertEquals(LocalDateTime.of(2026, 12, 14, 7, 30), nextAlarm(listOf(mondayOnly), wednesdayNoon))
    }

    @Test fun sameWeekdayNextWeekWhenTodayHasPassed() {
        val wednesdayOnly = slot(1, 7, 30, mask = Ls05Protocol.alarmDayBit(DayOfWeek.WEDNESDAY))
        assertEquals(LocalDateTime.of(2026, 12, 16, 7, 30), nextAlarm(listOf(wednesdayOnly), wednesdayNoon))
    }

    @Test fun textShowsWeekdayAndClock() {
        val next = LocalDateTime.of(2026, 12, 15, 7, 30)
        assertEquals("Tue 07:30", nextAlarmText(next, DateTimeFormatter.ofPattern("HH:mm")))
        assertEquals("Tue 7:30 AM", nextAlarmText(next, DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)))
    }
}
