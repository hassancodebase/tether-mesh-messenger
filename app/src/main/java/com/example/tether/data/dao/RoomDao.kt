package com.example.tether.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.tether.data.entity.Room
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

    @Query("SELECT * FROM rooms WHERE roomId = :roomId LIMIT 1")
    suspend fun getRoomById(roomId: String): Room?

    @Query("SELECT * FROM rooms ORDER BY createdAt DESC")
    suspend fun getAllRoomsSync(): List<Room>

    @Query("DELETE FROM rooms WHERE roomId = :roomId")
    suspend fun deleteRoom(roomId: String)
}
