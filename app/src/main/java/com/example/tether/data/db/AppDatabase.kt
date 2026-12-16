package com.example.tether.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room as RoomBuilder
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.tether.data.dao.MessageDao
import com.example.tether.data.dao.PacketDao
import com.example.tether.data.dao.RoomDao
import com.example.tether.data.entity.CachedPacket
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.Room

/**
 * Single shared Room database for Tether.
 * Stores joined rooms, decrypted chat/SOS messages, and cached mesh packets for store-and-forward.
 */
@Database(
    entities = [Message::class, Room::class, CachedPacket::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao
    abstract fun roomDao(): RoomDao
    abstract fun packetDao(): PacketDao

    companion object {
        private const val DATABASE_NAME = "tether_mesh.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: RoomBuilder.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
