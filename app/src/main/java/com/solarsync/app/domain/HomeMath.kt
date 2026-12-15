package com.solarsync.app.domain

import com.solarsync.app.data.entity.HeartRateEntity
import java.time.LocalDate
import kotlin.math.roundToInt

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
