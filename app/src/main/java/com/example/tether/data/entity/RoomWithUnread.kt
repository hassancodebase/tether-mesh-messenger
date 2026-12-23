package com.example.tether.data.entity

import androidx.room.Embedded

/**
 * Data holder combining a [Room] entity with its count of unread incoming chat messages.
 */
data class RoomWithUnread(
    @Embedded
    val room: Room,
    val unreadCount: Int = 0
)
