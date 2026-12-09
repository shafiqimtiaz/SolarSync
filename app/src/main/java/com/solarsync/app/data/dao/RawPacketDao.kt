package com.solarsync.app.data.dao

import androidx.room.*
import com.solarsync.app.data.entity.RawPacketEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RawPacketDao {
    @Insert
    suspend fun insert(packet: RawPacketEntity)

    /** One transaction for the whole batch. */
    @Insert
    suspend fun insertAll(packets: List<RawPacketEntity>)

    /** The newest [limit] packets, newest first. */
    @Query("SELECT * FROM raw_packets WHERE timestamp >= :sinceTs ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentSince(sinceTs: Long, limit: Int): List<RawPacketEntity>

    @Query("SELECT COUNT(*) FROM raw_packets WHERE decoded = 0")
    fun unknownCount(): Flow<Int>

    @Query("SELECT * FROM raw_packets WHERE timestamp >= :sinceTs ORDER BY timestamp ASC, id ASC")
    suspend fun getSince(sinceTs: Long): List<RawPacketEntity>

    @Query("DELETE FROM raw_packets WHERE timestamp < :beforeTs")
    suspend fun deleteOlderThan(beforeTs: Long)

    @Query("SELECT COUNT(*) FROM raw_packets")
    suspend fun countAll(): Int

    /**
     * Storage cap for the Bluetooth dump: keeps only the newest [keep] packets
     * and deletes the rest. Called alongside the age-based trim at startup.
     */
    @Query("DELETE FROM raw_packets WHERE id NOT IN (SELECT id FROM raw_packets ORDER BY timestamp DESC, id DESC LIMIT :keep)")
    suspend fun trimToNewest(keep: Int)

 
    @Query("DELETE FROM raw_packets")
    suspend fun deleteAll()
}
