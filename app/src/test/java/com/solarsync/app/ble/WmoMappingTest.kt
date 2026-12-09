package com.solarsync.app.ble

import com.solarsync.app.weather.WmoMapping
import org.junit.Assert.assertEquals
import org.junit.Test

class WmoMappingTest {
    @Test fun dayAndNightVariants() {
        assertEquals(0x01, WmoMapping.toWatchType(0, isDay = true))
        assertEquals(0x0C, WmoMapping.toWatchType(0, isDay = false))
        assertEquals(0x0D, WmoMapping.toWatchType(3, isDay = false))
        assertEquals(0x0E, WmoMapping.toWatchType(63, isDay = false))
        assertEquals(0x04, WmoMapping.toWatchType(95, isDay = false))
        assertEquals(0x08, WmoMapping.toWatchType(73))
        assertEquals(0x0A, WmoMapping.toWatchType(45))
        assertEquals(0, WmoMapping.toWatchType(1234))
    }
}
