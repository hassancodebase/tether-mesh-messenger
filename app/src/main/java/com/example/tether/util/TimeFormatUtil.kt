package com.example.tether.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formatting helpers for timestamps and GPS distances across chat and SOS screens.
 */
object TimeFormatUtil {

    fun formatClockTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    fun formatRelativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val diffMs = (now - timestamp).coerceAtLeast(0L)
        val seconds = diffMs / 1000L
        val minutes = seconds / 60L
        val hours = minutes / 60L
        val days = hours / 24L

        return when {
            seconds < 45 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday"
            else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
        }
    }

    fun formatDistanceMeters(meters: Float): String {
        return if (meters < 1000f) {
            "${meters.toInt()} m away"
        } else {
            String.format(Locale.getDefault(), "%.1f km away", meters / 1000f)
        }
    }
}
