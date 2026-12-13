package com.kanhaji.vaani.ai.scheduling

import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.TranscriptReducer
import com.kanhaji.vaani.model.*
import java.util.UUID

/** Captures received transcription, including model text preceding an interruption. */
internal class PracticeTranscript(private val clock: () -> Long = System::currentTimeMillis) {
    private val startedAt = clock()
    private val id = "practice_${UUID.randomUUID()}"
    private var lines = emptyList<TranscriptEntry>()
    private var nextId = 0L

    fun observe(event: GeminiServerEvent) {
        val speaker: TranscriptSpeaker
        val text: String
        when (event) {
            is GeminiServerEvent.CallerTranscript -> { speaker = TranscriptSpeaker.CALLER; text = event.text }
            is GeminiServerEvent.ModelTranscript -> { speaker = TranscriptSpeaker.GEMINI; text = event.text }
            else -> return
        }
        lines = TranscriptReducer.appendFragment(lines, speaker, text, clock(), nextId++)
    }

    suspend fun save(repository: CallTranscriptRepository, endedByVaani: Boolean) {
        if (lines.isEmpty()) return
        repository.saveSession(SavedCallTranscript(id, id, "", "Practice call", startedAt,
            clock(), endedByVaani, lines.map { it.toSavedLine() }))
    }
}
