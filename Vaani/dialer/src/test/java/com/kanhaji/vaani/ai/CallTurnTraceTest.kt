package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiServerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallTurnTraceTest {
    @Test fun observe_turnBoundary_logsCountsWithoutTranscriptContent() {
        val messages = mutableListOf<String>()
        val logger = object : GeminiLogger {
            override fun d(tag: String, message: String) { messages.add(message) }
            override fun w(tag: String, message: String, error: Throwable?) = Unit
        }
        val trace = CallTurnTrace(logger) { 42L }

        trace.observe(GeminiServerEvent.CallerTranscript("private question"))
        trace.observe(GeminiServerEvent.ModelTranscript("private answer"))
        repeat(2) { trace.observe(GeminiServerEvent.AudioChunk24k(ByteArray(480))) }
        trace.observe(GeminiServerEvent.TurnComplete)
        trace.observe(GeminiServerEvent.AudioChunk24k(ByteArray(480)))

        assertEquals(2, messages.count { it.endsWith("modelAudioStart") })
        assertTrue(messages.any { "turnComplete audioMs=20" in it })
        assertTrue(messages.last().contains("turn=2"))
        assertFalse(messages.any { "private" in it })
    }
}
