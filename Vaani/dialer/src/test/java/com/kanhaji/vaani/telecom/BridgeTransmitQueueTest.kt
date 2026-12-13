package com.kanhaji.vaani.telecom

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class BridgeTransmitQueueTest {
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
