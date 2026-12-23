package com.example.tether.data.repository

import com.example.tether.data.dao.MessageDao
import com.example.tether.data.dao.PacketDao
import com.example.tether.data.dao.RoomDao
import com.example.tether.data.entity.CachedPacket
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.MessageType
import com.example.tether.data.entity.Room
import com.example.tether.data.prefs.AppPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

import com.example.tether.data.entity.RoomWithUnread

/**
 * Single source of truth for Tether's local data (rooms, messages, cached relay packets,
 * and device/user preferences).
 */
class TetherRepository(
    private val messageDao: MessageDao,
    private val roomDao: RoomDao,
    private val packetDao: PacketDao,
    val preferences: AppPreferences
) {

    fun observeAllRooms(): Flow<List<Room>> = roomDao.getAllRooms()

    fun observeAllRoomsWithUnread(): Flow<List<RoomWithUnread>> =
        roomDao.getAllRoomsWithUnread()

    suspend fun markMessagesAsRead(roomId: String) {
        messageDao.markMessagesAsRead(roomId)
    }

    fun observeMessagesForRoom(roomId: String): Flow<List<Message>> =
        messageDao.getMessagesForRoom(roomId)

    fun observeAllSosMessages(): Flow<List<Message>> = messageDao.getAllSosMessages()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUnreadSosCount(): Flow<Int> =
        preferences.lastSeenSosTimestampFlow.flatMapLatest { lastSeen ->
            messageDao.getUnreadSosCount(lastSeen)
        }

    suspend fun saveRoom(room: Room) {
        roomDao.insert(room)
    }

    suspend fun getRoomById(roomId: String): Room? = roomDao.getRoomById(roomId)

    suspend fun deleteRoom(roomId: String) {
        val messages = messageDao.getMessagesForRoomSync(roomId)
        for (msg in messages) {
            if (!msg.mediaPath.isNullOrBlank()) {
                com.example.tether.util.ImageUtil.deleteImageFile(msg.mediaPath)
            }
        }
        messageDao.deleteMessagesForRoom(roomId)
        roomDao.deleteRoom(roomId)
    }

    suspend fun deleteMessagesForMe(messages: List<Message>) {
        for (msg in messages) {
            if (!msg.mediaPath.isNullOrBlank()) {
                com.example.tether.util.ImageUtil.deleteImageFile(msg.mediaPath)
            }
        }
        messageDao.deleteMessagesByIds(messages.map { it.id })
    }

    suspend fun deleteMessageById(id: String) {
        val msg = messageDao.getMessageById(id)
        if (msg != null && !msg.mediaPath.isNullOrBlank()) {
            com.example.tether.util.ImageUtil.deleteImageFile(msg.mediaPath)
        }
        messageDao.deleteMessageById(id)
    }

    suspend fun saveMessage(message: Message) {
        messageDao.insert(message)
    }

    /**
     * Inserts a new SOS alert or updates an active alert from the same sender within 10 minutes
     * so 30-second re-broadcasts keep coordinates fresh without creating duplicate cards.
     *
     * @return true if this is a new SOS alert, false if it updated an existing active alert.
     */
    suspend fun saveOrUpdateIncomingSos(message: Message): Boolean {
        val windowStart = message.timestamp - SOS_DEDUP_WINDOW_MS
        val existing = messageDao.findRecentSosFromSender(message.senderId, windowStart)
        return if (existing != null) {
            messageDao.updateSosAlert(
                existingId = existing.id,
                senderName = message.senderName,
                text = message.text,
                timestamp = message.timestamp,
                hopCount = message.hopCount,
                lat = message.lat,
                lng = message.lng,
                accuracy = message.accuracy,
                reasonTag = message.reasonTag
            )
            false
        } else {
            messageDao.insert(message)
            true
        }
    }

    suspend fun hasSeenMessageOrPacket(packetId: String): Boolean {
        return packetDao.exists(packetId) || messageDao.exists(packetId)
    }

    suspend fun saveCachedPacket(packet: CachedPacket) {
        packetDao.insert(packet)
    }

    suspend fun getRecentPacketsForSync(
        type: MessageType,
        sinceTimestamp: Long
    ): List<CachedPacket> {
        return packetDao.getRecentPackets(type, sinceTimestamp)
    }

    suspend fun pruneOldCachedPackets(cutoffTimestamp: Long) {
        packetDao.deleteOlderThan(cutoffTimestamp)
    }

    companion object {
        private const val SOS_DEDUP_WINDOW_MS = 10L * 60L * 1000L
    }
}
