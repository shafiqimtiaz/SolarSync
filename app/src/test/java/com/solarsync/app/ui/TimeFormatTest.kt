package com.solarsync.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {
    @Test
    fun `24-hour labels are two digits`() {
        assertEquals("00", hourLabel(0, true))
        assertEquals("09", hourLabel(9, true))
        assertEquals("23", hourLabel(23, true))
    }

    @Test
    fun `12-hour labels use a and p`() {
        assertEquals("12a", hourLabel(0, false))
        assertEquals("9a", hourLabel(9, false))
        assertEquals("12p", hourLabel(12, false))
        assertEquals("11p", hourLabel(23, false))
    }
}
