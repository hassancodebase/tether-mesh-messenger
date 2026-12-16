package com.example.tether.data.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * SharedPreferences wrapper that persists the user's display nickname, a unique random
 * deviceId generated once on first launch, and SOS alert read state.
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _lastSeenSosTimestampFlow = MutableStateFlow(getLastSeenSosTimestamp())
    val lastSeenSosTimestampFlow: StateFlow<Long> = _lastSeenSosTimestampFlow.asStateFlow()

    /**
     * Persistent UUID identifying this device on the mesh network.
     * Generated once on first access and reused across sessions.
     */
    val deviceId: String
        get() {
            val existing = prefs.getString(KEY_DEVICE_ID, null)
            if (!existing.isNullOrBlank()) return existing
            val generated = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            return generated
        }

    /**
     * User-chosen display name shown to nearby peers.
     */
    var nickname: String
        get() = prefs.getString(KEY_NICKNAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_NICKNAME, value.trim()).apply()
        }

    fun hasNickname(): Boolean = nickname.isNotBlank()

    fun getLastSeenSosTimestamp(): Long = prefs.getLong(KEY_LAST_SEEN_SOS_TS, 0L)

    fun markSosAlertsSeen(timestamp: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_SEEN_SOS_TS, timestamp).apply()
        _lastSeenSosTimestampFlow.value = timestamp
    }

    companion object {
        private const val PREFS_NAME = "tether_prefs"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_LAST_SEEN_SOS_TS = "last_seen_sos_ts"
    }
}
