package com.kanhaji.vaani.ui.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantLiveStateTest {
    private val ready = AssistantState(connection = AssistantConnection.READY, voiceAvailable = true)

    @Test fun readyForLiveVoice_replyFinished_listensAgain() {
        val replying = ready.copy(waiting = true, partial = "Hello")
        assertFalse(replying.readyForLiveVoice)
        assertTrue(replying.finishTurn().readyForLiveVoice)
    }

    @Test fun readyForLiveVoice_recognitionFailed_waitsForExplicitRetry() {
        assertFalse(ready.copy(notice = "No speech recognized").readyForLiveVoice)
    }

    @Test fun readyForLiveVoice_microphoneUnavailable_keepsTypingAvailable() {
        val textOnly = ready.copy(voiceAvailable = false)
        assertFalse(textOnly.readyForLiveVoice)
        assertTrue(textOnly.canInput)
    }
}
