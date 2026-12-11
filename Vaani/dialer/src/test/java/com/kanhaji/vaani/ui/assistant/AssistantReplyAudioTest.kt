package com.kanhaji.vaani.ui.assistant

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class AssistantReplyAudioTest {
    @Test fun receiving_lateQuestionWhileListening_closesMicBeforePlayback() {
        val state = MutableStateFlow(AssistantState(connection = AssistantConnection.READY, listening = true, voiceAvailable = true))
        val reply = AssistantReplyAudio(state) {
            assertTrue(state.value.waiting)
            state.value = state.value.copy(listening = false)
        }
        reply.receiving()
        assertFalse(state.value.listening)
        assertFalse(state.value.readyForLiveVoice)
    }

    @Test fun needsPrompt_audioBeforeLookupOnly_requestsOneSpokenFollowUp() {
        val reply = AssistantReplyAudio(MutableStateFlow(AssistantState())) {}
        reply.audio()
        reply.tool()
        assertTrue(reply.needsPrompt(true, false, false))
        assertFalse(reply.needsPrompt(true, false, false))
        reply.reset()
        reply.tool()
        reply.audio()
        assertFalse(reply.needsPrompt(true, false, false))
    }

    @Test fun needsPrompt_failedDrainOrCaptionOnly_retriesWithoutRepeatingAuthorizedAction() {
        val reply = AssistantReplyAudio(MutableStateFlow(AssistantState())) {}
        reply.audio()
        assertTrue(reply.needsPrompt(false, true, false))
        reply.reset()
        assertTrue(reply.needsPrompt(true, true, false))
        reply.reset()
        reply.tool()
        assertFalse(reply.needsPrompt(true, false, true))
    }
}
