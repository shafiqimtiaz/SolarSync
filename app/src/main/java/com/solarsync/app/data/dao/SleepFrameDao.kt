package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.SleepFrameEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SleepFrameDao {
    @Insert
    suspend fun insert(frame: SleepFrameEntity)

    @Query("SELECT COUNT(*) FROM sleep_frames WHERE timestamp = :timestamp AND hex = :hex")
    suspend fun countSame(timestamp: Long, hex: String): Int

    @Query("SELECT * FROM sleep_frames ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int = 100): Flow<List<SleepFrameEntity>>

    @Query("SELECT * FROM sleep_frames WHERE timestamp >= :fromMs ORDER BY timestamp ASC, id ASC")
    fun getSince(fromMs: Long): Flow<List<SleepFrameEntity>>

    @Query("SELECT * FROM sleep_frames WHERE timestamp >= :fromMs ORDER BY timestamp ASC, id ASC")
    suspend fun getSinceOnce(fromMs: Long): List<SleepFrameEntity>

    @Query("SELECT COUNT(*) FROM sleep_frames")
    fun getCount(): Flow<Int>

    @Query("DELETE FROM sleep_frames")
    suspend fun deleteAll()
}
