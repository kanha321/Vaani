package com.kanhaji.vaani.ai.assistant

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class AssistantPlaybackTest {
    @Test fun writeFully_speakerAcceptsPartialWritesAndStalls_preservesEveryByteInOrder() = runTest {
        val samples = ByteArray(14) { it.toByte() }
        val output = ByteArrayOutputStream()
        val capacity = listOf(0, 2, 0, 4, 6, 0, 2).iterator()
        writeFully(samples) { bytes, offset, remaining ->
            val count = minOf(capacity.next(), remaining)
            output.write(bytes, offset, count)
            count
        }
        assertArrayEquals(samples, output.toByteArray())
    }
}
