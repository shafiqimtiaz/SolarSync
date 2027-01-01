package com.solarsync.app.domain

import com.solarsync.app.data.entity.HeartRateEntity
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/** One kilometre of a track, or the shorter part left at its end. */
data class Split(val km: Int, val meters: Double, val startMs: Long, val endMs: Long) {
    val seconds: Long get() = (endMs - startMs) / 1000
}

/** Cuts a track into kilometres as its points arrive, with the distance rule of [trackDistanceMeters]. */
class KmSplitter {
    private var last: TrackPoint? = null
    private var total = 0.0
    private var done = 0
    private var startMs = 0L

    /** The kilometres that [point] finishes: usually none, several after a GPS gap. */
    fun add(point: TrackPoint): List<Split> {
        val from = last
        last = point
        if (from == null) {
            startMs = point.timestamp
            return emptyList()
        }
        val step = haversineMeters(from.lat, from.lon, point.lat, point.lon)
        if (step < MIN_SEGMENT_M) return emptyList()
        val before = total
        total += step
        val finished = ArrayList<Split>()
        while (total >= (done + 1) * KM_M) {
            done++
            val share = (done * KM_M - before) / step
            val at = from.timestamp + (share * (point.timestamp - from.timestamp)).toLong()
            finished += Split(done, KM_M, startMs, at)
            startMs = at
        }
        return finished
    }

    /** The unfinished kilometre, or null when it is too short for a pace. */
    fun rest(): Split? {
        val end = last ?: return null
        val meters = total - done * KM_M
        return if (meters < MIN_PACE_M) null else Split(done + 1, meters, startMs, end.timestamp)
    }
}

fun trackSplits(points: List<TrackPoint>): List<Split> {
    val splitter = KmSplitter()
    return points.flatMap(splitter::add) + listOfNotNull(splitter.rest())
}

private const val KM_M = 1000.0
private const val MIN_PACE_M = 50.0

/** Minutes per kilometre once there is enough distance to mean something. */
fun paceText(elapsedSec: Long, distanceMeters: Double): String {
    if (distanceMeters < MIN_PACE_M || elapsedSec <= 0) return "--"
    val secPerKm = (elapsedSec / (distanceMeters / 1000.0)).toLong()
    if (secPerKm >= 60 * 60) return "--"
    return String.format(Locale.ENGLISH, "%d:%02d /km", secPerKm / 60, secPerKm % 60)
}

/** What the watch shows when a kilometre is done, such as "Km 3: 5:12 /km, 142 bpm". */
fun kmAlertText(split: Split, bpm: Int?): String =
    "Km ${split.km}: ${paceText(split.seconds, split.meters)}" + (bpm?.let { ", $it bpm" } ?: "")

fun averageBpm(readings: List<HeartRateEntity>, fromMs: Long, toMs: Long): Int? =
    readings.filter { it.timestamp in fromMs..toMs }.map { it.bpm }.ifEmpty { null }?.average()?.roundToInt()

/** The heart rate at each point: the nearest of [readings] (oldest first), or null when none is within 5 minutes. */
fun trackBpm(points: List<TrackPoint>, readings: List<HeartRateEntity>): List<Int?> {
    var i = 0
    return points.map { p ->
        while (i < readings.lastIndex && abs(readings[i + 1].timestamp - p.timestamp) <= abs(readings[i].timestamp - p.timestamp)) i++
        readings.getOrNull(i)?.takeIf { abs(it.timestamp - p.timestamp) <= NEAR_READING_MS }?.bpm
    }
}

/** How far a reading may be from a moment and still count as the heart rate then. */
const val NEAR_READING_MS = 5 * 60_000L

/** A stretch of a track, from point [first] to point [last], at one [heat]: 0 at the lowest heart rate, 1 at the highest. */
data class RouteRun(val first: Int, val last: Int, val heat: Float?)

/** Steps between the coolest and the hottest stretch, so a long track is still a few lines. */
private const val HEAT_STEPS = 7

/** Cuts a track into stretches of the same heat, from the heart rate at each of its points. */
fun routeRuns(bpm: List<Int?>): List<RouteRun> {
    val low = bpm.filterNotNull().minOrNull() ?: 0
    val high = bpm.filterNotNull().maxOrNull() ?: 0
    val heat = bpm.map { b -> if (b == null || low == high) null else ((b - low) * HEAT_STEPS.toFloat() / (high - low)).roundToInt() / HEAT_STEPS.toFloat() }
    val runs = ArrayList<RouteRun>()
    for (i in 1..heat.lastIndex) {
        if (i > 1 && heat[i] == heat[i - 1]) runs[runs.lastIndex] = runs.last().copy(last = i)
        else runs += RouteRun(i - 1, i, heat[i])
    }
    return runs
}

/** The track as flat metres (x to the east, y to the south) from its first point, for drawing. */
fun routeShape(points: List<TrackPoint>): List<Pair<Float, Float>> {
    val origin = points.firstOrNull() ?: return emptyList()
    val mPerDegree = haversineMeters(0.0, 0.0, 1.0, 0.0)
    val shrink = cos(Math.toRadians(origin.lat))
    return points.map { ((it.lon - origin.lon) * shrink * mPerDegree).toFloat() to ((origin.lat - it.lat) * mPerDegree).toFloat() }
}
