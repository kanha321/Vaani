package com.kanhaji.vaani.ai

import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLiveTools
import com.kanhaji.vaani.domain.GeminiLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class EndCallCoordinator(
    private val callController: CallController,
    private val geminiClient: GeminiLiveClient,
    private val logger: GeminiLogger,
    private val clockMs: () -> Long
) {
    private var txDrainAtMs = 0L
    private var requestedAtMs = 0L
    private var lastAudioAtMs = 0L
    private var turnCompletedAfterTool = false
    private var pendingCallId: String? = null
    private var pendingJob: Job? = null

    @Volatile
    var endedByGemini: Boolean = false
        private set

    fun recordAudioQueued(pcm24kBytes: Int) {
        val now = clockMs()
        txDrainAtMs = maxOf(now, txDrainAtMs) + (pcm24kBytes / BYTES_PER_MS_24K)
        if (pendingCallId != null) lastAudioAtMs = now
    }

    fun recordTurnComplete() {
        if (pendingCallId != null) turnCompletedAfterTool = true
    }

    fun resetDrainEstimate() {
        txDrainAtMs = 0L
    }

    suspend fun handleToolCalls(
        calls: List<GeminiFunctionCall>,
        streamScope: CoroutineScope,
        onFlushTranscripts: () -> Unit,
        onDisconnectingByGemini: () -> Unit
    ) {
        for (call in calls) {
            if (call.name != GeminiLiveTools.TOOL_END_CALL) {
                geminiClient.sendToolResponse(call.id, call.name, "Unsupported tool")
                continue
            }
            onFlushTranscripts()
            logger.d(VaaniConstants.TAG_GEMINI, "Tool end_call id=${call.id} reason=${call.reason ?: "none"}")
            geminiClient.sendToolResponse(call.id, call.name, "Disconnecting call after final audio finishes.")
            if (pendingJob == null) {
                pendingCallId = call.id
                requestedAtMs = clockMs()
                lastAudioAtMs = requestedAtMs
                turnCompletedAfterTool = false
                pendingJob = streamScope.launch {
                    awaitAudioDrain()
                    endedByGemini = true
                    onDisconnectingByGemini()
                    logger.d(VaaniConstants.TAG_GEMINI, "Disconnecting call per Gemini end_call")
                    callController.rejectOrDisconnect()
                    streamScope.cancel(CancellationException("Call ended by Gemini"))
                }
            }
        }
    }

    private suspend fun awaitAudioDrain() {
        while (!shouldDisconnect(clockMs())) delay(POLL_INTERVAL_MS)
    }

    private fun shouldDisconnect(now: Long): Boolean {
        if (now >= requestedAtMs + MAX_END_CALL_WAIT_MS) return true
        val bridgeDrained = now >= txDrainAtMs + BRIDGE_BUFFER_TAIL_MS
        if (!bridgeDrained) return false
        return if (turnCompletedAfterTool) {
            now >= requestedAtMs + MIN_AFTER_TURN_MS
        } else {
            now >= maxOf(requestedAtMs, lastAudioAtMs) + QUIET_AFTER_AUDIO_MS
        }
    }

    fun cancelIfMatching(ids: List<String>) {
        if (pendingCallId != null && pendingCallId in ids) {
            pendingJob?.cancel()
            pendingJob = null
            pendingCallId = null
            turnCompletedAfterTool = false
            logger.d(VaaniConstants.TAG_GEMINI, "Cancelled pending end_call via toolCallCancellation")
        }
    }

    fun dispose() {
        pendingJob?.cancel()
        pendingJob = null
        pendingCallId = null
    }

    private companion object {
        const val BYTES_PER_MS_24K = 48L
        const val POLL_INTERVAL_MS = 100L
        const val BRIDGE_BUFFER_TAIL_MS = 250L
        const val MIN_AFTER_TURN_MS = 800L
        const val QUIET_AFTER_AUDIO_MS = 1_500L
        const val MAX_END_CALL_WAIT_MS = 6_000L
    }
}
