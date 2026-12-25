package com.solarsync.app.domain

import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.StepEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayMathTest {

    @Test
    fun layoutRoundTripsAndMoves() {
        val layout = TodayLayout.Default.move(TodayCard.SLEEP, -1).toggle(TodayCard.HEART)
        assertEquals(listOf(TodayCard.HEART, TodayCard.SLEEP, TodayCard.WORKOUTS), layout.order)
        assertEquals(listOf(TodayCard.SLEEP, TodayCard.WORKOUTS), layout.visible)
        assertEquals("-HEART,SLEEP,WORKOUTS", layout.encode())
        assertEquals(layout, TodayLayout.decode(layout.encode()))
        assertEquals(layout, layout.move(TodayCard.HEART, -1))
    }

    @Test
    fun layoutDecodeToleratesJunk() {
        assertEquals(TodayLayout.Default, TodayLayout.decode(null))
        assertEquals(TodayLayout.Default, TodayLayout.decode(""))
        val decoded = TodayLayout.decode("SLEEP,NOPE,SLEEP,-WORKOUTS")
        assertEquals(listOf(TodayCard.SLEEP, TodayCard.WORKOUTS, TodayCard.HEART), decoded.order)
        assertEquals(setOf(TodayCard.WORKOUTS), decoded.hidden)
    }

    @Test
    fun batteryGainSumsOnlyRisesSinceStart() {
        val history = listOf(
            BatteryEntity(0, 90),
            BatteryEntity(100, 80),
            BatteryEntity(200, 82),
            BatteryEntity(300, 81),
            BatteryEntity(400, 85)
        )
        assertEquals(6, batteryGainedSince(history, 100))
        assertEquals(0, batteryGainedSince(history, 500))
    }

    @Test
    fun outliersAreSingleSpikesOrDips() {
        assertEquals(listOf(3), heartOutliers(listOf(85, 86, 84, 57, 85, 88)))
        // A sustained change is not an outlier.
        assertEquals(emptyList<Int>(), heartOutliers(listOf(80, 82, 120, 122, 121)))
        assertEquals(emptyList<Int>(), heartOutliers(listOf(80)))
    }

    @Test
    fun hourlyBarsFillGapsUpToNow() {
        fun row(hour: Int, steps: Int) = StepEntity(0, steps, 0, 0, 2026, 12, 10, hour, 0)
        assertEquals(listOf(0, 0, 120, 0, 40), hourlyStepBars(listOf(row(2, 120), row(4, 40)), throughHour = 3))
        assertEquals(listOf(0, 0, 0), hourlyStepBars(emptyList(), throughHour = 2))
    }
}
