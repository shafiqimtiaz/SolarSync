package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.HeartRateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HeartRateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rate: HeartRateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rates: List<HeartRateEntity>)

    @Query("SELECT * FROM heart_rate ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int = 100): Flow<List<HeartRateEntity>>

    @Query("SELECT * FROM heart_rate WHERE timestamp BETWEEN :startTs AND :endTs ORDER BY timestamp ASC")
    fun getInRange(startTs: Long, endTs: Long): Flow<List<HeartRateEntity>>

    @Query("SELECT * FROM heart_rate WHERE timestamp BETWEEN :startTs AND :endTs ORDER BY timestamp ASC")
    suspend fun getListInRange(startTs: Long, endTs: Long): List<HeartRateEntity>

    @Query("SELECT AVG(bpm) FROM heart_rate WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getAverage(startTs: Long, endTs: Long): Float?

    @Query("SELECT MAX(bpm) FROM heart_rate WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getMax(startTs: Long, endTs: Long): Int?

    @Query("SELECT MIN(bpm) FROM heart_rate WHERE timestamp BETWEEN :startTs AND :endTs")
    suspend fun getMin(startTs: Long, endTs: Long): Int?

    @Query("SELECT * FROM heart_rate ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatest(): HeartRateEntity?

 
    @Query("SELECT * FROM heart_rate ORDER BY timestamp ASC")
    suspend fun getAll(): List<HeartRateEntity>

    @Query("DELETE FROM heart_rate")
    suspend fun deleteAll()
}
