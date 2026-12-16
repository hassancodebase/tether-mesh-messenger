package com.example.tether.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.tether.data.entity.CachedPacket
import com.example.tether.data.entity.MessageType

/**
 * Data Access Object for raw mesh packets cached for duplicate filtering and sync-on-connect.
 */
@Dao
interface PacketDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(packet: CachedPacket)

    @Query("SELECT EXISTS(SELECT 1 FROM cached_packets WHERE packetId = :packetId)")
    suspend fun exists(packetId: String): Boolean

    @Query("SELECT * FROM cached_packets WHERE type = :type AND timestamp >= :sinceTimestamp ORDER BY timestamp ASC")
    suspend fun getRecentPackets(type: MessageType, sinceTimestamp: Long): List<CachedPacket>

    @Query("DELETE FROM cached_packets WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long)
}
