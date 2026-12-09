package com.solarsync.app.ble

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeWakeupTest {

    @Test
    fun shouldScanOnlyWhileTheWatchIsSavedAndOffline() {
        assertTrue(RangeWakeupPolicy.shouldScan(hasWatch = true, connected = false, userDisconnected = false, mayScan = true))
        // A live link needs no scan.
        assertFalse(RangeWakeupPolicy.shouldScan(true, true, false, true))
        // No saved watch, nothing to wait for.
        assertFalse(RangeWakeupPolicy.shouldScan(false, false, false, true))
        // The user asked to stay disconnected.
        assertFalse(RangeWakeupPolicy.shouldScan(true, false, true, true))
        // No scan permission.
        assertFalse(RangeWakeupPolicy.shouldScan(true, false, false, false))
    }

    @Test
    fun needsRearmForANewWatchOrAnOldScan() {
        val now = 1_000_000L
        assertTrue(RangeWakeupPolicy.needsRearm(armedAddress = null, address = "AA:BB", armedAtMs = now, nowMs = now))
        assertTrue(RangeWakeupPolicy.needsRearm("CC:DD", "AA:BB", now, now))
        // MAC addresses differ only in case.
        assertFalse(RangeWakeupPolicy.needsRearm("aa:bb", "AA:BB", now, now))
        assertFalse(RangeWakeupPolicy.needsRearm("AA:BB", "AA:BB", now, now + RangeWakeupPolicy.ARM_LIFETIME_MS - 1))
        assertTrue(RangeWakeupPolicy.needsRearm("AA:BB", "AA:BB", now, now + RangeWakeupPolicy.ARM_LIFETIME_MS))
    }
}
