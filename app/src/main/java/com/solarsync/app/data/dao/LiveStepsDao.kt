package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.LiveStepsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LiveStepsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(liveSteps: LiveStepsEntity)

    @Query("SELECT * FROM live_steps WHERE date = :date")
    suspend fun getByDate(date: String): LiveStepsEntity?

    @Query("SELECT * FROM live_steps ORDER BY date DESC")
    fun getAll(): Flow<List<LiveStepsEntity>>

    @Query("DELETE FROM live_steps")
    suspend fun deleteAll()
}
