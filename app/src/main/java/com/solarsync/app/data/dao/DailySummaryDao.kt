package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.DailySummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailySummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: DailySummaryEntity)

    @Query("SELECT * FROM daily_summary ORDER BY date DESC LIMIT :limit")
    fun getRecent(limit: Int = 30): Flow<List<DailySummaryEntity>>

    @Query("SELECT * FROM daily_summary WHERE date = :date")
    suspend fun getByDate(date: String): DailySummaryEntity?

    @Query("SELECT * FROM daily_summary WHERE date = :date")
    fun observeByDate(date: String): Flow<DailySummaryEntity?>

    @Query("SELECT * FROM daily_summary ORDER BY date DESC LIMIT 1")
    fun getLatest(): Flow<DailySummaryEntity?>

    @Query("SELECT COUNT(*) FROM daily_summary")
    suspend fun getDayCount(): Int

    /** Distinct hour buckets (epoch hours) that have any stored data; mapped to local days in Kotlin. */
    @Query(
        "SELECT DISTINCT timestamp / 3600000 FROM heart_rate " +
            "UNION SELECT DISTINCT timestamp / 3600000 FROM steps " +
            "UNION SELECT DISTINCT timestamp / 3600000 FROM minute_steps"
    )
    suspend fun getDataHourBuckets(): List<Long>

    @Query("SELECT SUM(totalSteps) FROM daily_summary")
    suspend fun getAllTimeSteps(): Int?

 
    @Query("SELECT * FROM daily_summary ORDER BY date ASC")
    suspend fun getAll(): List<DailySummaryEntity>

    @Query("DELETE FROM daily_summary")
    suspend fun deleteAll()
}
