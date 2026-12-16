package com.solarsync.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A day that stood out from the weeks around it, and why, in plain words. */
data class OffPatternDay(val date: LocalDate, val reasons: List<String>)

/** Days needed in the baseline before anything is called unusual. */
private const val MIN_BASELINE_DAYS = 7

/** How many standard deviations from the usual counts as unusual. */
private const val OFF_PATTERN_Z = 2.0

/**
 * The days of the last [recentDays] whose steps, time asleep or bedtime sit far from the other days of the
 * last [windowDays]. Today's steps are left out because the day is not over. Newest first.
 */
fun offPatternDays(
    steps: Map<LocalDate, Int>,
    nights: List<SleepNight>,
    today: LocalDate,
    recentDays: Int = 7,
    windowDays: Int = 28,
    zone: ZoneId = ZoneId.systemDefault()
): List<OffPatternDay> {
    val from = today.minusDays(windowDays - 1L)
    val inWindow = { d: LocalDate -> !d.isBefore(from) && !d.isAfter(today) }
    val stepDays = steps.filter { (d, s) -> inWindow(d) && d != today && s > 0 }
    val sleep = nights.groupBy { it.date }.mapValues { (_, n) -> n.maxBy { it.asleepMin } }.filterKeys(inWindow)
    val bedtimes = sleep.mapValues { (_, n) -> minutesFromNoon(n.startMs, zone) }
    val asleep = sleep.mapValues { (_, n) -> n.asleepMin }

    fun unusual(values: Map<LocalDate, Int>, day: LocalDate, minSpread: Double): Pair<Double, Double>? {
        val x = values[day] ?: return null
        val others = values.filterKeys { it != day }.values
        if (others.size < MIN_BASELINE_DAYS) return null
        val mean = others.average()
        val sd = maxOf(sqrt(others.sumOf { (it - mean) * (it - mean) } / (others.size - 1)), minSpread)
        val z = (x - mean) / sd
        return if (abs(z) >= OFF_PATTERN_Z) z to mean else null
    }

    return (0 until recentDays).map { today.minusDays(it.toLong()) }.mapNotNull { day ->
        val reasons = listOfNotNull(
            unusual(stepDays, day, 1500.0)?.let { (z, mean) ->
                "${formatCount(stepDays.getValue(day))} steps, ${if (z < 0) "far below" else "far above"} your usual ${formatCount(mean.roundToInt())}"
            },
            unusual(asleep, day, 30.0)?.let { (z, mean) ->
                "${hm(asleep.getValue(day))} asleep, ${if (z < 0) "well under" else "well over"} your usual ${hm(mean.roundToInt())}"
            },
            unusual(bedtimes, day, 30.0)?.let { (z, mean) ->
                val shift = abs(bedtimes.getValue(day) - mean).roundToInt()
                "to bed ${hm(shift)} ${if (z < 0) "earlier" else "later"} than usual"
            }
        )
        if (reasons.isEmpty()) null else OffPatternDay(day, reasons)
    }
}

/**
 * A short recap of the 7 days up to [today] in plain words: steps against the week before, goal days and the
 * best day, sleep against the goal and the sleep debt, how steady bedtimes were, and any day that stood out.
 */
fun weeklyStory(
    steps: Map<LocalDate, Int>,
    nights: List<SleepNight>,
    today: LocalDate,
    stepGoal: Int,
    sleepGoalMin: Int = SLEEP_GOAL_MIN,
    zone: ZoneId = ZoneId.systemDefault()
): List<String> {
    val week = (0..6).map { today.minusDays(it.toLong()) }
    val before = (7..13).map { today.minusDays(it.toLong()) }
    val weekSteps = week.mapNotNull { d -> steps[d]?.takeIf { it > 0 }?.let { d to it } }
    val beforeSteps = before.sumOf { steps[it] ?: 0 }
    val lines = ArrayList<String>()

    if (weekSteps.isEmpty()) {
        lines += "No steps were recorded this week."
    } else {
        val total = weekSteps.sumOf { it.second }
        val change = if (beforeSteps > 0) ((total - beforeSteps) * 100.0 / beforeSteps).roundToInt() else null
        lines += "You walked ${formatCount(total)} steps" + when {
            change == null -> "."
            abs(change) < 5 -> ", about the same as the week before."
            change > 0 -> ", $change% more than the week before."
            else -> ", ${-change}% fewer than the week before."
        }
        val goalDays = weekSteps.count { it.second >= stepGoal }
        val (bestDay, bestSteps) = weekSteps.maxBy { it.second }
        lines += "You reached your step goal on $goalDays of 7 days, and ${dayName(bestDay, today)} was your best day " +
            "with ${formatCount(bestSteps)}."
    }

    val debt = sleepDebt(nights, today, sleepGoalMin)
    if (debt.nights == 0) {
        lines += "No sleep was recorded this week."
    } else {
        val recorded = nights.groupBy { it.date }.filterKeys { it in week }.values.map { n -> n.maxOf { it.asleepMin } }
        val avg = recorded.average().roundToInt()
        lines += "You slept ${hm(avg)} a night on average" + when {
            avg >= sleepGoalMin -> ", meeting your ${compactDuration(sleepGoalMin)} goal."
            else -> ", ${hm(sleepGoalMin - avg)} under your ${compactDuration(sleepGoalMin)} goal, for ${hm(debt.debtMin)} of sleep debt."
        }
        bodyClock(nights, today, sleepGoalMin, days = 7, zone = zone)?.let { clock ->
            lines += when {
                clock.driftMin <= 30 -> "Your sleep timing was steady, within about ${clock.driftMin} minutes night to night."
                else -> "Your sleep timing moved around by about ${hm(clock.driftMin)} from night to night."
            }
        }
    }

    val odd = offPatternDays(steps, nights, today, zone = zone)
    when (odd.size) {
        0 -> {}
        1 -> lines += "${dayName(odd[0].date, today).replaceFirstChar { it.uppercase() }} stood out: ${odd[0].reasons.first()}."
        else -> lines += "${odd.size} days stood out from your usual pattern; see Off-pattern days below."
    }
    return lines
}

/** The longest run of hours with almost no steps, as [hours] starting at [startHour]. */
data class SittingStreak(val startHour: Int, val hours: Int)

/**
 * The longest run of consecutive hours from [fromHour] up to (not including) [toHour] with fewer than
 * [threshold] steps each, from hourly step totals keyed by hour. An hour with no record counts as no steps.
 * Null when no run is at least [minHours] long.
 */
fun longestSittingStreak(
    hourly: Map<Int, Int>,
    fromHour: Int,
    toHour: Int,
    threshold: Int = 100,
    minHours: Int = 2
): SittingStreak? {
    var best: SittingStreak? = null
    var start = -1
    for (h in fromHour..toHour) {
        val still = h < toHour && (hourly[h] ?: 0) < threshold
        if (still && start < 0) start = h
        if (!still && start >= 0) {
            val len = h - start
            if (len >= minHours && len > (best?.hours ?: 0)) best = SittingStreak(start, len)
            start = -1
        }
    }
    return best
}

private fun minutesFromNoon(ms: Long, zone: ZoneId): Int {
    val t = Instant.ofEpochMilli(ms).atZone(zone)
    val m = t.hour * 60 + t.minute
    return if (m < 12 * 60) m + 24 * 60 else m
}

/** "6h 20m", "45m". */
private fun hm(minutes: Int): String = if (minutes < 60) "${minutes}m" else "${minutes / 60}h ${minutes % 60}m"

private fun dayName(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "today"
    today.minusDays(1) -> "yesterday"
    else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
}
