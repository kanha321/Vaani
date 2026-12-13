package com.kanhaji.vaani.ai.assistant

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

internal fun openAssistantSpeaker(usage: Int, outputDevice: AudioDeviceInfo?, startBufferMs: Int): AudioTrack {
    val rate = 24_000
    val format = AudioFormat.Builder().setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
    val minimum = AudioTrack.getMinBufferSize(rate, format.channelMask, format.encoding)
    return AudioTrack.Builder().setAudioFormat(format)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setBufferSizeInBytes(maxOf(minimum * 2, rate * 4 * startBufferMs / 1000, rate / 4))
        .setTransferMode(AudioTrack.MODE_STREAM).build().also { track ->
            val preferred = outputDevice?.let(track::setPreferredDevice)
            Log.d("VaaniLiveAudio", "speakerOpened bufferFrames=${track.bufferSizeInFrames} startBufferMs=$startBufferMs preferredRouteAccepted=$preferred")
        }
}

/** Leave silence queued while the worker waits for the last speech frame, then discard the tail. */
internal suspend fun AudioTrack.queueTurnTail() {
    val frames = minOf(sampleRate / 25, bufferSizeInFrames)
    writeFully(ByteArray(frames * 2)) { pcm, offset, size ->
        write(pcm, offset, size, AudioTrack.WRITE_NON_BLOCKING)
    }
}
