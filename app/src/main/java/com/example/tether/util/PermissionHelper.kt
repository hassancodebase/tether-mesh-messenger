package com.example.tether.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.tether.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Centralizes API-level-aware runtime permission checks and user-friendly
 * denial/settings dialogs for Nearby Connections, GPS Location, and Notifications.
 */
object PermissionHelper {

    /**
     * Exact permissions required for Nearby Connections on the current Android version.
     */
    fun getMeshPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.NEARBY_WIFI_DEVICES
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
            else -> arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    fun getLocationPermissions(): Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    fun getNotificationPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyArray()
        }
    }

    fun hasPermissions(context: Context, permissions: Array<String>): Boolean {
        return permissions.all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasMeshPermissions(context: Context): Boolean =
        hasPermissions(context, getMeshPermissions())

    fun hasLocationPermissions(context: Context): Boolean =
        hasPermissions(context, getLocationPermissions())

    fun hasNotificationPermission(context: Context): Boolean =
        hasPermissions(context, getNotificationPermissions())

    /**
     * Returns true if the user permanently denied any permission in [deniedPermissions]
     * ("Don't ask again" or system-enforced permanent denial after repeated refusals).
     */
    fun isAnyPermanentlyDenied(activity: Activity, deniedPermissions: List<String>): Boolean {
        return deniedPermissions.any { perm ->
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
        }
    }

    /**
     * Shows an explanation dialog when permissions are denied. If permanently denied,
     * includes a button that opens the system App Info Settings screen.
     */
    fun showPermissionDeniedDialog(
        activity: Activity,
        title: String,
        message: String,
        permanentlyDenied: Boolean,
        onRetry: (() -> Unit)? = null
    ) {
        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(R.string.dialog_cancel, null)

        if (permanentlyDenied) {
            builder.setPositiveButton(R.string.perm_open_settings) { _, _ ->
                openAppSettings(activity)
            }
        } else if (onRetry != null) {
            builder.setPositiveButton(R.string.perm_try_again) { _, _ ->
                onRetry()
            }
        } else {
            builder.setPositiveButton(android.R.string.ok, null)
        }

        builder.show()
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun isBluetoothEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val adapter = manager?.adapter ?: return true // Assume unavailable/handled by Nearby if null
        return adapter.isEnabled
    }

    fun openBluetoothSettings(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: Exception) {
        }
    }

    fun openLocationSettings(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        } catch (_: Exception) {
        }
    }
}
