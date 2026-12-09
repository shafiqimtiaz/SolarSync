package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.BatteryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BatteryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(battery: BatteryEntity)

    @Query("SELECT * FROM battery ORDER BY timestamp DESC LIMIT 1")
    fun getLatest(): Flow<BatteryEntity?>

    @Query("SELECT * FROM battery WHERE timestamp BETWEEN :startTs AND :endTs ORDER BY timestamp ASC")
    fun getInRange(startTs: Long, endTs: Long): Flow<List<BatteryEntity>>

 
    @Query("DELETE FROM battery")
    suspend fun deleteAll()
}
