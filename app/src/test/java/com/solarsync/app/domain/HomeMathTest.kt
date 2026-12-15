package com.solarsync.app.domain

import com.solarsync.app.data.entity.HeartRateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HomeMathTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 14)
    private fun at(h: Int, m: Int) = day.atTime(h, m).toInstant(zone).toEpochMilli()

    @Test
    fun segmentsShowAnyProgressAndCapAtFull() {
        assertEquals(0, filledSegments(0, 480, 10))
        assertEquals(1, filledSegments(5, 480, 10))
        assertEquals(4, filledSegments(188, 480, 10))
        assertEquals(40, filledSegments(30000, 20000, 40))
    }

    @Test
    fun nightIsTheOneEndingThatMorning() {
        val night = SleepNight(day, at(1, 30) - 86_400_000L, at(4, 38), emptyList(), 0, 0, 0, 0)
        assertEquals(night, nightEndingOn(listOf(night), day))
        assertNull(nightEndingOn(listOf(night), day.minusDays(1)))
    }

    @Test
    fun recentBpmIsNewestOldestFirst() {
        val readings = (0 until 30).map { HeartRateEntity(at(10, it), 60 + it, 1) }.shuffled()
        val bpm = recentBpm(readings)
        assertEquals(24, bpm.size)
        assertEquals(66, bpm.first())
        assertEquals(89, bpm.last())
    }

    @Test
    fun textFormats() {
        assertEquals("3h 8m", compactDuration(188))
        assertEquals("45m", compactDuration(45))
        assertEquals("8h", compactDuration(480))
        assertEquals("Good evening", greeting(21))
        assertEquals("Good morning", greeting(7))
    }
}
