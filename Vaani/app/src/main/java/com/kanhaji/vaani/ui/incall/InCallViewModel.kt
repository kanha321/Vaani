package com.kanhaji.vaani.ui.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.InCallReducer
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive

data class InCallUiState(
    val call: ActiveCallState? = null,
    val elapsedSeconds: Long = 0L,
    val showKeypad: Boolean = false,
    val dtmfDigits: String = "",
    val showAudioRouteDialog: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class InCallViewModel(
    private val callController: CallController,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val showKeypadFlow = MutableStateFlow(false)
    private val dtmfDigitsFlow = MutableStateFlow("")
    private val showAudioDialogFlow = MutableStateFlow(false)

    private val nowFlow = callController.callState
        .map { it?.phase == ActiveCallPhase.ACTIVE || it?.phase == ActiveCallPhase.HOLDING }
        .distinctUntilChanged()
        .flatMapLatest { running ->
            if (!running) {
                flowOf(clockMs())
            } else {
                flow {
                    while (currentCoroutineContext().isActive) {
                        emit(clockMs())
                        delay(1_000L)
                    }
                }
            }
        }

    val uiState: StateFlow<InCallUiState> = combine(
        callController.callState,
        nowFlow,
        showKeypadFlow,
        dtmfDigitsFlow,
        showAudioDialogFlow
    ) { call, now, showKeypad, dtmf, showAudio ->
        val elapsed = if (call?.phase == ActiveCallPhase.ACTIVE || call?.phase == ActiveCallPhase.HOLDING) {
            InCallReducer.elapsedSeconds(call.connectTimeMs, now)
        } else {
            0L
        }
        InCallUiState(
            call = call,
            elapsedSeconds = elapsed,
            showKeypad = showKeypad,
            dtmfDigits = dtmf,
            showAudioRouteDialog = showAudio
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), InCallUiState())

    fun answer() = callController.answer()

    fun rejectOrDisconnect() = callController.rejectOrDisconnect()

    fun toggleMute() = callController.toggleMute()

    fun toggleHold() = callController.toggleHold()

    fun toggleKeypad() {
        showKeypadFlow.value = !showKeypadFlow.value
    }

    fun setAudioRouteDialogVisible(visible: Boolean) {
        showAudioDialogFlow.value = visible
    }

    fun onAudioButtonClicked() {
        val call = callController.callState.value ?: return
        if (call.availableRoutes.size > 2) {
            showAudioDialogFlow.value = true
        } else {
            val next = InCallReducer.nextSpeakerToggleRoute(call.activeRoute, call.availableRoutes)
            callController.setAudioRoute(next)
        }
    }

    fun selectAudioRoute(route: AudioRoute) {
        showAudioDialogFlow.value = false
        callController.setAudioRoute(route)
    }

    fun pressDtmf(digit: Char) {
        dtmfDigitsFlow.value += digit
        callController.playDtmf(digit)
        callController.stopDtmf()
    }

    fun selectSim(simId: String) = callController.selectSimAccount(simId)
}
