package com.kanhaji.vaani.telecom

import java.io.DataInputStream
import java.io.OutputStream

internal object BridgeSocketFramer {
    const val MSG_TX_PCM: Byte = 0x01
    const val MSG_RX_PCM: Byte = 0x02
    const val MSG_FLUSH: Byte = 0x03
    const val MSG_STOP: Byte = 0x04
    const val MSG_ERROR: Byte = 0x05
    const val MSG_READY: Byte = 0x06
    const val MSG_READY_LEGACY_MUTE: Byte = 0x0a
    const val MSG_SET_LEGACY_MUTE: Byte = 0x08
    const val MSG_LEGACY_MUTE_STATE: Byte = 0x09
    private const val MAX_FRAME_BYTES = 131_072

    data class Frame(val type: Byte, val payload: ByteArray)

    fun readFrame(input: DataInputStream): Frame? {
        val type = input.readByte()
        val b0 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        val b2 = input.readUnsignedByte()
        val b3 = input.readUnsignedByte()
        val len = b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        if (len < 0 || len > MAX_FRAME_BYTES) return null
        val payload = ByteArray(len)
        if (len > 0) input.readFully(payload)
        return Frame(type, payload)
    }

    fun writeFrame(out: OutputStream, type: Byte, data: ByteArray) {
        val len = data.size
        val hdr = byteArrayOf(
            type,
            (len and 0xFF).toByte(),
            ((len ushr 8) and 0xFF).toByte(),
            ((len ushr 16) and 0xFF).toByte(),
            ((len ushr 24) and 0xFF).toByte()
        )
        out.write(hdr)
        if (len > 0) out.write(data)
        out.flush()
    }
}
