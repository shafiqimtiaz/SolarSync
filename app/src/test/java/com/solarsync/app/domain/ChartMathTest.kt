package com.solarsync.app.domain

import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.HeartRateEntity
import com.solarsync.app.data.entity.StepEntity
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId

class ChartMathTest {

    @Test
    fun downsampleKeepsShortInputAndCapsLongInput() {
        assertEquals(listOf(1f, 2f), downsample(listOf(1f, 2f), 300))
        val big = List(100_000) { it.toFloat() }
        val small = downsample(big, MAX_CHART_POINTS)
        assertEquals(MAX_CHART_POINTS, small.size)
        assertTrue(small.zipWithNext().all { (a, b) -> b >= a }) // still monotonic
        assertTrue(downsample(big, 0).isEmpty())
    }

    @Test
    fun downsampleOfSinglePointAndEmpty() {
        assertEquals(listOf(5f), downsample(listOf(5f), 300))
        assertTrue(downsample(emptyList(), 300).isEmpty())
    }

    @Test
    fun heartRateZeroAndFFAreNoReading() {
        assertNull(sanitizeBpm(0))
        assertNull(sanitizeBpm(255))
        assertNull(sanitizeBpm(-4))
    }

    @Test
    fun heartRateIsClampedToPlausibleRange() {
        assertEquals(25, sanitizeBpm(10))
        assertEquals(250, sanitizeBpm(254))
        assertEquals(72, sanitizeBpm(72))
    }

    @Test
    fun hourlyStepsAreLimited() {
        assertEquals(0, sanitizeHourlySteps(-5))
        assertEquals(20_000, sanitizeHourlySteps(65_535))
        assertEquals(1_234, sanitizeHourlySteps(1_234))
    }

    @Test
    fun goalOfZeroNeverDividesByZero() {
        assertEquals(0f, goalProgress(5_000, 0), 0f)
        assertEquals(0, goalPercent(5_000, 0))
        assertEquals(0f, goalProgress(5_000, -1), 0f)
        assertEquals(1f, goalProgress(9_000, 8_000), 0f)
        assertEquals(112, goalPercent(9_000, 8_000))
        assertEquals(0.5f, goalProgress(4_000, 8_000), 0f)
    }

    @Test
    fun heartSeriesWithNoDataIsEmpty() {
        assertSame(HeartSeries.Empty, heartSeries(emptyList()))
    }

    @Test
    fun heartSeriesWithOneReading() {
        val series = heartSeries(listOf(HeartRateEntity(1_000L, 70, 0)), ZoneId.of("UTC"))
        assertEquals(listOf(70f), series.spark)
        assertEquals(1, series.hours)
        assertEquals(1, series.count)
    }

    @Test
    fun heartSeriesIsSortedAndDownsampled() {
        val readings = (0 until 5_000).map { HeartRateEntity((5_000 - it) * 60_000L, 60 + it % 40, 1) }
        val series = heartSeries(readings, ZoneId.of("UTC"))
        assertEquals(MAX_CHART_POINTS, series.spark.size)
        assertEquals(5_000, series.count)
        assertTrue(series.hours in 1..24)
    }

    @Test
    fun cumulativeStepsRunsUp() {
        fun row(t: Long, n: Int) = StepEntity(t, n, 0, n, 2026, 12, 9, 0, 0)
        assertEquals(listOf(10f, 40f, 45f), cumulativeSteps(listOf(row(3, 5), row(1, 10), row(2, 30))))
        assertTrue(cumulativeSteps(emptyList()).isEmpty())
    }

    @Test
    fun chartDescriptionsHandleEmptyAndRange() {
        assertEquals("Heart rate, no data", lineChartDescription("Heart rate", emptyList(), "bpm"))
        assertEquals("Heart rate, 50 to 150 bpm, average 100", lineChartDescription("Heart rate", listOf(50f, 150f), "bpm"))
        assertTrue(barChartDescription("Steps", listOf(0f, 0f), "steps").endsWith("no data"))
        assertTrue(barChartDescription("Steps", listOf(1_000f, 3_000f), "steps", 8_000f).contains("goal 8,000"))
    }

    @Test
    fun batteryDrainNeedsTwoReadingsAndADrop() {
        assertNull(batteryDrainPerHour(emptyList()))
        assertNull(batteryDrainPerHour(listOf(BatteryEntity(0, 90))))
        val hour = 3_600_000L
        assertEquals(2f, batteryDrainPerHour(listOf(BatteryEntity(0, 90), BatteryEntity(5 * hour, 80)))!!, 1e-4f)
        // charging: percent went up, so there is no drain to report
        assertNull(batteryDrainPerHour(listOf(BatteryEntity(0, 50), BatteryEntity(hour, 70))))
        // unordered input
        assertEquals(10f, batteryDrainPerHour(listOf(BatteryEntity(hour, 80), BatteryEntity(0, 90)))!!, 1e-4f)
    }

    @Test
    fun batteryTimeLeftUsesTheDrainRate() {
        assertEquals(90f / 0.4f / 24f, batteryDaysLeft(90, 0.4f)!!, 1e-4f)
        assertEquals("About 9 days left", batteryTimeLeftText(90, 0.4f))
        assertEquals("About 1 day left", batteryTimeLeftText(24, 1f))
        assertEquals("Less than a day left", batteryTimeLeftText(10, 1f))
        assertNull(batteryDaysLeft(null, 0.4f))
        assertNull(batteryDaysLeft(90, null))
        assertNull(batteryDaysLeft(90, 0f))
        assertNull(batteryTimeLeftText(null, null))
    }
}
