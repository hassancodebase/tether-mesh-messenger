package com.example.tether.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import com.example.tether.util.PermissionHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Retrieves the device's GPS coordinates using Google Play Services FusedLocationProviderClient.
 *
 * Strategy:
 * 1. Check runtime location permissions and system location toggle.
 * 2. Request a fresh high-accuracy fix with an 8-second timeout.
 * 3. Fall back to the last known location if a fresh fix isn't available quickly.
 * 4. Return null safely if no location can be obtained (so SOS still sends without GPS).
 */
class LocationHelper(context: Context) {

    data class LocationFix(
        val lat: Double,
        val lng: Double,
        val accuracy: Float
    )

    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    fun isLocationEnabled(): Boolean {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    @SuppressLint("MissingPermission")
    suspend fun getBestLocation(): LocationFix? {
        if (!PermissionHelper.hasLocationPermissions(appContext)) return null
        if (!isLocationEnabled()) return null

        val fresh = tryCurrentLocation()
        if (fresh != null) {
            return LocationFix(fresh.latitude, fresh.longitude, fresh.accuracy)
        }

        val fallback = tryLastKnownLocation()
        if (fallback != null) {
            return LocationFix(fallback.latitude, fallback.longitude, fallback.accuracy)
        }

        val nativeFallback = tryNativeLocationManagerFallback()
        if (nativeFallback != null) {
            return nativeFallback
        }

        return null
    }

    @SuppressLint("MissingPermission")
    private fun tryNativeLocationManagerFallback(): LocationFix? {
        return try {
            val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return null

            val gpsLoc = if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } else null

            val netLoc = if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } else null

            val best = when {
                gpsLoc != null && netLoc != null -> if (gpsLoc.time > netLoc.time) gpsLoc else netLoc
                gpsLoc != null -> gpsLoc
                else -> netLoc
            }

            best?.let { LocationFix(it.latitude, it.longitude, it.accuracy) }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryCurrentLocation(): Location? {
        val tokenSource = CancellationTokenSource()
        return try {
            withTimeoutOrNull(CURRENT_LOCATION_TIMEOUT_MS) {
                fusedClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    tokenSource.token
                ).await()
            }
        } catch (_: Exception) {
            null
        } finally {
            tokenSource.cancel()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryLastKnownLocation(): Location? {
        return try {
            withTimeoutOrNull(LAST_LOCATION_TIMEOUT_MS) {
                fusedClient.lastLocation.await()
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val CURRENT_LOCATION_TIMEOUT_MS = 8_000L
        private const val LAST_LOCATION_TIMEOUT_MS = 2_000L
    }
}
