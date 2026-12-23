package com.example.tether.mesh

import android.content.Context
import android.util.Log
import com.example.tether.crypto.RoomCrypto
import com.example.tether.data.entity.CachedPacket
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.MessageType
import com.example.tether.data.entity.Room
import com.example.tether.data.repository.TetherRepository
import com.example.tether.util.NotificationHelper
import com.example.tether.util.PermissionHelper
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages offline Bluetooth + Wi-Fi Direct mesh networking using Google Nearby Connections API
 * ([Strategy.P2P_CLUSTER]).
 *
 * Key responsibilities:
 * - Advertise & discover nearby phones simultaneously using endpointName = "nickname|deviceId".
 * - Prevent simultaneous connection collisions via lexicographical deviceId tie-breaking.
 * - Auto-accept incoming connections (chat content is protected by AES-256-GCM room encryption).
 * - Flood-route packets with duplicate detection ([MeshRouter] + Room DB) and TTL decrement.
 * - Perform store-and-forward sync when a new peer connects (SOS last 6h, Chat last 30m).
 */
class NearbyManager(
    context: Context,
    private val repository: TetherRepository
) {

    enum class PeerStatus {
        DISCOVERED,
        CONNECTING,
        CONNECTED
    }

    data class PeerDevice(
        val endpointId: String,
        val nickname: String,
        val deviceId: String,
        val status: PeerStatus,
        val lastSeenAt: Long = System.currentTimeMillis()
    )

    enum class MeshState {
        STOPPED,
        STARTING,
        RUNNING,
        ERROR
    }

    data class MeshStatus(
        val state: MeshState = MeshState.STOPPED,
        val message: String = "Mesh is off"
    )

    private val appContext = context.applicationContext
    private val connectionsClient: ConnectionsClient = Nearby.getConnectionsClient(appContext)
    private val serviceId: String = appContext.packageName
    private val router = MeshRouter()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val discoveredMap = ConcurrentHashMap<String, PeerDevice>()
    private val connectedMap = ConcurrentHashMap<String, PeerDevice>()
    private val connectingEndpoints = ConcurrentHashMap.newKeySet<String>()

    private val _meshStatus = MutableStateFlow(MeshStatus())
    val meshStatus: StateFlow<MeshStatus> = _meshStatus.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _connectedPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val connectedPeers: StateFlow<List<PeerDevice>> = _connectedPeers.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<Message>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<Message> = _incomingMessages.asSharedFlow()

    private val _incomingPackets = MutableSharedFlow<Packet>(extraBufferCapacity = 64)
    val incomingPackets: SharedFlow<Packet> = _incomingPackets.asSharedFlow()

    @Volatile
    private var shouldBeRunning = false
    private var discoveryRetryJob: Job? = null
    private var retryBackoffMs = INITIAL_BACKOFF_MS

    /**
     * Starts both advertising and discovery on the P2P_CLUSTER strategy.
     */
    fun start() {
        if (shouldBeRunning && _meshStatus.value.state == MeshState.RUNNING) return

        val playServicesStatus = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(appContext)
        if (playServicesStatus != ConnectionResult.SUCCESS) {
            _isRunning.value = false
            _meshStatus.value = MeshStatus(
                state = MeshState.ERROR,
                message = "Google Play Services unavailable (required for Nearby mesh)."
            )
            return
        }

        if (!PermissionHelper.isBluetoothEnabled(appContext)) {
            _isRunning.value = false
            _meshStatus.value = MeshStatus(
                state = MeshState.ERROR,
                message = "Bluetooth is turned off. Turn on Bluetooth to join the offline mesh."
            )
            return
        }

        shouldBeRunning = true
        _isRunning.value = true
        _meshStatus.value = MeshStatus(MeshState.STARTING, "Starting offline mesh...")
        retryBackoffMs = INITIAL_BACKOFF_MS

        startAdvertising()
        startDiscovery()
    }

    /**
     * Cleanly stops advertising, discovery, and disconnects all connected endpoints.
     */
    fun stop() {
        shouldBeRunning = false
        _isRunning.value = false
        discoveryRetryJob?.cancel()
        discoveryRetryJob = null

        try {
            connectionsClient.stopAdvertising()
            connectionsClient.stopDiscovery()
            connectionsClient.stopAllEndpoints()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping Nearby Connections", e)
        }

        discoveredMap.clear()
        connectedMap.clear()
        connectingEndpoints.clear()
        publishPeerLists()
        _meshStatus.value = MeshStatus(MeshState.STOPPED, "Mesh is off")
    }

    private fun signPacket(packet: Packet): Packet {
        val pubKey = repository.preferences.publicKeyBase64
        val privKey = repository.preferences.privateKeyBase64
        val payloadStr = "${packet.id}:${packet.senderId}:${packet.timestamp}:${packet.text ?: ""}:${packet.ciphertext ?: ""}"
        val signature = RoomCrypto.signPayload(payloadStr, privKey)
        return packet.copy(senderPublicKey = pubKey, signature = signature)
    }

    /**
     * Encrypts and broadcasts a chat message for [room] to all currently connected peers.
     */
    suspend fun sendChatMessage(
        room: Room,
        plaintext: String,
        replyToMessage: Message? = null
    ): Boolean {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return false

        val encrypted = RoomCrypto.encrypt(trimmed, room.derivedKeyBase64) ?: return false
        val now = System.currentTimeMillis()
        val myDeviceId = repository.preferences.deviceId
        val myNickname = repository.preferences.nickname.ifBlank { "Hiker" }
        val packetId = UUID.randomUUID().toString()

        val rawPacket = Packet(
            id = packetId,
            type = MessageType.CHAT,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            ttl = MeshRouter.DEFAULT_CHAT_TTL,
            hopCount = 0,
            timestamp = now,
            ciphertext = encrypted.ciphertextBase64,
            iv = encrypted.ivBase64,
            replyToId = replyToMessage?.id,
            replyToSender = replyToMessage?.senderName,
            replyToText = replyToMessage?.text
        )
        val packet = signPacket(rawPacket)

        val bytes = packet.toBytes()
        if (bytes.size > Packet.MAX_PACKET_BYTES) return false

        // Mark seen locally and store in DB for UI + store-and-forward
        router.markSeen(packetId)
        val localMessage = Message(
            id = packetId,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            text = trimmed,
            timestamp = now,
            isMine = true,
            hopCount = 0,
            type = MessageType.CHAT,
            replyToId = replyToMessage?.id,
            replyToSender = replyToMessage?.senderName,
            replyToText = replyToMessage?.text
        )
        repository.saveMessage(localMessage)
        repository.saveCachedPacket(
            CachedPacket(
                packetId = packetId,
                type = MessageType.CHAT,
                roomId = room.roomId,
                timestamp = now,
                jsonPayload = packet.toJson()
            )
        )

        broadcastBytes(bytes, excludeEndpointId = null)
        return true
    }

    /**
     * Downscales, WebP-compresses, Base64-encodes, and AES-256-GCM encrypts an image attachment
     * for [room], sending it over the mesh and saving it locally.
     */
    suspend fun sendImageMessage(
        room: Room,
        imageUri: android.net.Uri,
        replyToMessage: Message? = null
    ): Boolean {
        val compressedBytes = com.example.tether.util.ImageUtil.compressUriToWebPBytes(
            appContext,
            imageUri,
            maxBytes = com.example.tether.util.ImageUtil.MAX_IMAGE_BYTES
        ) ?: return false

        val base64Image = android.util.Base64.encodeToString(compressedBytes, android.util.Base64.NO_WRAP)
        val encrypted = RoomCrypto.encrypt(base64Image, room.derivedKeyBase64) ?: return false

        val now = System.currentTimeMillis()
        val myDeviceId = repository.preferences.deviceId
        val myNickname = repository.preferences.nickname.ifBlank { "Hiker" }
        val packetId = UUID.randomUUID().toString()

        val rawPacket = Packet(
            id = packetId,
            type = MessageType.IMAGE,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            ttl = MeshRouter.DEFAULT_CHAT_TTL,
            hopCount = 0,
            timestamp = now,
            ciphertext = encrypted.ciphertextBase64,
            iv = encrypted.ivBase64,
            text = "📷 Photo",
            replyToId = replyToMessage?.id,
            replyToSender = replyToMessage?.senderName,
            replyToText = replyToMessage?.text
        )
        val packet = signPacket(rawPacket)

        val bytes = packet.toBytes()
        if (bytes.size > Packet.MAX_PACKET_BYTES) return false

        val localFilePath = com.example.tether.util.ImageUtil.saveImageBytesToDisk(
            appContext,
            compressedBytes,
            packetId
        ) ?: return false

        router.markSeen(packetId)
        val localMessage = Message(
            id = packetId,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            text = "📷 Photo",
            timestamp = now,
            isMine = true,
            hopCount = 0,
            type = MessageType.IMAGE,
            isRead = true,
            mediaPath = localFilePath,
            replyToId = replyToMessage?.id,
            replyToSender = replyToMessage?.senderName,
            replyToText = replyToMessage?.text
        )
        repository.saveMessage(localMessage)
        repository.saveCachedPacket(
            CachedPacket(
                packetId = packetId,
                type = MessageType.IMAGE,
                roomId = room.roomId,
                timestamp = now,
                jsonPayload = packet.toJson()
            )
        )

        broadcastBytes(bytes, excludeEndpointId = null)
        return true
    }

    /**
     * Reads a recorded 5-second voice memo file, Base64-encodes, AES-256-GCM encrypts,
     * signs, and broadcasts it over the mesh.
     */
    suspend fun sendAudioMessage(
        room: Room,
        audioFile: java.io.File,
        replyToMessage: Message? = null
    ): Boolean {
        if (!audioFile.exists() || audioFile.length() <= 0) return false
        val audioBytes = audioFile.readBytes()
        val base64Audio = android.util.Base64.encodeToString(audioBytes, android.util.Base64.NO_WRAP)
        val encrypted = RoomCrypto.encrypt(base64Audio, room.derivedKeyBase64) ?: return false

        val now = System.currentTimeMillis()
        val myDeviceId = repository.preferences.deviceId
        val myNickname = repository.preferences.nickname.ifBlank { "Hiker" }
        val packetId = UUID.randomUUID().toString()

        val rawPacket = Packet(
            id = packetId,
            type = MessageType.AUDIO,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            ttl = MeshRouter.DEFAULT_CHAT_TTL,
            hopCount = 0,
            timestamp = now,
            ciphertext = encrypted.ciphertextBase64,
            iv = encrypted.ivBase64,
            text = "🎤 Voice Memo",
            replyToId = replyToMessage?.id,
            replyToSender = replyToMessage?.senderName,
            replyToText = replyToMessage?.text
        )
        val packet = signPacket(rawPacket)

        val bytes = packet.toBytes()
        if (bytes.size > Packet.MAX_PACKET_BYTES) return false

        router.markSeen(packetId)
        val localMessage = Message(
            id = packetId,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            text = "🎤 Voice Memo",
            timestamp = now,
            isMine = true,
            hopCount = 0,
            type = MessageType.AUDIO,
            isRead = true,
            mediaPath = audioFile.absolutePath,
            replyToId = replyToMessage?.id,
            replyToSender = replyToMessage?.senderName,
            replyToText = replyToMessage?.text
        )
        repository.saveMessage(localMessage)
        repository.saveCachedPacket(
            CachedPacket(
                packetId = packetId,
                type = MessageType.AUDIO,
                roomId = room.roomId,
                timestamp = now,
                jsonPayload = packet.toJson()
            )
        )

        broadcastBytes(bytes, excludeEndpointId = null)
        return true
    }

    /**
     * Deletes specified messages locally and broadcasts an encrypted DELETE revocation packet
     * to all connected peers in the room.
     */
    suspend fun sendDeleteForEveryoneMessage(room: Room, messages: List<Message>): Boolean {
        if (messages.isEmpty()) return false
        val ids = messages.map { it.id }
        val idsPayload = ids.joinToString(",")

        val encrypted = RoomCrypto.encrypt(idsPayload, room.derivedKeyBase64) ?: return false
        val now = System.currentTimeMillis()
        val myDeviceId = repository.preferences.deviceId
        val myNickname = repository.preferences.nickname.ifBlank { "Hiker" }
        val packetId = UUID.randomUUID().toString()

        val rawPacket = Packet(
            id = packetId,
            type = MessageType.DELETE,
            roomId = room.roomId,
            senderId = myDeviceId,
            senderName = myNickname,
            ttl = MeshRouter.DEFAULT_CHAT_TTL,
            hopCount = 0,
            timestamp = now,
            ciphertext = encrypted.ciphertextBase64,
            iv = encrypted.ivBase64,
            text = idsPayload
        )
        val packet = signPacket(rawPacket)

        // Delete locally for sender first
        repository.deleteMessagesForMe(messages)

        val bytes = packet.toBytes()
        if (bytes.size <= Packet.MAX_PACKET_BYTES) {
            router.markSeen(packetId)
            repository.saveCachedPacket(
                CachedPacket(
                    packetId = packetId,
                    type = MessageType.DELETE,
                    roomId = room.roomId,
                    timestamp = now,
                    jsonPayload = packet.toJson()
                )
            )
            broadcastBytes(bytes, excludeEndpointId = null)
        }
        return true
    }

    /**
     * Sends an unencrypted public SOS emergency alert (TTL = 10) to all connected peers
     * and stores it locally for store-and-forward relaying.
     *
     * @param saveLocally true for initial send; false for 30-second re-broadcast heartbeats
     *        so the sender's own alert list isn't flooded with duplicates.
     * @return number of directly connected peers the SOS was immediately transmitted to.
     */
    suspend fun sendSosAlert(
        text: String,
        lat: Double?,
        lng: Double?,
        accuracy: Float?,
        saveLocally: Boolean = true,
        reasonTag: String? = null
    ): Int {
        val now = System.currentTimeMillis()
        val myDeviceId = repository.preferences.deviceId
        val myNickname = repository.preferences.nickname.ifBlank { "Hiker" }
        val packetId = UUID.randomUUID().toString()

        val rawPacket = Packet(
            id = packetId,
            type = MessageType.SOS,
            roomId = Packet.SOS_ROOM_ID,
            senderId = myDeviceId,
            senderName = myNickname,
            ttl = MeshRouter.DEFAULT_SOS_TTL,
            hopCount = 0,
            timestamp = now,
            lat = lat,
            lng = lng,
            accuracy = accuracy,
            text = text,
            reasonTag = reasonTag
        )
        val packet = signPacket(rawPacket)

        val bytes = packet.toBytes()
        router.markSeen(packetId)

        if (saveLocally) {
            val localSos = Message(
                id = packetId,
                roomId = Packet.SOS_ROOM_ID,
                senderId = myDeviceId,
                senderName = myNickname,
                text = text,
                timestamp = now,
                isMine = true,
                hopCount = 0,
                type = MessageType.SOS,
                lat = lat,
                lng = lng,
                accuracy = accuracy,
                reasonTag = reasonTag
            )
            repository.saveMessage(localSos)
        }
        repository.saveCachedPacket(
            CachedPacket(
                packetId = packetId,
                type = MessageType.SOS,
                roomId = Packet.SOS_ROOM_ID,
                timestamp = now,
                jsonPayload = packet.toJson()
            )
        )

        return broadcastBytes(bytes, excludeEndpointId = null)
    }

    private fun buildLocalEndpointName(): String {
        val safeName = repository.preferences.nickname
            .ifBlank { "Hiker" }
            .replace("|", " ")
            .take(30)
        return "$safeName|${repository.preferences.deviceId}"
    }

    private fun parseEndpointName(raw: String): Pair<String, String> {
        val separatorIndex = raw.lastIndexOf('|')
        return if (separatorIndex > 0 && separatorIndex < raw.length - 1) {
            raw.substring(0, separatorIndex) to raw.substring(separatorIndex + 1)
        } else {
            raw to ""
        }
    }

    private fun startAdvertising() {
        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .build()

        connectionsClient.startAdvertising(
            buildLocalEndpointName(),
            serviceId,
            connectionLifecycleCallback,
            options
        ).addOnSuccessListener {
            if (shouldBeRunning) {
                _meshStatus.value = MeshStatus(MeshState.RUNNING, "Mesh active")
            }
        }.addOnFailureListener { e ->
            handleNearbyFailure("Advertising failed", e)
        }
    }

    private fun startDiscovery() {
        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .build()

        connectionsClient.startDiscovery(
            serviceId,
            endpointDiscoveryCallback,
            options
        ).addOnSuccessListener {
            retryBackoffMs = INITIAL_BACKOFF_MS
            if (shouldBeRunning) {
                _meshStatus.value = MeshStatus(MeshState.RUNNING, "Mesh active")
            }
        }.addOnFailureListener { e ->
            handleNearbyFailure("Discovery failed", e)
            scheduleDiscoveryRetry()
        }
    }

    private fun handleNearbyFailure(prefix: String, e: Exception) {
        val statusCode = (e as? ApiException)?.statusCode
        val friendly = when (statusCode) {
            ConnectionsStatusCodes.STATUS_RADIO_ERROR ->
                "Bluetooth or Wi-Fi radio error. Check that Bluetooth and Wi-Fi are ON."
            ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING,
            ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING -> {
                if (shouldBeRunning) {
                    _meshStatus.value = MeshStatus(MeshState.RUNNING, "Mesh active")
                }
                return
            }
            ConnectionsStatusCodes.STATUS_ERROR ->
                "$prefix. Ensure Bluetooth, Wi-Fi, and Location are enabled."
            else -> "$prefix: ${e.localizedMessage ?: "Check permissions and radios"}"
        }
        Log.w(TAG, "$prefix (code=$statusCode)", e)
        if (shouldBeRunning) {
            _meshStatus.value = MeshStatus(MeshState.ERROR, friendly)
        }
    }

    private fun scheduleDiscoveryRetry() {
        if (!shouldBeRunning) return
        discoveryRetryJob?.cancel()
        discoveryRetryJob = scope.launch {
            val waitMs = retryBackoffMs
            retryBackoffMs = (retryBackoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)
            delay(waitMs)
            if (shouldBeRunning) {
                try {
                    connectionsClient.stopDiscovery()
                } catch (_: Exception) {
                }
                startDiscovery()
            }
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!shouldBeRunning) return
            val (peerNickname, peerDeviceId) = parseEndpointName(info.endpointName)
            val peer = PeerDevice(
                endpointId = endpointId,
                nickname = peerNickname,
                deviceId = peerDeviceId,
                status = when {
                    connectedMap.containsKey(endpointId) -> PeerStatus.CONNECTED
                    connectingEndpoints.contains(endpointId) -> PeerStatus.CONNECTING
                    else -> PeerStatus.DISCOVERED
                }
            )
            discoveredMap[endpointId] = peer
            publishPeerLists()

            // Avoid both sides requesting a connection simultaneously:
            // Only the device whose deviceId is lexicographically smaller initiates.
            val myDeviceId = repository.preferences.deviceId
            val alreadyLinked = connectedMap.containsKey(endpointId) ||
                connectingEndpoints.contains(endpointId) ||
                (peerDeviceId.isNotEmpty() && connectedMap.values.any { it.deviceId == peerDeviceId })

            if (!alreadyLinked && (peerDeviceId.isEmpty() || myDeviceId < peerDeviceId)) {
                requestConnection(endpointId, peer)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            discoveredMap.remove(endpointId)
            publishPeerLists()
        }
    }

    private fun requestConnection(endpointId: String, peer: PeerDevice) {
        if (!connectingEndpoints.add(endpointId)) return
        discoveredMap[endpointId] = peer.copy(status = PeerStatus.CONNECTING)
        publishPeerLists()

        connectionsClient.requestConnection(
            buildLocalEndpointName(),
            endpointId,
            connectionLifecycleCallback
        ).addOnFailureListener { e ->
            connectingEndpoints.remove(endpointId)
            discoveredMap[endpointId]?.let {
                discoveredMap[endpointId] = it.copy(status = PeerStatus.DISCOVERED)
            }
            publishPeerLists()
            Log.w(TAG, "requestConnection failed for $endpointId", e)
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            val (peerNickname, peerDeviceId) = parseEndpointName(connectionInfo.endpointName)
            connectingEndpoints.add(endpointId)
            discoveredMap[endpointId] = PeerDevice(
                endpointId = endpointId,
                nickname = peerNickname,
                deviceId = peerDeviceId,
                status = PeerStatus.CONNECTING
            )
            publishPeerLists()

            // Auto-accept connections; room messages remain encrypted end-to-end
            connectionsClient.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { e ->
                    connectingEndpoints.remove(endpointId)
                    Log.w(TAG, "acceptConnection failed for $endpointId", e)
                }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            connectingEndpoints.remove(endpointId)
            val existing = discoveredMap[endpointId]
            if (result.status.isSuccess) {
                val connectedPeer = (existing ?: PeerDevice(
                    endpointId = endpointId,
                    nickname = "Nearby Device",
                    deviceId = "",
                    status = PeerStatus.CONNECTED
                )).copy(status = PeerStatus.CONNECTED, lastSeenAt = System.currentTimeMillis())

                connectedMap[endpointId] = connectedPeer
                discoveredMap[endpointId] = connectedPeer
                publishPeerLists()

                // Store-and-forward sync when a new peer joins
                scope.launch {
                    syncRecentPacketsToPeer(endpointId)
                }
            } else {
                existing?.let {
                    discoveredMap[endpointId] = it.copy(status = PeerStatus.DISCOVERED)
                }
                publishPeerLists()
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectingEndpoints.remove(endpointId)
            connectedMap.remove(endpointId)
            discoveredMap.remove(endpointId)
            publishPeerLists()

            if (shouldBeRunning) {
                scheduleDiscoveryRetry()
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            scope.launch {
                handleIncomingBytes(endpointId, bytes)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // Byte payloads arrive in a single callback; no streaming progress needed
        }
    }

    private suspend fun handleIncomingBytes(fromEndpointId: String, bytes: ByteArray) {
        val packet = Packet.fromBytes(bytes) ?: return

        // 1. Verify ECDSA signature if present
        if (!packet.signature.isNullOrBlank() && !packet.senderPublicKey.isNullOrBlank()) {
            val payloadStr = "${packet.id}:${packet.senderId}:${packet.timestamp}:${packet.text ?: ""}:${packet.ciphertext ?: ""}"
            val valid = RoomCrypto.verifySignature(payloadStr, packet.signature, packet.senderPublicKey)
            if (!valid) {
                Log.w(TAG, "Dropping packet ${packet.id} due to invalid ECDSA signature from ${packet.senderId}")
                return
            }
        }

        // 2. Check both in-memory LRU and Room DB for duplicates
        if (router.isSeen(packet.id) || repository.hasSeenMessageOrPacket(packet.id)) {
            router.markSeen(packet.id)
            return
        }

        // 3. Evaluate routing decision (marks seen, increments hopCount, decrements TTL)
        val decision = router.processIncoming(
            packetId = packet.id,
            currentHopCount = packet.hopCount,
            currentTtl = packet.ttl
        )
        if (!decision.shouldAccept) return

        val forwardedPacket = packet.withNextHop(
            nextHopCount = decision.nextHopCount,
            nextTtl = decision.nextTtl
        )

        // 4. Persist raw packet for duplicate suppression and future store-and-forward
        repository.saveCachedPacket(
            CachedPacket(
                packetId = packet.id,
                type = packet.type,
                roomId = packet.roomId,
                timestamp = packet.timestamp,
                jsonPayload = forwardedPacket.toJson()
            )
        )

        // 5. Process payload by type
        when (packet.type) {
            MessageType.CHAT,
            MessageType.IMAGE,
            MessageType.AUDIO -> {
                val joinedRoom = repository.getRoomById(packet.roomId)
                if (joinedRoom != null && packet.ciphertext != null && packet.iv != null) {
                    val decryptedStr = RoomCrypto.decrypt(
                        ciphertextBase64 = packet.ciphertext,
                        ivBase64 = packet.iv,
                        derivedKeyBase64 = joinedRoom.derivedKeyBase64
                    )
                    if (decryptedStr != null) {
                        val isCurrentlyViewing = NotificationHelper.activeChatRoomId == packet.roomId
                        var localMediaFilePath: String? = null
                        val messageText: String

                        if (packet.type == MessageType.IMAGE) {
                            try {
                                val imageBytes = android.util.Base64.decode(
                                    decryptedStr.trim(),
                                    android.util.Base64.DEFAULT or android.util.Base64.NO_WRAP
                                )
                                localMediaFilePath = com.example.tether.util.ImageUtil.saveImageBytesToDisk(
                                    appContext,
                                    imageBytes,
                                    packet.id
                                )
                            } catch (_: Exception) {
                            }
                            messageText = "📷 Photo"
                        } else if (packet.type == MessageType.AUDIO) {
                            try {
                                val audioBytes = android.util.Base64.decode(
                                    decryptedStr.trim(),
                                    android.util.Base64.DEFAULT or android.util.Base64.NO_WRAP
                                )
                                val mediaDir = java.io.File(appContext.filesDir, "chat_media")
                                if (!mediaDir.exists()) mediaDir.mkdirs()
                                val file = java.io.File(mediaDir, "${packet.id}.m4a")
                                java.io.FileOutputStream(file).use { it.write(audioBytes) }
                                localMediaFilePath = file.absolutePath
                            } catch (_: Exception) {
                            }
                            messageText = "🎤 Voice Memo"
                        } else {
                            messageText = decryptedStr
                        }

                        val message = Message(
                            id = packet.id,
                            roomId = packet.roomId,
                            senderId = packet.senderId,
                            senderName = packet.senderName,
                            text = messageText,
                            timestamp = packet.timestamp,
                            isMine = false,
                            hopCount = decision.nextHopCount,
                            type = packet.type,
                            isRead = isCurrentlyViewing,
                            mediaPath = localMediaFilePath,
                            replyToId = packet.replyToId,
                            replyToSender = packet.replyToSender,
                            replyToText = packet.replyToText
                        )
                        repository.saveMessage(message)
                        NotificationHelper.showRoomMessageNotification(
                            appContext,
                            roomName = joinedRoom.name,
                            message = message
                        )
                        _incomingMessages.emit(message)
                        _incomingPackets.emit(forwardedPacket)
                    }
                }
                // Even if we haven't joined this room, we still relay it below
            }

            MessageType.DELETE -> {
                val joinedRoom = repository.getRoomById(packet.roomId)
                if (joinedRoom != null && packet.ciphertext != null && packet.iv != null) {
                    val decryptedStr = RoomCrypto.decrypt(
                        ciphertextBase64 = packet.ciphertext,
                        ivBase64 = packet.iv,
                        derivedKeyBase64 = joinedRoom.derivedKeyBase64
                    )
                    if (decryptedStr != null) {
                        val idsToDelete = decryptedStr.split(",")
                        for (id in idsToDelete) {
                            val cleanId = id.trim()
                            if (cleanId.isNotEmpty()) {
                                repository.deleteMessageById(cleanId)
                            }
                        }
                    }
                }
            }

            MessageType.SOS -> {
                val sosMessage = Message(
                    id = packet.id,
                    roomId = Packet.SOS_ROOM_ID,
                    senderId = packet.senderId,
                    senderName = packet.senderName,
                    text = packet.text?.takeIf { it.isNotBlank() } ?: "SOS Emergency Alert",
                    timestamp = packet.timestamp,
                    isMine = false,
                    hopCount = decision.nextHopCount,
                    type = MessageType.SOS,
                    lat = packet.lat,
                    lng = packet.lng,
                    accuracy = packet.accuracy,
                    reasonTag = packet.reasonTag
                )
                val isNewAlert = repository.saveOrUpdateIncomingSos(sosMessage)
                NotificationHelper.showSosNotification(appContext, sosMessage, isNewAlert = isNewAlert)
                _incomingMessages.emit(sosMessage)
                _incomingPackets.emit(forwardedPacket)
            }
        }

        // 6. Flood-forward to all other connected peers if TTL allows (with jitter delay to avoid broadcast storms)
        if (decision.shouldForward) {
            val forwardBytes = forwardedPacket.toBytes()
            if (forwardBytes.size <= Packet.MAX_PACKET_BYTES) {
                val jitterMs = kotlin.random.Random.nextLong(50L, 250L)
                delay(jitterMs)
                broadcastBytes(forwardBytes, excludeEndpointId = fromEndpointId)
            }
        }
    }

    /**
     * Store-and-forward sync: sends SOS packets from the last 6 hours and CHAT packets
     * from the last 30 minutes to a newly connected peer.
     */
    private suspend fun syncRecentPacketsToPeer(endpointId: String) {
        val now = System.currentTimeMillis()
        val sosCutoff = now - SOS_SYNC_WINDOW_MS
        val chatCutoff = now - CHAT_SYNC_WINDOW_MS

        val recentSos = repository.getRecentPacketsForSync(MessageType.SOS, sosCutoff)
        val recentChat = repository.getRecentPacketsForSync(MessageType.CHAT, chatCutoff)
        val recentImage = repository.getRecentPacketsForSync(MessageType.IMAGE, chatCutoff)
        val recentAudio = repository.getRecentPacketsForSync(MessageType.AUDIO, chatCutoff)

        for (cached in recentSos + recentChat + recentImage + recentAudio) {
            val packet = Packet.fromJson(cached.jsonPayload) ?: continue
            if (packet.ttl < 1) continue
            val bytes = packet.toBytes()
            if (bytes.size <= Packet.MAX_PACKET_BYTES) {
                try {
                    connectionsClient.sendPayload(endpointId, Payload.fromBytes(bytes))
                } catch (e: Exception) {
                    Log.w(TAG, "Sync send failed to $endpointId", e)
                }
            }
        }

        // Prune packets older than 24 hours to keep database compact
        repository.pruneOldCachedPackets(now - PRUNE_WINDOW_MS)
    }

    private fun broadcastBytes(bytes: ByteArray, excludeEndpointId: String?): Int {
        val targets = connectedMap.keys.filter { it != excludeEndpointId }
        if (targets.isEmpty()) return 0

        for (endpointId in targets) {
            try {
                connectionsClient.sendPayload(endpointId, Payload.fromBytes(bytes))
            } catch (e: Exception) {
                Log.w(TAG, "Failed sending payload to $endpointId", e)
            }
        }
        return targets.size
    }

    private fun publishPeerLists() {
        _connectedPeers.value = connectedMap.values.sortedBy { it.nickname.lowercase() }
        _discoveredPeers.value = discoveredMap.values.sortedWith(
            compareBy<PeerDevice> { it.status != PeerStatus.CONNECTED }
                .thenBy { it.nickname.lowercase() }
        )
    }

    companion object {
        private const val TAG = "NearbyManager"
        private const val INITIAL_BACKOFF_MS = 3_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val SOS_SYNC_WINDOW_MS = 6L * 60L * 60L * 1000L
        private const val CHAT_SYNC_WINDOW_MS = 30L * 60L * 1000L
        private const val PRUNE_WINDOW_MS = 24L * 60L * 60L * 1000L
    }
}
