package com.example.tether

import android.app.Application
import com.example.tether.data.db.AppDatabase
import com.example.tether.data.prefs.AppPreferences
import com.example.tether.data.repository.TetherRepository
import com.example.tether.location.LocationHelper
import com.example.tether.location.SosBroadcaster
import com.example.tether.mesh.NearbyManager
import com.example.tether.util.NotificationHelper

/**
 * Custom Application class that holds single shared instances of local storage
 * (Room database, SharedPreferences, Repository), mesh engine ([NearbyManager]),
 * GPS location helper, and SOS broadcaster.
 */
class MeshApp : Application() {

    lateinit var preferences: AppPreferences
        private set

    lateinit var database: AppDatabase
        private set

    lateinit var repository: TetherRepository
        private set

    lateinit var nearbyManager: NearbyManager
        private set

    lateinit var locationHelper: LocationHelper
        private set

    lateinit var sosBroadcaster: SosBroadcaster
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        preferences = AppPreferences(this)
        // Ensure persistent deviceId is initialized immediately on first launch
        preferences.deviceId
        database = AppDatabase.getInstance(this)
        repository = TetherRepository(
            messageDao = database.messageDao(),
            roomDao = database.roomDao(),
            packetDao = database.packetDao(),
            preferences = preferences
        )
        nearbyManager = NearbyManager(this, repository)
        locationHelper = LocationHelper(this)
        sosBroadcaster = SosBroadcaster(nearbyManager, locationHelper)

        // Automatically purge cached media files older than 7 days
        com.example.tether.util.ImageUtil.cleanupOldMedia(this, maxAgeDays = 7)
    }
}
