package com.solarsync.app.domain

import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** What the dashboard needs from today's heart-rate readings, worked out once off the main thread. */
data class HeartSeries(
    /** Readings oldest first, thinned to at most [MAX_CHART_POINTS] values. */
    val spark: List<Float>,
    /** Distinct local clock hours (0..23) that have a reading; DST days simply have 23 or 24 possible values. */
    val hours: Int,
    val count: Int
) {
    companion object {
        val Empty = HeartSeries(emptyList(), 0, 0)
    }
}

fun heartSeries(readings: List<HeartRateEntity>, zone: ZoneId = ZoneId.systemDefault()): HeartSeries {
    if (readings.isEmpty()) return HeartSeries.Empty
    val sorted = readings.sortedBy { it.timestamp }
    val hours = sorted.mapTo(HashSet()) { Instant.ofEpochMilli(it.timestamp).atZone(zone).hour }.size
    return HeartSeries(downsample(sorted.map { it.bpm.toFloat() }, MAX_CHART_POINTS), hours, sorted.size)
}

/** Running total of steps through the day, one value per hourly row (at most [MAX_CHART_POINTS]). */
fun cumulativeSteps(steps: List<StepEntity>): List<Float> {
    var running = 0f
    return downsample(steps.sortedBy { it.timestamp }.map { running += it.steps; running }, MAX_CHART_POINTS)
}

// ---- Text summaries for screen readers ----

private fun number(v: Float): String = if (v >= 100f || v == v.toInt().toFloat()) v.toInt().toString() else String.format(Locale.US, "%.1f", v)

/** "Heart rate today, 54 to 128 bpm, average 72." */
fun lineChartDescription(title: String, values: List<Float>, unit: String): String {
    if (values.isEmpty()) return "$title, no data"
    return "$title, ${number(values.min())} to ${number(values.max())} $unit, average ${number(values.average().toFloat())}"
}

/** "Steps per day, 14 days, 3,210 to 11,200 steps, average 7,400, goal 8,000." */
fun barChartDescription(title: String, values: List<Float>, unit: String, goal: Float? = null): String {
    val shown = values.filter { it > 0f }
    if (shown.isEmpty()) return "$title, no data"
    val goalText = if (goal != null && goal > 0f) ", goal ${formatCount(goal.toInt())}" else ""
    return "$title, ${values.size} bars, ${formatCount(shown.min().toInt())} to ${formatCount(shown.max().toInt())} $unit, " +
        "average ${formatCount(shown.average().toInt())}$goalText"
}
