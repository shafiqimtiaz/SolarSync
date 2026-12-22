package com.solarsync.app.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** There is no sleep-goal setting yet: eight hours. */
const val SLEEP_GOAL_MIN = 8 * 60

private const val MINUTES_PER_DAY = 24 * 60

/** Roughly how long it takes to fall asleep, added in front of a suggested bedtime. */
private const val FALL_ASLEEP_MIN = 15

/** The night as stretches of one stage each: neighbouring spans of the same stage joined. */
fun stageBlocks(night: SleepNight): List<SleepStageSpan> {
    val blocks = ArrayList<SleepStageSpan>()
    night.spans.sortedBy { it.startMs }.forEach { s ->
        val last = blocks.lastOrNull()
        if (last != null && last.stage == s.stage) blocks[blocks.lastIndex] = last.copy(endMs = maxOf(last.endMs, s.endMs)) else blocks += s
    }
    return blocks
}

/** The longest night recorded for each wake date, so a nap does not count as the night. */
internal fun nightsByDate(nights: List<SleepNight>): Map<LocalDate, SleepNight> =
    nights.groupBy { it.date }.mapValues { (_, n) -> n.maxBy { it.asleepMin } }

/** How far under the goal the recorded nights of the last [days] days fell, all told. */
data class SleepDebt(val debtMin: Int, val nights: Int, val nightsOnGoal: Int)

/**
 * Sleep debt over the [days] nights up to [today]: the minutes each recorded night fell short of [goalMin],
 * added up. A night over the goal pays nothing back, and a night with nothing recorded counts for nothing.
 */
fun sleepDebt(nights: List<SleepNight>, today: LocalDate, goalMin: Int = SLEEP_GOAL_MIN, days: Int = 7): SleepDebt {
    val from = today.minusDays(days - 1L)
    val recent = nightsByDate(nights).filterKeys { !it.isBefore(from) && !it.isAfter(today) }.values
    return SleepDebt(
        debtMin = recent.sumOf { (goalMin - it.asleepMin).coerceAtLeast(0) },
        nights = recent.size,
        nightsOnGoal = recent.count { it.asleepMin >= goalMin }
    )
}

/**
 * The usual sleep timing over recent nights. Times are minutes after midnight. [driftMin] is how much the
 * middle of the night moves from night to night (one standard deviation). [weekendShiftMin] is how much later
 * the middle of the night falls on nights ending on Saturday or Sunday; null until there is one of each kind.
 */
data class BodyClock(
    val nights: Int,
    val bedtimeMin: Int,
    val wakeMin: Int,
    val midpointMin: Int,
    val driftMin: Int,
    val weekendShiftMin: Int?,
    val suggestedBedtimeMin: Int
)

/** Body clock from the nights of the last [days] days, or null with fewer than [minNights]. */
fun bodyClock(
    nights: List<SleepNight>,
    today: LocalDate,
    goalMin: Int = SLEEP_GOAL_MIN,
    days: Int = 14,
    minNights: Int = 3,
    zone: ZoneId = ZoneId.systemDefault()
): BodyClock? {
    val from = today.minusDays(days - 1L)
    val recent = nightsByDate(nights).filterKeys { !it.isBefore(from) && !it.isAfter(today) }.values.toList()
    if (recent.size < minNights) return null
    // Bedtimes straddle midnight: count them from noon so 23:30 and 00:30 sit an hour apart, not 23 hours.
    fun fromNoon(ms: Long): Int {
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        val m = t.hour * 60 + t.minute
        return if (m < 12 * 60) m + MINUTES_PER_DAY else m
    }
    val beds = recent.map { fromNoon(it.startMs) }
    val wakes = recent.map { fromNoon(it.endMs) }
    val mids = recent.map { fromNoon(it.startMs + (it.endMs - it.startMs) / 2) }
    fun weekend(n: SleepNight) = n.date.dayOfWeek == DayOfWeek.SATURDAY || n.date.dayOfWeek == DayOfWeek.SUNDAY
    val weekendMids = recent.filter(::weekend).map { fromNoon(it.startMs + (it.endMs - it.startMs) / 2) }
    val weekdayMids = recent.filterNot(::weekend).map { fromNoon(it.startMs + (it.endMs - it.startMs) / 2) }
    val weekdayWakes = recent.filterNot(::weekend).map { fromNoon(it.endMs) }
    val usualWake = (weekdayWakes.ifEmpty { wakes }).average()
    return BodyClock(
        nights = recent.size,
        bedtimeMin = clock(beds.average()),
        wakeMin = clock(wakes.average()),
        midpointMin = clock(mids.average()),
        driftMin = standardDeviation(mids).roundToInt(),
        weekendShiftMin = if (weekendMids.isNotEmpty() && weekdayMids.isNotEmpty()) {
            (weekendMids.average() - weekdayMids.average()).roundToInt()
        } else null,
        suggestedBedtimeMin = clock(usualWake - goalMin - FALL_ASLEEP_MIN)
    )
}

/** A time counted from noon (or any number of minutes) as minutes after midnight, 0 until 1440. */
private fun clock(minutes: Double): Int = Math.floorMod(minutes.roundToInt(), MINUTES_PER_DAY)

private fun standardDeviation(values: List<Int>): Double {
    if (values.size < 2) return 0.0
    val mean = values.average()
    return sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
}

