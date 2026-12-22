package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.MinuteStepEntity
import com.solarsync.app.data.entity.WorkoutEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

// Pure calculations behind the screens. Nothing here touches Android, Room or the clock.

fun formatCount(n: Int): String = String.format(Locale.US, "%,d", n)

/** Day / Week / Month switch on the Heart and Steps screens. */
enum class StatsRange(val label: String, val days: Int) {
    DAY("Day", 1), WEEK("Week", 7), MONTH("Month", 30);

    companion object {
        /** The range called [name], or [DAY] for anything unknown (e.g. restored state from another version). */
        fun fromName(name: String?): StatsRange = entries.firstOrNull { it.name == name } ?: DAY
    }
}

fun LocalDate.startMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atStartOfDay(zone).toInstant().toEpochMilli()
fun LocalDate.endMillis(zone: ZoneId = ZoneId.systemDefault()): Long = plusDays(1).startMillis(zone) - 1

// ---- Distance and calories (estimates) ----

private const val STRIDE_PER_HEIGHT = 0.415
private const val KM_TO_MILES = 0.621371

/** Walking stride: height × 0.415. */
fun strideMeters(heightCm: Int): Double = heightCm * STRIDE_PER_HEIGHT / 100.0

fun distanceKm(steps: Int, heightCm: Int): Double = steps * strideMeters(heightCm) / 1000.0

/** kcal = steps × 0.04 × (weight ÷ 70). */
fun caloriesKcal(steps: Int, weightKg: Int): Int = (steps * 0.04 * (weightKg / 70.0)).roundToInt()

/** Distance as shown on screen: ("4.6", "km") or ("2.9", "mi"). */
fun distanceText(steps: Int, heightCm: Int, metric: Boolean): Pair<String, String> {
    val km = distanceKm(steps, heightCm)
    return if (metric) {
        String.format(Locale.US, "%.1f", km) to "km"
    } else {
        String.format(Locale.US, "%.1f", km * KM_TO_MILES) to "mi"
    }
}

// ---- Heart-rate zones ----

enum class HrZone(val label: String, val fromPercent: Int, val toPercent: Int?) {
    LIGHT("Light", 50, 60),
    MODERATE("Moderate", 60, 70),
    HARD("Hard", 70, 80),
    VERY_HARD("Very hard", 80, 90),
    MAX("Max", 90, null)
}

/** Tanaka: 208 − 0.7 × age. */
fun maxHeartRate(age: Int): Int = (208 - 0.7 * age).roundToInt()

fun zoneFor(bpm: Int, maxHr: Int): HrZone? =
    HrZone.entries.lastOrNull { bpm * 100 >= it.fromPercent * maxHr }

/** Lowest and highest bpm of a zone; the top zone has no upper end. */
fun zoneBpmRange(zone: HrZone, maxHr: Int): Pair<Int, Int?> {
    val from = ceil(zone.fromPercent * maxHr / 100.0).toInt()
    val to = zone.toPercent?.let { ceil(it * maxHr / 100.0).toInt() - 1 }
    return from to to
}

const val MINUTES_PER_HISTORY_READING = 10

/** Minutes per zone. Each history reading stands for 10 minutes; live readings are ignored. */
fun zoneMinutes(readings: List<HeartRateEntity>, maxHr: Int): Map<HrZone, Int> {
    val result = HrZone.entries.associateWith { 0 }.toMutableMap()
    readings.filter { it.source != 0 && it.bpm > 0 }.forEach { reading ->
        zoneFor(reading.bpm, maxHr)?.let { result[it] = result.getValue(it) + MINUTES_PER_HISTORY_READING }
    }
    return result
}

// ---- Resting heart rate ----

fun isUnusualResting(bpm: Int): Boolean = bpm in 1..39 || bpm > 100

const val PREVIOUS_7_DAYS = "your average over the previous 7 days"

