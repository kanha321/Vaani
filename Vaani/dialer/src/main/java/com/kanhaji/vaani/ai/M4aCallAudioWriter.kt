package com.kanhaji.vaani.ai

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.kanhaji.vaani.domain.CallAudioFileWriter
import java.io.File
import java.nio.ByteBuffer

class M4aCallAudioWriter : CallAudioFileWriter {

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var outFile: File? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var totalSamples = 0L

    @Synchronized
    override fun start(outputFile: File) {
        finish(keepFile = false)
        outputFile.parentFile?.mkdirs()
        outFile = outputFile
        totalSamples = 0L
        trackIndex = -1
        muxerStarted = false

        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT_BYTES)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        enc.start()
        codec = enc
        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    @Synchronized
    override fun writePcm16k(pcm16k: ByteArray): Long {
        val enc = codec ?: return 0L
        if (pcm16k.isEmpty()) return 0L
        val initialSamples = totalSamples
        var offset = 0
        while (offset < pcm16k.size) {
            val inIdx = enc.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
            if (inIdx < 0) {
                drainOutput(enc, endOfStream = false)
                continue
            }
            val inBuf = enc.getInputBuffer(inIdx) ?: break
            inBuf.clear()
            val chunk = minOf(pcm16k.size - offset, inBuf.remaining())
            inBuf.put(pcm16k, offset, chunk)
            val ptsUs = totalSamples * 1_000_000L / SAMPLE_RATE
            enc.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
            totalSamples += chunk / 2L
            offset += chunk
            drainOutput(enc, endOfStream = false)
        }
        return totalSamples - initialSamples
    }

    @Synchronized
    override fun finish(keepFile: Boolean): Boolean {
        val enc = codec ?: return false
        val mux = muxer
        val file = outFile
        val hasAudio = totalSamples > 0L
        if (hasAudio && keepFile) {
            signalEndOfStream(enc)
            drainOutput(enc, endOfStream = true)
        }
        runCatching { enc.stop() }
        runCatching { enc.release() }
        runCatching { if (muxerStarted) mux?.stop() }
        runCatching { mux?.release() }
        codec = null; muxer = null; outFile = null; muxerStarted = false; trackIndex = -1
        val saved = keepFile && hasAudio && (file?.length() ?: 0L) > 0L
        if (!saved) runCatching { file?.delete() }
        return saved
    }

    private fun signalEndOfStream(enc: MediaCodec) {
        val idx = enc.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
        if (idx >= 0) {
            enc.getInputBuffer(idx)?.clear()
            enc.queueInputBuffer(idx, 0, 0, totalSamples * 1_000_000L / SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
    }

    private fun drainOutput(enc: MediaCodec, endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        val mux = muxer ?: return
        val timeout = if (endOfStream) DEQUEUE_TIMEOUT_US else 0L
        while (true) {
            when (val outIdx = enc.dequeueOutputBuffer(info, timeout)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> if (!muxerStarted) {
                    trackIndex = mux.addTrack(enc.outputFormat)
                    mux.start()
                    muxerStarted = true
                }
                else -> if (outIdx >= 0) {
                    val outBuf: ByteBuffer? = enc.getOutputBuffer(outIdx)
                    val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    if (!isConfig && outBuf != null && info.size > 0 && muxerStarted && trackIndex >= 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        mux.writeSampleData(trackIndex, outBuf, info)
                    }
                    enc.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                }
            }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNELS = 1
        const val BIT_RATE = 64_000
        const val MAX_INPUT_BYTES = 16_384
        const val DEQUEUE_TIMEOUT_US = 10_000L
    }
}
