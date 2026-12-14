package com.kanhaji.vaani.model

import kotlinx.serialization.Serializable

@Serializable
enum class SavedTranscriptSpeaker {
    CALLER,
    GEMINI
}

@Serializable
data class SavedTranscriptLine(
    val id: Long,
    val speaker: SavedTranscriptSpeaker,
    val text: String,
    val timestampMs: Long
)

@Serializable
data class SavedCallTranscript(
    val sessionId: String,
    val callId: String,
    val number: String,
    val contactName: String?,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val endedByGemini: Boolean = false,
    val lines: List<SavedTranscriptLine>,
    val verifiedPartyNumber: String? = null,
    val verifiedHistoryScope: Boolean? = null
)

fun TranscriptEntry.toSavedLine(): SavedTranscriptLine = SavedTranscriptLine(
    id = id,
    speaker = if (speaker == TranscriptSpeaker.GEMINI) {
        SavedTranscriptSpeaker.GEMINI
    } else {
        SavedTranscriptSpeaker.CALLER
    },
    text = text,
    timestampMs = timestampMs
)
