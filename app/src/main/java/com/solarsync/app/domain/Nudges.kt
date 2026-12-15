package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.StepEntity
import com.solarsync.app.data.entity.WorkoutEntity
import java.time.LocalDate
import kotlin.math.roundToInt

// ---- Streaks ----

/** Steps per day from the daily summaries, with today's live count when it is higher. */
fun stepsByDate(summaries: List<DailySummaryEntity>, today: LocalDate, todaySteps: Int): Map<LocalDate, Int> {
    val map = summaries.mapNotNull { s -> runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { it to s.totalSteps } }.toMap()
    return map + (today to maxOf(map[today] ?: 0, todaySteps))
}

/** Nights in a row asleep at least [goalMin], ending on the night that ended today, or yesterday's if today has none. */
fun sleepStreak(nights: List<SleepNight>, goalMin: Int, today: LocalDate): Int {
    val asleep = nights.groupBy { it.date }.mapValues { (_, n) -> n.sumOf { it.asleepMin } }
    var day = if (asleep.containsKey(today)) today else today.minusDays(1)
    var count = 0
    while ((asleep[day] ?: 0) >= goalMin) {
        count++
        day = day.minusDays(1)
    }
    return count
}

// ---- Bedtime ----

/** True from [leadMin] minutes before [bedtimeMin] until bedtime; minutes after midnight, across midnight too. */
fun inBedtimeWindow(nowMin: Int, bedtimeMin: Int, leadMin: Int = BEDTIME_LEAD_MIN): Boolean {
    val before = Math.floorMod(bedtimeMin - nowMin, MINUTES_IN_DAY)
    return before in 1..leadMin
}

const val BEDTIME_LEAD_MIN = 30
private const val MINUTES_IN_DAY = 24 * 60

// ---- Weekly recap ----

/** Two short lines: steps against the week before, and average sleep. Null without a week of steps. */
fun weeklyRecap(
    summaries: List<DailySummaryEntity>,
    nights: List<SleepNight>,
    today: LocalDate
): List<String>? {
    val c = compareWeeks(summaries, today)
    if (c.thisWeek.daysWithData == 0) return null
    val steps = buildString {
        append("${formatCount(c.thisWeek.steps)} steps")
        if (c.lastWeek.steps > 0) {
            val pct = ((c.thisWeek.steps - c.lastWeek.steps) * 100.0 / c.lastWeek.steps).roundToInt()
            append(if (pct >= 0) ", up $pct%" else ", down ${-pct}%")
        }
    }
    val from = today.minusDays(6)
    val week = nights.filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
    val sleep = if (week.isEmpty()) null else "${compactDuration(week.sumOf { it.asleepMin } / week.size)} sleep a night"
    return listOfNotNull(steps, sleep)
}

// ---- Charge ----

/** Warn under this many days left. */
const val CHARGE_WARN_DAYS = 2f

fun needsCharge(daysLeft: Float?): Boolean = daysLeft != null && daysLeft < CHARGE_WARN_DAYS

// ---- Walks ----

/** An hour with enough steps to have been a walk. */
data class WalkCandidate(val startMs: Long, val steps: Int)

const val WALK_MIN_STEPS = 2000

/**
 * Hours with at least [minSteps] steps that no workout overlaps and that were not dismissed, newest first.
 * [hours] are the watch's hourly rows; each covers [timestamp, timestamp + 1 h).
 */
fun walkCandidates(
    hours: List<StepEntity>,
    workouts: List<WorkoutEntity>,
    dismissed: Set<Long>,
    minSteps: Int = WALK_MIN_STEPS
): List<WalkCandidate> = hours
    .filter { it.steps >= minSteps && it.timestamp !in dismissed }
    .filter { h ->
        val end = h.timestamp + HOUR_MS
        workouts.none { w -> w.startTime < end && (w.endTime ?: Long.MAX_VALUE) > h.timestamp }
    }
    .sortedByDescending { it.timestamp }
    .map { WalkCandidate(it.timestamp, it.steps) }

private const val HOUR_MS = 60L * 60 * 1000
