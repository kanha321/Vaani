package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.AutoAnswerPolicy
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AutoAnswerUiState(
    val targetCallId: String? = null,
    val secondsRemaining: Int? = null,
    val totalSeconds: Int = 0
)

class AutoAnswerCoordinator(
    private val settingsRepository: GeminiSettingsRepository,
    private val aiOrchestrator: AiCallSessionOrchestrator,
    private val audioDiagnostics: AudioDiagnosticsController,
    dispatchers: AppDispatchers,
    private val logger: GeminiLogger = GeminiLogger.NoOp
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val _state = MutableStateFlow(AutoAnswerUiState())
    val state: StateFlow<AutoAnswerUiState> = _state.asStateFlow()

    private val suppressedCallIds = HashSet<String>()
    private var trackedCallId: String? = null
    private var countdownJob: Job? = null

    @Volatile
    private var latestRingingCall: ActiveCallState? = null

    fun onCallStateUpdated(call: ActiveCallState?, hasOtherActiveCall: Boolean) {
        if (call == null || call.phase == ActiveCallPhase.DISCONNECTED) {
            onNoCalls()
            return
        }
        if (call.phase != ActiveCallPhase.RINGING) {
            latestRingingCall = null
            clearActiveCountdown()
            return
        }
        latestRingingCall = call
        val config = settingsRepository.config.value
        val eligible = AutoAnswerPolicy.shouldAutoAnswer(
            call = call,
            config = config,
            hasOtherActiveCall = hasOtherActiveCall,
            isDismissed = call.callId in suppressedCallIds
        )
        val aiStatus = aiOrchestrator.state.value.status
        val aiBusy = aiStatus != AiCallStatus.IDLE && aiStatus != AiCallStatus.ERROR
        if (!eligible || aiBusy) {
            clearActiveCountdown()
            return
        }
        if (trackedCallId == call.callId && countdownJob?.isActive == true) return
        startCountdown(call, config.autoAnswerDelaySeconds)
    }

    fun cancelForCurrentCall() {
        trackedCallId?.let { suppressedCallIds.add(it) }
        logger.d(VaaniConstants.TAG_GEMINI, "Auto-answer cancelled by user for call=$trackedCallId")
        clearActiveCountdown()
    }

    fun markHandled(callId: String?) {
        if (!callId.isNullOrBlank()) suppressedCallIds.add(callId)
        if (trackedCallId == callId || callId == null) clearActiveCountdown()
    }

    fun onNoCalls() {
        latestRingingCall = null
        clearActiveCountdown()
        suppressedCallIds.clear()
    }

    private fun startCountdown(call: ActiveCallState, delaySeconds: Int) {
        clearActiveCountdown()
        val total = delaySeconds.coerceIn(0, 30)
        if (total == 0) {
            triggerAnswer(call)
            return
        }
        trackedCallId = call.callId
        logger.d(VaaniConstants.TAG_GEMINI, "Auto-answer armed for call=${call.callId} (${total}s)")
        countdownJob = scope.launch {
            for (sec in total downTo 1) {
                _state.value = AutoAnswerUiState(call.callId, sec, total)
                delay(1_000L)
            }
            val current = latestRingingCall ?: call
            if (current.callId == call.callId && current.phase == ActiveCallPhase.RINGING) {
                triggerAnswer(current)
            } else {
                clearActiveCountdown()
            }
        }
    }

    private fun triggerAnswer(call: ActiveCallState) {
        suppressedCallIds.add(call.callId)
        clearActiveCountdown()
        logger.d(VaaniConstants.TAG_GEMINI, "Auto-answering call=${call.callId} with Gemini")
        audioDiagnostics.detachForHandoff()
        aiOrchestrator.answerWithGemini(call, com.kanhaji.vaani.domain.CallActivation.Unanswered)
    }

    private fun clearActiveCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        trackedCallId = null
        _state.value = AutoAnswerUiState()
    }
}
