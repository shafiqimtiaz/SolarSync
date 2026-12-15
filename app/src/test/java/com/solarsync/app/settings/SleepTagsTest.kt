package com.solarsync.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SleepTagsTest {
    @Test fun decodesDatesAndTagsAndDropsJunk() {
        val tags = decodeSleepTags(setOf("2026-12-13|Late coffee", "2026-12-13|Alcohol", "2026-12-12|Workout", "nonsense", "2026-12-11|"))
        assertEquals(
            mapOf(
                LocalDate.of(2026, 12, 13) to setOf("Late coffee", "Alcohol"),
                LocalDate.of(2026, 12, 12) to setOf("Workout")
            ),
            tags
        )
    }
}
