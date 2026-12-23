package com.example.tether.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.tether.data.entity.Room
import com.example.tether.data.entity.RoomWithUnread
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for joined/created private chat rooms.
 */
@Dao
interface RoomDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(room: Room)

    @Query("SELECT * FROM rooms ORDER BY createdAt DESC")
    fun getAllRooms(): Flow<List<Room>>

    @Query(
        "SELECT rooms.*, " +
            "(SELECT COUNT(*) FROM messages WHERE messages.roomId = rooms.roomId " +
            "AND messages.type = 'CHAT' AND messages.isMine = 0 AND messages.isRead = 0) AS unreadCount " +
            "FROM rooms ORDER BY rooms.createdAt DESC"
    )
    fun getAllRoomsWithUnread(): Flow<List<RoomWithUnread>>

    @Query("SELECT * FROM rooms WHERE roomId = :roomId LIMIT 1")
    suspend fun getRoomById(roomId: String): Room?

    @Query("SELECT * FROM rooms ORDER BY createdAt DESC")
    suspend fun getAllRoomsSync(): List<Room>

    @Query("DELETE FROM rooms WHERE roomId = :roomId")
    suspend fun deleteRoom(roomId: String)
}
