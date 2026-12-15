package com.solarsync.app.domain

import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.StepEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class BodyChartsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 15) // a Tuesday

    private fun row(date: LocalDate, hour: Int, steps: Int) = StepEntity(
        date.atTime(hour, 0).toInstant(zone).toEpochMilli(), steps, 0, steps,
        date.year, date.monthValue, date.dayOfMonth, hour, 0
    )

    @Test fun heatmapAveragesEachWeekdayOverItsOwnDays() {
        val rows = (1..14).map { ago -> today.minusDays(ago.toLong()) }.map { d -> row(d, 9, if (d.dayOfWeek == DayOfWeek.MONDAY) 1000 else 100) } +
            row(today, 9, 5000)
        val map = activityHeatmap(rows, today)!!
        assertEquals(14, map.days)
        assertEquals(1000f, map.cells[0][9])
        assertEquals(100f, map.cells[1][9])
        assertEquals(0f, map.cells[0][10])
        assertEquals(1000f, map.max)
    }

    @Test fun heatmapNeedsAWeek() {
        val rows = (1..6).map { row(today.minusDays(it.toLong()), 9, 500) }
        assertNull(activityHeatmap(rows, today))
    }

    @Test fun rollingAverageWaitsForThreePoints() {
        val avg = rollingAverage(listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f), window = 7)
        assertEquals(listOf(null, null, 2f, 2.5f, 3f, 3.5f, 4f, 5f), avg)
    }

    @Test fun trendComparesLastWeekWithTheFourBefore() {
        val steps = (1..35).associate { today.minusDays(it.toLong()) to if (it <= 7) 11_000 else 10_000 }
        assertEquals(10, stepsTrendPercent(steps, today))
        assertNull(stepsTrendPercent(steps.filterKeys { it.isAfter(today.minusDays(8)) }, today))
    }

    @Test fun rhythmCountsANightForTheDayItEndsOn() {
        val monday = LocalDate.of(2026, 12, 14)
        val start = monday.minusDays(1).atTime(23, 0).toInstant(zone).toEpochMilli()
        val night = SleepNight(monday, start, start + 7 * 3_600_000L, emptyList(), 60, 360, 0, 0)
        val rhythm = weekdayRhythm(mapOf(monday to 9000, monday.minusDays(7) to 7000), listOf(night), today)
        val mon = rhythm.first { it.day == DayOfWeek.MONDAY }
        assertEquals(8000, mon.steps)
        assertEquals(420, mon.sleepMin)
        assertNull(rhythm.first { it.day == DayOfWeek.FRIDAY }.steps)
    }

    @Test fun batteryDaysSplitRisesAndDrops() {
        fun at(day: LocalDate, hour: Int, pct: Int) = BatteryEntity(day.atTime(hour, 0).toInstant(zone).toEpochMilli(), pct)
        val y = today.minusDays(1)
        val history = listOf(at(y, 8, 80), at(y, 12, 86), at(y, 20, 79), at(today, 7, 75), at(today, 13, 78))
        val days = batteryDays(history, today, days = 3, zone = zone)
        assertEquals(listOf(today.minusDays(2), y, today), days.map { it.date })
        assertEquals(BatteryDay(y, gained = 6, used = 7), days[1])
        assertEquals(BatteryDay(today, gained = 3, used = 4), days[2])
        assertEquals(BatteryDay(today.minusDays(2), 0, 0), days[0])
    }

    @Test fun sleepWindowsKeepTheLongestNightPerDate() {
        fun night(date: LocalDate, bedHour: Int, hours: Int, asleep: Int): SleepNight {
            val s = date.minusDays(1).atTime(bedHour, 30).toInstant(zone).toEpochMilli()
            return SleepNight(date, s, s + hours * 3_600_000L, emptyList(), 0, asleep, 0, 0)
        }
        val windows = sleepWindows(
            listOf(night(today, 23, 7, 400), night(today, 14, 1, 50), night(today.minusDays(20), 22, 8, 450)),
            today, zone = zone
        )
        assertEquals(listOf(SleepWindow(today, 23 * 60 + 30, 6 * 60 + 30, 400)), windows)
    }
}
