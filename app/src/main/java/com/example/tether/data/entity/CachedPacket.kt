package com.example.tether.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stores serialized mesh packets in Room for two purposes:
 * 1. Persistent duplicate detection across app restarts.
 * 2. Store-and-forward (sync-on-connect): when a new peer connects later, we can forward
 *    recent SOS alerts (last 6h) and chat packets (last 30m), even for rooms we haven't joined.
 */
@Entity(
    tableName = "cached_packets",
    indices = [Index(value = ["type", "timestamp"])]
)
data class CachedPacket(
    @PrimaryKey
    val packetId: String,
    val type: MessageType,
    val roomId: String,
    val timestamp: Long,
    val jsonPayload: String
)
