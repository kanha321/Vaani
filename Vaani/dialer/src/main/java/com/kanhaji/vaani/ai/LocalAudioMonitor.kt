package com.kanhaji.vaani.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.kanhaji.vaani.domain.LocalMonitor

/** Plays mono S16_LE PCM locally (24 kHz Gemini or 16 kHz RX monitor) through voice communication routing. */
class LocalAudioMonitor : LocalMonitor {

    private val lock = Any()
    private var enabled: Boolean = false
    private var activeRateHz: Int = 0
    private var audioTrack: AudioTrack? = null

    override fun setEnabled(enable: Boolean) {
        synchronized(lock) {
            enabled = enable
            if (!enable) releaseTrackLocked()
        }
    }

    override fun write24k(pcm24k: ByteArray) = writePcm(pcm24k, 24_000)

    override fun write16k(pcm16k: ByteArray) = writePcm(pcm16k, 16_000)

    private fun writePcm(pcm: ByteArray, sampleRateHz: Int) {
        if (pcm.isEmpty()) return
        synchronized(lock) {
            if (!enabled) return
            if (activeRateHz != sampleRateHz) releaseTrackLocked()
            val track = audioTrack ?: createTrackLocked(sampleRateHz) ?: return
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) runCatching { track.play() }
            var offset = 0
            while (offset < pcm.size && enabled) {
                val written = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_NON_BLOCKING)
                if (written <= 0) break
                offset += written
            }
        }
    }

    override fun flush() {
        synchronized(lock) {
            val track = audioTrack ?: return
            runCatching {
                track.pause()
                track.flush()
                if (enabled) track.play()
            }
        }
    }

    override fun stop() {
        synchronized(lock) {
            enabled = false
            releaseTrackLocked()
        }
    }

    private fun createTrackLocked(sampleRateHz: Int): AudioTrack? = runCatching {
        val minBytes = AudioTrack.getMinBufferSize(sampleRateHz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufferBytes = maxOf(minBytes * 4, sampleRateHz * 2)
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also {
                it.play()
                activeRateHz = sampleRateHz
                audioTrack = it
            }
    }.getOrNull()

    private fun releaseTrackLocked() {
        val track = audioTrack ?: return
        audioTrack = null
        activeRateHz = 0
        runCatching {
            track.pause()
            track.flush()
            track.release()
        }
    }
}
