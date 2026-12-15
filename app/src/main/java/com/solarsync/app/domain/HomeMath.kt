package com.solarsync.app.domain

import com.solarsync.app.data.entity.DailySummaryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.MinuteStepEntity
import com.solarsync.app.data.entity.StepEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/** A day's steps cut into equal slots from midnight: 48 half hours when the watch sent per-minute steps, else 24 hours. */
data class StepHistogram(val bins: List<Int>, val slotMinutes: Int) {
    /** Index of the busiest slot; null when the day has no steps. */
    val peak: Int? get() = bins.indices.maxByOrNull { bins[it] }?.takeIf { bins[it] > 0 }

    companion object {
        val Empty = StepHistogram(List(24) { 0 }, 60)
    }
}

/**
 * Half-hourly bins from [minute] rows when there are any; otherwise hourly bins from the watch's hourly [hourly]
 * rows, so the chart never shows a finer split than the data has.
 */
fun stepHistogram(minute: List<MinuteStepEntity>, hourly: List<StepEntity>, zone: ZoneId = ZoneId.systemDefault()): StepHistogram {
    if (minute.isNotEmpty()) {
        val bins = IntArray(48)
        minute.forEach {
            val t = Instant.ofEpochMilli(it.timestamp).atZone(zone)
            bins[t.hour * 2 + t.minute / 30] += it.steps
        }
        return StepHistogram(bins.toList(), 30)
    }
    val bins = IntArray(24)
    hourly.forEach { if (it.hour in 0..23) bins[it.hour] += it.steps }
    return StepHistogram(bins.toList(), 60)
}

/** Steps per day for the [days] days ending on [end], oldest first; [endSteps] is the live total for [end]. */
fun dailyStepBars(summaries: List<DailySummaryEntity>, end: LocalDate, days: Int, endSteps: Int): List<Int> {
    val byDate = summaries.associate { it.date to it.totalSteps }
    return (days - 1 downTo 0).map { back ->
        val date = end.minusDays(back.toLong())
        val stored = byDate[date.toString()] ?: 0
        if (back == 0) maxOf(stored, endSteps) else stored
    }
}

/** How many of [segments] blocks a meter fills for [value] of [goal]: at least one once there is any progress. */
fun filledSegments(value: Int, goal: Int, segments: Int): Int {
    if (value <= 0 || goal <= 0) return 0
    return (value.toFloat() / goal * segments).roundToInt().coerceIn(1, segments)
}

/** The decoded night that ended on [date], the morning that belongs to that day. */
fun nightEndingOn(nights: List<SleepNight>, date: LocalDate): SleepNight? = nights.lastOrNull { it.date == date }

fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** The [count] newest readings' bpm, oldest first. */
fun recentBpm(readings: List<HeartRateEntity>, count: Int = 24): List<Int> =
    readings.sortedBy { it.timestamp }.takeLast(count).map { it.bpm }

/** "3h 8m", "45m", "8h". */
fun compactDuration(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

/** A goal as it fits after a slash: "20k", "8.5k", "900". */
fun compactGoal(steps: Int): String = when {
    steps < 1000 -> "$steps"
    steps % 1000 == 0 -> "${steps / 1000}k"
    else -> String.format(Locale.US, "%.1fk", steps / 1000f)
}
