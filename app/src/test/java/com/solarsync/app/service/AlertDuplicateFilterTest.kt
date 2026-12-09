package com.solarsync.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDuplicateFilterTest {

    @Test
    fun sameKeyInsideWindowIsDropped() {
        val filter = AlertDuplicateFilter(windowMs = 5_000)
        assertFalse(filter.isDuplicate("a", 0))
        assertTrue(filter.isDuplicate("a", 4_999))
    }

    @Test
    fun sameKeyAfterWindowIsAcceptedAgain() {
        val filter = AlertDuplicateFilter(windowMs = 5_000)
        assertFalse(filter.isDuplicate("a", 0))
        assertFalse(filter.isDuplicate("a", 5_000))
    }

    @Test
    fun differentKeysAreIndependent() {
        val filter = AlertDuplicateFilter()
        assertFalse(filter.isDuplicate("a", 0))
        assertFalse(filter.isDuplicate("b", 1))
    }

    @Test
    fun memoryStaysBounded() {
        val filter = AlertDuplicateFilter(windowMs = 1_000_000, capacity = 4)
        (0 until 1_000).forEach { assertFalse(filter.isDuplicate("k$it", it.toLong())) }
        // the oldest keys were forgotten, the newest are still remembered
        assertFalse(filter.isDuplicate("k0", 1_001))
        assertTrue(filter.isDuplicate("k999", 1_002))
    }
}
