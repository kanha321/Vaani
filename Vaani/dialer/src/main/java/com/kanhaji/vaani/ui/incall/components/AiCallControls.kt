package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.AiCallSessionState
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconButton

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

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ExpandableContent(visible = aiSession.status == AiCallStatus.ERROR && !aiSession.errorMessage.isNullOrBlank()) {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                AiErrorBanner(message = aiSession.errorMessage.orEmpty(), onDismiss = onClearError)
            }
        }
        ExpandableContent(visible = isActive || aiSession.transcripts.isNotEmpty()) {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                AiTranscriptPanel(entries = aiSession.transcripts)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isActive) {
                VaaniOutlinedButton(
                    onClick = onToggleAssistant,
                    active = true,
                    accentColor = MaterialTheme.colorScheme.tertiary
                ) {
                    if (aiSession.status == AiCallStatus.PREPARING || aiSession.status == AiCallStatus.CONNECTING) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Take Over (${statusLabel(aiSession.status)})")
                }
                VaaniOutlinedIconButton(
                    onClick = onToggleMonitor,
                    icon = if (aiSession.localMonitorEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                    contentDescription = "Monitor Gemini audio",
                    tint = if (aiSession.localMonitorEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                VaaniOutlinedButton(onClick = onToggleAssistant) {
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
    VaaniOutlinedCard(
        highlighted = true,
        accentColor = MaterialTheme.colorScheme.error,
        cornerRadius = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
            TextButton(onClick = rememberHapticClick(onDismiss)) { Text("Dismiss") }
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
