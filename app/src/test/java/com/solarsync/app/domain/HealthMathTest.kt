package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.MinuteStepEntity
import com.solarsync.app.data.entity.WorkoutEntity
import com.solarsync.app.export.csvField
import com.solarsync.app.export.csvLine
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class HealthMathTest {

    private val today = LocalDate.of(2026, 12, 9)

    // ---- distance and calories ----

    @Test
    fun distanceUsesStrideOfHeightTimes0415() {
        // 170 cm -> 70.55 cm stride; 10,000 steps -> 7.055 km
        assertEquals(0.7055, strideMeters(170), 1e-9)
        assertEquals(7.055, distanceKm(10_000, 170), 1e-9)
    }

    @Test
    fun distanceTextFollowsUnitSetting() {
        assertEquals("7.1" to "km", distanceText(10_000, 170, metric = true))
        assertEquals("4.4" to "mi", distanceText(10_000, 170, metric = false))
        assertEquals("0.0" to "km", distanceText(0, 170, metric = true))
    }

    @Test
    fun caloriesScaleWithWeight() {
        assertEquals(400, caloriesKcal(10_000, 70))
        assertEquals(571, caloriesKcal(10_000, 100))
        assertEquals(0, caloriesKcal(0, 70))
    }

    // ---- zones ----

    @Test
    fun maxHeartRateIsTanaka() {
        assertEquals(187, maxHeartRate(30))
        assertEquals(173, maxHeartRate(50))
    }

    @Test
    fun zoneBoundariesAreInclusiveAtTheLowEnd() {
        val max = 200
        assertNull(zoneFor(99, max))
        assertEquals(HrZone.LIGHT, zoneFor(100, max))
        assertEquals(HrZone.LIGHT, zoneFor(119, max))
        assertEquals(HrZone.MODERATE, zoneFor(120, max))
        assertEquals(HrZone.HARD, zoneFor(140, max))
        assertEquals(HrZone.VERY_HARD, zoneFor(160, max))
        assertEquals(HrZone.MAX, zoneFor(180, max))
        assertEquals(HrZone.MAX, zoneFor(205, max))
    }

    @Test
    fun zoneBpmRangesDoNotOverlap() {
        val max = 187
        assertEquals(94 to 112, zoneBpmRange(HrZone.LIGHT, max))
        assertEquals(113 to 130, zoneBpmRange(HrZone.MODERATE, max))
        assertEquals(169 to null, zoneBpmRange(HrZone.MAX, max))
        // The last bpm of a zone is in that zone, the next one is in the next zone.
        assertEquals(HrZone.LIGHT, zoneFor(112, max))
        assertEquals(HrZone.MODERATE, zoneFor(113, max))
    }

    @Test
    fun zoneMinutesCountTenPerHistoryReadingAndIgnoreLive() {
        val readings = listOf(
            HeartRateEntity(1, 60, 1),   // below 50%
            HeartRateEntity(2, 100, 1),  // light
            HeartRateEntity(3, 105, 1),  // light
            HeartRateEntity(4, 135, 1),  // moderate (max 187: 113-130 is moderate, 131-149 hard)
            HeartRateEntity(5, 190, 0),  // live: ignored
            HeartRateEntity(6, 180, 1)   // max
        )
        val minutes = zoneMinutes(readings, 187)
        assertEquals(20, minutes[HrZone.LIGHT])
        assertEquals(0, minutes[HrZone.MODERATE])
        assertEquals(10, minutes[HrZone.HARD])
        assertEquals(0, minutes[HrZone.VERY_HARD])
        assertEquals(10, minutes[HrZone.MAX])
    }

    @Test
    fun zoneMinutesIsZeroEverywhereWithoutReadings() {
        assertTrue(zoneMinutes(emptyList(), 187).values.all { it == 0 })
        assertEquals(HrZone.entries.size, zoneMinutes(emptyList(), 187).size)
    }

    // ---- resting HR ----

    @Test
    fun unusualRestingIsBelow40OrAbove100() {
        assertFalse(isUnusualResting(0))
        assertTrue(isUnusualResting(39))
        assertFalse(isUnusualResting(40))
        assertFalse(isUnusualResting(100))
        assertTrue(isUnusualResting(101))
    }

    @Test
    fun restingComparisonSentences() {
        assertEquals("2 bpm lower than your average over the previous 7 days.", restingComparison(56, 58))
        assertEquals("3 bpm higher than your average over the previous 7 days.", restingComparison(61, 58))
        assertEquals("Same as your average over the previous 7 days.", restingComparison(58, 58))
        assertNull(restingComparison(0, 58))
        assertNull(restingComparison(58, null))
    }

    // ---- streak ----

    @Test
    fun streakCountsBackFromTodayWhenTodayIsMet() {
        val steps = mapOf(today to 9000, today.minusDays(1) to 8000, today.minusDays(2) to 12000, today.minusDays(3) to 100)
        assertEquals(3, goalStreak(steps, 8000, today))
    }

    @Test
    fun streakEndsYesterdayWhenTodayIsNotMetYet() {
        val steps = mapOf(today to 1200, today.minusDays(1) to 8000, today.minusDays(2) to 9000)
        assertEquals(2, goalStreak(steps, 8000, today))
    }

    @Test
    fun streakIsZeroWhenYesterdayWasMissedAndTodayNotMet() {
        val steps = mapOf(today to 100, today.minusDays(2) to 9000)
        assertEquals(0, goalStreak(steps, 8000, today))
    }

    @Test
    fun streakBreaksOnAMissingDay() {
        val steps = mapOf(today to 9000, today.minusDays(2) to 9000)
        assertEquals(1, goalStreak(steps, 8000, today))
    }

    @Test
    fun streakIsZeroWithNoDataOrNoGoal() {
        assertEquals(0, goalStreak(emptyMap(), 8000, today))
        assertEquals(0, goalStreak(mapOf(today to 5), 0, today))
    }

    // ---- periods ----

    @Test
    fun periodStatsSummariseAWeek() {
        val steps = mapOf(
            today to 9000, today.minusDays(1) to 6000, today.minusDays(2) to 12000,
            today.minusDays(4) to 8000, today.minusDays(20) to 99999 // outside the window
        )
        val stats = periodStats(steps, today.minusDays(6), today, 8000)
        assertEquals(35_000, stats.totalSteps)
        assertEquals(7, stats.dayCount)
        assertEquals(4, stats.daysWithData)
        assertEquals(8750, stats.dailyAverage)
        assertEquals(12_000, stats.bestSteps)
        assertEquals(today.minusDays(2), stats.bestDay)
        assertEquals(3, stats.daysGoalMet)
    }

    @Test
    fun periodStatsHandleNoData() {
        val stats = periodStats(emptyMap(), today.minusDays(6), today, 8000)
        assertEquals(0, stats.totalSteps)
        assertEquals(0, stats.dailyAverage)
        assertNull(stats.bestDay)
        assertEquals(0, stats.daysGoalMet)
    }

    // ---- week comparison ----

    private fun summary(daysAgo: Int, steps: Int, active: Int = steps / 100, resting: Int = 0) = DailySummaryEntity(
        date = today.minusDays(daysAgo.toLong()).toString(),
        totalSteps = steps, avgHeartRate = 70f, maxHeartRate = 120, minHeartRate = 50,
        activeMinutes = active, lastUpdated = 0L, restingHeartRate = resting
    )

    @Test
    fun weekComparisonSplitsTheLast14Days() {
        val summaries = listOf(
            summary(0, 10_000, resting = 56), summary(3, 8_000, resting = 58),     // this week: 18,000 steps
            summary(7, 7_000, resting = 60), summary(10, 8_860, resting = 60),     // week before: 15,860 steps
            summary(14, 50_000)                                                    // too old
        )
        val c = compareWeeks(summaries, today)
        assertEquals(18_000, c.thisWeek.steps)
        assertEquals(15_860, c.lastWeek.steps)
        assertEquals(57, c.thisWeek.avgResting)
        assertEquals(60, c.lastWeek.avgResting)
        assertEquals("You walked 2,140 more steps than the week before.", stepsSentence(c))
        assertEquals("Your resting heart rate averaged 57 bpm, 3 lower than the week before.", restingSentence(c))
    }

    @Test
    fun weekSentencesForFewerAndSame() {
        val fewer = compareWeeks(listOf(summary(0, 1_000, 10), summary(8, 4_000, 40)), today)
        assertEquals("You walked 3,000 fewer steps than the week before.", stepsSentence(fewer))
        assertEquals("You were active 30 minutes less than the week before.", activeSentence(fewer))
        val same = compareWeeks(listOf(summary(0, 4_000, 40), summary(8, 4_000, 40)), today)
        assertEquals("You walked the same number of steps as the week before.", stepsSentence(same))
        assertEquals("You were active for the same time as the week before.", activeSentence(same))
    }

    @Test
    fun weekSentencesWithoutAWeekBefore() {
        val c = compareWeeks(listOf(summary(0, 4_000, 40, resting = 58)), today)
        assertEquals("No steps recorded in the week before to compare with.", stepsSentence(c))
        assertEquals("Your resting heart rate averaged 58 bpm.", restingSentence(c))
        assertNull(restingSentence(compareWeeks(emptyList(), today)))
    }

    // ---- calendar ----

    @Test
    fun monthGridStartsOnMondayAndPadsWeeks() {
        // December 2026 starts on a Tuesday and has 31 days.
        val grid = monthGrid(YearMonth.of(2026, 12))
        assertEquals(5, grid.size)
        assertTrue(grid.all { it.size == 7 })
        assertNull(grid[0][0])
        assertEquals(LocalDate.of(2026, 12, 1), grid[0][1])
        assertEquals(LocalDate.of(2026, 12, 31), grid[4][3])
        assertEquals(31, grid.flatten().filterNotNull().size)
    }

    @Test
    fun monthGridWhenMonthStartsOnMonday() {
        val grid = monthGrid(YearMonth.of(2026, 6)) // 1 June 2026 is a Monday
        assertEquals(LocalDate.of(2026, 6, 1), grid[0][0])
        assertEquals(5, grid.size)
    }

    // ---- workouts ----

    @Test
    fun workoutStatsUseReadingsAndStepsBetweenStartAndEnd() {
        val w = WorkoutEntity(id = 1, startTime = 1_000_000, endTime = 1_000_000 + 30 * 60_000L, sportKind = 1, sportName = "Run")
        val hr = listOf(
            HeartRateEntity(w.startTime - 1, 200, 0),
            HeartRateEntity(w.startTime + 60_000, 120, 0),
            HeartRateEntity(w.startTime + 120_000, 160, 0),
            HeartRateEntity(w.endTime!! + 1, 200, 0)
        )
        val steps = listOf(
            MinuteStepEntity(w.startTime - 60_000, 50),
            MinuteStepEntity(w.startTime + 60_000, 100),
            MinuteStepEntity(w.startTime + 120_000, 110)
        )
        val stats = workoutStats(w, hr, steps, nowMs = 0)
        assertEquals(30, stats.durationMin)
        assertEquals(140, stats.avgHr)
        assertEquals(160, stats.maxHr)
        assertEquals(210, stats.steps)
        assertFalse(stats.inProgress)
    }

    @Test
    fun workoutStatsWithoutReadingsOrEnd() {
        val w = WorkoutEntity(id = 2, startTime = 0, endTime = null, sportKind = 1, sportName = "Walk")
        val stats = workoutStats(w, emptyList(), emptyList(), nowMs = 5 * 60_000L)
        assertEquals(5, stats.durationMin)
        assertNull(stats.avgHr)
        assertNull(stats.maxHr)
        assertTrue(stats.inProgress)
    }

    @Test
    fun durationText() {
        assertEquals("45 min", durationText(45))
        assertEquals("1 h", durationText(60))
        assertEquals("1 h 5 min", durationText(65))
    }

    // ---- time ----

    @Test
    fun relativeTime() {
        val now = 10_000_000_000L
        assertEquals("just now", relativeTimeText(now, now - 20_000))
        assertEquals("4 min ago", relativeTimeText(now, now - 4 * 60_000L))
        assertEquals("2 h ago", relativeTimeText(now, now - 150 * 60_000L))
        assertEquals("3 d ago", relativeTimeText(now, now - 3 * 24 * 3_600_000L))
        assertEquals("just now", relativeTimeText(now, now + 5_000)) // clock skew
    }

    // ---- CSV ----

    @Test
    fun csvFieldsAreQuotedOnlyWhenNeeded() {
        assertEquals("plain", csvField("plain"))
        assertEquals("\"a,b\"", csvField("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", csvField("say \"hi\""))
        assertEquals("a,,3", csvLine("a", null, 3))
    }

    // ---- insights ----

    @Test
    fun weekInsightTotalsGoalsBestDayAndStreak() {
        fun summary(daysAgo: Long, steps: Int) = DailySummaryEntity(
            date = today.minusDays(daysAgo).toString(),
            totalSteps = steps, avgHeartRate = 70f, maxHeartRate = 120, minHeartRate = 60,
            activeMinutes = 30, lastUpdated = 0L, restingHeartRate = 55
        )
        val summaries = listOf(
            summary(0, 9000), summary(1, 5000), summary(2, 10_000),
            summary(3, 5000), summary(4, 5000), summary(5, 5000), summary(6, 5000)
        )
        val insight = weekInsight(summaries, today, goal = 8000)
        assertEquals(44_000, insight.steps)
        assertEquals(7, insight.daysWithData)
        assertEquals(2, insight.goalDays)
        assertEquals(today.minusDays(2), insight.bestDay)
        assertEquals(10_000, insight.bestSteps)
        assertEquals(1, insight.streak)
        assertEquals(55, insight.resting)
        assertEquals(3, insight.notes.size)
    }

    @Test
    fun weekInsightWithoutDataHasNoNotes() {
        val insight = weekInsight(emptyList(), today, goal = 8000)
        assertEquals(0, insight.steps)
        assertEquals(0, insight.daysWithData)
        assertNull(insight.bestDay)
        assertNull(insight.resting)
        assertTrue(insight.notes.isEmpty())
    }

    @Test
    fun weekChangeNeedsBothWeeks() {
        assertEquals("+1,030 vs week before", weekChangeText(1_330, 300))
        assertEquals("−3 vs week before", weekChangeText(57, 60))
        assertEquals("Same as week before", weekChangeText(57, 57))
        assertNull(weekChangeText(57, null))
        assertNull(weekChangeText(null, 57))
    }
}