/** "2 bpm lower than ..." against an earlier average; null if there is nothing to compare. */
fun restingComparison(resting: Int, previousAverage: Int?, against: String = PREVIOUS_7_DAYS): String? {
    if (resting <= 0 || previousAverage == null || previousAverage <= 0) return null
    val diff = resting - previousAverage
    return when {
        diff == 0 -> "Same as $against."
        diff < 0 -> "${abs(diff)} bpm lower than $against."
        else -> "$diff bpm higher than $against."
    }
}

// ---- Step goal streak ----

/** Days in a row with steps >= goal, ending today if today is met, otherwise yesterday. */
fun goalStreak(stepsByDate: Map<LocalDate, Int>, goal: Int, today: LocalDate): Int {
    if (goal <= 0) return 0
    var day = if ((stepsByDate[today] ?: 0) >= goal) today else today.minusDays(1)
    var count = 0
    while ((stepsByDate[day] ?: 0) >= goal) {
        count++
        day = day.minusDays(1)
    }
    return count
}

// ---- Periods ----

data class PeriodStats(
    val totalSteps: Int,
    val dayCount: Int,
    val daysWithData: Int,
    val dailyAverage: Int,
    val bestDay: LocalDate?,
    val bestSteps: Int,
    val daysGoalMet: Int
)

/** Totals for from..to (inclusive). The average covers days that have steps recorded. */
fun periodStats(stepsByDate: Map<LocalDate, Int>, from: LocalDate, to: LocalDate, goal: Int): PeriodStats {
    val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
    val values = days.map { it to (stepsByDate[it] ?: 0) }
    val withData = values.filter { it.second > 0 }
    val best = withData.maxByOrNull { it.second }
    return PeriodStats(
        totalSteps = values.sumOf { it.second },
        dayCount = days.size,
        daysWithData = withData.size,
        dailyAverage = if (withData.isEmpty()) 0 else withData.sumOf { it.second } / withData.size,
        bestDay = best?.first,
        bestSteps = best?.second ?: 0,
        daysGoalMet = if (goal > 0) values.count { it.second >= goal } else 0
    )
}

data class WeekTotals(val steps: Int, val activeMinutes: Int, val avgResting: Int?, val daysWithData: Int)

fun weekTotals(summaries: List<DailySummaryEntity>, from: LocalDate, to: LocalDate): WeekTotals {
    val inRange = summaries.filter { s ->
        val d = s.date.toLocalDateOrNull()
        d != null && !d.isBefore(from) && !d.isAfter(to)
    }
    val resting = inRange.map { it.restingHeartRate }.filter { it > 0 }
    return WeekTotals(
        steps = inRange.sumOf { it.totalSteps },
        activeMinutes = inRange.sumOf { it.activeMinutes },
        avgResting = if (resting.isEmpty()) null else resting.average().roundToInt(),
        daysWithData = inRange.count { it.totalSteps > 0 || it.avgHeartRate > 0f }
    )
}

data class WeekComparison(val thisWeek: WeekTotals, val lastWeek: WeekTotals)

/** The 7 days up to and including [today] against the 7 days before them. */
fun compareWeeks(summaries: List<DailySummaryEntity>, today: LocalDate) = WeekComparison(
    thisWeek = weekTotals(summaries, today.minusDays(6), today),
    lastWeek = weekTotals(summaries, today.minusDays(13), today.minusDays(7))
)

fun stepsSentence(c: WeekComparison): String {
    if (c.lastWeek.daysWithData == 0) return "No steps recorded in the week before to compare with."
    val diff = c.thisWeek.steps - c.lastWeek.steps
    return when {
        diff == 0 -> "You walked the same number of steps as the week before."
        diff > 0 -> "You walked ${formatCount(diff)} more steps than the week before."
        else -> "You walked ${formatCount(-diff)} fewer steps than the week before."
    }
}

fun activeSentence(c: WeekComparison): String {
    if (c.lastWeek.daysWithData == 0) return "No active minutes in the week before to compare with."
    val diff = c.thisWeek.activeMinutes - c.lastWeek.activeMinutes
    return when {
        diff == 0 -> "You were active for the same time as the week before."
        diff > 0 -> "You were active $diff minutes more than the week before."
        else -> "You were active ${-diff} minutes less than the week before."
    }
}

