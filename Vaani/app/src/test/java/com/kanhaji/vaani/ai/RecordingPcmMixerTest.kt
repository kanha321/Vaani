package com.kanhaji.vaani.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RecordingPcmMixerTest {

    @Test
    fun pushGemini24kAndMix_combinesResampledGeminiWithCallerAndClearsOnInterrupt() {
        val mixer = RecordingPcmMixer()
        val caller = byteArrayOf(10, 0, 20, 0) // [10, 20] @ 16k
        // 3 samples @ 24k -> [100, 200] @ 16k
        val gemini24k = byteArrayOf(
            100, 0,
            (200 and 0xFF).toByte(), (200 ushr 8).toByte(),
            (200 and 0xFF).toByte(), (200 ushr 8).toByte()
        )

        mixer.pushGemini24k(gemini24k)
        val mixed = mixer.mixCallerWithGemini16k(caller)

        assertThat(readLe16(mixed, 0)).isEqualTo(110)
        assertThat(readLe16(mixed, 2)).isEqualTo(220)

        // Second frame with no queued Gemini audio returns caller untouched
        assertThat(mixer.mixCallerWithGemini16k(caller)).isEqualTo(caller)

        mixer.pushGemini24k(gemini24k)
        mixer.clearGemini()
        assertThat(mixer.mixCallerWithGemini16k(caller)).isEqualTo(caller)
    }

    private fun readLe16(bytes: ByteArray, offset: Int): Int {
        val lo = bytes[offset].toInt() and 0xFF
        val hi = bytes[offset + 1].toInt()
        return (hi shl 8) or lo
    }
}
