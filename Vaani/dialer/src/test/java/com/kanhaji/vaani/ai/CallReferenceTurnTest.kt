package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.domain.library.ReferenceLibrary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class CallReferenceTurnTest {
    @Test fun continuation_duringLookup_attachesCurrentQuestionAndStructuredReference() {
        val turn = CallReferenceTurn()
        turn.observe(GeminiServerEvent.CallerTranscript("Does Android"))
        turn.observe(GeminiServerEvent.CallerTranscript("Does Android allow uplink injection?"))

        val answer = turn.continuation("""{"body":"This uses a privileged bridge."}""")
        val wire = GeminiProtocol.buildToolResponseJson("lookup", ReferenceLibrary.READ, answer)

        assertTrue(wire.contains("Does Android allow uplink injection?"))
        assertTrue(wire.contains("Continue this same turn"))
        assertTrue(wire.contains(""""reference":{"body":"This uses a privileged bridge."}"""))
    }

    @Test fun continuation_afterTurnEnds_leavesPreviousQuestionOut() {
        val turn = CallReferenceTurn()
        turn.observe(GeminiServerEvent.CallerTranscript("How does the audio bridge work?"))
        turn.observe(GeminiServerEvent.TurnComplete)

        val answer = turn.continuation("Reference unavailable")

        assertFalse(answer.contains("audio bridge"))
        assertTrue(answer.contains("unavailable"))
    }

    @Test fun buildSetupJson_forCall_usesModelDefaultCompressionThreshold() {
        val setup = GeminiSetupConfig("gemini-4-live", "MINIMAL", "Puck", "Instructions")

        val payload = Json.parseToJsonElement(GeminiProtocol.buildSetupJson(setup)).jsonObject

        val compression = payload.getValue("setup").jsonObject.getValue("contextWindowCompression").jsonObject
        assertTrue(compression.containsKey("slidingWindow"))
        assertFalse(compression.containsKey("triggerTokens"))
    }
}
