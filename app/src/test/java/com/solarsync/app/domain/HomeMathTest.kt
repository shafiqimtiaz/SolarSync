package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.MinuteStepEntity
import com.solarsync.app.data.entity.StepEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HomeMathTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 14)
    private fun at(h: Int, m: Int) = day.atTime(h, m).toInstant(zone).toEpochMilli()

    @Test
    fun minuteStepsGoIntoHalfHours() {
        val h = stepHistogram(
            listOf(MinuteStepEntity(at(13, 5), 40), MinuteStepEntity(at(13, 29), 10), MinuteStepEntity(at(13, 30), 7)),
            emptyList(), zone
        )
        assertEquals(30, h.slotMinutes)
        assertEquals(48, h.bins.size)
        assertEquals(50, h.bins[26])
        assertEquals(7, h.bins[27])
        assertEquals(26, h.peak)
    }

    @Test
    fun hourlyRowsStayHourlyWithoutMinuteData() {
        val rows = listOf(9 to 300, 9 to 20, 14 to 900).map { (hour, steps) ->
            StepEntity(at(hour, 0), steps, 0, steps, 2026, 12, 14, hour, 0)
        }
        val h = stepHistogram(emptyList(), rows, zone)
        assertEquals(60, h.slotMinutes)
        assertEquals(24, h.bins.size)
        assertEquals(320, h.bins[9])
        assertEquals(14, h.peak)
    }

    @Test
    fun emptyDayHasNoPeak() {
        assertNull(stepHistogram(emptyList(), emptyList(), zone).peak)
    }

    @Test
    fun dailyBarsFillGapsAndUseLiveTotalForTheLastDay() {
        val summaries = listOf(
            DailySummaryEntity("2026-12-14", 1000, 0f, 0, 0, 0, 0L),
            DailySummaryEntity("2026-12-12", 5000, 0f, 0, 0, 0, 0L)
        )
        assertEquals(listOf(5000, 0, 1500), dailyStepBars(summaries, day, 3, 1500))
    }

    @Test
    fun segmentsShowAnyProgressAndCapAtFull() {
        assertEquals(0, filledSegments(0, 480, 10))
        assertEquals(1, filledSegments(5, 480, 10))
        assertEquals(4, filledSegments(188, 480, 10))
        assertEquals(40, filledSegments(30000, 20000, 40))
    }

    @Test
    fun nightIsTheOneEndingThatMorning() {
        val night = SleepNight(day, at(1, 30) - 86_400_000L, at(4, 38), emptyList(), 0, 0, 0, 0)
        assertEquals(night, nightEndingOn(listOf(night), day))
        assertNull(nightEndingOn(listOf(night), day.minusDays(1)))
    }

    @Test
    fun recentBpmIsNewestOldestFirst() {
        val readings = (0 until 30).map { HeartRateEntity(at(10, it), 60 + it, 1) }.shuffled()
        val bpm = recentBpm(readings)
        assertEquals(24, bpm.size)
        assertEquals(66, bpm.first())
        assertEquals(89, bpm.last())
    }

    @Test
    fun textFormats() {
        assertEquals("3h 8m", compactDuration(188))
        assertEquals("45m", compactDuration(45))
        assertEquals("8h", compactDuration(480))
        assertEquals("20k", compactGoal(20000))
        assertEquals("8.5k", compactGoal(8500))
        assertEquals("Good evening", greeting(21))
        assertEquals("Good morning", greeting(7))
    }
}
