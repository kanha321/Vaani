package com.kanhaji.vaani.telecom

import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import org.junit.Test

class BridgeSocketFramerTest {

    @Test
    fun writeThenReadFrame_roundTripsTxRxErrorAndFlushFrames() {
        val out = ByteArrayOutputStream()
        BridgeSocketFramer.writeFrame(out, BridgeSocketFramer.MSG_TX_PCM, byteArrayOf(1, 2, 3, 4))
        BridgeSocketFramer.writeFrame(out, BridgeSocketFramer.MSG_FLUSH, ByteArray(0))
        BridgeSocketFramer.writeFrame(out, BridgeSocketFramer.MSG_ERROR, "rc=-22".encodeToByteArray())

        val input = DataInputStream(ByteArrayInputStream(out.toByteArray()))
        val first = BridgeSocketFramer.readFrame(input)!!
        val second = BridgeSocketFramer.readFrame(input)!!
        val third = BridgeSocketFramer.readFrame(input)!!

        assertThat(first.type).isEqualTo(BridgeSocketFramer.MSG_TX_PCM)
        assertThat(first.payload).isEqualTo(byteArrayOf(1, 2, 3, 4))
        assertThat(second.type).isEqualTo(BridgeSocketFramer.MSG_FLUSH)
        assertThat(second.payload).isEmpty()
        assertThat(third.type).isEqualTo(BridgeSocketFramer.MSG_ERROR)
        assertThat(third.payload.decodeToString()).isEqualTo("rc=-22")
    }
}
