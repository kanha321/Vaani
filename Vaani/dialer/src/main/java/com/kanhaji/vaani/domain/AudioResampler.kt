package com.kanhaji.vaani.domain

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

object AudioResampler {

    fun upsample24kTo48kMono(pcm24k: ByteArray): ByteArray {
        val sampleCount = pcm24k.size / 2
        if (sampleCount == 0) return ByteArray(0)
        val out = ByteArray(sampleCount * 4)
        for (i in 0 until sampleCount) {
            val s0 = readLe16(pcm24k, i * 2)
            val s1 = if (i + 1 < sampleCount) readLe16(pcm24k, (i + 1) * 2) else s0
            writeLe16(out, i * 4, s0)
            writeLe16(out, i * 4 + 2, (s0 + s1) / 2)
        }
        return out
    }

    /** Causal two-to-one interpolation. Carry the preceding sample across Live packet boundaries. */
    class LiveUpsampler {
        private var previous: Int? = null

        fun convert(pcm24k: ByteArray): ByteArray {
            val count = pcm24k.size / 2
            val out = ByteArray(count * 4)
            for (i in 0 until count) {
                val sample = readLe16(pcm24k, i * 2)
                writeLe16(out, i * 4, ((previous ?: sample) + sample) / 2)
                writeLe16(out, i * 4 + 2, sample)
                previous = sample
            }
            return out
        }

        fun reset() { previous = null }
    }

    fun upsample16kTo48kMono(pcm16k: ByteArray): ByteArray {
        val sampleCount = pcm16k.size / 2
        if (sampleCount == 0) return ByteArray(0)
        val out = ByteArray(sampleCount * 6)
        for (i in 0 until sampleCount) {
            val s0 = readLe16(pcm16k, i * 2)
            val s1 = if (i + 1 < sampleCount) readLe16(pcm16k, (i + 1) * 2) else s0
            writeLe16(out, i * 6, s0)
            writeLe16(out, i * 6 + 2, (2 * s0 + s1) / 3)
            writeLe16(out, i * 6 + 4, (s0 + 2 * s1) / 3)
        }
        return out
    }

    fun computeRms(pcm16: ByteArray): Int {
        val count = pcm16.size / 2
        if (count == 0) return 0
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = readLe16(pcm16, i * 2).toDouble()
            sumSq += s * s
        }
        return kotlin.math.sqrt(sumSq / count).toInt()
    }

    fun chunkFrames(buffer: ByteArray, chunkBytes: Int): List<ByteArray> {
        if (buffer.isEmpty() || chunkBytes <= 0) return emptyList()
        val result = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < buffer.size) {
            val end = minOf(offset + chunkBytes, buffer.size)
            result.add(buffer.copyOfRange(offset, end))
            offset = end
        }
        return result
    }

    fun generateSineFrame48k(
        frequencyHz: Double,
        startPhaseRad: Double,
        frameSamples: Int = 960,
        amplitude: Int = 14_000
    ): Pair<ByteArray, Double> {
        val frame = ByteArray(frameSamples * 2)
        var phase = startPhaseRad
        val step = 2.0 * PI * frequencyHz / 48_000.0
        for (i in 0 until frameSamples) {
            writeLe16(frame, i * 2, (sin(phase) * amplitude).roundToInt())
            phase += step
            if (phase >= 2.0 * PI) phase -= 2.0 * PI
        }
        return frame to phase
    }

    fun downsample24kTo16kMono(pcm24k: ByteArray): ByteArray {
        val sampleCount = pcm24k.size / 2
        val groups = sampleCount / 3
        if (groups == 0) return ByteArray(0)
        val out = ByteArray(groups * 4)
        for (g in 0 until groups) {
            val s0 = readLe16(pcm24k, (g * 3) * 2)
            val s1 = readLe16(pcm24k, (g * 3 + 1) * 2)
            val s2 = readLe16(pcm24k, (g * 3 + 2) * 2)
            writeLe16(out, g * 4, s0)
            writeLe16(out, g * 4 + 2, (s1 + s2) / 2)
        }
        return out
    }

    fun mixPcm16Mono(primary: ByteArray, secondary: ByteArray): ByteArray {
        val sampleCount = primary.size / 2
        if (sampleCount == 0) return ByteArray(0)
        val secondarySamples = secondary.size / 2
        val out = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val a = readLe16(primary, i * 2)
            val b = if (i < secondarySamples) readLe16(secondary, i * 2) else 0
            writeLe16(out, i * 2, a + b)
        }
        return out
    }

    private fun readLe16(bytes: ByteArray, offset: Int): Int {
        val lo = bytes[offset].toInt() and 0xFF
        val hi = bytes[offset + 1].toInt()
        return (hi shl 8) or lo
    }

    private fun writeLe16(bytes: ByteArray, offset: Int, sample: Int) {
        val clamped = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        bytes[offset] = (clamped and 0xFF).toByte()
        bytes[offset + 1] = ((clamped shr 8) and 0xFF).toByte()
    }
}
