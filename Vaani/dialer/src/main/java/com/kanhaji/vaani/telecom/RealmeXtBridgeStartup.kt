package com.kanhaji.vaani.telecom

import android.net.LocalSocket
import java.io.DataInputStream

internal fun awaitRealmeXtAudio(socket: LocalSocket, legacyMute: Boolean) {
    socket.soTimeout = 5_000
    try {
        val frame = BridgeSocketFramer.readFrame(DataInputStream(socket.inputStream))
        val expected = if (legacyMute) BridgeSocketFramer.MSG_READY_LEGACY_MUTE else BridgeSocketFramer.MSG_READY
        check(frame?.type == expected) {
            frame?.takeIf { it.type == BridgeSocketFramer.MSG_ERROR }?.payload?.decodeToString()
                ?: "Realme XT audio bridge did not start. Reinstall the bridge from Settings."
        }
    } finally {
        socket.soTimeout = 0
    }
}
