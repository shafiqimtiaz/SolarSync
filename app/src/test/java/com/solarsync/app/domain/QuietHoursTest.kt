package com.solarsync.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {

    private fun min(hour: Int, minute: Int = 0) = hour * 60 + minute
    private val start = min(22)
    private val end = min(7)

    @Test fun windowCrossingMidnight() {
        assertTrue(isInQuietHours(min(22), start, end))
        assertTrue(isInQuietHours(min(23, 59), start, end))
        assertTrue(isInQuietHours(min(0), start, end))
        assertTrue(isInQuietHours(min(6, 59), start, end))
        assertFalse(isInQuietHours(min(7), start, end))
        assertFalse(isInQuietHours(min(12), start, end))
        assertFalse(isInQuietHours(min(21, 59), start, end))
    }

    @Test fun windowWithinOneDay() {
        assertFalse(isInQuietHours(min(12, 59), min(13), min(15)))
        assertTrue(isInQuietHours(min(13), min(13), min(15)))
        assertTrue(isInQuietHours(min(14, 59), min(13), min(15)))
        assertFalse(isInQuietHours(min(15), min(13), min(15)))
    }

    @Test fun windowStartingAtMidnight() {
        assertTrue(isInQuietHours(0, 0, min(6)))
        assertFalse(isInQuietHours(min(6), 0, min(6)))
        assertFalse(isInQuietHours(min(23, 59), 0, min(6)))
    }

    @Test fun equalTimesMakeAnEmptyWindow() {
        assertFalse(isInQuietHours(min(22), min(22), min(22)))
        assertFalse(isInQuietHours(0, 0, 0))
    }
}
