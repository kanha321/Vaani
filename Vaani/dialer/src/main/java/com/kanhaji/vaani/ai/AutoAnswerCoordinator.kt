package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.AutoAnswerPolicy
import com.kanhaji.vaani.domain.CallActivation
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
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private val _state = MutableStateFlow(AutoAnswerUiState())
    val state: StateFlow<AutoAnswerUiState> = _state.asStateFlow()

    private val suppressedCallIds = HashSet<String>()
    private var trackedCallId: String? = null
    private var countdownJob: Job? = null
    @Volatile private var pickupCallId: String? = null
    @Volatile private var otherCallActive = false

    @Volatile
    private var latestRingingCall: ActiveCallState? = null

    init {
        scope.launch {
            settingsRepository.config.collect { config ->
                if (!AutoAnswerPolicy.shouldAutoAnswer(latestRingingCall, config, otherCallActive, isDismissed = false))
                    clearActiveCountdown()
            }
        }
    }
    fun onCallStateUpdated(call: ActiveCallState?, hasOtherActiveCall: Boolean) {
        otherCallActive = hasOtherActiveCall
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
        if (pickupCallId == call.callId) {
            if (!AutoAnswerPolicy.shouldAutoAnswer(call, config, hasOtherActiveCall, isDismissed = false))
                clearActiveCountdown()
            return
        }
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
        (trackedCallId ?: pickupCallId)?.let { suppressedCallIds.add(it) }
        logger.d(VaaniConstants.TAG_GEMINI, "Auto-answer cancelled by user for call=$trackedCallId")
        clearActiveCountdown()
    }
    fun markHandled(callId: String?, keepPrewarm: Boolean = false) {
        if (!callId.isNullOrBlank()) suppressedCallIds.add(callId)
        if (trackedCallId == callId || pickupCallId == callId || callId == null) clearActiveCountdown(keepPrewarm)
    }
    fun onNoCalls() {
        latestRingingCall = null
        clearActiveCountdown()
        suppressedCallIds.clear()
    }
    private fun startCountdown(call: ActiveCallState, delaySeconds: Int) {
        clearActiveCountdown()
        val total = delaySeconds.coerceIn(0, 30)
        trackedCallId = call.callId
        logger.d(VaaniConstants.TAG_GEMINI, "Auto-answer armed for call=${call.callId} (${total}s)")
        countdownJob = scope.launch {
            if (total == 0) aiOrchestrator.prewarm(call, CallActivation.Unanswered)
            for (sec in total downTo 1) {
                _state.value = AutoAnswerUiState(call.callId, sec, total)
                if (sec == minOf(total, AUTO_ANSWER_WARM_SECONDS)) {
                    latestRingingCall?.takeIf { it.callId == call.callId }?.let {
                        aiOrchestrator.prewarm(it, CallActivation.Unanswered)
                    }
                }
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
        clearActiveCountdown(keepPrewarm = true)
        pickupCallId = call.callId
        logger.d(VaaniConstants.TAG_GEMINI, "Auto-answering call=${call.callId} with Gemini")
        audioDiagnostics.detachForHandoff()
        aiOrchestrator.answerWithGemini(call, CallActivation.Unanswered, autoEligible = {
            pickupCallId == call.callId && latestRingingCall?.let {
                it.callId == call.callId && AutoAnswerPolicy.shouldAutoAnswer(
                    it, settingsRepository.config.value, otherCallActive, isDismissed = false
                )
            } == true
        })
    }

    private fun clearActiveCountdown(keepPrewarm: Boolean = false) {
        if (!keepPrewarm) (trackedCallId ?: pickupCallId)?.let(aiOrchestrator::cancelPrewarm)
        if (!keepPrewarm) pickupCallId?.let(aiOrchestrator::cancelAutoPickup)
        countdownJob?.cancel()
        countdownJob = null
        trackedCallId = null
        pickupCallId = null
        _state.value = AutoAnswerUiState()
    }
}
