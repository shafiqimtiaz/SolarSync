package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import java.time.LocalDate

/** The last 7 days boiled down for the Insights screen, with the 7 days before for comparison. */
data class WeekInsight(
    val steps: Int,
    val daysWithData: Int,
    val activeMinutes: Int,
    val goalDays: Int,
    val bestDay: LocalDate?,
    val bestSteps: Int,
    val resting: Int?,
    val previousResting: Int?,
    val streak: Int,
    /** One sentence each about steps, active minutes and resting heart rate. */
    val notes: List<String>
)

/** Totals, goal days, best day and streak for the 7 days up to and including [today]. */
fun weekInsight(summaries: List<DailySummaryEntity>, today: LocalDate, goal: Int): WeekInsight {
    val comparison = compareWeeks(summaries, today)
    val stepsByDate = HashMap<LocalDate, Int>(summaries.size * 2)
    summaries.forEach { s ->
        runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { stepsByDate[it] = s.totalSteps }
    }
    val from = today.minusDays(6)
    val week = periodStats(stepsByDate, from, today, goal)
    val notes = if (week.daysWithData == 0) {
        emptyList()
    } else {
        listOfNotNull(
            stepsSentence(comparison),
            activeSentence(comparison),
            restingSentence(comparison)
        )
    }
    return WeekInsight(
        steps = week.totalSteps,
        daysWithData = week.daysWithData,
        activeMinutes = comparison.thisWeek.activeMinutes,
        goalDays = week.daysGoalMet,
        bestDay = week.bestDay,
        bestSteps = week.bestSteps,
        resting = comparison.thisWeek.avgResting,
        previousResting = comparison.lastWeek.avgResting,
        streak = goalStreak(stepsByDate, goal, today),
        notes = notes
    )
}
