package com.kanhaji.vaani.ui.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.ai.AiCallSessionOrchestrator
import com.kanhaji.vaani.ai.AudioDiagnosticsController
import com.kanhaji.vaani.ai.AutoAnswerCoordinator
import com.kanhaji.vaani.ai.CallRecorderCoordinator
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.InCallReducer
import com.kanhaji.vaani.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@OptIn(ExperimentalCoroutinesApi::class)
class InCallViewModel(
    private val callController: CallController,
    private val aiOrchestrator: AiCallSessionOrchestrator,
    private val geminiSettings: GeminiSettingsRepository,
    private val audioDiagnostics: AudioDiagnosticsController,
    private val autoAnswerCoordinator: AutoAnswerCoordinator,
    private val recorderCoordinator: CallRecorderCoordinator,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val showKeypadFlow = MutableStateFlow(false)
    private val dtmfDigitsFlow = MutableStateFlow("")
    private val showAudioDialogFlow = MutableStateFlow(false)

    private val nowFlow = callController.callState
        .map { it?.phase == ActiveCallPhase.ACTIVE || it?.phase == ActiveCallPhase.HOLDING }
        .distinctUntilChanged()
        .flatMapLatest { running ->
            if (!running) flowOf(clockMs())
            else flow { while (currentCoroutineContext().isActive) { emit(clockMs()); delay(1_000L) } }
        }

    private val callUiFlow = combine(
        callController.callState, nowFlow, showKeypadFlow, dtmfDigitsFlow, showAudioDialogFlow
    ) { call, now, showKeypad, dtmf, showAudio ->
        val elapsed = if (call?.phase == ActiveCallPhase.ACTIVE || call?.phase == ActiveCallPhase.HOLDING) {
            InCallReducer.elapsedSeconds(call.connectTimeMs, now)
        } else 0L
        InCallUiState(call = call, elapsedSeconds = elapsed, showKeypad = showKeypad, dtmfDigits = dtmf, showAudioRouteDialog = showAudio)
    }

    private val aiGroupFlow = combine(
        aiOrchestrator.state,
        audioDiagnostics.state,
        autoAnswerCoordinator.state,
        recorderCoordinator.state,
        aiOrchestrator.legacyMicrophoneMuted
    ) { aiSession, diag, autoAns, rec, legacyMuted ->
        listOf(aiSession, diag, autoAns, rec, legacyMuted)
    }

    val uiState: StateFlow<InCallUiState> = combine(
        callUiFlow,
        aiGroupFlow,
        geminiSettings.config.map { it.hasApiKey }.distinctUntilChanged()
    ) { base, g, hasKey ->
        val aiSession = g[0] as AiCallSessionState
        val diag = g[1] as AudioDiagnosticsState
        val autoAns = g[2] as com.kanhaji.vaani.ai.AutoAnswerUiState
        val rec = g[3] as CallRecordingUiState
        val call = base.call
        val legacyMuted = (g[4] as Boolean?).takeIf { aiSession.activeCallId == call?.callId }
        val secLeft = if (autoAns.targetCallId != null && autoAns.targetCallId == base.call?.callId) autoAns.secondsRemaining else null
        base.copy(
            call = if (call != null && legacyMuted != null) call.copy(isMuted = legacyMuted) else call,
            aiSession = aiSession, diagnostics = diag, recording = rec, hasGeminiKey = hasKey,
            autoAnswerSecondsLeft = secLeft, autoAnswerTotalSeconds = if (secLeft != null) autoAns.totalSeconds else 0
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), InCallUiState())

    fun answer() { autoAnswerCoordinator.markHandled(callController.callState.value?.callId); callController.answer() }

    fun answerWithGemini() {
        val call = callController.callState.value ?: return
        autoAnswerCoordinator.markHandled(call.callId, keepPrewarm = true)
        audioDiagnostics.detachForHandoff(); aiOrchestrator.answerWithGemini(call)
    }

    fun cancelAutoAnswer() = autoAnswerCoordinator.cancelForCurrentCall()

    fun toggleGeminiAssistant() {
        val call = callController.callState.value ?: return
        val status = aiOrchestrator.state.value.status
        if (status == AiCallStatus.IDLE || status == AiCallStatus.ERROR) {
            audioDiagnostics.detachForHandoff(); aiOrchestrator.startOnActiveCall(call)
        } else aiOrchestrator.stopSession()
    }

    fun toggleRecording() {
        audioDiagnostics.detachForHandoff()
        recorderCoordinator.toggleRecording(callController.callState.value)
    }

    fun clearRecordingError() = recorderCoordinator.clearError()

    fun toggleDiagnosticsTest(mode: AudioTestMode) {
        val aiStatus = aiOrchestrator.state.value.status
        if ((aiStatus != AiCallStatus.IDLE && aiStatus != AiCallStatus.ERROR) ||
            recorderCoordinator.state.value.status == CallRecordingStatus.RECORDING
        ) return
        if (audioDiagnostics.state.value.activeTest == mode) { audioDiagnostics.stop(); return }
        when (mode) {
            AudioTestMode.TX_TONE -> audioDiagnostics.startTxToneTest()
            AudioTestMode.RX_CAPTURE -> audioDiagnostics.startRxCaptureTest()
            AudioTestMode.ECHO_LOOP -> audioDiagnostics.startEchoLoopTest()
            AudioTestMode.NONE -> audioDiagnostics.stop()
        }
    }

    fun toggleDiagnosticsMonitor() = audioDiagnostics.toggleMonitorRxLocally()
    fun clearDiagnosticsError() = audioDiagnostics.clearError()
    fun toggleAiMonitor() = aiOrchestrator.toggleLocalMonitor()
    fun clearAiError() = aiOrchestrator.clearError()

    fun rejectOrDisconnect() {
        autoAnswerCoordinator.markHandled(callController.callState.value?.callId)
        aiOrchestrator.stopSession(); audioDiagnostics.stop(); recorderCoordinator.onCallStateChanged(null)
        callController.rejectOrDisconnect()
    }

    fun toggleMute() {
        if (!aiOrchestrator.handleLegacyMuteButton()) callController.toggleMute()
    }
    fun toggleHold() = callController.toggleHold()
    fun toggleKeypad() { showKeypadFlow.value = !showKeypadFlow.value }
    fun setAudioRouteDialogVisible(visible: Boolean) { showAudioDialogFlow.value = visible }

    fun onAudioButtonClicked() {
        val call = callController.callState.value ?: return
        if (call.availableRoutes.size > 2) showAudioDialogFlow.value = true
        else callController.setAudioRoute(InCallReducer.nextSpeakerToggleRoute(call.activeRoute, call.availableRoutes))
    }

    fun selectAudioRoute(route: AudioRoute) { showAudioDialogFlow.value = false; callController.setAudioRoute(route) }
    fun pressDtmf(digit: Char) { dtmfDigitsFlow.value += digit; callController.playDtmf(digit); callController.stopDtmf() }
    fun selectSim(simId: String) = callController.selectSimAccount(simId)
}
