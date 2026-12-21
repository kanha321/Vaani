package com.kanhaji.vaani.telecom

import com.kanhaji.vaani.domain.AudioResampler
import java.io.OutputStream
import kotlinx.coroutines.channels.Channel

/** A single writer owns the socket. Flush supersedes all PCM from older generations. */
internal class BridgeTransmitQueue {
    private data class Frame(val generation: Long, val type: Byte, val bytes: ByteArray)
    private val frames = Channel<Frame>(Channel.UNLIMITED)
    private var generation = 0L
    private var pendingBytes = 0

    @Synchronized
    fun enqueue(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        if (bytes.size > MAX_PENDING_BYTES - pendingBytes) return false
        for (part in AudioResampler.chunkFrames(bytes, 3840)) {
            if (!frames.trySend(Frame(generation, BridgeSocketFramer.MSG_TX_PCM, part)).isSuccess) return false
            pendingBytes += part.size
        }
        return true
    }

    @Synchronized
    fun flush() {
        generation++
        var mute: ByteArray? = null
        while (true) {
            val frame = frames.tryReceive().getOrNull() ?: break
            if (frame.type == BridgeSocketFramer.MSG_SET_LEGACY_MUTE) mute = frame.bytes
        }
        pendingBytes = 0
        frames.trySend(Frame(generation, BridgeSocketFramer.MSG_FLUSH, byteArrayOf()))
        mute?.let { frames.trySend(Frame(generation, BridgeSocketFramer.MSG_SET_LEGACY_MUTE, it)) }
    }

    @Synchronized
    fun setLegacyMute(muted: Boolean): Boolean = frames.trySend(
        Frame(generation, BridgeSocketFramer.MSG_SET_LEGACY_MUTE, byteArrayOf(if (muted) 1 else 0))
    ).isSuccess

    suspend fun writeTo(out: OutputStream) {
        for (frame in frames) {
            val current = synchronized(this) {
                val keep = frame.generation == generation || frame.type == BridgeSocketFramer.MSG_SET_LEGACY_MUTE
                if (keep && frame.type == BridgeSocketFramer.MSG_TX_PCM) pendingBytes -= frame.bytes.size
                keep
            }
            // Only this writer can issue the flush, so an in-flight frame always precedes it.
            if (current) BridgeSocketFramer.writeFrame(out, frame.type, frame.bytes)
        }
    }

    fun close() = frames.cancel()

    private companion object { const val MAX_PENDING_BYTES = 48_000 * 2 * 8 }
}
