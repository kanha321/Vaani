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
class AiCallSessionOrchestrator internal constructor(
    private val callController: CallController,
    private val settingsRepository: GeminiSettingsRepository,
    audioBridge: CallAudioBridge,
    private val geminiClient: GeminiLiveClient,
    private val localMonitor: LocalMonitor,
    dispatchers: AppDispatchers,
    private val logger: GeminiLogger = GeminiLogger.NoOp,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val transcriptRepository: CallTranscriptRepository = CallTranscriptRepository.NoOp,
    recorderCoordinator: CallRecorderCoordinator? = null,
    private val callReferences: suspend (GeminiConfig) -> com.kanhaji.vaani.domain.library.CallReferences = {
        com.kanhaji.vaani.domain.library.SessionReferences(emptyList())
    },
    private val contextFactory: LiveCallContextFactory? = null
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
    @Volatile private var transcriptNumber: String? = null
    @Volatile private var startedAtMs: Long = 0L
    @Volatile private var endedByGemini: Boolean = false
    private val sessionPersisted = AtomicBoolean(true)

    internal fun answerWithGemini(call: ActiveCallState, activation: CallActivation = CallActivation.Delegated) = launchSession(call, AiCallStatus.PREPARING) { gen, key, cfg ->
        val actual = contextFactory?.answerActivation(call, activation) ?: activation
        val references = callReferences(cfg)
        val context = context(call, actual, cfg, gen)
        if (sessionGen.get() != gen || !callController.answerForVaani(call.callId)) return@launchSession
        val connectJob = CoroutineScope(currentCoroutineContext()).async { geminiClient.connect(key, context.setup(references)) }
        val live = withTimeoutOrNull(10_000L) {
            callController.callState.first { it == null || it.phase == ActiveCallPhase.ACTIVE || it.phase == ActiveCallPhase.DISCONNECTED }
        }
        if (live?.callId != call.callId || live.phase != ActiveCallPhase.ACTIVE) { connectJob.cancel(); return@launchSession }
        currentCall = live
        when (val result = connectJob.await()) {
            is DialerResult.Failure -> setError(gen, call.callId, result.error.toUserMessage())
            is DialerResult.Success -> runRelay(gen, live, cfg, actual, references, context)
        }
    }
    internal fun startOnActiveCall(call: ActiveCallState, activation: CallActivation = CallActivation.Handoff) = launchSession(call, AiCallStatus.CONNECTING) { gen, key, cfg ->
        val references = callReferences(cfg)
        val context = context(call, activation, cfg, gen)
        when (val result = geminiClient.connect(key, context.setup(references))) {
            is DialerResult.Failure -> setError(gen, call.callId, result.error.toUserMessage())
            is DialerResult.Success -> if (callController.callState.value?.let { it.callId == call.callId && it.phase == ActiveCallPhase.ACTIVE } == true) {
                runRelay(gen, call, cfg, activation, references, context)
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
        val model = config.modelId.takeIf { it in GeminiConfig.PRESET_MODELS } ?: "other"
        val voice = config.voiceName.takeIf { it in GeminiConfig.PRESET_VOICES } ?: "other"
        logger.d("VaaniTiming", "profile=1 model=$model voice=$voice silenceMs=${com.kanhaji.vaani.dialer.BuildConfig.CALL_SILENCE_MS}")
        transcriptLogger.reset()
        currentCall = call; transcriptNumber = contextFactory?.verifiedNumber(call.callId)
        startedAtMs = clockMs(); endedByGemini = false; sessionPersisted.set(false)
        _state.value = AiCallSessionState(initialStatus, call.callId, config.monitorLocally)
        sessionJob = scope.launch {
            prevJob?.cancelAndJoin()
            try { block(gen, apiKey, config) } finally {
                withContext(NonCancellable) {
                    if (sessionGen.get() == gen) finalizeTranscriptSession()
                    geminiClient.disconnect()
                    if (sessionGen.get() == gen && _state.value.status != AiCallStatus.ERROR) _state.value = AiCallSessionState()
                }
            }
        }
    }

    private fun context(call: ActiveCallState, activation: CallActivation, config: GeminiConfig, gen: Long): LiveCallContext =
        contextFactory?.create(call, activation, config) {
            sessionGen.get() == gen && callController.callState.value?.let {
                it.callId == call.callId && it.phase == ActiveCallPhase.ACTIVE
            } == true
        } ?: LiveCallContext(call, activation, config, false)

    private suspend fun runRelay(gen: Long, call: ActiveCallState, cfg: GeminiConfig, activation: CallActivation, references: com.kanhaji.vaani.domain.library.CallReferences, context: LiveCallContext) =
        relay.runBridgeLoop(
            activation = activation, references = references, context = context, call = call, autoMuteMic = cfg.autoMuteMic, monitorLocally = _state.value.localMonitorEnabled,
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
        val number = currentCall?.callId?.let { contextFactory?.historyNumber(it) }?.takeIf { it == transcriptNumber }
        val saved = transcriptLogger.buildSavedSession(currentCall, startedAtMs, clockMs(), endedByGemini,
            entries, number, verifiedHistoryScope = contextFactory != null) ?: return
        persistScope.launch { transcriptRepository.saveSession(saved) }
    }

    private fun setError(gen: Long, callId: String, message: String) {
        logger.w(VaaniConstants.TAG_GEMINI, "AI session error (callId=$callId): $message")
        if (sessionGen.get() == gen) _state.update { it.copy(status = AiCallStatus.ERROR, activeCallId = callId, errorMessage = message) }
    }
}
