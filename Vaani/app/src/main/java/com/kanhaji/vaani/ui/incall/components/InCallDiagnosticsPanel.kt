package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.AudioDiagnosticsState
import com.kanhaji.vaani.model.AudioTestMode

private val DIAGNOSTIC_BUTTONS = listOf(
    AudioTestMode.TX_TONE to "TX 880Hz",
    AudioTestMode.RX_CAPTURE to "RX Only",
    AudioTestMode.ECHO_LOOP to "Echo RX->TX"
)

@Composable
fun InCallDiagnosticsPanel(
    diagnostics: AudioDiagnosticsState,
    onToggleTest: (AudioTestMode) -> Unit,
    onToggleMonitor: () -> Unit,
    onClearError: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val hasError = !diagnostics.errorMessage.isNullOrBlank()
    val isActive = diagnostics.activeTest != AudioTestMode.NONE
    val showBody = expanded || isActive || hasError

    Surface(
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audio Bridge Lab", style = MaterialTheme.typography.titleSmall)
                    val subtitle = when (diagnostics.activeTest) {
                        AudioTestMode.NONE -> "Hardware TX/RX isolation checks"
                        AudioTestMode.TX_TONE -> "Running 880 Hz test tone on uplink"
                        AudioTestMode.RX_CAPTURE -> "Capturing downlink PCM (16 kHz)"
                        AudioTestMode.ECHO_LOOP -> "Looping caller downlink to uplink"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isActive && !hasError) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Hide" else "Test")
                    }
                }
            }
            if (showBody) {
                DiagnosticsBody(diagnostics, onToggleTest, onToggleMonitor, onClearError)
            }
        }
    }
}

@Composable
private fun DiagnosticsBody(
    diagnostics: AudioDiagnosticsState,
    onToggleTest: (AudioTestMode) -> Unit,
    onToggleMonitor: () -> Unit,
    onClearError: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DIAGNOSTIC_BUTTONS.forEach { (mode, label) ->
            val selected = diagnostics.activeTest == mode
            val colors = if (selected) {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                ButtonDefaults.filledTonalButtonColors()
            }
            FilledTonalButton(
                onClick = { onToggleTest(mode) },
                colors = colors,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (selected) "Stop" else label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "TX:${diagnostics.txChunks}  RX:${diagnostics.rxChunks}  RMS:${diagnostics.rxRms}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace
        )
        val canMonitor = diagnostics.activeTest == AudioTestMode.RX_CAPTURE || diagnostics.activeTest == AudioTestMode.ECHO_LOOP
        OutlinedButton(
            onClick = onToggleMonitor,
            enabled = canMonitor,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                if (diagnostics.monitorRxLocally) "Speaker On" else "Speaker Off",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
    diagnostics.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
        AiErrorBanner(message = err, onDismiss = onClearError)
    }
    Text(
        text = "Tip: pause BCR Call Recorder during RX Only / Echo tests (single PAL stream 11 limit).",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
