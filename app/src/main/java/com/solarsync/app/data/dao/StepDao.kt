package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.StepEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StepDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(step: StepEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(steps: List<StepEntity>)

    @Query("SELECT * FROM steps WHERE timestamp BETWEEN :startTs AND :endTs ORDER BY timestamp ASC")
    fun getInRange(startTs: Long, endTs: Long): Flow<List<StepEntity>>

    @Query("SELECT SUM(steps) FROM steps WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getTotalSteps(startTs: Long, endTs: Long): Int?

    @Query("SELECT SUM(runSteps) FROM steps WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getTotalRunSteps(startTs: Long, endTs: Long): Int?

    @Query("SELECT SUM(walkSteps) FROM steps WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getTotalWalkSteps(startTs: Long, endTs: Long): Int?

    @Query("SELECT AVG(steps) FROM steps WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getAverageSteps(startTs: Long, endTs: Long): Float?

 
    /** Up to [limit] rows after [afterTs], oldest first: the export reads the table one page at a time. */
    @Query("SELECT * FROM steps WHERE timestamp > :afterTs ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getPage(afterTs: Long, limit: Int): List<StepEntity>

    @Query("DELETE FROM steps")
    suspend fun deleteAll()
}
