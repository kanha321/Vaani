package com.kanhaji.vaani.ui.incall

import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallSessionState
import com.kanhaji.vaani.model.AudioDiagnosticsState
import com.kanhaji.vaani.model.CallRecordingUiState

data class InCallUiState(
    val call: ActiveCallState? = null,
    val elapsedSeconds: Long = 0L,
    val showKeypad: Boolean = false,
    val dtmfDigits: String = "",
    val showAudioRouteDialog: Boolean = false,
    val aiSession: AiCallSessionState = AiCallSessionState(),
    val diagnostics: AudioDiagnosticsState = AudioDiagnosticsState(),
    val recording: CallRecordingUiState = CallRecordingUiState(),
    val hasGeminiKey: Boolean = false,
    val autoAnswerSecondsLeft: Int? = null,
    val autoAnswerTotalSeconds: Int = 0
)
