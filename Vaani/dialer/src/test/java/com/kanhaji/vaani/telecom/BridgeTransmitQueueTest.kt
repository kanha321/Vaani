package com.kanhaji.vaani.telecom

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class BridgeTransmitQueueTest {
    @Test fun flush_pendingLegacyMute_keepsTheCommandAndWaitsForAcknowledgement() = runTest {
        val queue = BridgeTransmitQueue()
        val control = LegacyMicrophoneControl().apply { update(true) }
        val bytes = ByteArrayOutputStream()
        control.toggle(queue)
        queue.flush()
        control.toggle(queue)
        val writer = launch { queue.writeTo(bytes) }
        runCurrent()
        queue.close()
        writer.join()

        val input = DataInputStream(bytes.toByteArray().inputStream())
        assertEquals(BridgeSocketFramer.MSG_FLUSH, BridgeSocketFramer.readFrame(input)!!.type)
        val request = BridgeSocketFramer.readFrame(input)!!
        assertEquals(BridgeSocketFramer.MSG_SET_LEGACY_MUTE, request.type)
        assertArrayEquals(byteArrayOf(0), request.payload)
        assertEquals(0, input.available())
        assertEquals(true, control.muted.value)

        control.acknowledge(0)
        assertEquals(false, control.muted.value)
    }

    @Test fun flush_pendingAndFreshPcm_writesFlushThenOnlyFreshAudio() = runTest {
        val queue = BridgeTransmitQueue()
        val bytes = ByteArrayOutputStream()
        queue.enqueue(ByteArray(8192) { 11 })
        queue.flush()
        queue.enqueue(byteArrayOf(22, 0))
        val writer = launch { queue.writeTo(bytes) }
        runCurrent()
        queue.close()
        writer.join()
        val input = DataInputStream(bytes.toByteArray().inputStream())
        assertEquals(BridgeSocketFramer.MSG_FLUSH, BridgeSocketFramer.readFrame(input)!!.type)
        assertArrayEquals(byteArrayOf(22, 0), BridgeSocketFramer.readFrame(input)!!.payload)
        assertEquals(0, input.available())
    }
}
