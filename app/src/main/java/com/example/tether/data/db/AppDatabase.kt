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

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Single shared Room database for Tether.
 * Stores joined rooms, decrypted chat/SOS messages, and cached mesh packets for store-and-forward.
 */
@Database(
    entities = [Message::class, Room::class, CachedPacket::class],
    version = 5,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao
    abstract fun roomDao(): RoomDao
    abstract fun packetDao(): PacketDao

    companion object {
        private const val DATABASE_NAME = "tether_mesh.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN isRead INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN reasonTag TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaPath TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Version 4 includes MessageType.AUDIO enum support
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN replyToId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE messages ADD COLUMN replyToSender TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE messages ADD COLUMN replyToText TEXT DEFAULT NULL")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: RoomBuilder.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(true)
                    .build().also { instance = it }
            }
        }
    }
}
