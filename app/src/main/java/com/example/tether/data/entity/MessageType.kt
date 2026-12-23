package com.example.tether.data.entity

/**
 * Distinguishes between encrypted private room chat messages and public emergency SOS alerts.
 */
enum class MessageType {
    CHAT,
    SOS,
    IMAGE,
    AUDIO,
    DELETE
}
