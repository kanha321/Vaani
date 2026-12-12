package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.TranscriptEntry
import com.kanhaji.vaani.model.TranscriptSpeaker
import org.junit.Test

class TranscriptReducerTest {

    private val call = ActiveCallState(
        callId = "call",
        number = "+1 (415) 555-0137",
        contactName = "Rohan",
        phase = ActiveCallPhase.RINGING
    )

    @Test
    fun buildSetupConfig_withFormattedNumber_sendsOnlyLastFourDigits() {
        val setup = TranscriptReducer.buildSetupConfig(GeminiConfig(systemPrompt = "Be brief."), call)

        assertThat(setup.systemInstruction).contains("Rohan (phone number ends in 0137)")
        assertThat(setup.systemInstruction.filter(Char::isDigit)).isEqualTo("0137")
    }

    @Test
    fun buildSystemInstruction_withNumberInDisplayName_usesOnlyNumberSuffix() {
        val prompt = TranscriptReducer.buildSystemInstruction("Be brief.", call.copy(contactName = "Rohan 415-555-0137"))

        assertThat(prompt).contains("Unknown caller (phone number ends in 0137)")
        assertThat(prompt.filter(Char::isDigit)).isEqualTo("0137")
    }

    @Test
    fun buildSystemInstruction_withFourDigitNumber_omitsFullNumber() {
        val prompt = TranscriptReducer.buildSystemInstruction("Be brief.", call.copy(number = "1234", contactName = null))

        assertThat(prompt).contains("Unknown caller")
        assertThat(prompt.filter(Char::isDigit)).isEmpty()
    }

    @Test
    fun setup_numberInDisplayName_keepsItOutOfActivationContext() {
        val numberAsName = call.copy(contactName = "Rohan 415-555-0137")

        for (activation in listOf(CallActivation.Delegated, CallActivation.Unanswered, CallActivation.Handoff)) {
            val prompt = activation.setup(com.kanhaji.vaani.model.GeminiConfig(), numberAsName).systemInstruction
            assertThat(prompt).doesNotContain("415-555-0137")
            assertThat(prompt).contains(activation.reason)
        }
    }

    @Test
    fun appendFragment_preservesLeadingSpacesAndJoinsPunctuationCleanly() {
        var entries = emptyList<TranscriptEntry>()
        val fragments = listOf("Hello", " Rajat", ",", " I", "'m", " Vaani,", " an", " assistant", " answering", ".")

        fragments.forEachIndexed { idx, token ->
            entries = TranscriptReducer.appendFragment(
                current = entries,
                speaker = TranscriptSpeaker.GEMINI,
                fragment = token,
                timestampMs = 1_000L + idx,
                nextId = 1L
            )
        }

        assertThat(entries.single().text).isEqualTo("Hello Rajat, I'm Vaani, an assistant answering.")
    }

    @Test
    fun appendFragment_tokensWithoutLeadingSpaces_addsSpacesBetweenWords() {
        var entries = emptyList<TranscriptEntry>()
        entries = TranscriptReducer.appendFragment(entries, TranscriptSpeaker.CALLER, "Hello", 10L, 1L)
        entries = TranscriptReducer.appendFragment(entries, TranscriptSpeaker.CALLER, "there", 20L, 2L)

        assertThat(entries.single().text).isEqualTo("Hello there")
    }
}
