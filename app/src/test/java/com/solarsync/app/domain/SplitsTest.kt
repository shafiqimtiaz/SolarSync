package com.solarsync.app.domain

import com.solarsync.app.data.entity.HeartRateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitsTest {
    private val mPerDegree = haversineMeters(0.0, 0.0, 1.0, 0.0)

    /** A point [meters] north of the start. */
    private fun at(meters: Double, sec: Long) = TrackPoint(sec * 1000, meters / mPerDegree, 0.0)

    @Test fun cutsEachKilometreWhereItWasCrossed() {
        // 3 m/s, a point every 100 s: the first km ends a third of the way from 900 m to 1200 m.
        val splits = trackSplits((0..8).map { at(it * 300.0, it * 100L) })
        assertEquals(listOf(1, 2, 3), splits.map { it.km })
        assertEquals(listOf(333L, 333L, 133L), splits.map { it.seconds })
        assertEquals(400.0, splits.last().meters, 0.1)
        assertEquals("5:33 /km", paceText(splits[0].seconds, splits[0].meters))
    }

    @Test fun aGpsGapCanFinishSeveralKilometresAtOnce() {
        val splitter = KmSplitter()
        assertTrue(splitter.add(at(0.0, 0)).isEmpty())
        assertEquals(listOf(400L, 400L), splitter.add(at(2500.0, 1000)).map { it.seconds })
        assertEquals(500.0, splitter.rest()!!.meters, 0.1)
    }

    @Test fun theBuzzLeavesOutAMissingHeartRate() {
        val split = Split(3, 1000.0, 0, 312_000)
        assertEquals("Km 3: 5:12 /km, 142 bpm", kmAlertText(split, 142))
        assertEquals("Km 3: 5:12 /km", kmAlertText(split, null))
    }

    @Test fun aFewLeftoverMetresAreNotASplit() {
        assertEquals(1, trackSplits(listOf(at(0.0, 0), at(1020.0, 300))).size)
        assertTrue(trackSplits(emptyList()).isEmpty())
        assertTrue(trackSplits(listOf(at(0.0, 0))).isEmpty())
    }

    @Test fun eachPointTakesTheNearestReadingWithinFiveMinutes() {
        val readings = listOf(HeartRateEntity(0, 100, 0), HeartRateEntity(60_000, 140, 0))
        val points = listOf(at(0.0, 10), at(10.0, 50), at(20.0, 360), at(30.0, 361))
        assertEquals(listOf(100, 140, 140, null), trackBpm(points, readings))
        assertEquals(listOf(null), trackBpm(points.take(1), emptyList()))
        assertEquals(120, averageBpm(readings, 0, 60_000))
        assertEquals(null, averageBpm(readings, 61_000, 90_000))
    }

    @Test fun routeKeepsItsProportionsAwayFromTheEquator() {
        val shape = routeShape(listOf(TrackPoint(0, 60.0, 10.0), TrackPoint(1, 60.01, 10.02)))
        assertEquals(-shape[1].second, shape[1].first, 1f) // cos 60° halves a degree of longitude; north is up
    }

    @Test fun routeRunsJoinStretchesOfTheSameHeat() {
        assertEquals(
            listOf(RouteRun(0, 2, 0f), RouteRun(2, 4, 1f), RouteRun(4, 5, null)),
            routeRuns(listOf(100, 100, 100, 170, 170, null))
        )
        assertEquals(listOf(RouteRun(0, 2, null)), routeRuns(listOf(null, null, null)))
        assertEquals(listOf(RouteRun(0, 1, null)), routeRuns(listOf(120, 120)))
    }
}
