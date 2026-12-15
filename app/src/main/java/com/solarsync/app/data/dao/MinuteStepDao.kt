package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.MinuteStepEntity

@Dao
interface MinuteStepDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(step: MinuteStepEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(steps: List<MinuteStepEntity>)

    @Query("SELECT SUM(steps) FROM minute_steps WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getTotal(startTs: Long, endTs: Long): Int?

    @Query("SELECT COUNT(*) FROM minute_steps WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getCount(startTs: Long, endTs: Long): Int

    /** Minutes in the range with at least [minSteps] steps. */
    @Query("SELECT COUNT(*) FROM minute_steps WHERE timestamp BETWEEN :startTs AND :endTs AND steps >= :minSteps")
    suspend fun getActiveMinutes(startTs: Long, endTs: Long, minSteps: Int): Int

    @Query("SELECT COUNT(*) FROM minute_steps WHERE timestamp BETWEEN :startTs AND :endTs AND steps > 0")
    suspend fun getMovingMinutes(startTs: Long, endTs: Long): Int

 
    @Query("SELECT * FROM minute_steps WHERE timestamp BETWEEN :startTs AND :endTs ORDER BY timestamp ASC")
    suspend fun getListInRange(startTs: Long, endTs: Long): List<MinuteStepEntity>

    /** Up to [limit] rows after [afterTs], oldest first: the export reads the table one page at a time. */
    @Query("SELECT * FROM minute_steps WHERE timestamp > :afterTs ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getPage(afterTs: Long, limit: Int): List<MinuteStepEntity>

    @Query("SELECT MAX(timestamp) FROM minute_steps")
    suspend fun getLatestTimestamp(): Long?

    @Query("DELETE FROM minute_steps")
    suspend fun deleteAll()
}
