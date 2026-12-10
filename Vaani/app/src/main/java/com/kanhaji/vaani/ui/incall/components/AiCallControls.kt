package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.AiCallSessionState
import com.kanhaji.vaani.model.AiCallStatus

@Composable
fun AiCallControls(
    aiSession: AiCallSessionState,
    hasGeminiKey: Boolean,
    onToggleAssistant: () -> Unit,
    onToggleMonitor: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = aiSession.status != AiCallStatus.IDLE && aiSession.status != AiCallStatus.ERROR

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (aiSession.status == AiCallStatus.ERROR && !aiSession.errorMessage.isNullOrBlank()) {
            AiErrorBanner(message = aiSession.errorMessage, onDismiss = onClearError)
        }
        if (isActive || aiSession.transcripts.isNotEmpty()) {
            AiTranscriptPanel(entries = aiSession.transcripts)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive) {
                Button(
                    onClick = rememberHapticClick(onToggleAssistant),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                ) {
                    Icon(Icons.Outlined.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Take Over (${statusLabel(aiSession.status)})")
                }
                FilledTonalIconToggleButton(
                    checked = aiSession.localMonitorEnabled,
                    onCheckedChange = { onToggleMonitor() }
                ) {
                    Icon(
                        imageVector = if (aiSession.localMonitorEnabled) {
                            Icons.AutoMirrored.Outlined.VolumeUp
                        } else {
                            Icons.AutoMirrored.Outlined.VolumeOff
                        },
                        contentDescription = "Monitor Gemini audio"
                    )
                }
            } else {
                FilledTonalButton(onClick = rememberHapticClick(onToggleAssistant)) {
                    Icon(Icons.Outlined.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (hasGeminiKey) "Let Gemini Talk" else "Let Gemini Talk (Setup Key)")
                }
            }
        }
    }
}

@Composable
fun AiErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = rememberHapticClick(onDismiss)) {
                Text("Dismiss")
            }
        }
    }
}

private fun statusLabel(status: AiCallStatus): String = when (status) {
    AiCallStatus.PREPARING -> "Preparing"
    AiCallStatus.CONNECTING -> "Connecting"
    AiCallStatus.LISTENING -> "Listening"
    AiCallStatus.SPEAKING -> "Speaking"
    AiCallStatus.IDLE, AiCallStatus.ERROR -> ""
}
