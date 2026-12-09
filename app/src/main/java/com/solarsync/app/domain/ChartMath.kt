package com.solarsync.app.domain

import kotlin.math.max

/** Upper bound for the points a line chart draws; more than a phone screen can show anyway. */
const val MAX_CHART_POINTS = 300

/** Valid heart-rate range accepted from the watch. */
const val MIN_VALID_BPM = 25
const val MAX_VALID_BPM = 250

/** The most steps a single hour can plausibly hold. */
const val MAX_STEPS_PER_HOUR = 20_000

/** Averages [data] into at most [target] evenly sized buckets; shorter input is returned as is. */
fun downsample(data: List<Float>, target: Int): List<Float> {
    if (target <= 0) return emptyList()
    if (data.size <= target) return data
    val bucket = data.size.toFloat() / target
    return List(target) { i ->
        val from = (i * bucket).toInt()
        val to = max(from + 1, ((i + 1) * bucket).toInt()).coerceAtMost(data.size)
        var sum = 0.0
        for (j in from until to) sum += data[j]
        (sum / (to - from)).toFloat()
    }
}

/**
 * A heart-rate value from the watch made safe to store: 0 and 0xFF mean "no reading" (null),
 * anything else is limited to 25..250 bpm.
 */
fun sanitizeBpm(raw: Int): Int? = if (raw <= 0 || raw >= 255) null else raw.coerceIn(MIN_VALID_BPM, MAX_VALID_BPM)

/** An hourly step count limited to what a person can do in an hour. */
fun sanitizeHourlySteps(raw: Int): Int = raw.coerceIn(0, MAX_STEPS_PER_HOUR)

/** 0..1 progress towards [goal]; a goal of zero or less counts as no progress (never NaN or infinity). */
fun goalProgress(value: Int, goal: Int): Float =
    if (goal <= 0 || value <= 0) 0f else (value / goal.toFloat()).coerceIn(0f, 1f)

/** Whole-number percentage of [goal]; 0 when there is no goal. Can exceed 100. */
fun goalPercent(value: Int, goal: Int): Int =
    if (goal <= 0 || value <= 0) 0 else (value.toLong() * 100 / goal).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
