package com.kanhaji.vaani.ai

import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.AudioResampler
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.GeminiConfig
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
        config: GeminiConfig,
        monitorLocally: Boolean,
        activation: CallActivation,
        references: com.kanhaji.vaani.domain.library.CallReferences,
        context: LiveCallContext,
        isCurrentSession: () -> Boolean,
        onStatus: (AiCallStatus) -> Unit,
        onTranscript: (TranscriptSpeaker, String) -> Unit,
        onFlushTranscripts: () -> Unit,
        onEndedByGemini: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        if (!context.maySend()) return
        if (!audioBridge.supportsPhysicalMicAutoMute && callController.callState.value?.isMuted == true) {
            onError("Unmute this call before starting Vaani. Call mute also silences Vaani on Realme XT.")
            return
        }
        recorderCoordinator?.prepareForAiHandoff()
        val mode = if (config.legacyMicrophoneMute && audioBridge.supportsLegacyMicrophoneMute) {
            BridgeMode.DUPLEX_LEGACY_MUTE
        } else {
            BridgeMode.DUPLEX
        }
        val bridgeResult = audioBridge.start(mode)
        if (bridgeResult is DialerResult.Failure) {
            onError(bridgeResult.error.toUserMessage())
            val stillActive = callController.callState.value?.phase == ActiveCallPhase.ACTIVE
            recorderCoordinator?.onAiReleasedBridge(stillActive)
            return
        }
        logger.cellularTiming("bridgeReady")
        logger.d("VaaniTiming", "activation=${activation.javaClass.simpleName}")
        var mutedByAi = false
        val events = CallRelayEvents(audioBridge, localMonitor, recorderCoordinator)
        val endCall = EndCallCoordinator(geminiClient, logger, clockMs) {
            isCurrentSession() && callController.callState.value?.callId == call.callId
        }
        try {
            localMonitor.setEnabled(monitorLocally)
            if (config.autoMuteMic && audioBridge.supportsPhysicalMicAutoMute && !call.isMuted) {
                callController.setMuted(true)
                mutedByAi = true
            }
            onStatus(AiCallStatus.LISTENING)
            coroutineScope {
                val streamScope = this
                val conversation = CallConversation({
                    events.resetAudio()
                    endCall.dispose()
                    endCall.resetDrainEstimate()
                    audioBridge.flushTx()
                    localMonitor.flush()
                    recorderCoordinator?.onAiInterrupted()
                }, geminiClient, logger)
                launch {
                    while (true) {
                        kotlinx.coroutines.delay(500)
                        conversation.checkIn(isCurrentSession)
                    }
                }
                launch {
                    callController.callState.first { it == null || it.phase == ActiveCallPhase.DISCONNECTED || it.callId != call.callId || it.phase != ActiveCallPhase.ACTIVE }
                    streamScope.cancel()
                }
                launch { audioBridge.errors.collect { msg -> onError(msg); streamScope.cancel(CancellationException(msg)) } }
                launch { context.participantInvalidated.collect { streamScope.cancel() } }
                launch {
                    audioBridge.rxPcm16k.collect { pcm ->
                        if (!context.maySend()) { streamScope.cancel(); return@collect }
                        conversation.observe(pcm)
                        recorderCoordinator?.onAiCallerPcm16k(pcm)
                        geminiClient.sendAudio16k(pcm)
                    }
                }
                launch {
                    geminiClient.events.collect { event ->
                        if (!isCurrentSession()) return@collect
                        conversation.dispatch(event) {
                            if (!isCurrentSession()) return@dispatch
                            if (!context.maySend()) {
                                streamScope.cancel(CancellationException("Call participant changed"))
                                return@dispatch
                            }
                            val remaining = conversation.handleCallContext(it, context) ?: return@dispatch
                            events.handle(conversation.handleReferenceCalls(remaining, references) ?: return@dispatch, endCall, streamScope, onStatus, onTranscript, onFlushTranscripts, onEndedByGemini, onError) {
                                callController.rejectOrDisconnect()
                                streamScope.cancel(CancellationException("Call ended by Vaani"))
                            }
                        }
                    }
                }
                launch {
                    conversation.open(activation) {
                        context.maySend() && callController.callState.value?.let { it.callId == call.callId && it.phase == ActiveCallPhase.ACTIVE } == true
                    }
                }
            }
        } finally {
            withContext(NonCancellable) {
                if (endCall.endedByGemini) onEndedByGemini()
                endCall.dispose()
                onFlushTranscripts()
                if (mutedByAi) callController.setMuted(false)
                audioBridge.flushTx(); localMonitor.stop(); audioBridge.stop()
                val stillActive = callController.callState.value?.phase == ActiveCallPhase.ACTIVE
                recorderCoordinator?.onAiReleasedBridge(stillActive)
                logger.d(VaaniConstants.TAG_GEMINI, "Relay stopped cleanly")
            }
        }
    }

}
