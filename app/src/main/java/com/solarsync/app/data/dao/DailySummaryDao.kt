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

    @Query("SELECT * FROM daily_summary ORDER BY date DESC LIMIT 1")
    fun getLatest(): Flow<DailySummaryEntity?>

    @Query("SELECT SUM(totalSteps) FROM daily_summary")
    suspend fun getAllTimeSteps(): Int?
}
