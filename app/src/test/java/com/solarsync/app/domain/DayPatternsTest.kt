package com.solarsync.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class DayPatternsTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 13)

    init { Locale.setDefault(Locale.ENGLISH) }

    private fun night(date: LocalDate, bedH: Int, asleep: Int): SleepNight {
        val bedDay = if (bedH >= 12) date.minusDays(1) else date
        val start = bedDay.atTime(bedH, 0).atZone(zone).toInstant().toEpochMilli()
        return SleepNight(date, start, start + asleep * 60_000L, emptyList(), 0, asleep, 0, 0)
    }

    /** 28 days of about 9,000 steps with a little wobble. */
    private fun usualSteps() = (0 until 28).associate { today.minusDays(it.toLong()) to 9000 + (it % 5) * 200 }

    @Test fun aQuietDayStandsOut() {
        val steps = usualSteps() + (today.minusDays(2) to 1200)
        val odd = offPatternDays(steps, emptyList(), today, zone = zone)
        assertEquals(listOf(today.minusDays(2)), odd.map { it.date })
        assertTrue(odd.single().reasons.single().startsWith("1,200 steps, far below your usual"))
    }

    @Test fun todayIsNotJudgedOnStepsBeforeItEnds() {
        val steps = usualSteps() + (today to 300)
        assertTrue(offPatternDays(steps, emptyList(), today, zone = zone).isEmpty())
    }

    @Test fun nothingIsUnusualWithoutAWeekOfBaseline() {
        val steps = (0 until 5).associate { today.minusDays(it.toLong()) to 9000 } + (today.minusDays(1) to 500)
        assertTrue(offPatternDays(steps, emptyList(), today, zone = zone).isEmpty())
    }

    @Test fun aShortNightAndALateBedtimeStandOut() {
        val nights = (1 until 20).map { night(today.minusDays(it.toLong()), 23, 450 + (it % 3) * 10) } +
            night(today, 2, 240)
        val odd = offPatternDays(emptyMap(), nights, today, zone = zone).single()
        assertEquals(today, odd.date)
        assertEquals(2, odd.reasons.size)
        assertTrue(odd.reasons[0].contains("well under"))
        assertTrue(odd.reasons[1].endsWith("later than usual"))
    }

    @Test fun storyCoversStepsGoalAndSleep() {
        val steps = (0 until 14).associate { today.minusDays(it.toLong()) to if (it < 7) 11000 else 10000 } +
            (today.minusDays(3) to 15000)
        val nights = (0 until 7).map { night(today.minusDays(it.toLong()), 23, 420) }
        val story = weeklyStory(steps, nights, today, stepGoal = 10000, zone = zone)
        assertEquals("You walked 81,000 steps, 16% more than the week before.", story[0])
        assertEquals("You reached your step goal on 7 of 7 days, and Thursday was your best day with 15,000.", story[1])
        assertEquals("You slept 7h 0m a night on average, 1h 0m under your 8 h goal, for 7h 0m of sleep debt.", story[2])
        assertTrue(story[3].startsWith("Your sleep timing was steady"))
    }

    @Test fun storySaysWhenNothingWasRecorded() {
        assertEquals(
            listOf("No steps were recorded this week.", "No sleep was recorded this week."),
            weeklyStory(emptyMap(), emptyList(), today, stepGoal = 8000, zone = zone)
        )
    }

    @Test fun sittingStreakFindsTheLongestQuietRun() {
        val hourly = mapOf(8 to 900, 9 to 40, 10 to 20, 11 to 600, 13 to 10, 14 to 30, 15 to 50) + (16..21).associateWith { 800 }
        // 12 has no record, so 12..15 is four quiet hours.
        assertEquals(SittingStreak(12, 4), longestSittingStreak(hourly, fromHour = 8, toHour = 22))
    }

    @Test fun sittingStreakStopsAtTheEndHour() {
        val hourly = mapOf(8 to 500, 9 to 500)
        assertEquals(SittingStreak(10, 3), longestSittingStreak(hourly, fromHour = 8, toHour = 13))
        assertNull(longestSittingStreak(hourly, fromHour = 8, toHour = 11))
    }
}
