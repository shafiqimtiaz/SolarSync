package com.solarsync.app.domain

import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.StepEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Average steps for each weekday (Monday first) and hour, over the [days] whole days before today. */
data class ActivityHeatmap(val cells: List<List<Float>>, val days: Int) {
    val max: Float get() = cells.maxOf { row -> row.max() }
}

/**
 * Hourly steps averaged by weekday and hour. Today is left out because its later hours have not happened
 * yet. Each weekday is divided by the number of those weekdays that have any steps, so a missing day
 * does not drag the average down. Null with fewer than [minDays] days of data.
 */
fun activityHeatmap(rows: List<StepEntity>, today: LocalDate, days: Int = 28, minDays: Int = 7): ActivityHeatmap? {
    val from = today.minusDays(days.toLong())
    val byDate = rows.groupBy { LocalDate.of(it.year, it.month, it.day) }
        .filterKeys { !it.isBefore(from) && it.isBefore(today) }
        .filterValues { r -> r.sumOf { it.steps } > 0 }
    if (byDate.size < minDays) return null
    val sums = List(7) { FloatArray(24) }
    val counts = IntArray(7)
    byDate.forEach { (date, r) ->
        val d = date.dayOfWeek.value - 1
        counts[d]++
        r.forEach { if (it.hour in 0..23) sums[d][it.hour] += it.steps.toFloat() }
    }
    val cells = sums.mapIndexed { d, row -> row.map { if (counts[d] == 0) 0f else it / counts[d] } }
    return ActivityHeatmap(cells, byDate.size)
}

/** Mean of the last [window] values at each point; null until [minPoints] values are in. */
fun rollingAverage(values: List<Float>, window: Int = 7, minPoints: Int = 3): List<Float?> =
    values.indices.map { i ->
        if (i + 1 < minPoints) null else values.subList(maxOf(0, i + 1 - window), i + 1).average().toFloat()
    }

/**
 * The last 7 whole days' average steps against the 28 days before them, as a percent change. Null
 * without 4 days in each part.
 */
fun stepsTrendPercent(steps: Map<LocalDate, Int>, today: LocalDate): Int? {
    fun avg(from: LocalDate, to: LocalDate): Double? {
        val v = steps.filterKeys { !it.isBefore(from) && !it.isAfter(to) }.values.filter { it > 0 }
        return if (v.size < 4) null else v.average()
    }
    val recent = avg(today.minusDays(7), today.minusDays(1)) ?: return null
    val before = avg(today.minusDays(35), today.minusDays(8)) ?: return null
    if (before <= 0) return null
    return ((recent - before) / before * 100).let { Math.round(it).toInt() }
}

/** Average steps and minutes asleep for one weekday; null where there is no data. */
data class WeekdayRhythm(val day: DayOfWeek, val steps: Int?, val sleepMin: Int?)

/**
 * Averages by weekday over the [weeks] weeks before today. A night counts for the day it ends on, so
 * Monday's sleep is the night into Monday.
 */
fun weekdayRhythm(steps: Map<LocalDate, Int>, nights: List<SleepNight>, today: LocalDate, weeks: Int = 8): List<WeekdayRhythm> {
    val from = today.minusDays(weeks * 7L)
    fun inRange(d: LocalDate) = !d.isBefore(from) && d.isBefore(today)
    val stepDays = steps.filter { (d, s) -> inRange(d) && s > 0 }
    val sleepDays = nights.groupBy { it.date }.filterKeys(::inRange).mapValues { (_, n) -> n.maxOf { it.asleepMin } }
    return DayOfWeek.entries.map { day ->
        WeekdayRhythm(
            day,
            stepDays.filterKeys { it.dayOfWeek == day }.values.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            sleepDays.filterKeys { it.dayOfWeek == day }.values.takeIf { it.isNotEmpty() }?.average()?.toInt()
        )
    }
}

/** Percentage points the battery rose ([gained]) and fell ([used]) on one day. */
data class BatteryDay(val date: LocalDate, val gained: Int, val used: Int)

/**
 * Daily battery rises and drops for the [days] days through today. A rise is counted on the day of the
 * later reading. Rises come from the sun or the cable; the readings cannot tell the two apart.
 */
fun batteryDays(history: List<BatteryEntity>, today: LocalDate, days: Int = 14, zone: ZoneId = ZoneId.systemDefault()): List<BatteryDay> {
    val from = today.minusDays(days - 1L)
    val gained = HashMap<LocalDate, Int>()
    val used = HashMap<LocalDate, Int>()
    history.sortedBy { it.timestamp }.zipWithNext { a, b ->
        val date = Instant.ofEpochMilli(b.timestamp).atZone(zone).toLocalDate()
        val change = b.percent - a.percent
        if (change > 0) gained.merge(date, change, Int::plus) else if (change < 0) used.merge(date, -change, Int::plus)
    }
    return (0 until days).map { from.plusDays(it.toLong()) }.map { BatteryDay(it, gained[it] ?: 0, used[it] ?: 0) }
}

/** One night drawn as a bar, in minutes after midnight. */
data class SleepWindow(val date: LocalDate, val startMin: Int, val endMin: Int, val asleepMin: Int)

/** Each recorded night of the [days] days through today, oldest first; the longest night for a date. */
fun sleepWindows(nights: List<SleepNight>, today: LocalDate, days: Int = 14, zone: ZoneId = ZoneId.systemDefault()): List<SleepWindow> {
    val from = today.minusDays(days - 1L)
    fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }
    return nights.groupBy { it.date }
        .filterKeys { !it.isBefore(from) && !it.isAfter(today) }
        .map { (_, n) -> n.maxBy { it.asleepMin } }
        .sortedBy { it.date }
        .map { SleepWindow(it.date, clock(it.startMs), clock(it.endMs), it.asleepMin) }
}
