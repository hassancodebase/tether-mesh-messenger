package com.example.tether.location

import com.example.tether.mesh.NearbyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates emergency SOS transmission with GPS location lookup and automatic
 * 30-second re-broadcasting until the user explicitly cancels the SOS.
 */
class SosBroadcaster(
    private val nearbyManager: NearbyManager,
    private val locationHelper: LocationHelper
) {

    data class ActiveSosState(
        val sentPeerCount: Int,
        val hasLocation: Boolean,
        val lastBroadcastTimestamp: Long
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var broadcastJob: Job? = null

    private val _activeSos = MutableStateFlow<ActiveSosState?>(null)
    val activeSos: StateFlow<ActiveSosState?> = _activeSos.asStateFlow()

    /**
     * Triggers an immediate SOS broadcast (persisted locally) and then re-broadcasts
     * a fresh SOS packet every 30 seconds until [cancelSos] is called.
     */
    fun startSos() {
        broadcastJob?.cancel()
        broadcastJob = scope.launch {
            var isFirst = true
            while (isActive) {
                val fix = locationHelper.getBestLocation()
                val text = if (fix != null) {
                    "SOS! Emergency assistance needed."
                } else {
                    "SOS! Emergency assistance needed (Location unavailable)."
                }

                val sentCount = nearbyManager.sendSosAlert(
                    text = text,
                    lat = fix?.lat,
                    lng = fix?.lng,
                    accuracy = fix?.accuracy,
                    saveLocally = isFirst
                )
                isFirst = false

                _activeSos.value = ActiveSosState(
                    sentPeerCount = sentCount,
                    hasLocation = fix != null,
                    lastBroadcastTimestamp = System.currentTimeMillis()
                )

                delay(REBROADCAST_INTERVAL_MS)
            }
        }
    }

    /**
     * Stops the 30-second SOS re-broadcast loop and clears the active SOS banner.
     */
    fun cancelSos() {
        broadcastJob?.cancel()
        broadcastJob = null
        _activeSos.value = null
    }

    companion object {
        private const val REBROADCAST_INTERVAL_MS = 30_000L
    }
}
