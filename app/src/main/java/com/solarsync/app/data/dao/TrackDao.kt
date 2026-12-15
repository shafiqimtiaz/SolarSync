package com.solarsync.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.solarsync.app.data.entity.TrackPointEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Insert
    suspend fun insert(point: TrackPointEntity)

    @Insert
    suspend fun insertAll(points: List<TrackPointEntity>)

    @Query("SELECT * FROM track_points ORDER BY workoutId ASC, timestamp ASC")
    suspend fun getAll(): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE workoutId = :workoutId ORDER BY timestamp ASC")
    suspend fun getFor(workoutId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE workoutId = :workoutId ORDER BY timestamp ASC")
    fun observeFor(workoutId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT COUNT(*) FROM track_points WHERE workoutId = :workoutId")
    suspend fun countFor(workoutId: Long): Int

    @Query("DELETE FROM track_points WHERE workoutId = :workoutId")
    suspend fun deleteFor(workoutId: Long)

    @Query("DELETE FROM track_points")
    suspend fun deleteAll()
}
