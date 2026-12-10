package com.solarsync.app.domain

import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.StepEntity
import kotlin.math.abs

/** The one plain sentence under the rings on Today. */
fun todayInsight(steps: Int, stepGoal: Int, activeMinutes: Int, activeGoal: Int, hour: Int): String {
    val stepsLeft = stepGoal - steps
    val activeLeft = activeGoal - activeMinutes
    return when {
        stepsLeft <= 0 && activeLeft <= 0 -> "Both goals done. Nice work today."
        stepsLeft <= 0 -> "Step goal done. $activeLeft more active minutes closes the day."
        steps == 0 && hour < 12 -> "A fresh day. A short walk gets things going."
        steps < stepGoal / 10 && hour < 12 -> "Quiet morning so far. A 10-minute walk would make a good start."
        hour >= 20 -> "${formatCount(stepsLeft)} steps to your goal. An evening stroll would get you close."
        steps * 2 >= stepGoal -> "Past halfway: ${formatCount(stepsLeft)} steps to go."
        else -> "${formatCount(stepsLeft)} steps to your goal. About ${stepsLeft / STEPS_PER_MINUTE} minutes of walking."
    }
}

private const val STEPS_PER_MINUTE = 100

/** Cards on Today below the rings, in the order the user chose. */
enum class TodayCard(val label: String) { HEART("Heart rate"), WORKOUTS("Workouts"), SLEEP("Sleep") }

data class TodayLayout(val order: List<TodayCard>, val hidden: Set<TodayCard>) {
    val visible: List<TodayCard> get() = order.filter { it !in hidden }

    fun move(card: TodayCard, by: Int): TodayLayout {
        val from = order.indexOf(card)
        val to = (from + by).coerceIn(0, order.lastIndex)
        if (from == to) return this
        val list = order.toMutableList().apply { add(to, removeAt(from)) }
        return copy(order = list)
    }

    fun toggle(card: TodayCard): TodayLayout = copy(hidden = if (card in hidden) hidden - card else hidden + card)

    /** "HEART,-WORKOUTS,SLEEP": a minus marks a hidden card. */
    fun encode(): String = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        val Default = TodayLayout(TodayCard.entries, emptySet())

        /** Unknown names are dropped and missing cards are added at the end, so older or newer values still load. */
        fun decode(value: String?): TodayLayout {
            if (value.isNullOrBlank()) return Default
            val order = mutableListOf<TodayCard>()
            val hidden = mutableSetOf<TodayCard>()
            value.split(",").forEach { raw ->
                val name = raw.trim().removePrefix("-")
                val card = TodayCard.entries.firstOrNull { it.name == name } ?: return@forEach
                if (card in order) return@forEach
                order += card
                if (raw.trim().startsWith("-")) hidden += card
            }
            TodayCard.entries.filter { it !in order }.forEach { order += it }
            return TodayLayout(order, hidden)
        }
    }
}

/** Percentage points the battery rose since [fromMillis] (solar or cable), summed over rises between readings. */
fun batteryGainedSince(history: List<BatteryEntity>, fromMillis: Long): Int =
    history.filter { it.timestamp >= fromMillis }
        .sortedBy { it.timestamp }
        .zipWithNext { a, b -> (b.percent - a.percent).coerceAtLeast(0) }
        .sum()

/**
 * Indices of readings that jump away from both neighbours by more than [threshold] bpm in the same direction,
 * such as one low reading in a steady day. These are likely sensor glitches, not real changes.
 */
fun heartOutliers(bpm: List<Int>, threshold: Int = 20): List<Int> =
    (1 until bpm.lastIndex).filter { i ->
        val before = bpm[i] - bpm[i - 1]
        val after = bpm[i] - bpm[i + 1]
        abs(before) > threshold && abs(after) > threshold && (before > 0) == (after > 0)
    }

/** Steps for each hour from midnight through [throughHour], with 0 for hours the watch has no row for. */
fun hourlyStepBars(rows: List<StepEntity>, throughHour: Int): List<Int> {
    val byHour = IntArray(24)
    rows.forEach { if (it.hour in 0..23) byHour[it.hour] += it.steps }
    val last = maxOf(throughHour, rows.maxOfOrNull { it.hour } ?: 0).coerceIn(0, 23)
    return (0..last).map { byHour[it] }
}
