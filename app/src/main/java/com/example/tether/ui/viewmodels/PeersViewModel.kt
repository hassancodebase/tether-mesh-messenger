package com.example.tether.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.tether.MeshApp
import com.example.tether.mesh.NearbyManager
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel exposing live discovered/connected Nearby peers and local node identity.
 */
class PeersViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MeshApp
    private val nearbyManager = app.nearbyManager
    private val preferences = app.preferences

    val meshStatus: StateFlow<NearbyManager.MeshStatus> = nearbyManager.meshStatus
    val discoveredPeers: StateFlow<List<NearbyManager.PeerDevice>> = nearbyManager.discoveredPeers
    val connectedPeers: StateFlow<List<NearbyManager.PeerDevice>> = nearbyManager.connectedPeers

    val selfNickname: String
        get() = preferences.nickname.ifBlank { "Hiker" }

    val selfShortId: String
        get() = preferences.deviceId.take(8)
}
