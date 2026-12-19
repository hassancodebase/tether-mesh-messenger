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
        val lastBroadcastTimestamp: Long,
        val reasonTag: String? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var broadcastJob: Job? = null
    @Volatile
    private var currentReasonTag: String? = null

    private val _activeSos = MutableStateFlow<ActiveSosState?>(null)
    val activeSos: StateFlow<ActiveSosState?> = _activeSos.asStateFlow()

    /**
     * Triggers an immediate SOS broadcast (persisted locally) and then re-broadcasts
     * a fresh SOS packet every 30 seconds until [cancelSos] is called.
     */
    fun startSos(reasonTag: String? = null) {
        currentReasonTag = reasonTag
        broadcastJob?.cancel()
        broadcastJob = scope.launch {
            var isFirst = true
            while (isActive) {
                val fix = locationHelper.getBestLocation()
                val tag = currentReasonTag
                val tagPrefix = if (!tag.isNullGlank()) "[$tag] " else ""
                val text = if (fix != null) {
                    "${tagPrefix}SOS! Emergency assistance needed."
                } else {
                    "${tagPrefix}SOS! Emergency assistance needed (Location unavailable)."
                }

                val sentCount = nearbyManager.sendSosAlert(
                    text = text,
                    lat = fix?.lat,
                    lng = fix?.lng,
                    accuracy = fix?.accuracy,
                    saveLocally = isFirst,
                    reasonTag = tag
                )
                isFirst = false

                _activeSos.value = ActiveSosState(
                    sentPeerCount = sentCount,
                    hasLocation = fix != null,
                    lastBroadcastTimestamp = System.currentTimeMillis(),
                    reasonTag = tag
                )

                delay(REBROADCAST_INTERVAL_MS)
            }
        }
    }

    private fun String?.isNullGlank(): Boolean = this.isNullOrBlank()

    fun updateReasonTag(reasonTag: String) {
        if (_activeSos.value != null) {
            startSos(reasonTag)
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
