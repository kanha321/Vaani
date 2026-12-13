package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import org.junit.Assert.*
import org.junit.Test

class ConversationPersonaTest {
    private val number = "9876543210"
    private val draft = ScheduleDraft(number, 1, 0, 1, "Asia/Kolkata", "Check the delivery", "", "", "", 1, false)
    private val config = GeminiConfig(systemPrompt = "Confirm the name. Call $number")
    private val call = ActiveCallState("local", number, phase = ActiveCallPhase.ACTIVE)

    @Test fun setup_allActivations_composePersonaOnceAndRedactPreferences() {
        for (activation in listOf(CallActivation.Unanswered, CallActivation.Delegated, CallActivation.Handoff,
            CallActivation.Immediate(draft), CallActivation.Scheduled(draft))) {
            val setup = activation.setup(config, call)
            val prompt = setup.systemInstruction
            assertEquals(2, prompt.split(ConversationPersona.STYLE).size)
            assertTrue(prompt.contains(activation.reason))
            assertTrue(prompt.contains("Confirm the name"))
            assertFalse(prompt.contains(number))
            assertTrue(prompt.contains("3210"))
            assertTrue(GeminiProtocol.buildSetupJson(setup).contains("silenceDurationMs"))
            if (activation is CallActivation.Outbound) assertTrue(prompt.contains(draft.goal))
        }
    }

    @Test fun setup_delegatedMeeting_preservesConstraintsAcrossLiveAndDryRun() {
        val meeting = draft.copy(goal = "Arrange 30 minutes tomorrow between 4 PM and 6 PM",
            allowedInfo = "Prefer 5 PM", endCondition = "Confirm the agreed time or bring back alternatives")
        val scheduled = CallActivation.Scheduled(meeting)
        val simulated = scheduled.compose(config, GeminiSetupConfig(config.modelId, config.thinkingLevel,
            config.voiceName, "", outbound = true))
        val real = scheduled.setup(config, call)
        assertEquals(real.systemInstruction, simulated.systemInstruction)
        for (setup in listOf(real, CallActivation.Immediate(meeting).setup(config, call))) {
            val prompt = setup.systemInstruction
            for (fact in listOf(meeting.goal, meeting.allowedInfo, meeting.endCondition)) assertTrue(prompt.contains(fact))
            assertTrue(prompt.contains("ask which time they prefer"))
            assertTrue(prompt.contains("For an inquiry, collect the answer"))
            assertFalse(prompt.contains(number))
        }
    }

    @Test fun personalInstructions_newPersona_preservesDeviceConfirmationAndClarification() {
        val prompt = com.kanhaji.vaani.domain.assistant.personalAssistantInstructions(java.time.Clock.systemUTC())
        assertEquals(2, prompt.split(ConversationPersona.STYLE).size)
        assertTrue(prompt.contains("read the numbered options aloud"))
        assertTrue(prompt.contains("confirm_reviewed_call"))
        assertFalse(prompt.contains("mini project"))
    }

    @Test fun buildSetup_personalOrUnsupportedModel_omitsCellularTiming() {
        val setup = CallActivation.Unanswered.setup(config, call)
        for (other in listOf(setup.copy(personalAssistant = true), setup.copy(modelId = "another-model"))) {
            assertFalse(GeminiProtocol.buildSetupJson(other).contains("realtimeInputConfig"))
        }
    }
}
