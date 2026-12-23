package com.example.tether.util

import android.media.MediaPlayer
import android.util.Log
import java.io.File

/**
 * Singleton helper for playing voice memo clips in chat bubbles.
 * Ensures only one audio file plays at a time and resources are released cleanly.
 */
object AudioPlayerHelper {

    private const val TAG = "AudioPlayerHelper"
    private var mediaPlayer: MediaPlayer? = null
    private var currentlyPlayingPath: String? = null

    fun playOrPause(
        filePath: String,
        onPlaying: () -> Unit,
        onPaused: () -> Unit,
        onCompleted: () -> Unit
    ) {
        if (currentlyPlayingPath == filePath && mediaPlayer != null) {
            val player = mediaPlayer!!
            if (player.isPlaying) {
                player.pause()
                onPaused()
            } else {
                player.start()
                onPlaying()
            }
            return
        }

        stop()

        val file = File(filePath)
        if (!file.exists()) {
            onCompleted()
            return
        }

        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stop()
                    onCompleted()
                }
            }
            mediaPlayer = player
            currentlyPlayingPath = filePath
            player.start()
            onPlaying()
        } catch (e: Exception) {
            Log.e(TAG, "Error playing audio file: $filePath", e)
            stop()
            onCompleted()
        }
    }

    fun isPlaying(filePath: String): Boolean {
        return currentlyPlayingPath == filePath && mediaPlayer?.isPlaying == true
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            currentlyPlayingPath = null
        }
    }
}
