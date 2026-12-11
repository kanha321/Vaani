package com.kanhaji.vaani.ai.scheduling

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.domain.GeminiLiveClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

internal class DryRunMicrophone(private val context: Context) {
    @SuppressLint("MissingPermission")
    suspend fun stream(client: GeminiLiveClient) {
        check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val size = AudioRecord.getMinBufferSize(16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(size > 0)
        val microphone = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(size, 1280)
        )
        try {
            check(microphone.state == AudioRecord.STATE_INITIALIZED)
            microphone.startRecording()
            val frame = ByteArray(640)
            while (currentCoroutineContext().isActive) {
                val count = microphone.read(frame, 0, frame.size, AudioRecord.READ_NON_BLOCKING)
                check(count >= 0)
                if (count > 0) client.sendAudio16k(frame.copyOf(count))
                delay(10)
            }
        } finally {
            runCatching { microphone.stop() }
            microphone.release()
        }
    }
}
