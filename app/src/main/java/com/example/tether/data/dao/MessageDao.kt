package com.example.tether.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.MessageType
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for chat messages and SOS alerts stored locally.
 */
@Dao
interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: Message)

    /**
     * Observes all chat messages (text, photos, voice memos) in a room ordered chronologically.
     */
    @Query("SELECT * FROM messages WHERE roomId = :roomId AND type != 'SOS' ORDER BY timestamp ASC")
    fun getMessagesForRoom(roomId: String): Flow<List<Message>>

    /**
     * Observes all received/sent SOS alerts ordered newest first.
     */
    @Query("SELECT * FROM messages WHERE type = 'SOS' ORDER BY timestamp DESC")
    fun getAllSosMessages(): Flow<List<Message>>

    /**
     * Observes how many incoming SOS alerts arrived after [lastSeenTimestamp].
     */
    @Query("SELECT COUNT(*) FROM messages WHERE type = 'SOS' AND isMine = 0 AND timestamp > :lastSeenTimestamp")
    fun getUnreadSosCount(lastSeenTimestamp: Long): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Query(
        "SELECT * FROM messages WHERE type = 'SOS' AND senderId = :senderId " +
            "AND timestamp >= :sinceTimestamp ORDER BY timestamp DESC LIMIT 1"
    )
    suspend fun findRecentSosFromSender(senderId: String, sinceTimestamp: Long): Message?

    @Query(
        "UPDATE messages SET senderName = :senderName, text = :text, timestamp = :timestamp, " +
            "hopCount = :hopCount, lat = :lat, lng = :lng, accuracy = :accuracy, " +
            "reasonTag = COALESCE(:reasonTag, reasonTag) WHERE id = :existingId"
    )
    suspend fun updateSosAlert(
        existingId: String,
        senderName: String,
        text: String,
        timestamp: Long,
        hopCount: Int,
        lat: Double?,
        lng: Double?,
        accuracy: Float?,
        reasonTag: String? = null
    )

    @Query("UPDATE messages SET isRead = 1 WHERE roomId = :roomId AND isRead = 0")
    suspend fun markMessagesAsRead(roomId: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessageById(id: String)

    @Query("DELETE FROM messages WHERE id IN (:ids)")
    suspend fun deleteMessagesByIds(ids: List<String>)

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: String): Message?

    @Query("SELECT * FROM messages WHERE id IN (:ids)")
    suspend fun getMessagesByIds(ids: List<String>): List<Message>

    @Query("DELETE FROM messages WHERE roomId = :roomId")
    suspend fun deleteMessagesForRoom(roomId: String)

    @Query("SELECT * FROM messages WHERE roomId = :roomId")
    suspend fun getMessagesForRoomSync(roomId: String): List<Message>

    @Query("SELECT * FROM messages WHERE type = :type AND timestamp >= :sinceTimestamp ORDER BY timestamp ASC")
    suspend fun getRecentMessagesByType(type: MessageType, sinceTimestamp: Long): List<Message>
}
