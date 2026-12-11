package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import org.junit.Test

class OutboundPromptTest {
    @Test
    fun build_withFormattedPhone_redactsNumberAndKeepsTaskFirstOpener() {
        val draft = ScheduleDraft(
            "+919876543210", 1, 0, 1, "Asia/Kolkata", "Ask for hours",
            "Reference 98765-43210", "Once we have the hours", "", 3, false
        )

        val prompt = OutboundPrompt.build(draft)

        assertThat(prompt).contains("open with the task")
        assertThat(prompt).contains("answer yes directly")
        assertThat(prompt).contains("Reference 3210")
        assertThat(prompt).doesNotContain("98765-43210")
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

    @Test
    fun handle_endCallBeforeOutcome_refusesUntilOutcomeIsReported() {
        val tools = SimulatedOutboundTools()
        val early = GeminiFunctionCall("early", "end_call")
        val event = GeminiProtocol.parseServerEvents(
            """{"toolCall":{"functionCalls":[{"id":"report","name":"report_outcome","args":{"status":"SUCCESS","summary":"Shop opens at nine"}}]}}"""
        ).single() as GeminiServerEvent.ToolCall

        assertThat(tools.handle(early)).isEqualTo("Report the outcome first.")
        assertThat(tools.handle(event.calls.single())).isEqualTo("Dry run outcome accepted.")
        tools.handle(GeminiFunctionCall("later", "end_call"))

        assertThat(tools.complete).isTrue()
    }
}
