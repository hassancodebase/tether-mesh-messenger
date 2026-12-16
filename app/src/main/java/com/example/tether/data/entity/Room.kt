package com.example.tether.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room database entity representing a private mesh chat room the user has created or joined.
 *
 * Storing [derivedKeyBase64] locally allows the app to decrypt incoming room messages
 * automatically even after an app restart, without storing the raw passcode.
 */
@Entity(tableName = "rooms")
data class Room(
    @PrimaryKey
    val roomId: String,
    val name: String,
    val derivedKeyBase64: String,
    val createdAt: Long
)
