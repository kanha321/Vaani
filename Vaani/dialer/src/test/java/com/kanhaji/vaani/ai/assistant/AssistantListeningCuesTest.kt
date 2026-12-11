package com.kanhaji.vaani.ai.assistant

import org.junit.Assert.*
import org.junit.Test

class AssistantListeningCuesTest {
    @Test fun ended_repeatedCallbacksAndCleanup_emitsOnePair() {
        val played = mutableListOf<Boolean>()
        val cues = AssistantListeningCues(played::add)
        cues.ready()
        cues.ready()
        cues.ended()
        cues.ended()
        assertEquals(listOf(true, false), played)
    }

    @Test fun ended_cancelledBeforeReady_staysSilentOnLateCallback() {
        val played = mutableListOf<Boolean>()
        val cues = AssistantListeningCues(played::add)
        cues.ended()
        cues.ready()
        assertTrue(played.isEmpty())
    }
}
