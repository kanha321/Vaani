package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.AudioResampler

internal class RecordingPcmMixer(capacityBytes: Int = DEFAULT_CAPACITY_BYTES) {
    private val ring = ByteArray(capacityBytes)
    private var head = 0
    private var count = 0

    @Synchronized
    fun pushGemini24k(pcm24k: ByteArray) {
        val pcm16k = AudioResampler.downsample24kTo16kMono(pcm24k)
        if (pcm16k.isEmpty()) return
        val incoming = if (pcm16k.size >= ring.size) {
            clearLocked()
            pcm16k.copyOfRange(pcm16k.size - ring.size, pcm16k.size)
        } else {
            pcm16k
        }
        val overflow = (count + incoming.size) - ring.size
        if (overflow > 0) {
            head = (head + overflow) % ring.size
            count -= overflow
        }
        var tail = (head + count) % ring.size
        val first = minOf(incoming.size, ring.size - tail)
        incoming.copyInto(ring, tail, 0, first)
        if (incoming.size > first) incoming.copyInto(ring, 0, first, incoming.size)
        count += incoming.size
    }

    @Synchronized
    fun mixCallerWithGemini16k(caller16k: ByteArray): ByteArray {
        if (caller16k.isEmpty() || count == 0) return caller16k
        val take = minOf(caller16k.size, count) and -2
        if (take <= 0) return caller16k
        val gemini = ByteArray(take)
        val first = minOf(take, ring.size - head)
        ring.copyInto(gemini, 0, head, head + first)
        if (take > first) ring.copyInto(gemini, first, 0, take - first)
        head = (head + take) % ring.size
        count -= take
        return AudioResampler.mixPcm16Mono(caller16k, gemini)
    }

    @Synchronized
    fun clearGemini() = clearLocked()

    private fun clearLocked() {
        head = 0
        count = 0
    }

    private companion object {
        const val DEFAULT_CAPACITY_BYTES = 16_000 * 2 * 10
    }
}