/** Tags offered for a night, in the order they are shown. */
val SLEEP_TAGS = listOf("Late coffee", "Alcohol", "Late meal", "Workout", "Late screen", "Stressed")

/**
 * Tags the data sets by itself, keyed by wake date: the step goal met the day before, a workout in the
 * 24 hours before bed, and bed after midnight. They sit beside the tags the user sets.
 */
fun autoSleepTags(
    nights: List<SleepNight>,
    stepsByDate: Map<LocalDate, Int>,
    stepGoal: Int,
    workoutStarts: List<Long>,
    zone: ZoneId = ZoneId.systemDefault()
): Map<LocalDate, Set<String>> = nightsByDate(nights).mapValues { (date, night) ->
    buildSet {
        if ((stepsByDate[date.minusDays(1)] ?: 0) >= stepGoal) add("Step goal")
        if (workoutStarts.any { it in (night.startMs - MS_PER_DAY) until night.startMs }) add("Workout")
        if (Instant.ofEpochMilli(night.startMs).atZone(zone).hour < 12) add("Bed after midnight")
    }
}

private const val MS_PER_DAY = 24 * 60 * 60_000L

/** How the nights carrying [tag] compare with the rest. */
data class TagEffect(
    val tag: String,
    val taggedNights: Int,
    val otherNights: Int,
    val taggedAvgMin: Int,
    val otherAvgMin: Int
) {
    /** Minutes more (positive) or less (negative) asleep on tagged nights. */
    val differenceMin: Int get() = taggedAvgMin - otherAvgMin

    /** Enough nights on both sides to say anything. */
    val comparable: Boolean get() = taggedNights >= MIN_COMPARE_NIGHTS && otherNights >= MIN_COMPARE_NIGHTS

    companion object {
        const val MIN_COMPARE_NIGHTS = 3
    }
}

/**
 * For every tag used on at least one recorded night, the average time asleep on nights with it against
 * nights without it. Tags are keyed by the night's wake date. Tags on dates with no recorded night are ignored.
 */
fun tagEffects(nights: List<SleepNight>, tags: Map<LocalDate, Set<String>>): List<TagEffect> {
    val byDate = nightsByDate(nights)
    val used = byDate.keys.flatMap { tags[it].orEmpty() }.toSet()
    return SLEEP_TAGS.filter { it in used }.plus(used - SLEEP_TAGS.toSet()).map { tag ->
        val (with, without) = byDate.entries.partition { tag in tags[it.key].orEmpty() }
        TagEffect(
            tag = tag,
            taggedNights = with.size,
            otherNights = without.size,
            taggedAvgMin = with.map { it.value.asleepMin }.average().roundToInt(),
            otherAvgMin = if (without.isEmpty()) 0 else without.map { it.value.asleepMin }.average().roundToInt()
        )
    }
}

/** A day's well-being out of 100 and the parts it is made of, each 0–100 or null without data. */
data class Wellbeing(val score: Int, val sleep: Int?, val steps: Int?, val heart: Int?)

/**
 * Well-being for [day]: sleep that night against [sleepGoalMin], steps against [stepGoal], and resting heart
 * rate against its own average of the 14 days before (10 points off per bpm above it). The score is the
 * average of the parts there is data for; null with none. The heart part needs 3 earlier resting readings.
 */
fun wellbeing(
    day: LocalDate,
    nights: List<SleepNight>,
    stepsByDate: Map<LocalDate, Int>,
    restingByDate: Map<LocalDate, Int>,
    sleepGoalMin: Int,
    stepGoal: Int
): Wellbeing? {
    val sleep = nightsByDate(nights)[day]?.let { (it.asleepMin * 100 / sleepGoalMin).coerceAtMost(100) }
    val steps = stepsByDate[day]?.takeIf { it > 0 }?.let { (it * 100L / stepGoal).toInt().coerceAtMost(100) }
    val baseline = (1..14L).mapNotNull { restingByDate[day.minusDays(it)]?.takeIf { r -> r > 0 } }
    val heart = restingByDate[day]?.takeIf { it > 0 && baseline.size >= 3 }
        ?.let { (100 - 10 * (it - baseline.average()).coerceAtLeast(0.0)).roundToInt().coerceIn(0, 100) }
    val parts = listOfNotNull(sleep, steps, heart).ifEmpty { return null }
    return Wellbeing(parts.average().roundToInt(), sleep, steps, heart)
}

/** Which parts lift the score and which hold it back, such as "Pulled up by sleep, down by steps". */
fun wellbeingReason(w: Wellbeing): String {
    val parts = listOf("sleep" to w.sleep, "steps" to w.steps, "resting heart rate" to w.heart)
        .mapNotNull { (name, part) -> part?.let { name to it - w.score } }
    if (parts.size == 1) return "Only ${parts[0].first} so far"
    val up = parts.filter { it.second >= PULL_POINTS }.joinToString(" and ") { it.first }
    val down = parts.filter { it.second <= -PULL_POINTS }.joinToString(" and ") { it.first }
    return when {
        up.isEmpty() && down.isEmpty() -> "All parts about even"
        down.isEmpty() -> "Pulled up by $up"
        up.isEmpty() -> "Pulled down by $down"
        else -> "Pulled up by $up, down by $down"
    }
}

/** Points a part must be away from the score to count as pulling it. */
private const val PULL_POINTS = 5
