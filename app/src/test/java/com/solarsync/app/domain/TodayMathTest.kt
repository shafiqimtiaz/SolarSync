package com.solarsync.app.domain

import com.solarsync.app.data.entity.BatteryEntity
import com.solarsync.app.data.entity.StepEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayMathTest {

    @Test
    fun insightCoversTheDay() {
        assertEquals("A fresh day. A short walk gets things going.", todayInsight(0, 8000, 0, 30, 7))
        assertEquals("Quiet morning so far. A 10-minute walk would make a good start.", todayInsight(21, 8000, 0, 30, 11))
        assertEquals("Past halfway: 3,000 steps to go.", todayInsight(5000, 8000, 10, 30, 15))
        assertEquals("6,000 steps to your goal. About 60 minutes of walking.", todayInsight(2000, 8000, 10, 30, 15))
        assertEquals("6,000 steps to your goal. An evening stroll would get you close.", todayInsight(2000, 8000, 10, 30, 21))
        assertEquals("Step goal done. 5 more active minutes closes the day.", todayInsight(9000, 8000, 25, 30, 18))
        assertEquals("Both goals done. Nice work today.", todayInsight(9000, 8000, 30, 30, 18))
    }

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
