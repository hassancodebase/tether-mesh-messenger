package com.example.tether.mesh

import com.example.tether.data.entity.MessageType
import org.json.JSONObject
import java.util.UUID

/**
 * Wire-format packet exchanged between phones over Nearby Connections (Payload.fromBytes).
 *
 * - CHAT packets carry AES-256-GCM [ciphertext] and [iv] plus the hashed [roomId]
 *   (the room passcode is never transmitted).
 * - SOS packets carry unencrypted location ([lat], [lng], [accuracy]) and [text]
 *   so every nearby phone can read and relay emergency alerts immediately.
 */
data class Packet(
    val id: String = UUID.randomUUID().toString(),
    val type: MessageType,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val ttl: Int,
    val hopCount: Int,
    val timestamp: Long,
    val ciphertext: String? = null,
    val iv: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracy: Float? = null,
    val text: String? = null,
    val reasonTag: String? = null,
    val senderPublicKey: String? = null,
    val signature: String? = null,
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToText: String? = null
) {

    /**
     * Serializes this packet to a compact JSON string.
     */
    fun toJson(): String {
        val obj = JSONObject().apply {
            put(KEY_ID, id)
            put(KEY_TYPE, type.name)
            put(KEY_ROOM_ID, roomId)
            put(KEY_SENDER_ID, senderId)
            put(KEY_SENDER_NAME, senderName)
            put(KEY_TTL, ttl)
            put(KEY_HOP_COUNT, hopCount)
            put(KEY_TIMESTAMP, timestamp)
            ciphertext?.let { put(KEY_CIPHERTEXT, it) }
            iv?.let { put(KEY_IV, it) }
            lat?.let { put(KEY_LAT, it) }
            lng?.let { put(KEY_LNG, it) }
            accuracy?.let { put(KEY_ACCURACY, it.toDouble()) }
            text?.let { put(KEY_TEXT, it) }
            reasonTag?.let { put(KEY_REASON_TAG, it) }
            senderPublicKey?.let { put(KEY_SENDER_PUB_KEY, it) }
            signature?.let { put(KEY_SIGNATURE, it) }
            replyToId?.let { put(KEY_REPLY_TO_ID, it) }
            replyToSender?.let { put(KEY_REPLY_TO_SENDER, it) }
            replyToText?.let { put(KEY_REPLY_TO_TEXT, it) }
        }
        return obj.toString()
    }

    /**
     * Converts this packet to UTF-8 bytes ready for Nearby Connections Payload.fromBytes.
     */
    fun toBytes(): ByteArray = toJson().toByteArray(Charsets.UTF_8)

    /**
     * Returns a copy with incremented [hopCount] and decremented [ttl] for relaying.
     */
    fun withNextHop(nextHopCount: Int, nextTtl: Int): Packet {
        return copy(hopCount = nextHopCount, ttl = nextTtl)
    }

    companion object {
        const val SOS_ROOM_ID = "PUBLIC_SOS"
        const val MAX_PACKET_BYTES = 30_000

        private const val KEY_ID = "id"
        private const val KEY_TYPE = "type"
        private const val KEY_ROOM_ID = "roomId"
        private const val KEY_SENDER_ID = "senderId"
        private const val KEY_SENDER_NAME = "senderName"
        private const val KEY_TTL = "ttl"
        private const val KEY_HOP_COUNT = "hopCount"
        private const val KEY_TIMESTAMP = "timestamp"
        private const val KEY_CIPHERTEXT = "ciphertext"
        private const val KEY_IV = "iv"
        private const val KEY_LAT = "lat"
        private const val KEY_LNG = "lng"
        private const val KEY_ACCURACY = "accuracy"
        private const val KEY_TEXT = "text"
        private const val KEY_REASON_TAG = "reasonTag"
        private const val KEY_SENDER_PUB_KEY = "senderPubKey"
        private const val KEY_SIGNATURE = "sig"
        private const val KEY_REPLY_TO_ID = "replyToId"
        private const val KEY_REPLY_TO_SENDER = "replyToSender"
        private const val KEY_REPLY_TO_TEXT = "replyToText"

        fun fromBytes(bytes: ByteArray): Packet? {
            if (bytes.isEmpty() || bytes.size > MAX_PACKET_BYTES) return null
            return fromJson(String(bytes, Charsets.UTF_8))
        }

        fun fromJson(json: String): Packet? {
            return try {
                val obj = JSONObject(json)
                val id = obj.getString(KEY_ID)
                val type = MessageType.valueOf(obj.getString(KEY_TYPE))
                val roomId = obj.getString(KEY_ROOM_ID)
                val senderId = obj.getString(KEY_SENDER_ID)
                val senderName = obj.getString(KEY_SENDER_NAME)
                val ttl = obj.getInt(KEY_TTL)
                val hopCount = obj.getInt(KEY_HOP_COUNT)
                val timestamp = obj.getLong(KEY_TIMESTAMP)

                Packet(
                    id = id,
                    type = type,
                    roomId = roomId,
                    senderId = senderId,
                    senderName = senderName,
                    ttl = ttl,
                    hopCount = hopCount,
                    timestamp = timestamp,
                    ciphertext = if (obj.has(KEY_CIPHERTEXT)) obj.getString(KEY_CIPHERTEXT) else null,
                    iv = if (obj.has(KEY_IV)) obj.getString(KEY_IV) else null,
                    lat = if (obj.has(KEY_LAT)) obj.getDouble(KEY_LAT) else null,
                    lng = if (obj.has(KEY_LNG)) obj.getDouble(KEY_LNG) else null,
                    accuracy = if (obj.has(KEY_ACCURACY)) obj.getDouble(KEY_ACCURACY).toFloat() else null,
                    text = if (obj.has(KEY_TEXT)) obj.getString(KEY_TEXT) else null,
                    reasonTag = if (obj.has(KEY_REASON_TAG)) obj.getString(KEY_REASON_TAG) else null,
                    senderPublicKey = if (obj.has(KEY_SENDER_PUB_KEY)) obj.getString(KEY_SENDER_PUB_KEY) else null,
                    signature = if (obj.has(KEY_SIGNATURE)) obj.getString(KEY_SIGNATURE) else null,
                    replyToId = if (obj.has(KEY_REPLY_TO_ID)) obj.getString(KEY_REPLY_TO_ID) else null,
                    replyToSender = if (obj.has(KEY_REPLY_TO_SENDER)) obj.getString(KEY_REPLY_TO_SENDER) else null,
                    replyToText = if (obj.has(KEY_REPLY_TO_TEXT)) obj.getString(KEY_REPLY_TO_TEXT) else null
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
