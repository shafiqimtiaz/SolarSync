package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.RawPacketEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RawPacketDao {
    @Insert
    suspend fun insert(packet: RawPacketEntity)

    @Query("SELECT COUNT(*) FROM raw_packets WHERE decoded = 0")
    fun unknownCount(): Flow<Int>

    @Query("SELECT * FROM raw_packets WHERE timestamp >= :sinceTs ORDER BY timestamp ASC, id ASC")
    suspend fun getSince(sinceTs: Long): List<RawPacketEntity>

    @Query("DELETE FROM raw_packets WHERE timestamp < :beforeTs")
    suspend fun deleteOlderThan(beforeTs: Long)

 
    @Query("DELETE FROM raw_packets")
    suspend fun deleteAll()
}
