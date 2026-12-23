package com.example.tether.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.util.UUID

/**
 * Utility for recording short 5-second compressed voice memos (MPEG-4 AAC, 16 kHz Mono, 12 kbps)
 * designed to fit safely within Nearby Connections' 32 KB payload size limit.
 */
class AudioUtil(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var currentOutputFile: File? = null

    /**
     * Starts recording a 5-second audio clip to internal storage `context.filesDir/chat_media/<fileId>.m4a`.
     */
    fun startRecording(fileId: String = UUID.randomUUID().toString()): File? {
        return try {
            stopRecording()

            val mediaDir = File(context.filesDir, "chat_media")
            if (!mediaDir.exists()) {
                mediaDir.mkdirs()
            }

            val outputFile = File(mediaDir, "$fileId.m4a")
            currentOutputFile = outputFile

            @Suppress("DEPRECATION")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }

            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16000)
            mr.setAudioChannels(1)
            mr.setAudioEncodingBitRate(12000)
            mr.setOutputFile(outputFile.absolutePath)
            mr.setMaxDuration(MAX_RECORD_DURATION_MS)

            mr.prepare()
            mr.start()
            recorder = mr
            outputFile
        } catch (e: Exception) {
            Log.e(TAG, "Error starting audio recording", e)
            cleanupCurrentFile()
            null
        }
    }

    /**
     * Stops the active recording and returns the recorded File.
     */
    fun stopRecording(): File? {
        val active = recorder ?: return currentOutputFile
        return try {
            active.stop()
            active.release()
            recorder = null
            val result = currentOutputFile
            currentOutputFile = null
            result
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping recorder (clip may be too short)", e)
            active.release()
            recorder = null
            cleanupCurrentFile()
            null
        }
    }

    fun cancelRecording() {
        try {
            recorder?.stop()
            recorder?.release()
        } catch (_: Exception) {
        } finally {
            recorder = null
            cleanupCurrentFile()
        }
    }

    private fun cleanupCurrentFile() {
        try {
            currentOutputFile?.let {
                if (it.exists()) it.delete()
            }
        } catch (_: Exception) {
        } finally {
            currentOutputFile = null
        }
    }

    companion object {
        private const val TAG = "AudioUtil"
        const val MAX_RECORD_DURATION_MS = 5000
    }
}
