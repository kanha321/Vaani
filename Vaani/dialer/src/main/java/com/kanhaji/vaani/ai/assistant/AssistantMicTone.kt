package com.kanhaji.vaani.ai.assistant

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

internal object AssistantMicTone {
    private const val DURATION_MS = 65
    private val handler = Handler(Looper.getMainLooper())

    fun play(opening: Boolean) {
        val generator = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 35) }.getOrNull() ?: return
        val tone = if (opening) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK
        try {
            generator.startTone(tone, DURATION_MS)
        } finally {
            handler.postDelayed(generator::release, DURATION_MS + 30L)
        }
    }
}
