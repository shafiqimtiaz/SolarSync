package com.solarsync.app.health

import com.solarsync.app.data.dao.SleepFrameDao
import com.solarsync.app.domain.SleepDecoder
import com.solarsync.app.domain.SleepStageSpan
import javax.inject.Inject

interface SleepHealthSource {
    suspend fun sessions(startMs: Long, endMs: Long): List<SleepSession>
}

data class SleepSession(val startMs: Long, val endMs: Long, val stages: List<SleepStageSpan> = emptyList())

/** One session per decoded night, from the stored watch frames. */
class DecodedSleepHealthSource @Inject constructor(private val dao: SleepFrameDao) : SleepHealthSource {
    override suspend fun sessions(startMs: Long, endMs: Long): List<SleepSession> =
        SleepDecoder.decodeNights(dao.getSinceOnce(startMs))
            .filter { it.endMs in startMs..endMs }
            .map { SleepSession(it.startMs, it.endMs, it.spans) }
}
