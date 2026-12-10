package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.AudioRoute

object InCallReducer {

    fun elapsedSeconds(connectTimeMs: Long?, nowMs: Long): Long {
        if (connectTimeMs == null || connectTimeMs <= 0L) return 0L
        return ((nowMs - connectTimeMs) / 1000L).coerceAtLeast(0L)
    }

    fun nextSpeakerToggleRoute(
        current: AudioRoute,
        available: Set<AudioRoute>
    ): AudioRoute {
        if (current == AudioRoute.SPEAKER) {
            return when {
                AudioRoute.BLUETOOTH in available -> AudioRoute.BLUETOOTH
                AudioRoute.WIRED_HEADSET in available -> AudioRoute.WIRED_HEADSET
                else -> AudioRoute.EARPIECE
            }
        }
        return AudioRoute.SPEAKER
    }
}
