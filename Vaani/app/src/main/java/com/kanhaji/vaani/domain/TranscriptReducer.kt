package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.TranscriptEntry
import com.kanhaji.vaani.model.TranscriptSpeaker

/** Pure helpers for transcript accumulation and call-context Gemini prompts. */
object TranscriptReducer {

    fun appendFragment(
        current: List<TranscriptEntry>,
        speaker: TranscriptSpeaker,
        fragment: String,
        timestampMs: Long,
        nextId: Long
    ): List<TranscriptEntry> {
        if (fragment.isBlank()) return current
        val last = current.lastOrNull()
        return if (last != null && last.speaker == speaker) {
            val merged = mergeText(last.text, fragment)
            current.dropLast(1) + last.copy(text = merged, timestampMs = timestampMs)
        } else {
            (current + TranscriptEntry(id = nextId, speaker = speaker, text = fragment.trim(), timestampMs = timestampMs))
                .takeLast(MAX_ENTRIES)
        }
    }

    fun buildSetupConfig(config: GeminiConfig, call: ActiveCallState): GeminiSetupConfig = GeminiSetupConfig(
        modelId = config.modelId,
        thinkingLevel = config.thinkingLevel,
        voiceName = config.voiceName,
        systemInstruction = buildSystemInstruction(config.systemPrompt, call)
    )

    fun buildSystemInstruction(basePrompt: String, call: ActiveCallState): String {
        val callerLabel = call.contactName?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Unknown caller" }
        val numberNote = if (call.number.isNotBlank() && callerLabel != call.number) " (${call.number})" else ""
        return buildString {
            append(basePrompt.trim())
            append("\nCaller on the line: ")
            append(callerLabel)
            append(numberNote)
            append(". Respond briefly and naturally as in a live phone conversation.")
            append(" You can end the phone call using the end_call tool: call end_call after a brief goodbye whenever the caller or user asks to cut, hang up, or end the call, or finishes with a clear final goodbye.")
        }
    }

    fun buildOpeningGreetingPrompt(call: ActiveCallState, autoAnswered: Boolean = false): String {
        val callerName = call.contactName?.takeIf { it.isNotBlank() }
        val who = callerName ?: "the caller"
        return if (autoAnswered) {
            "The incoming call from $who rang unanswered and you automatically picked up before voicemail. Greet them warmly, mention that the owner isn't available to pick up right now, and ask if you can take a message or help."
        } else if (callerName != null) {
            "The incoming call from $callerName just connected. Greet them politely, mention you are answering on the user's behalf, and ask how you can help."
        } else {
            "The incoming phone call just connected. Greet the caller politely, mention you are answering on the user's behalf, and ask who is calling and how you can help."
        }
    }

    private fun mergeText(existing: String, incoming: String): String {
        val base = existing.trimEnd()
        val trimmed = incoming.trim()
        if (trimmed.isEmpty()) return base
        if (base.isEmpty()) return trimmed
        val hadLeadingSpace = incoming.first().isWhitespace()
        val needsSpace = hadLeadingSpace || trimmed.first() !in PUNCTUATION
        return if (needsSpace) "$base $trimmed" else "$base$trimmed"
    }

    private val PUNCTUATION = setOf('.', ',', '!', '?', ':', ';', '\'')
    private const val MAX_ENTRIES = 80
}
