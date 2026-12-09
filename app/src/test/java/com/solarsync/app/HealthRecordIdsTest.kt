package com.solarsync.app

import com.solarsync.app.health.HealthRecordIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same stored row must always get the same Health Connect id, so a sync never adds a copy. */
class HealthRecordIdsTest {

    @Test
    fun heartRateIdIsStablePerTimestamp() {
        assertEquals(HealthRecordIds.heartRate(1_765_300_000_000), HealthRecordIds.heartRate(1_765_300_000_000))
        assertNotEquals(HealthRecordIds.heartRate(1_765_300_000_000), HealthRecordIds.heartRate(1_765_300_060_000))
    }

    @Test
    fun stepIdIsStablePerDay() {
        assertEquals("solarsync-steps-2026-12-09", HealthRecordIds.steps("2026-12-09"))
        assertNotEquals(HealthRecordIds.steps("2026-12-09"), HealthRecordIds.steps("2026-12-10"))
    }

    @Test
    fun sleepIdIsStablePerSession() {
        assertEquals(HealthRecordIds.sleep(1_000), HealthRecordIds.sleep(1_000))
        assertNotEquals(HealthRecordIds.sleep(1_000), HealthRecordIds.sleep(2_000))
    }

    @Test
    fun theThreeKindsNeverShareAnId() {
        val ids = setOf(
            HealthRecordIds.heartRate(7),
            HealthRecordIds.steps("7"),
            HealthRecordIds.sleep(7)
        )
        assertEquals(3, ids.size)
        ids.forEach { assertTrue(it.startsWith("solarsync-")) }
    }
}
