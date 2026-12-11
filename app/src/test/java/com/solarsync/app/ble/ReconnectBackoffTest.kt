package com.solarsync.app.ble

import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectBackoffTest {

    @Test
    fun doublesFromTwoSeconds() {
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L), (1..5).map(::reconnectDelayMs))
    }

    @Test
    fun capsAtOneMinute() {
        assertEquals(60_000L, reconnectDelayMs(6))
        assertEquals(60_000L, reconnectDelayMs(1_000))
        assertEquals(60_000L, reconnectDelayMs(Int.MAX_VALUE))
    }

    @Test
    fun treatsAttemptZeroAsTheFirst() {
        assertEquals(2_000L, reconnectDelayMs(0))
    }
}
