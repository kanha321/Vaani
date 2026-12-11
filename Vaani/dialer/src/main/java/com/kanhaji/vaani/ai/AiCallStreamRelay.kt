package com.kanhaji.vaani.ai

import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.AudioResampler
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.domain.TranscriptReducer
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.TranscriptSpeaker
import com.kanhaji.vaani.model.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

internal class AiCallStreamRelay(
    private val callController: CallController,
    private val audioBridge: CallAudioBridge,
    private val geminiClient: GeminiLiveClient,
    private val localMonitor: LocalMonitor,
    private val logger: GeminiLogger = GeminiLogger.NoOp,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val recorderCoordinator: CallRecorderCoordinator? = null
) {
    suspend fun runBridgeLoop(
        call: ActiveCallState,
        autoMuteMic: Boolean,
        monitorLocally: Boolean,
        sendGreeting: Boolean,
        autoAnswered: Boolean = false,
        scheduled: Boolean = false,
        isCurrentSession: () -> Boolean,
        onStatus: (AiCallStatus) -> Unit,
        onTranscript: (TranscriptSpeaker, String) -> Unit,
        onFlushTranscripts: () -> Unit,
        onEndedByGemini: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        recorderCoordinator?.prepareForAiHandoff()
        val bridgeResult = audioBridge.start()
        if (bridgeResult is DialerResult.Failure) {
            onError(bridgeResult.error.toUserMessage())
            val stillActive = callController.callState.value?.phase == ActiveCallPhase.ACTIVE
            recorderCoordinator?.onAiReleasedBridge(stillActive)
            return
        }
        logger.d(VaaniConstants.TAG_GEMINI, "Relay started (autoMuteMic=$autoMuteMic, monitor=$monitorLocally, greeting=$sendGreeting)")
        var mutedByAi = false
        var loggedFirstRx = false
        var loggedFirstTx = false
        val endCall = EndCallCoordinator(callController, geminiClient, logger, clockMs)
        try {
            localMonitor.setEnabled(monitorLocally)
            if (autoMuteMic) { callController.setMuted(true); mutedByAi = true }
            onStatus(AiCallStatus.LISTENING)
            coroutineScope {
                val streamScope = this
                launch {
                    callController.callState.first { it == null || it.phase == ActiveCallPhase.DISCONNECTED || (scheduled && (it.callId != call.callId || it.phase != ActiveCallPhase.ACTIVE)) }
                    streamScope.cancel()
                }
                launch { audioBridge.errors.collect { msg -> onError(msg); streamScope.cancel(CancellationException(msg)) } }
                launch {
                    audioBridge.rxPcm16k.collect { pcm ->
                        if (!loggedFirstRx) { loggedFirstRx = true; logger.d(VaaniConstants.TAG_GEMINI, "First RX 16k chunk -> Gemini (${pcm.size}B)") }
                        recorderCoordinator?.onAiCallerPcm16k(pcm)
                        geminiClient.sendAudio16k(pcm)
                    }
                }
                launch {
                    geminiClient.events.collect { event ->
                        if (!isCurrentSession()) return@collect
                        if (event is GeminiServerEvent.AudioChunk24k && !loggedFirstTx) {
                            loggedFirstTx = true; logger.d(VaaniConstants.TAG_GEMINI, "First Gemini 24k chunk -> uplink (${event.pcm24k.size}B)")
                        }
                        handleEvent(
                            event, endCall, streamScope, onStatus, onTranscript, onFlushTranscripts, onEndedByGemini, onError
                        )
                    }
                }
                if (sendGreeting) launch { yield()
                    if (scheduled) geminiClient.sendScheduledOpening("The scheduled call has connected. Begin using the saved task.")
                    else geminiClient.sendClientGreeting(TranscriptReducer.buildOpeningGreetingPrompt(call, autoAnswered)) }
            }
        } finally {
            withContext(NonCancellable) {
                if (endCall.endedByGemini) onEndedByGemini()
                endCall.dispose()
                onFlushTranscripts()
                if (mutedByAi) callController.setMuted(false)
                localMonitor.stop(); audioBridge.stop()
                val stillActive = callController.callState.value?.phase == ActiveCallPhase.ACTIVE
                recorderCoordinator?.onAiReleasedBridge(stillActive)
                logger.d(VaaniConstants.TAG_GEMINI, "Relay stopped cleanly")
            }
        }
    }

    private suspend fun handleEvent(
        event: GeminiServerEvent,
        endCall: EndCallCoordinator,
        streamScope: CoroutineScope,
        onStatus: (AiCallStatus) -> Unit,
        onTranscript: (TranscriptSpeaker, String) -> Unit,
        onFlushTranscripts: () -> Unit,
        onEndedByGemini: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        when (event) {
            is GeminiServerEvent.AudioChunk24k -> {
                onStatus(AiCallStatus.SPEAKING)
                endCall.recordAudioQueued(event.pcm24k.size)
                recorderCoordinator?.onAiGeminiPcm24k(event.pcm24k)
                audioBridge.enqueueTx48k(AudioResampler.upsample24kTo48kMono(event.pcm24k))
                localMonitor.write24k(event.pcm24k)
            }
            is GeminiServerEvent.Interrupted -> {
                endCall.resetDrainEstimate(); audioBridge.flushTx(); localMonitor.flush()
                recorderCoordinator?.onAiInterrupted()
                onFlushTranscripts(); onStatus(AiCallStatus.LISTENING)
            }
            is GeminiServerEvent.TurnComplete -> {
                endCall.recordTurnComplete(); onFlushTranscripts(); onStatus(AiCallStatus.LISTENING)
            }
            is GeminiServerEvent.CallerTranscript -> onTranscript(TranscriptSpeaker.CALLER, event.text)
            is GeminiServerEvent.ModelTranscript -> onTranscript(TranscriptSpeaker.GEMINI, event.text)
            is GeminiServerEvent.ToolCall ->
                endCall.handleToolCalls(event.calls, streamScope, onFlushTranscripts, onEndedByGemini)
            is GeminiServerEvent.ToolCallCancellation -> endCall.cancelIfMatching(event.ids)
            is GeminiServerEvent.ServerError -> { onError(event.message); streamScope.cancel(CancellationException(event.message)) }
            is GeminiServerEvent.Disconnected -> {
                val msg = event.reason ?: "Gemini Live disconnected"
                onError(msg); streamScope.cancel(CancellationException(msg))
            }
            else -> Unit
        }
    }
}
