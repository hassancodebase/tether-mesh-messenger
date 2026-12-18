package com.example.tether.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tether.MeshApp
import com.example.tether.data.entity.Message
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for [com.example.tether.ui.activities.SosAlertsActivity].
 * Loads SOS alerts and refreshes the local GPS fix to compute distance to each alert.
 */
class SosAlertsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MeshApp
    private val repository = app.repository
    private val locationHelper = app.locationHelper

    val sosAlerts: StateFlow<List<Message>> = repository.observeAllSosMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _currentLocation = MutableStateFlow<Pair<Double, Double>?>(null)
    val currentLocation: StateFlow<Pair<Double, Double>?> = _currentLocation.asStateFlow()

    fun refreshMyLocation() {
        viewModelScope.launch {
            val fix = locationHelper.getBestLocation()
            if (fix != null) {
                _currentLocation.value = fix.lat to fix.lng
            }
        }
    }

    fun markAllAlertsSeen() {
        repository.preferences.markSosAlertsSeen()
    }
}
