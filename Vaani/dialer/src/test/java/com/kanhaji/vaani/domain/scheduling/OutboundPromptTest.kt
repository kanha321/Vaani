package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import org.junit.Test

class OutboundPromptTest {
    @Test
    fun build_withFormattedPhone_redactsNumberAndPreservesGoal() {
        val draft = ScheduleDraft(
            "+919876543210", 1, 0, 1, "Asia/Kolkata", "Ask for hours",
            "Reference 98765-43210", "Once we have the hours", "", 3, false
        )

        val prompt = OutboundPrompt.build(draft)

        assertThat(prompt).contains("Ask for hours")
        assertThat(prompt).contains("answer yes directly")
        assertThat(prompt).contains("Reference 3210")
        assertThat(prompt).doesNotContain("98765-43210")
    }

    @Test
    fun build_multiStepBrief_keepsLaterStepsPrivateAndYieldsAfterGreeting() {
        val draft = ScheduleDraft("", -1, 0, 0, "Asia/Kolkata", "Ask when the delivery is due",
            "Only if asked, say the parcel is blue", "Finish after confirming the day", "", 1, false)

        val prompt = OutboundPrompt.build(draft)

        assertThat(prompt).contains("private context")
        assertThat(prompt).contains("ask which time they prefer, then STOP and listen")
        assertThat(prompt).contains(draft.allowedInfo)
        assertThat(prompt).contains(draft.endCondition)
    }

    @Test
    fun buildSetupJson_outboundProfile_includesOutcomeAndTakeoverTools() {
        val config = GeminiSetupConfig("gemini-4-live", "MINIMAL", "Puck", "Ask for hours", outbound = true)

        val json = GeminiProtocol.buildSetupJson(config)

        assertThat(json).contains("report_outcome")
        assertThat(json).contains("report_call_type")
        assertThat(json).contains("request_takeover")
        assertThat(json).contains("end_call")
    }
}
