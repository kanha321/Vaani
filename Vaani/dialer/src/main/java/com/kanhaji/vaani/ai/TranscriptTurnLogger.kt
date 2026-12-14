package com.kanhaji.vaani.ai

import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.TranscriptEntry
import com.kanhaji.vaani.model.toSavedLine
import java.util.UUID

internal class TranscriptTurnLogger(
    private val logger: GeminiLogger
) {
    private var lastLoggedId = -1L
    private var lastLoggedLength = 0

    @Synchronized
    fun flushCompletedPrevious(entries: List<TranscriptEntry>) {
        if (entries.size < 2) return
        entries.dropLast(1).forEach { logDeltaIfNeeded(it) }
    }

    @Synchronized
    fun flushAll(entries: List<TranscriptEntry>) {
        entries.forEach { logDeltaIfNeeded(it) }
    }

    @Synchronized
    fun reset() {
        lastLoggedId = -1L
        lastLoggedLength = 0
    }

    fun buildSavedSession(
        call: ActiveCallState?,
        startedAtMs: Long,
        endedAtMs: Long,
        endedByGemini: Boolean,
        entries: List<TranscriptEntry>,
        verifiedPartyNumber: String? = null,
        verifiedHistoryScope: Boolean? = null
    ): SavedCallTranscript? {
        if (call == null || entries.isEmpty()) return null
        return SavedCallTranscript(
            sessionId = UUID.randomUUID().toString(),
            callId = call.callId,
            number = call.number,
            contactName = call.contactName,
            startedAtMs = startedAtMs,
            endedAtMs = maxOf(startedAtMs, endedAtMs),
            endedByGemini = endedByGemini,
            lines = entries.map { it.toSavedLine() },
            verifiedPartyNumber = verifiedPartyNumber,
            verifiedHistoryScope = verifiedHistoryScope
        )
    }

    private fun logDeltaIfNeeded(entry: TranscriptEntry) {
        val delta = when {
            entry.id > lastLoggedId -> entry.text.trim()
            entry.id == lastLoggedId && entry.text.length > lastLoggedLength ->
                entry.text.substring(lastLoggedLength).trim()
            else -> ""
        }
        if (entry.id >= lastLoggedId) {
            lastLoggedId = entry.id
            lastLoggedLength = entry.text.length
        }
        if (delta.isNotEmpty()) {
            logger.d(VaaniConstants.TAG_GEMINI, "transcript speaker=${entry.speaker.name} characters=${delta.length}")
        }
    }
}
