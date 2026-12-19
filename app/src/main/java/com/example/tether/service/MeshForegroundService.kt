package com.example.tether.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.tether.MeshApp
import com.example.tether.R
import com.example.tether.ui.activities.MainActivity
import com.example.tether.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (connectedDevice) that keeps [com.example.tether.mesh.NearbyManager]
 * alive when Tether is in the background, showing live connected peer count and a Stop action.
 */
class MeshForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var peerObserverJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as MeshApp

        when (intent?.action) {
            ACTION_STOP -> {
                app.nearbyManager.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                NotificationHelper.ensureChannels(this)
                val initialCount = app.nearbyManager.connectedPeers.value.size
                val notification = buildNotification(initialCount)

                try {
                    val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                    } else {
                        0
                    }
                    ServiceCompat.startForeground(
                        this,
                        NotificationHelper.NOTIFICATION_ID_MESH_SERVICE,
                        notification,
                        fgType
                    )
                } catch (e: SecurityException) {
                    Log.e(TAG, "Cannot start connectedDevice foreground service without permissions", e)
                    stopSelf()
                    return START_NOT_STICKY
                }

                app.nearbyManager.start()
                observePeersForNotification(app)
            }
        }

        return START_STICKY
    }

    private fun observePeersForNotification(app: MeshApp) {
        peerObserverJob?.cancel()
        peerObserverJob = serviceScope.launch {
            app.nearbyManager.connectedPeers.collect { peers ->
                val manager = getSystemService(NotificationManager::class.java)
                manager?.notify(
                    NotificationHelper.NOTIFICATION_ID_MESH_SERVICE,
                    buildNotification(peers.size)
                )
            }
        }
    }

    private fun buildNotification(connectedCount: Int): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MeshForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ID_MESH_SERVICE)
            .setSmallIcon(R.drawable.ic_tether_logo)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_text, connectedCount))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.service_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        peerObserverJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MeshForegroundService"
        const val ACTION_START = "com.example.tether.action.START_MESH"
        const val ACTION_STOP = "com.example.tether.action.STOP_MESH"

        fun startService(context: Context) {
            val intent = Intent(context, MeshForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, MeshForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
