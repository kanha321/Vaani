package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton

@Composable
fun InCallControls(
    call: ActiveCallState,
    showKeypad: Boolean,
    aiPreparing: Boolean,
    isRecording: Boolean = false,
    recordingEnabled: Boolean = false,
    onAnswer: () -> Unit,
    onAnswerWithGemini: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onAudioClick: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecord: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (call.phase == ActiveCallPhase.RINGING) {
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            VaaniOutlinedButton(
                onClick = onAnswerWithGemini,
                enabled = !aiPreparing,
                active = true,
                shape = CircleShape
            ) {
                Icon(Icons.Outlined.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (aiPreparing) "Preparing Gemini..." else "Answer with Gemini")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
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
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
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
            CallToggleControl(
                checked = isRecording,
                enabled = recordingEnabled,
                icon = if (isRecording) Icons.Filled.Stop else Icons.Filled.RadioButtonChecked,
                label = if (isRecording) "Stop Rec" else "Record",
                onClick = rememberHapticClick(onToggleRecord)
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
