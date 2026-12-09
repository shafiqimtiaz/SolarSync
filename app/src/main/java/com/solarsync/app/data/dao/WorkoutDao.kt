package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.WorkoutEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insert(workout: WorkoutEntity): Long

    @Query("SELECT * FROM workouts WHERE endTime IS NULL AND sportKind = :kind ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpen(kind: Int): WorkoutEntity?

    @Query("UPDATE workouts SET endTime = :endTime WHERE id = :id")
    suspend fun setEnd(id: Long, endTime: Long)

    @Query("SELECT * FROM workouts ORDER BY startTime DESC LIMIT :limit")
    fun getRecent(limit: Int = 50): Flow<List<WorkoutEntity>>
}
