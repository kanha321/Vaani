package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute

@Composable
fun InCallControls(
    call: ActiveCallState,
    showKeypad: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onAudioClick: () -> Unit,
    onToggleHold: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (call.phase == ActiveCallPhase.RINGING) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallActionFab(
                icon = Icons.Filled.CallEnd,
                label = "Decline",
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                onClick = rememberHapticClick(onDeclineOrEnd)
            )
            CallActionFab(
                icon = Icons.Filled.Call,
                label = "Answer",
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                onClick = rememberHapticClick(onAnswer)
            )
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            CallToggleControl(
                checked = call.isMuted,
                icon = if (call.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                label = if (call.isMuted) "Unmute" else "Mute",
                onClick = rememberHapticClick(onToggleMute)
            )
            CallToggleControl(
                checked = showKeypad,
                icon = Icons.Filled.Dialpad,
                label = "Keypad",
                onClick = rememberHapticClick(onToggleKeypad)
            )
            CallToggleControl(
                checked = call.activeRoute != AudioRoute.EARPIECE,
                icon = audioRouteIcon(call.activeRoute),
                label = audioRouteLabel(call.activeRoute),
                onClick = rememberHapticClick(onAudioClick)
            )
            CallToggleControl(
                checked = call.phase == ActiveCallPhase.HOLDING,
                icon = if (call.phase == ActiveCallPhase.HOLDING) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                label = if (call.phase == ActiveCallPhase.HOLDING) "Resume" else "Hold",
                onClick = rememberHapticClick(onToggleHold)
            )
        }

        FloatingActionButton(
            onClick = rememberHapticClick(onDeclineOrEnd),
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            modifier = Modifier.size(72.dp)
        ) {
            Icon(Icons.Filled.CallEnd, contentDescription = "End call", modifier = Modifier.size(30.dp))
        }
    }
}
