package com.kanhaji.vaani.ai.scheduling

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.domain.GeminiLiveClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

internal class DryRunMicrophone(private val context: Context) {
    @SuppressLint("MissingPermission")
    suspend fun stream(client: GeminiLiveClient, observe: suspend (ByteArray) -> Unit) {
        check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val size = AudioRecord.getMinBufferSize(16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(size > 0)
        val microphone = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(size, 1280)
        )
        var frames = 0L
        try {
            check(microphone.state == AudioRecord.STATE_INITIALIZED)
            microphone.startRecording()
            Log.d("VaaniLiveAudio", "practiceCaptureStarted sampleRate=16000")
            val frame = ByteArray(640)
            while (currentCoroutineContext().isActive) {
                val count = microphone.read(frame, 0, frame.size, AudioRecord.READ_NON_BLOCKING)
                check(count >= 0) { "Microphone read failed ($count)" }
                if (count > 0) {
                    frames += count / 2
                    val pcm = frame.copyOf(count)
                    observe(pcm)
                    client.sendAudio16k(pcm)
                }
                delay(10)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: IllegalStateException) {
            Log.w("VaaniLiveAudio", "practiceCaptureFailed state=${microphone.recordingState}")
            throw error
        } finally {
            Log.d("VaaniLiveAudio", "practiceCaptureStopped frames=$frames")
            runCatching { microphone.stop() }
            microphone.release()
        }
    }
}
