package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.TranscriptReducer
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.TranscriptEntry
import com.kanhaji.vaani.model.TranscriptSpeaker
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class CellularTranscriptSession(
    private val repository: CallTranscriptRepository,
    private val factory: LiveCallContextFactory?,
    logger: GeminiLogger,
    private val clock: () -> Long,
    private val persistScope: CoroutineScope
) {
    private class Recording(val call: ActiveCallState, val number: String?, val startedAt: Long) {
        var endedByGemini = false
    }
    private val logger = TranscriptTurnLogger(logger)
    private val nextId = AtomicLong(1)
    private var recording: Recording? = null

    @Synchronized
    fun begin(call: ActiveCallState) {
        logger.reset()
        recording = Recording(call, factory?.verifiedNumber(call.callId), clock())
    }

    fun append(entries: List<TranscriptEntry>, speaker: TranscriptSpeaker, text: String): List<TranscriptEntry> =
        TranscriptReducer.appendFragment(entries, speaker, text, clock(), nextId.getAndIncrement())
            .also(logger::flushCompletedPrevious)

    fun flush(entries: List<TranscriptEntry>) = logger.flushAll(entries)

    @Synchronized
    fun markEndedByGemini() { recording?.endedByGemini = true }

    @Synchronized
    fun finish(entries: List<TranscriptEntry>) {
        val session = recording ?: return
        recording = null
        flush(entries)
        val number = factory?.historyNumber(session.call.callId)?.takeIf { it == session.number }
        val artifact = logger.buildSavedSession(
            session.call, session.startedAt, clock(), session.endedByGemini, entries, number,
            verifiedHistoryScope = factory != null
        ) ?: return
        persistScope.launch { repository.saveSession(artifact) }
    }
}
