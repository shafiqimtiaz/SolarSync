package com.solarsync.app.health

/**
 * Sleep sessions for Health Connect. The watch's sleep records are decoded in Phase 2, so this
 * interface stays empty until then. Nothing else in the sync code needs to change after that.
 */
interface SleepHealthSource {
    suspend fun sessions(startMs: Long, endMs: Long): List<SleepSession>
}

data class SleepSession(val startMs: Long, val endMs: Long)

/** Returns nothing until the sleep protocol is known. */
class StubSleepHealthSource : SleepHealthSource {
    override suspend fun sessions(startMs: Long, endMs: Long): List<SleepSession> = emptyList()
}