fun restingSentence(c: WeekComparison): String? {
    val now = c.thisWeek.avgResting ?: return null
    val before = c.lastWeek.avgResting ?: return "Your resting heart rate averaged $now bpm."
    val diff = now - before
    return when {
        diff == 0 -> "Your resting heart rate averaged $now bpm, the same as the week before."
        diff < 0 -> "Your resting heart rate averaged $now bpm, ${-diff} lower than the week before."
        else -> "Your resting heart rate averaged $now bpm, $diff higher than the week before."
    }
}

/** A short "+30 vs week before", or null when either week has no value. */
fun weekChangeText(now: Int?, before: Int?): String? = when {
    now == null || before == null -> null
    now == before -> "Same as week before"
    else -> "${if (now > before) "+" else "−"}${formatCount(abs(now - before))} vs week before"
}

// ---- Calendar ----

/** Weeks (Monday first) covering [month]; days outside the month are null. */
fun monthGrid(month: YearMonth): List<List<LocalDate?>> {
    val first = month.atDay(1)
    val leading = (first.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val cells = List(leading) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val padded = cells + List((7 - cells.size % 7) % 7) { null }
    return padded.chunked(7)
}

// ---- Workouts ----

data class WorkoutStats(val durationMin: Int, val avgHr: Int?, val maxHr: Int?, val steps: Int, val inProgress: Boolean)

fun workoutStats(
    workout: WorkoutEntity,
    heartRates: List<HeartRateEntity>,
    minuteSteps: List<MinuteStepEntity>,
    nowMs: Long
): WorkoutStats {
    val end = workout.endTime ?: nowMs
    val hr = heartRates.filter { it.timestamp in workout.startTime..end && it.bpm > 0 }.map { it.bpm }
    val steps = minuteSteps.filter { it.timestamp in workout.startTime..end }.sumOf { it.steps }
    return WorkoutStats(
        durationMin = ((end - workout.startTime) / 60_000L).toInt().coerceAtLeast(0),
        avgHr = if (hr.isEmpty()) null else hr.average().roundToInt(),
        maxHr = hr.maxOrNull(),
        steps = steps,
        inProgress = workout.endTime == null
    )
}

/** A workout with the numbers worked out from the readings recorded during it. */
data class WorkoutSummary(
    val workout: WorkoutEntity,
    val stats: WorkoutStats,
    val heartRates: List<HeartRateEntity>
)

fun durationText(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

// ---- Time ----

fun relativeTimeText(nowMs: Long, thenMs: Long): String {
    val minutes = ((nowMs - thenMs) / 60_000L).coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} d ago"
    }
}

// ---- Battery ----

/** Percent lost per hour between the first and last reading; null with fewer than two readings or no drop. */
fun batteryDrainPerHour(history: List<com.solarsync.app.data.entity.BatteryEntity>): Float? {
    if (history.size < 2) return null
    val oldest = history.minBy { it.timestamp }
    val newest = history.maxBy { it.timestamp }
    val hours = (newest.timestamp - oldest.timestamp) / (1000f * 60 * 60)
    val drop = oldest.percent - newest.percent
    return if (hours > 0f && drop > 0) drop / hours else null
}

/** Days until 0% at a constant [drainPerHour]; null without a charge level or a drain rate. */
fun batteryDaysLeft(percent: Int?, drainPerHour: Float?): Float? {
    if (percent == null || drainPerHour == null || drainPerHour <= 0f) return null
    return percent / drainPerHour / 24f
}

/** "About 9 days left", "About 1 day left" or "Less than a day left"; null without an estimate. */
fun batteryTimeLeftText(percent: Int?, drainPerHour: Float?): String? {
    val days = batteryDaysLeft(percent, drainPerHour) ?: return null
    return when {
        days < 1f -> "Less than a day left"
        days < 1.5f -> "About 1 day left"
        else -> "About ${days.roundToInt()} days left"
    }
}
