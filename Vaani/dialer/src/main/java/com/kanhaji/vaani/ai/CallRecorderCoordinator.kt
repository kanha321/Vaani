package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.*
import com.kanhaji.vaani.model.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Coordinates manual and auto call recording across direct PAL capture and Gemini AI handoff. */
class CallRecorderCoordinator(
    private val audioBridge: CallAudioBridge,
    private val repository: CallRecordingRepository,
    private val settingsRepository: GeminiSettingsRepository,
    private val dispatchers: AppDispatchers,
    private val logger: GeminiLogger = GeminiLogger.NoOp,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val writerFactory: () -> CallAudioFileWriter = { M4aCallAudioWriter() }
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val mutex = Mutex()
    private val mixer = RecordingPcmMixer()
    private val _state = MutableStateFlow(CallRecordingUiState())
    val state: StateFlow<CallRecordingUiState> = _state.asStateFlow()

    private val autoTriggeredIds = HashSet<String>()
    private val wantRecording = AtomicBoolean(false)
    @Volatile private var currentCall: ActiveCallState? = null
    @Volatile private var aiOwnsBridge = false
    @Volatile private var activeSession: ActiveCallRecordingSession? = null
    private var captureJob: Job? = null
    private var tickerJob: Job? = null

    fun onCallStateChanged(call: ActiveCallState?) {
        if (call == null || call.phase == ActiveCallPhase.DISCONNECTED) {
            currentCall = null
            autoTriggeredIds.clear()
            if (wantRecording.get()) scope.launch { stopInternal() }
            return
        }
        currentCall = call
        activeSession?.let { if (it.call.callId == call.callId) it.call = call }
        val shouldAutoRecord = call.phase == ActiveCallPhase.ACTIVE &&
            settingsRepository.config.value.autoRecordCalls &&
            autoTriggeredIds.add(call.callId) &&
            !wantRecording.get()
        if (shouldAutoRecord) scope.launch { startInternal(call) }
    }

    fun toggleRecording(call: ActiveCallState?) {
        if (wantRecording.get()) { scope.launch { stopInternal() }; return }
        val target = call ?: currentCall ?: return
        if (target.phase != ActiveCallPhase.ACTIVE && target.phase != ActiveCallPhase.HOLDING) return
        autoTriggeredIds.add(target.callId)
        scope.launch { startInternal(target) }
    }

    fun clearError() = _state.update { if (it.status == CallRecordingStatus.ERROR) CallRecordingUiState() else it }

    suspend fun prepareForAiHandoff() = mutex.withLock {
        aiOwnsBridge = true
        if (wantRecording.get()) { activeSession?.includesGemini = true; stopStandaloneCaptureLocked() }
    }

    fun onAiCallerPcm16k(pcm16k: ByteArray) {
        val session = activeSession?.takeIf { wantRecording.get() } ?: return
        session.includesGemini = true
        runCatching { session.writePcm16k(mixer.mixCallerWithGemini16k(pcm16k)) }
    }

    fun onAiGeminiPcm24k(pcm24k: ByteArray) {
        val session = activeSession?.takeIf { wantRecording.get() } ?: return
        session.includesGemini = true
        mixer.pushGemini24k(pcm24k)
    }

    fun onAiInterrupted() = mixer.clearGemini()

    suspend fun onAiReleasedBridge(callStillActive: Boolean) = mutex.withLock {
        aiOwnsBridge = false
        mixer.clearGemini()
        val call = currentCall
        if (wantRecording.get() && callStillActive && call?.phase == ActiveCallPhase.ACTIVE) launchStandaloneCaptureLocked()
    }

    private suspend fun startInternal(call: ActiveCallState) = mutex.withLock {
        if (wantRecording.get()) return
        val session = ActiveCallRecordingSession.open(call, repository, writerFactory, clockMs(), aiOwnsBridge)
            .getOrElse { err ->
                val msg = err.message ?: "Unable to start audio encoder"
                logger.w(VaaniConstants.TAG_TELECOM, "Call recording encoder failed: $msg")
                _state.value = CallRecordingUiState(CallRecordingStatus.ERROR, call.callId, errorMessage = msg)
                return
            }
        wantRecording.set(true)
        activeSession = session
        currentCall = call
        mixer.clearGemini()
        _state.value = CallRecordingUiState(CallRecordingStatus.RECORDING, call.callId, 0L)
        startTickerLocked(call.callId, session.startedAtMs)
        if (!aiOwnsBridge) launchStandaloneCaptureLocked()
        logger.d(VaaniConstants.TAG_TELECOM, "Call recording started id=${session.id} aiActive=$aiOwnsBridge")
    }

    private suspend fun stopInternal() = mutex.withLock {
        val session = activeSession ?: run { wantRecording.set(false); _state.value = CallRecordingUiState(); return }
        wantRecording.set(false)
        tickerJob?.cancel(); tickerJob = null
        if (!aiOwnsBridge) stopStandaloneCaptureLocked()
        activeSession = null
        mixer.clearGemini()
        _state.value = CallRecordingUiState()
        session.finishAndSave(repository, clockMs(), logger)
    }

    private fun startTickerLocked(callId: String, startedAtMs: Long) {
        tickerJob?.cancel()
        tickerJob = scope.launchRecordingTicker({ wantRecording.get() }) {
            _state.update {
                if (it.status != CallRecordingStatus.RECORDING) it
                else it.copy(activeCallId = callId, elapsedSeconds = maxOf(0L, (clockMs() - startedAtMs) / 1_000L))
            }
        }
    }

    private fun launchStandaloneCaptureLocked() {
        captureJob?.cancel()
        captureJob = scope.launchRecordBridgeCapture(audioBridge, logger, { activeSession?.writePcm16k(it) }, ::onStandaloneFailure)
    }

    private suspend fun stopStandaloneCaptureLocked() {
        captureJob?.cancelAndJoin()
        captureJob = null
        runCatching { audioBridge.stop() }
    }

    private fun onStandaloneFailure(message: String) {
        if (!wantRecording.get() || aiOwnsBridge) return
        val failedCallId = activeSession?.call?.callId ?: currentCall?.callId
        scope.launch {
            stopInternal()
            _state.value = CallRecordingUiState(CallRecordingStatus.ERROR, failedCallId, errorMessage = message)
        }
    }
}
