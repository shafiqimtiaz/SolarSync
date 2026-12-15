package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.BatteryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BatteryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(battery: BatteryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<BatteryEntity>)

    @Query("SELECT * FROM battery ORDER BY timestamp DESC LIMIT 1")
    fun getLatest(): Flow<BatteryEntity?>

    @Query("SELECT * FROM battery WHERE timestamp BETWEEN :startTs AND :endTs ORDER BY timestamp ASC")
    fun getInRange(startTs: Long, endTs: Long): Flow<List<BatteryEntity>>

 
    /** Up to [limit] rows after [afterTs], oldest first: the export reads the table one page at a time. */
    @Query("SELECT * FROM battery WHERE timestamp > :afterTs ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getPage(afterTs: Long, limit: Int): List<BatteryEntity>

    @Query("DELETE FROM battery")
    suspend fun deleteAll()
}
