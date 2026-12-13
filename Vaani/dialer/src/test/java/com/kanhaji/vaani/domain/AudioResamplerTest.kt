package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AudioResamplerTest {
    @Test
    fun convert_splitPackets_matchesContinuousWaveformAndResetsOnFlush() {
        val samples = byteArrayOf(0, 1, 0, 2, 0, 3, 0, 4)
        val whole = AudioResampler.LiveUpsampler().convert(samples)
        val streaming = AudioResampler.LiveUpsampler()
        val first = streaming.convert(samples.copyOfRange(0, 4))
        val rest = streaming.convert(samples.copyOfRange(4, 8))
        org.junit.Assert.assertArrayEquals(whole, first + rest)
        streaming.reset()
        org.junit.Assert.assertArrayEquals(whole, streaming.convert(samples))
    }


    @Test
    fun upsample24kTo48kMono_twoSamples_doublesFramesWithLinearMidpoint() {
        // Arrange: samples [100, 300] in S16_LE
        val input = byteArrayOf(
            0x64, 0x00,
            0x2C, 0x01
        )

        // Act
        val output = AudioResampler.upsample24kTo48kMono(input)

        // Assert: [100, 200, 300, 300]
        assertThat(output.size).isEqualTo(8)
        assertThat(readLe16(output, 0)).isEqualTo(100)
        assertThat(readLe16(output, 2)).isEqualTo(200)
        assertThat(readLe16(output, 4)).isEqualTo(300)
        assertThat(readLe16(output, 6)).isEqualTo(300)
    }

    @Test
    fun upsample24kTo48kMono_emptyInput_returnsEmpty() {
        // Arrange & Act
        val output = AudioResampler.upsample24kTo48kMono(ByteArray(0))

        // Assert
        assertThat(output).isEmpty()
    }

    @Test
    fun chunkFrames_exactAndRemainder_splitsCorrectly() {
        // Arrange
        val input = ByteArray(1000) { it.toByte() }

        // Act
        val chunks = AudioResampler.chunkFrames(input, 640)

        // Assert
        assertThat(chunks).hasSize(2)
        assertThat(chunks[0].size).isEqualTo(640)
        assertThat(chunks[1].size).isEqualTo(360)
    }

    @Test
    fun upsample16kTo48kMono_twoSamples_triplesFramesWithLinearInterpolation() {
        val input = byteArrayOf(
            0x64, 0x00, // 100
            (400 and 0xFF).toByte(), (400 ushr 8).toByte() // 400
        )

        val output = AudioResampler.upsample16kTo48kMono(input)

        assertThat(output.size).isEqualTo(12)
        assertThat(readLe16(output, 0)).isEqualTo(100)
        assertThat(readLe16(output, 2)).isEqualTo(200)
        assertThat(readLe16(output, 4)).isEqualTo(300)
        assertThat(readLe16(output, 6)).isEqualTo(400)
        assertThat(readLe16(output, 8)).isEqualTo(400)
        assertThat(readLe16(output, 10)).isEqualTo(400)
    }

    @Test
    fun computeRms_constantSignal_returnsExactAmplitude() {
        val pcm = ByteArray(8)
        for (i in 0 until 4) {
            pcm[i * 2] = (1000 and 0xFF).toByte()
            pcm[i * 2 + 1] = (1000 ushr 8).toByte()
        }

        assertThat(AudioResampler.computeRms(ByteArray(0))).isEqualTo(0)
        assertThat(AudioResampler.computeRms(pcm)).isEqualTo(1000)
    }

    @Test
    fun generateSineFrame48k_produces960SamplesWithNonZeroEnergy() {
        val (frame, nextPhase) = AudioResampler.generateSineFrame48k(880.0, 0.0)

        assertThat(frame.size).isEqualTo(1920)
        assertThat(AudioResampler.computeRms(frame)).isGreaterThan(5_000)
        assertThat(nextPhase).isAtLeast(0.0)
    }

    @Test
    fun downsample24kTo16kMono_threeSamples_producesTwoInterpolatedSamples() {
        val input = byteArrayOf(
            100, 0, // 100
            (200 and 0xFF).toByte(), (200 ushr 8).toByte(), // 200
            (400 and 0xFF).toByte(), (400 ushr 8).toByte() // 400
        )

        val output = AudioResampler.downsample24kTo16kMono(input)

        assertThat(output.size).isEqualTo(4)
        assertThat(readLe16(output, 0)).isEqualTo(100)
        assertThat(readLe16(output, 2)).isEqualTo(300)
    }

    @Test
    fun mixPcm16Mono_addsSamplesAndClampsSaturation() {
        val primary = byteArrayOf(0x00, 0x70, 0x64, 0x00) // [28672, 100]
        val secondary = byteArrayOf(0x00, 0x70) // [28672]

        val mixed = AudioResampler.mixPcm16Mono(primary, secondary)

        assertThat(readLe16(mixed, 0)).isEqualTo(Short.MAX_VALUE.toInt())
        assertThat(readLe16(mixed, 2)).isEqualTo(100)
    }

    private fun readLe16(bytes: ByteArray, offset: Int): Int {
        val lo = bytes[offset].toInt() and 0xFF
        val hi = bytes[offset + 1].toInt()
        return (hi shl 8) or lo
    }
}
