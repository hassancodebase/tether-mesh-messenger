package com.example.tether.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room database entity representing either an encrypted room chat message (already decrypted
 * for a joined room) or a public SOS emergency alert.
 */
@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["roomId", "timestamp"]),
        Index(value = ["type", "timestamp"])
    ]
)
data class Message(
    @PrimaryKey
    val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val timestamp: Long,
    val isMine: Boolean,
    val hopCount: Int,
    val type: MessageType,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracy: Float? = null,
    val isRead: Boolean = false,
    val reasonTag: String? = null,
    val mediaPath: String? = null,
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToText: String? = null
)
