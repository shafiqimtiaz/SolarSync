package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.SleepFrameEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SleepFrameDao {
    @Insert
    suspend fun insert(frame: SleepFrameEntity)

    @Query("SELECT * FROM sleep_frames ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int = 100): Flow<List<SleepFrameEntity>>

    @Query("SELECT COUNT(*) FROM sleep_frames")
    fun getCount(): Flow<Int>

    @Query("DELETE FROM sleep_frames")
    suspend fun deleteAll()
}
