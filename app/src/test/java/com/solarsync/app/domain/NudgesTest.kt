package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.data.entity.WorkoutEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class NudgesTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 15)

    private fun night(date: LocalDate, asleepMin: Int) = SleepNight(
        date, date.atTime(0, 0).toInstant(zone).toEpochMilli(), date.atTime(8, 0).toInstant(zone).toEpochMilli(),
        emptyList(), deepMin = 0, lightMin = asleepMin, remMin = 0, awakeMin = 0
    )

    private fun summary(date: LocalDate, steps: Int) = DailySummaryEntity(date.toString(), steps, 0f, 0, 0, 0, 0L)

    private fun hour(date: LocalDate, h: Int, steps: Int) = StepEntity(
        date.atTime(h, 0).toInstant(zone).toEpochMilli(), steps, 0, steps, date.year, date.monthValue, date.dayOfMonth, h, 0
    )

    @Test fun liveStepsCountForTodaysStreak() {
        val map = stepsByDate(listOf(summary(today, 100), summary(today.minusDays(1), 9000)), today, 8500)
        assertEquals(2, goalStreak(map, 8000, today))
    }

    @Test fun sleepStreakStartsYesterdayWhenTonightIsNotIn() {
        val nights = listOf(night(today.minusDays(3), 400), night(today.minusDays(2), 490), night(today.minusDays(1), 500))
        assertEquals(2, sleepStreak(nights, 480, today))
    }

    @Test fun shortNightTodayEndsTheStreak() {
        val nights = listOf(night(today.minusDays(1), 500), night(today, 300))
        assertEquals(0, sleepStreak(nights, 480, today))
    }

    @Test fun bedtimeWindowCrossesMidnight() {
        assertTrue(inBedtimeWindow(23 * 60 + 45, 10))
        assertTrue(inBedtimeWindow(22 * 60 + 30, 23 * 60))
        assertFalse(inBedtimeWindow(23 * 60, 23 * 60))
        assertFalse(inBedtimeWindow(22 * 60, 23 * 60))
    }

    @Test fun recapComparesWithTheWeekBefore() {
        val summaries = (0..13).map { summary(today.minusDays(it.toLong()), if (it < 7) 11000 else 10000) }
        val nights = (0..6).map { night(today.minusDays(it.toLong()), 420) }
        assertEquals(listOf("77,000 steps, up 10%", "7h sleep a night"), weeklyRecap(summaries, nights, today))
    }

    @Test fun recapNeedsThisWeek() {
        assertNull(weeklyRecap(listOf(summary(today.minusDays(10), 5000)), emptyList(), today))
    }

    @Test fun chargeWarningUnderTwoDays() {
        assertTrue(needsCharge(1.5f))
        assertFalse(needsCharge(3f))
        assertFalse(needsCharge(null))
    }

    @Test fun walksSkipWorkoutsAndDismissedHours() {
        val rows = listOf(hour(today, 8, 2500), hour(today, 12, 3000), hour(today, 17, 2200), hour(today, 19, 900))
        val workout = WorkoutEntity(1, rows[1].timestamp + 10 * 60_000, rows[1].timestamp + 40 * 60_000, 1, "Run")
        val walks = walkCandidates(rows, listOf(workout), dismissed = setOf(rows[0].timestamp))
        assertEquals(listOf(rows[2].timestamp), walks.map { it.startMs })
    }
}
