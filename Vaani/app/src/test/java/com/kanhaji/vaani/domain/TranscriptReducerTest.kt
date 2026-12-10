package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.TranscriptEntry
import com.kanhaji.vaani.model.TranscriptSpeaker
import org.junit.Test

class TranscriptReducerTest {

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
