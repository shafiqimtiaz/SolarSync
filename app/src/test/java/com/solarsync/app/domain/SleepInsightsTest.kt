package com.solarsync.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SleepInsightsTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 13) // a Sunday

    /** A night ending on [date]: in bed at [bedH]:[bedM] the evening before (or that morning if bedH < 12), [asleep] minutes. */
    private fun night(date: LocalDate, bedH: Int, bedM: Int, asleep: Int, awake: Int = 0): SleepNight {
        val bedDay = if (bedH >= 12) date.minusDays(1) else date
        val start = bedDay.atTime(bedH, bedM).atZone(zone).toInstant().toEpochMilli()
        val end = start + (asleep + awake) * 60_000L
        return SleepNight(date, start, end, emptyList(), deepMin = 0, lightMin = asleep, remMin = 0, awakeMin = awake)
    }

    @Test fun debtAddsOnlyShortfallsOfRecordedNights() {
        val nights = listOf(
            night(today, 23, 0, 420), // 60 short
            night(today.minusDays(1), 23, 0, 500), // over: pays nothing back
            night(today.minusDays(3), 0, 30, 390), // 90 short
            night(today.minusDays(9), 23, 0, 200) // outside the week
        )
        assertEquals(SleepDebt(debtMin = 150, nights = 3, nightsOnGoal = 1), sleepDebt(nights, today))
    }

    @Test fun debtCountsTheLongestNightOfADate() {
        val nights = listOf(night(today, 23, 0, 480), night(today, 14, 0, 30))
        assertEquals(0, sleepDebt(nights, today).debtMin)
        assertEquals(1, sleepDebt(nights, today).nights)
    }

    @Test fun bodyClockNeedsThreeNights() {
        assertNull(bodyClock(listOf(night(today, 23, 0, 450), night(today.minusDays(1), 23, 0, 450)), today, zone = zone))
    }

    @Test fun bodyClockAveragesAcrossMidnight() {
        // Weekday bedtimes 23:30 and 00:30 average to midnight, not noon.
        val nights = listOf(
            night(LocalDate.of(2026, 12, 9), 23, 30, 450), // Wed
            night(LocalDate.of(2026, 12, 10), 0, 30, 450), // Thu
            night(LocalDate.of(2026, 12, 11), 23, 30, 450), // Fri
            night(LocalDate.of(2026, 12, 12), 0, 30, 450) // Sat
        )
        val c = bodyClock(nights, today, zone = zone)!!
        assertEquals(4, c.nights)
        assertEquals(0, c.bedtimeMin)
        assertEquals(7 * 60 + 30, c.wakeMin)
        assertTrue(c.driftMin in 30..40)
    }

    @Test fun weekendShiftAndSuggestedBedtime() {
        val nights = listOf(
            night(LocalDate.of(2026, 12, 9), 23, 0, 450), // Wed: mid 02:45, wake 06:30
            night(LocalDate.of(2026, 12, 10), 23, 0, 450), // Thu
            night(LocalDate.of(2026, 12, 12), 0, 30, 450), // Sat: mid 04:15
            night(LocalDate.of(2026, 12, 13), 0, 30, 450) // Sun
        )
        val c = bodyClock(nights, today, zone = zone)!!
        assertEquals(90, c.weekendShiftMin)
        // Weekday wake 06:30, minus 8 h, minus 15 min to fall asleep.
        assertEquals(22 * 60 + 15, c.suggestedBedtimeMin)
    }

    @Test fun weekendShiftNeedsBothKinds() {
        val weekdays = (8..11).map { night(LocalDate.of(2026, 12, it), 23, 0, 450) }
        assertNull(bodyClock(weekdays, today, zone = zone)!!.weekendShiftMin)
    }

    @Test fun tagsCompareTaggedNightsWithTheRest() {
        val nights = (1..8).map { night(today.minusDays(it.toLong()), 23, 0, if (it <= 3) 360 else 480) }
        val tags = (1..3).associate { today.minusDays(it.toLong()) to setOf("Late coffee") } +
            (today.minusDays(30) to setOf("Alcohol")) // no night recorded that day
        val effects = tagEffects(nights, tags)
        assertEquals(1, effects.size)
        val e = effects.single()
        assertEquals("Late coffee", e.tag)
        assertEquals(3, e.taggedNights)
        assertEquals(5, e.otherNights)
        assertEquals(-120, e.differenceMin)
        assertTrue(e.comparable)
    }

    @Test fun twoTaggedNightsAreNotEnoughToCompare() {
        val nights = (1..6).map { night(today.minusDays(it.toLong()), 23, 0, 450) }
        val tags = mapOf(today.minusDays(1) to setOf("Alcohol"), today.minusDays(2) to setOf("Alcohol"))
        assertFalse(tagEffects(nights, tags).single().comparable)
    }

    @Test fun stageBlocksJoinNeighboursOfTheSameStage() {
        val m = 60_000L
        val spans = listOf(
            SleepStageSpan(0, 10 * m, SleepStage.LIGHT),
            SleepStageSpan(30 * m, 50 * m, SleepStage.DEEP),
            SleepStageSpan(10 * m, 30 * m, SleepStage.LIGHT),
            SleepStageSpan(50 * m, 60 * m, SleepStage.DEEP),
            SleepStageSpan(60 * m, 70 * m, SleepStage.LIGHT)
        )
        val n = SleepNight(LocalDate.of(2026, 12, 15), 0, 70 * m, spans, deepMin = 30, lightMin = 40, remMin = 0, awakeMin = 0)
        assertEquals(
            listOf(
                SleepStageSpan(0, 30 * m, SleepStage.LIGHT),
                SleepStageSpan(30 * m, 60 * m, SleepStage.DEEP),
                SleepStageSpan(60 * m, 70 * m, SleepStage.LIGHT)
            ),
            stageBlocks(n)
        )
    }

    @Test fun autoTagsComeFromTheDayBeforeAndTheBedtime() {
        val early = night(today, 22, 30, 480)
        val late = night(today.minusDays(1), 0, 40, 400)
        val steps = mapOf(today.minusDays(1) to 9_000, today.minusDays(2) to 3_000)
        val workout = early.startMs - 3 * 3_600_000L
        val tags = autoSleepTags(listOf(early, late), steps, stepGoal = 8_000, workoutStarts = listOf(workout), zone = zone)
        assertEquals(setOf("Step goal", "Workout"), tags[today])
        assertEquals(setOf("Bed after midnight"), tags[today.minusDays(1)])
    }

    @Test fun aWorkoutAfterBedOrOverADayBeforeDoesNotCount() {
        val n = night(today, 23, 0, 480)
        val tags = autoSleepTags(listOf(n), emptyMap(), stepGoal = 8_000, workoutStarts = listOf(n.startMs, n.startMs - 25 * 3_600_000L), zone = zone)
        assertEquals(emptySet<String>(), tags[today])
    }

    @Test fun wellbeingAveragesTheCappedParts() {
        val n = night(today, 23, 0, 360) // 75% of 8 h
        val resting = (1..14L).associate { today.minusDays(it) to 60 } + (today to 62) // 2 bpm over: 80
        val w = wellbeing(today, listOf(n), mapOf(today to 12_000), resting, sleepGoalMin = 480, stepGoal = 8_000)
        assertEquals(Wellbeing(score = 85, sleep = 75, steps = 100, heart = 80), w)
    }

    @Test fun wellbeingReasonNamesWhatPulled() {
        assertEquals("Pulled up by steps, down by sleep", wellbeingReason(Wellbeing(85, sleep = 75, steps = 100, heart = 82)))
        assertEquals("Pulled up by sleep and steps, down by resting heart rate", wellbeingReason(Wellbeing(80, 95, 95, 50)))
        assertEquals("All parts about even", wellbeingReason(Wellbeing(80, 81, 79, null)))
        assertEquals("Only steps so far", wellbeingReason(Wellbeing(50, null, 50, null)))
    }

    @Test fun wellbeingSkipsPartsWithoutData() {
        val resting = mapOf(today to 55, today.minusDays(1) to 60) // too few earlier readings
        assertEquals(Wellbeing(50, null, 50, null), wellbeing(today, emptyList(), mapOf(today to 4_000), resting, 480, 8_000))
        assertNull(wellbeing(today, emptyList(), emptyMap(), emptyMap(), 480, 8_000))
    }
}
