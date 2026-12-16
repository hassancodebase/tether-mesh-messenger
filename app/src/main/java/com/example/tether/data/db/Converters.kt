package com.example.tether.data.db

import androidx.room.TypeConverter
import com.example.tether.data.entity.MessageType

/**
 * Room type converters for persisting enum values as Strings in SQLite.
 */
class Converters {

    @TypeConverter
    fun fromMessageType(type: MessageType): String = type.name

    @TypeConverter
    fun toMessageType(value: String): MessageType {
        return try {
            MessageType.valueOf(value)
        } catch (_: IllegalArgumentException) {
            MessageType.CHAT
        }
    }
}
