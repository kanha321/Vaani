package com.kanhaji.vaani.ui.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.model.CallRecordingStatus
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniStatusPill
import com.kanhaji.vaani.ui.incall.components.AiCallControls
import com.kanhaji.vaani.ui.incall.components.AiErrorBanner
import com.kanhaji.vaani.ui.incall.components.AudioRouteDialog
import com.kanhaji.vaani.ui.incall.components.AutoAnswerCountdownBanner
import com.kanhaji.vaani.ui.incall.components.InCallCallerHeader
import com.kanhaji.vaani.ui.incall.components.InCallControls
import com.kanhaji.vaani.ui.incall.components.InCallDiagnosticsPanel
import com.kanhaji.vaani.ui.incall.components.InCallKeypad
import com.kanhaji.vaani.ui.incall.components.SimSelectDialog
import org.koin.androidx.compose.koinViewModel

@Composable
fun InCallScreen(
    viewModel: InCallViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val call = state.call ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        InCallCallerHeader(call = call, elapsedSeconds = state.elapsedSeconds)
        CallbackTaskPicker(call.callId, call.phase == ActiveCallPhase.ACTIVE)

        if (state.showKeypad) {
            InCallKeypad(dtmfDigits = state.dtmfDigits, onDigitPress = viewModel::pressDtmf)
        } else if (call.phase == ActiveCallPhase.ACTIVE) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ExpandableContent(visible = state.recording.status == CallRecordingStatus.RECORDING) {
                    androidx.compose.foundation.layout.Box(modifier = Modifier.padding(bottom = 10.dp)) {
                        VaaniStatusPill(
                            text = "● REC ${PhoneNumberUtils.formatCallDuration(state.recording.elapsedSeconds)}",
                            tint = androidx.compose.material3.MaterialTheme.colorScheme.error
                        )
                    }
                }
                val recErr = state.recording.errorMessage?.takeIf { it.isNotBlank() }
                ExpandableContent(visible = recErr != null) {
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        AiErrorBanner(message = recErr.orEmpty(), onDismiss = viewModel::clearRecordingError)
                    }
                }
                AiCallControls(
                    aiSession = state.aiSession,
                    hasGeminiKey = state.hasGeminiKey,
                    onToggleAssistant = viewModel::toggleGeminiAssistant,
                    onToggleMonitor = viewModel::toggleAiMonitor,
                    onClearError = viewModel::clearAiError
                )
                ExpandableContent(visible = state.aiSession.status == AiCallStatus.IDLE || state.aiSession.status == AiCallStatus.ERROR) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        InCallDiagnosticsPanel(
                            diagnostics = state.diagnostics,
                            onToggleTest = viewModel::toggleDiagnosticsTest,
                            onToggleMonitor = viewModel::toggleDiagnosticsMonitor,
                            onClearError = viewModel::clearDiagnosticsError
                        )
                    }
                }
            }
        } else if (call.phase == ActiveCallPhase.RINGING && state.autoAnswerSecondsLeft != null) {
            AutoAnswerCountdownBanner(
                secondsLeft = state.autoAnswerSecondsLeft!!,
                totalSeconds = state.autoAnswerTotalSeconds,
                onCancel = viewModel::cancelAutoAnswer,
                onAnswerNow = viewModel::answerWithGemini
            )
        } else if (state.aiSession.status == AiCallStatus.ERROR && !state.aiSession.errorMessage.isNullOrBlank()) {
            AiErrorBanner(message = state.aiSession.errorMessage!!, onDismiss = viewModel::clearAiError)
        }

        InCallControls(
            call = call,
            showKeypad = state.showKeypad,
            aiPreparing = state.aiSession.status == AiCallStatus.PREPARING,
            isRecording = state.recording.status == CallRecordingStatus.RECORDING,
            recordingEnabled = call.phase == ActiveCallPhase.ACTIVE || call.phase == ActiveCallPhase.HOLDING,
            onAnswer = viewModel::answer,
            onAnswerWithGemini = viewModel::answerWithGemini,
            onDeclineOrEnd = viewModel::rejectOrDisconnect,
            onToggleMute = viewModel::toggleMute,
            onToggleKeypad = viewModel::toggleKeypad,
            onAudioClick = viewModel::onAudioButtonClicked,
            onToggleHold = viewModel::toggleHold,
            onToggleRecord = viewModel::toggleRecording
        )
    }

    if (state.showAudioRouteDialog) {
        AudioRouteDialog(
            activeRoute = call.activeRoute,
            availableRoutes = call.availableRoutes,
            onSelect = viewModel::selectAudioRoute,
            onDismiss = { viewModel.setAudioRouteDialogVisible(false) }
        )
    }

    if (call.phase == ActiveCallPhase.SELECT_SIM && call.availableSims.isNotEmpty()) {
        SimSelectDialog(
            sims = call.availableSims,
            onSelectSim = viewModel::selectSim,
            onCancel = viewModel::rejectOrDisconnect
        )
    }
}
