package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.*
import com.kanhaji.vaani.model.*
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Coordinates Gemini Live connection, call answer pre-connect, mute state, and transcripts. */
class AiCallSessionOrchestrator(
    private val callController: CallController,
    private val settingsRepository: GeminiSettingsRepository,
    audioBridge: CallAudioBridge,
    private val geminiClient: GeminiLiveClient,
    private val localMonitor: LocalMonitor,
    dispatchers: AppDispatchers,
    private val logger: GeminiLogger = GeminiLogger.NoOp,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val transcriptRepository: CallTranscriptRepository = CallTranscriptRepository.NoOp,
    recorderCoordinator: CallRecorderCoordinator? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val persistScope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val relay = AiCallStreamRelay(callController, audioBridge, geminiClient, localMonitor, logger, clockMs, recorderCoordinator)
    private val transcriptLogger = TranscriptTurnLogger(logger)
    private val _state = MutableStateFlow(AiCallSessionState())
    val state: StateFlow<AiCallSessionState> = _state.asStateFlow()

    private val sessionGen = AtomicLong(0L)
    private val nextTranscriptId = AtomicLong(1L)
    @Volatile private var sessionJob: Job? = null
    @Volatile private var currentCall: ActiveCallState? = null
    @Volatile private var startedAtMs: Long = 0L
    @Volatile private var endedByGemini: Boolean = false
    private val sessionPersisted = AtomicBoolean(true)

    fun answerWithGemini(call: ActiveCallState, autoAnswered: Boolean = false) = launchSession(call, AiCallStatus.PREPARING) { gen, key, cfg ->
        val connectJob = scope.async { geminiClient.connect(key, TranscriptReducer.buildSetupConfig(cfg, call)) }
        callController.answer()
        val live = withTimeoutOrNull(10_000L) {
            callController.callState.first { it == null || it.phase == ActiveCallPhase.ACTIVE || it.phase == ActiveCallPhase.DISCONNECTED }
        }
        if (live == null || live.phase != ActiveCallPhase.ACTIVE) { connectJob.cancel(); return@launchSession }
        currentCall = live
        when (val result = connectJob.await()) {
            is DialerResult.Failure -> setError(gen, call.callId, result.error.toUserMessage())
            is DialerResult.Success -> runRelay(gen, live, cfg, sendGreeting = true, autoAnswered = autoAnswered)
        }
    }

    fun startOnActiveCall(call: ActiveCallState, draft: com.kanhaji.vaani.model.scheduling.ScheduleDraft? = null) = launchSession(call, AiCallStatus.CONNECTING) { gen, key, cfg ->
        val setup = TranscriptReducer.buildSetupConfig(cfg, call)
        val instructions = draft?.let { com.kanhaji.vaani.domain.scheduling.OutboundPrompt.build(it) }
        val outboundSetup = if (instructions == null) setup else setup.copy(
            modelId = setup.modelId.takeUnless { it.contains("translate") } ?: GeminiConfig.DEFAULT_MODEL,
            systemInstruction = instructions
        )
        when (val result = geminiClient.connect(key, outboundSetup)) {
            is DialerResult.Failure -> setError(gen, call.callId, result.error.toUserMessage())
            is DialerResult.Success -> if (draft == null || callController.callState.value?.let { it.callId == call.callId && it.phase == ActiveCallPhase.ACTIVE } == true) {
                runRelay(gen, call, cfg, sendGreeting = draft != null, scheduled = draft != null)
            } else Unit
        }
    }

    fun toggleLocalMonitor() {
        val next = !_state.value.localMonitorEnabled
        localMonitor.setEnabled(next); _state.update { it.copy(localMonitorEnabled = next) }
    }

    fun clearError() { _state.update { if (it.status == AiCallStatus.ERROR) AiCallSessionState() else it } }

    fun stopSession() {
        sessionGen.incrementAndGet()
        finalizeTranscriptSession()
        transcriptLogger.reset()
        localMonitor.stop()
        _state.value = AiCallSessionState()
        sessionJob?.cancel(); sessionJob = null
    }

    private fun launchSession(call: ActiveCallState, initialStatus: AiCallStatus, block: suspend (Long, String, GeminiConfig) -> Unit) {
        val apiKey = settingsRepository.readApiKey()?.trim().orEmpty()
        if (apiKey.isBlank()) {
            sessionGen.incrementAndGet()
            _state.value = AiCallSessionState(AiCallStatus.ERROR, call.callId, errorMessage = "Add a Gemini API key in Settings first.")
            return
        }
        val gen = sessionGen.incrementAndGet(); val prevJob = sessionJob; val config = settingsRepository.config.value
        transcriptLogger.reset()
        currentCall = call; startedAtMs = clockMs(); endedByGemini = false; sessionPersisted.set(false)
        _state.value = AiCallSessionState(initialStatus, call.callId, config.monitorLocally)
        sessionJob = scope.launch {
            prevJob?.cancelAndJoin()
            try { block(gen, apiKey, config) } finally {
                withContext(NonCancellable) {
                    finalizeTranscriptSession()
                    geminiClient.disconnect()
                    if (sessionGen.get() == gen && _state.value.status != AiCallStatus.ERROR) _state.value = AiCallSessionState()
                }
            }
        }
    }

    private suspend fun runRelay(gen: Long, call: ActiveCallState, cfg: GeminiConfig, sendGreeting: Boolean, autoAnswered: Boolean = false, scheduled: Boolean = false) =
        relay.runBridgeLoop(
            scheduled = scheduled, call = call, autoMuteMic = cfg.autoMuteMic, monitorLocally = _state.value.localMonitorEnabled, sendGreeting = sendGreeting, autoAnswered = autoAnswered,
            isCurrentSession = { sessionGen.get() == gen },
            onStatus = { status -> if (sessionGen.get() == gen) _state.update { it.copy(status = status) } },
            onTranscript = ::appendTranscript,
            onFlushTranscripts = { transcriptLogger.flushAll(_state.value.transcripts) },
            onEndedByGemini = { endedByGemini = true },
            onError = { msg -> setError(gen, call.callId, msg) }
        )

    private fun appendTranscript(speaker: TranscriptSpeaker, text: String) {
        _state.update {
            val updated = TranscriptReducer.appendFragment(it.transcripts, speaker, text, clockMs(), nextTranscriptId.getAndIncrement())
            transcriptLogger.flushCompletedPrevious(updated); it.copy(transcripts = updated)
        }
    }

    private fun finalizeTranscriptSession() {
        val entries = _state.value.transcripts
        transcriptLogger.flushAll(entries)
        if (!sessionPersisted.compareAndSet(false, true)) return
        val saved = transcriptLogger.buildSavedSession(currentCall, startedAtMs, clockMs(), endedByGemini, entries) ?: return
        persistScope.launch { transcriptRepository.saveSession(saved) }
    }

    private fun setError(gen: Long, callId: String, message: String) {
        logger.w(VaaniConstants.TAG_GEMINI, "AI session error (callId=$callId): $message")
        if (sessionGen.get() == gen) _state.update { it.copy(status = AiCallStatus.ERROR, activeCallId = callId, errorMessage = message) }
    }
}
