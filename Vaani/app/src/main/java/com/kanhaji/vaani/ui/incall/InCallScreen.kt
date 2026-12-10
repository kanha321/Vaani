package com.kanhaji.vaani.ui.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.ui.incall.components.AudioRouteDialog
import com.kanhaji.vaani.ui.incall.components.InCallControls
import com.kanhaji.vaani.ui.incall.components.InCallKeypad
import com.kanhaji.vaani.ui.incall.components.SimSelectDialog
import org.koin.androidx.compose.koinViewModel

@Composable
fun InCallScreen(
    viewModel: InCallViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val call = state.call ?: return

    val title = call.contactName?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Unknown" }
    val initial = title.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val statusText = when (call.phase) {
        ActiveCallPhase.SELECT_SIM -> "Choose SIM"
        ActiveCallPhase.DIALING -> "Dialing..."
        ActiveCallPhase.RINGING -> "Incoming call"
        ActiveCallPhase.ACTIVE -> PhoneNumberUtils.formatCallDuration(state.elapsedSeconds)
        ActiveCallPhase.HOLDING -> "On hold · ${PhoneNumberUtils.formatCallDuration(state.elapsedSeconds)}"
        ActiveCallPhase.DISCONNECTING -> "Disconnecting..."
        ActiveCallPhase.DISCONNECTED -> "Call ended"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            call.simLabel?.let { sim ->
                AssistChip(onClick = {}, label = { Text(sim) })
                Spacer(modifier = Modifier.height(12.dp))
            }
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (!call.contactName.isNullOrBlank() && call.number.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = call.number,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (state.showKeypad) {
            InCallKeypad(
                dtmfDigits = state.dtmfDigits,
                onDigitPress = viewModel::pressDtmf
            )
        }

        InCallControls(
            call = call,
            showKeypad = state.showKeypad,
            onAnswer = viewModel::answer,
            onDeclineOrEnd = viewModel::rejectOrDisconnect,
            onToggleMute = viewModel::toggleMute,
            onToggleKeypad = viewModel::toggleKeypad,
            onAudioClick = viewModel::onAudioButtonClicked,
            onToggleHold = viewModel::toggleHold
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
