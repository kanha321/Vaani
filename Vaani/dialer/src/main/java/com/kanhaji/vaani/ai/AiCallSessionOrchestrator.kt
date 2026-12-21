package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.*
import com.kanhaji.vaani.model.*
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Coordinates Gemini Live connection, call answer pre-connect, mute state, and transcripts. */
class AiCallSessionOrchestrator internal constructor(
    private val callController: CallController,
    private val settingsRepository: GeminiSettingsRepository,
    private val audioBridge: CallAudioBridge,
    clientFactory: () -> GeminiLiveClient,
    private val localMonitor: LocalMonitor,
    dispatchers: AppDispatchers,
    private val logger: GeminiLogger = GeminiLogger.NoOp,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    transcriptRepository: CallTranscriptRepository = CallTranscriptRepository.NoOp,
    private val recorderCoordinator: CallRecorderCoordinator? = null,
    callReferences: suspend (GeminiConfig) -> com.kanhaji.vaani.domain.library.CallReferences = {
        com.kanhaji.vaani.domain.library.SessionReferences(emptyList())
    },
    contextFactory: LiveCallContextFactory? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val preparations = CellularLivePreparation(scope, clientFactory, logger)
    private val startup = CellularCallStartup(callController, preparations, logger, dispatchers.main)
    private val contexts = CellularCallContextResolver(settingsRepository, callReferences, contextFactory)
    private val transcripts = CellularTranscriptSession(transcriptRepository, contextFactory, logger, clockMs,
        CoroutineScope(SupervisorJob() + dispatchers.io))
    private val _state = MutableStateFlow(AiCallSessionState())
    val state: StateFlow<AiCallSessionState> = _state.asStateFlow()
    val legacyMicrophoneMuted = audioBridge.legacyMicrophoneMuted
    private val sessionGen = AtomicLong(0L)
    @Volatile private var sessionJob: Job? = null
    @Volatile private var armedPickup: String? = null
    internal fun prewarm(call: ActiveCallState, activation: CallActivation, verified: suspend () -> Boolean = { true }) {
        if (_state.value.status !in setOf(AiCallStatus.IDLE, AiCallStatus.ERROR)) return
        preparations.prepare(call.callId) {
            if (!verified()) return@prepare null
            contexts.resolve(call, activation, pickup = activation == CallActivation.Unanswered, preparing = true) { false }?.setup
        }
    }

    internal fun cancelPrewarm(callId: String) = preparations.cancel(callId)
    internal fun cancelAutoPickup(callId: String) {
        if (armedPickup != callId) return
        armedPickup = null
        sessionJob?.cancel()
    }

    internal fun answerWithGemini(
        call: ActiveCallState,
        activation: CallActivation = CallActivation.Delegated,
        autoEligible: (() -> Boolean)? = null
    ) = start(call, activation, pickup = true, autoEligible = autoEligible)

    internal fun startOnActiveCall(
        call: ActiveCallState, activation: CallActivation = CallActivation.Handoff, verified: suspend () -> Boolean = { true }
    ) = start(call, activation, pickup = false, verified = verified)

    private fun start(
        call: ActiveCallState,
        activation: CallActivation,
        pickup: Boolean,
        autoEligible: (() -> Boolean)? = null,
        verified: suspend () -> Boolean = { true }
    ) = launchSession(call, if (pickup) AiCallStatus.PREPARING else AiCallStatus.CONNECTING) { gen, warm ->
        armedPickup = call.callId.takeIf { autoEligible != null }
        startup.run(call, pickup, autoEligible, warm, { sessionGen.get() == gen }, { armedPickup = null }, { latest ->
            if (!verified()) return@run null
            contexts.resolve(latest, activation, pickup, preparing = latest.phase != ActiveCallPhase.RINGING) {
                sessionGen.get() == gen && callController.callState.value?.let {
                    it.callId == call.callId && it.phase == ActiveCallPhase.ACTIVE
                } == true
            }
        }, { setError(gen, call.callId, it) }) { active, resolved, client ->
            transcripts.begin(active)
            runRelay(gen, active, resolved, client)
        }
    }
    fun toggleLocalMonitor() {
        val next = !_state.value.localMonitorEnabled
        localMonitor.setEnabled(next); _state.update { it.copy(localMonitorEnabled = next) }
    }
    fun clearError() { _state.update { if (it.status == AiCallStatus.ERROR) AiCallSessionState() else it } }
    fun handleLegacyMuteButton(): Boolean = audioBridge.toggleLegacyMicrophoneMute() ||
        (audioBridge.supportsLegacyMicrophoneMute && settingsRepository.config.value.legacyMicrophoneMute &&
            _state.value.status != AiCallStatus.IDLE && _state.value.status != AiCallStatus.ERROR)
    fun stopSession() {
        armedPickup = null
        sessionGen.incrementAndGet()
        preparations.cancel()
        transcripts.finish(_state.value.transcripts)
        localMonitor.stop()
        _state.value = AiCallSessionState()
        sessionJob?.cancel(); sessionJob = null
    }
    private fun launchSession(call: ActiveCallState, initialStatus: AiCallStatus, block: suspend (Long, CellularConnection?) -> Unit) {
        if (settingsRepository.readApiKey().isNullOrBlank()) {
            preparations.cancel(call.callId)
            sessionGen.incrementAndGet()
            _state.value = AiCallSessionState(AiCallStatus.ERROR, call.callId, errorMessage = "Add a Gemini API key in Settings first.")
            return
        }
        val gen = sessionGen.incrementAndGet(); val prevJob = sessionJob; val config = settingsRepository.config.value
        val model = config.modelId.takeIf { it in GeminiConfig.PRESET_MODELS } ?: "other"
        val voice = config.voiceName.takeIf { it in GeminiConfig.PRESET_VOICES } ?: "other"
        logger.d("VaaniTiming", "profile=1 model=$model voice=$voice silenceMs=${com.kanhaji.vaani.dialer.BuildConfig.CALL_SILENCE_MS}")
        transcripts.finish(_state.value.transcripts)
        _state.value = AiCallSessionState(initialStatus, call.callId, config.monitorLocally)
        sessionJob = scope.launch {
            try {
                prevJob?.cancelAndJoin()
                block(gen, preparations.take(call.callId))
            } finally {
                withContext(NonCancellable) {
                    if (sessionGen.get() == gen) {
                        armedPickup = null
                        transcripts.finish(_state.value.transcripts)
                        if (_state.value.status != AiCallStatus.ERROR) _state.value = AiCallSessionState()
                    }
                }
            }
        }
    }

    private suspend fun runRelay(gen: Long, call: ActiveCallState, context: ResolvedCellularCall, client: GeminiLiveClient) =
        AiCallStreamRelay(callController, audioBridge, client, localMonitor, logger, clockMs, recorderCoordinator).runBridgeLoop(
            activation = context.activation, references = context.references, context = context.context, call = call,
            config = context.config, monitorLocally = _state.value.localMonitorEnabled,
            isCurrentSession = { sessionGen.get() == gen },
            onStatus = { status -> if (sessionGen.get() == gen) _state.update { it.copy(status = status) } },
            onTranscript = ::appendTranscript,
            onFlushTranscripts = { transcripts.flush(_state.value.transcripts) },
            onEndedByGemini = transcripts::markEndedByGemini,
            onError = { msg -> setError(gen, call.callId, msg) }
        )

    private fun appendTranscript(speaker: TranscriptSpeaker, text: String) {
        _state.update { it.copy(transcripts = transcripts.append(it.transcripts, speaker, text)) }
    }
    private fun setError(gen: Long, callId: String, message: String) {
        logger.w(VaaniConstants.TAG_GEMINI, "AI session error (callId=$callId): $message")
        if (sessionGen.get() == gen) _state.update { it.copy(status = AiCallStatus.ERROR, activeCallId = callId, errorMessage = message) }
    }
}
