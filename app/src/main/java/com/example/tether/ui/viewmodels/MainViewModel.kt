package com.example.tether.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tether.MeshApp
import com.example.tether.crypto.RoomCrypto
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.MessageType
import com.example.tether.data.entity.Room
import com.example.tether.location.SosBroadcaster
import com.example.tether.mesh.NearbyManager
import com.example.tether.service.MeshForegroundService
import com.example.tether.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.example.tether.data.entity.RoomWithUnread

/**
 * ViewModel for [com.example.tether.ui.activities.MainActivity].
 * Holds UI state across configuration changes (screen rotations) via StateFlow.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MeshApp
    private val repository = app.repository
    private val nearbyManager = app.nearbyManager
    private val sosBroadcaster = app.sosBroadcaster

    val roomsWithUnread: StateFlow<List<RoomWithUnread>> = repository.observeAllRoomsWithUnread()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadSosCount: StateFlow<Int> = repository.observeUnreadSosCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val meshStatus: StateFlow<NearbyManager.MeshStatus> = nearbyManager.meshStatus
    val isMeshRunning: StateFlow<Boolean> = nearbyManager.isRunning
    val connectedPeers: StateFlow<List<NearbyManager.PeerDevice>> = nearbyManager.connectedPeers
    val activeSos: StateFlow<SosBroadcaster.ActiveSosState?> = sosBroadcaster.activeSos

    private val _incomingSosBanner = MutableStateFlow<Message?>(null)
    val incomingSosBanner: StateFlow<Message?> = _incomingSosBanner.asStateFlow()

    init {
        viewModelScope.launch {
            nearbyManager.incomingMessages.collect { msg ->
                if (msg.type == MessageType.SOS && !msg.isMine) {
                    _incomingSosBanner.value = msg
                }
            }
        }
    }

    fun setMeshEnabled(enabled: Boolean) {
        if (enabled) {
            MeshForegroundService.startService(app)
        } else {
            if (nearbyManager.isRunning.value) {
                MeshForegroundService.stopService(app)
            } else {
                nearbyManager.stop()
            }
        }
    }

    /**
     * Derives PBKDF2 key and roomId on a background dispatcher, persists the room,
     * and invokes [onRoomReady] on the main thread.
     */
    fun createOrJoinRoom(roomName: String, passcode: String, onRoomReady: (Room) -> Unit) {
        val cleanName = roomName.trim()
        viewModelScope.launch {
            val room = withContext(Dispatchers.Default) {
                val (roomId, derivedKeyBase64) = RoomCrypto.deriveRoomCredentials(cleanName, passcode)
                Room(
                    roomId = roomId,
                    name = cleanName,
                    derivedKeyBase64 = derivedKeyBase64,
                    createdAt = System.currentTimeMillis()
                )
            }
            repository.saveRoom(room)
            onRoomReady(room)
        }
    }

    fun deleteRoom(roomId: String) {
        viewModelScope.launch {
            repository.deleteRoom(roomId)
        }
    }

    fun getNickname(): String = repository.preferences.nickname

    fun updateNickname(newNickname: String) {
        val clean = newNickname.trim()
        if (clean.isEmpty() || clean == repository.preferences.nickname) return
        repository.preferences.nickname = clean

        // Restart mesh advertising/discovery if active so peers see the updated name
        if (nearbyManager.isRunning.value) {
            nearbyManager.stop()
            MeshForegroundService.startService(app)
        }
    }

    fun triggerSos(reasonTag: String? = null) {
        if (!nearbyManager.isRunning.value && PermissionHelper.hasMeshPermissions(app)) {
            MeshForegroundService.startService(app)
        }
        sosBroadcaster.startSos(reasonTag)
    }

    fun updateSosReason(reasonTag: String) {
        sosBroadcaster.updateReasonTag(reasonTag)
    }

    fun cancelSos() {
        sosBroadcaster.cancelSos()
    }

    fun dismissIncomingSosBanner() {
        _incomingSosBanner.value = null
    }
}
