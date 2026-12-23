package com.example.tether.util

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.TaskStackBuilder
import com.example.tether.R
import com.example.tether.data.entity.Message
import com.example.tether.ui.activities.MainActivity
import com.example.tether.ui.activities.SosAlertsActivity
import java.util.Locale

/**
 * Manages notification channels and posts high-priority SOS emergency notifications.
 */
object NotificationHelper {

    const val CHANNEL_ID_SOS = "tether_sos_alerts"
    const val CHANNEL_ID_MESH_SERVICE = "tether_mesh_service"
    const val CHANNEL_ID_ROOM_MESSAGES = "tether_room_messages"
    const val NOTIFICATION_ID_MESH_SERVICE = 1001

    @Volatile
    var activeChatRoomId: String? = null

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (manager.getNotificationChannel(CHANNEL_ID_SOS) == null) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val sosChannel = NotificationChannel(
                CHANNEL_ID_SOS,
                context.getString(R.string.sos_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.sos_channel_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 400L, 200L, 400L)
                setSound(soundUri, audioAttributes)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(sosChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_MESH_SERVICE) == null) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID_MESH_SERVICE,
                context.getString(R.string.mesh_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.mesh_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(serviceChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_ROOM_MESSAGES) == null) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val roomMessagesChannel = NotificationChannel(
                CHANNEL_ID_ROOM_MESSAGES,
                context.getString(R.string.room_messages_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.room_messages_channel_desc)
                enableVibration(true)
                setSound(soundUri, audioAttributes)
            }
            manager.createNotificationChannel(roomMessagesChannel)
        }
    }

    @SuppressLint("MissingPermission")
    fun showRoomMessageNotification(
        context: Context,
        roomName: String,
        message: Message
    ) {
        ensureChannels(context)
        if (!PermissionHelper.hasNotificationPermission(context)) return

        // Do not post notification if the user is actively viewing this room in ChatActivity
        if (activeChatRoomId == message.roomId) return

        val chatIntent = Intent(context, com.example.tether.ui.activities.ChatActivity::class.java).apply {
            putExtra(com.example.tether.ui.activities.ChatActivity.EXTRA_ROOM_ID, message.roomId)
            putExtra(com.example.tether.ui.activities.ChatActivity.EXTRA_ROOM_NAME, roomName)
        }

        val pendingIntent = TaskStackBuilder.create(context).run {
            addNextIntent(Intent(context, MainActivity::class.java))
            addNextIntent(chatIntent)
            getPendingIntent(
                message.roomId.hashCode(),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val title = "$roomName • ${message.senderName}"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ROOM_MESSAGES)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentTitle(title)
            .setContentText(message.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context)
            .notify(message.roomId.hashCode(), notification)
    }

    @SuppressLint("MissingPermission")
    fun showSosNotification(
        context: Context,
        sosMessage: Message,
        isNewAlert: Boolean = true
    ) {
        ensureChannels(context)
        if (!PermissionHelper.hasNotificationPermission(context)) return

        val sosIntent = Intent(context, SosAlertsActivity::class.java)
        val pendingIntent = TaskStackBuilder.create(context).run {
            addNextIntent(Intent(context, MainActivity::class.java))
            addNextIntent(sosIntent)
            getPendingIntent(
                sosMessage.senderId.hashCode(),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val coordsSummary = if (sosMessage.lat != null && sosMessage.lng != null) {
            String.format(Locale.US, "GPS: %.4f, %.4f", sosMessage.lat, sosMessage.lng)
        } else {
            context.getString(R.string.sos_location_unavailable)
        }

        val tagPrefix = sosMessage.reasonTag?.let { "[$it] " } ?: ""
        val title = "SOS: ${sosMessage.senderName}"
        val bodyText = "$tagPrefix${sosMessage.text} ($coordsSummary)"
        val bigText = "$tagPrefix${sosMessage.text}\n$coordsSummary • via ${sosMessage.hopCount} hop(s)"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SOS)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setOnlyAlertOnce(!isNewAlert)
            .setContentIntent(pendingIntent)
            .setVibrate(longArrayOf(0L, 400L, 200L, 400L))
            .build()

        NotificationManagerCompat.from(context)
            .notify(sosMessage.senderId.hashCode(), notification)
    }
}
