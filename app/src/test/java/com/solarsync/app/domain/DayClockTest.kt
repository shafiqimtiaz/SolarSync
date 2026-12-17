package com.solarsync.app.domain

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

class DayClockTest {

    private val newYork = ZoneId.of("America/New_York")
    private val hour = 3_600_000L

    @Test
    fun normalDayIsTwentyFourHours() {
        assertEquals(24 * hour, millisUntilNextDay(ZonedDateTime.of(2026, 12, 9, 0, 0, 0, 0, newYork)))
    }

    @Test
    fun springForwardDayIsTwentyThreeHours() {
        assertEquals(23 * hour, millisUntilNextDay(ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, newYork)))
    }

    @Test
    fun fallBackDayIsTwentyFiveHours() {
        assertEquals(25 * hour, millisUntilNextDay(ZonedDateTime.of(2026, 11, 1, 0, 0, 0, 0, newYork)))
    }

    @Test
    fun dayBoundsFollowTheZone() {
        val springDay = LocalDate.of(2026, 3, 8)
        val length = springDay.endMillis(newYork) + 1 - springDay.startMillis(newYork)
        assertEquals(23 * hour, length)
    }

    @Test
    fun checkIntervalIsCappedAtOneMinuteAndNeverBusy() {
        assertEquals(60_000L, millisUntilNextDateCheck(ZonedDateTime.of(2026, 12, 9, 12, 0, 0, 0, newYork)))
        // 100 ms before midnight: wait a little past it, but not less than one second
        val almost = ZonedDateTime.of(2026, 12, 9, 23, 59, 59, 900_000_000, newYork)
        assertEquals(1_000L, millisUntilNextDateCheck(almost))
    }

    @Test
    fun todayFlowEmitsTheNewDateAfterMidnight() = runBlocking {
        val calls = AtomicInteger()
        val utc = ZoneId.of("UTC")
        val dates = withTimeout(15_000) {
            todayFlow(zone = { utc }, nowProvider = {
                if (calls.getAndIncrement() == 0) ZonedDateTime.of(2026, 12, 9, 23, 59, 59, 900_000_000, it)
                else ZonedDateTime.of(2026, 12, 10, 0, 0, 1, 0, it)
            }).take(2).toList()
        }
        assertEquals(listOf(LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 10)), dates)
    }

    @Test
    fun parsesIsoDatesAndRejectsAnythingElse() {
        assertEquals(LocalDate.of(2026, 12, 17), "2026-12-17".toLocalDateOrNull())
        assertEquals(null, "2026-13-01".toLocalDateOrNull())
        assertEquals(null, "".toLocalDateOrNull())
    }
}
