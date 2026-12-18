package com.example.tether.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tether.MeshApp
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.Room
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for [com.example.tether.ui.activities.ChatActivity] scoped to a single [roomId].
 */
class ChatViewModel(
    application: Application,
    private val roomId: String
) : AndroidViewModel(application) {

    private val app = application as MeshApp
    private val repository = app.repository
    private val nearbyManager = app.nearbyManager

    val messages: StateFlow<List<Message>> = repository.observeMessagesForRoom(roomId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val connectedPeerCount: StateFlow<Int> = nearbyManager.connectedPeers
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun sendMessage(text: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val room: Room? = repository.getRoomById(roomId)
            if (room == null) {
                onResult(false)
                return@launch
            }
            val success = nearbyManager.sendChatMessage(room, text)
            onResult(success)
        }
    }

    class Factory(
        private val application: Application,
        private val roomId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(application, roomId) as T
        }
    }
}
