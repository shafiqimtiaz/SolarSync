package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.WorkoutEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insert(workout: WorkoutEntity): Long

    @Query("SELECT * FROM workouts WHERE startTime = :startTime AND sportKind = :kind LIMIT 1")
    suspend fun findByStart(startTime: Long, kind: Int): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE endTime IS NULL AND sportKind = :kind ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpen(kind: Int): WorkoutEntity?

    @Query("UPDATE workouts SET endTime = :endTime WHERE id = :id")
    suspend fun setEnd(id: Long, endTime: Long)

    @Query("SELECT * FROM workouts WHERE endTime IS NULL AND sportKind = :kind ORDER BY startTime DESC LIMIT 1")
    fun observeOpen(kind: Int): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE endTime IS NULL AND sportKind = :kind ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpenAny(kind: Int): WorkoutEntity?

    @Query("SELECT * FROM workouts ORDER BY startTime DESC LIMIT :limit")
    fun getRecent(limit: Int = 50): Flow<List<WorkoutEntity>>

 
    @Query("SELECT * FROM workouts WHERE startTime BETWEEN :startTs AND :endTs ORDER BY startTime DESC")
    fun observeInRange(startTs: Long, endTs: Long): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts ORDER BY startTime ASC")
    suspend fun getAll(): List<WorkoutEntity>

    @Query("UPDATE workouts SET sportName = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM workouts")
    suspend fun deleteAll()
}
