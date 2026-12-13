package com.kanhaji.vaani.ui.assistant

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import com.kanhaji.vaani.domain.assistant.AssistantRecipient

@Composable
internal fun AssistantLivePanel(
    state: AssistantState, muted: Boolean, onMic: () -> Unit, onKeyboard: () -> Unit,
    onEnd: () -> Unit, onRetry: () -> Unit, onSettings: () -> Unit,
    onChoice: (AssistantRecipient) -> Unit
) {
    var captions by remember { mutableStateOf(false) }
    val ready = state.connection == AssistantConnection.READY
    val status = when (state.connection) {
        AssistantConnection.CONNECTING -> "Connecting…"
        AssistantConnection.NO_KEY -> "Set up Vaani to start Live"
        AssistantConnection.ERROR -> "Connection lost"
        AssistantConnection.IN_CALL -> "Paused during your call"
        AssistantConnection.INACTIVE -> "Session paused"
        AssistantConnection.READY -> when {
            state.listening && state.microphoneReady -> "Listening…"
            state.listening && state.speechEnded -> "Processing speech…"
            state.listening -> "Opening microphone…"
            state.partial.isNotEmpty() -> "Vaani is speaking"
            state.waiting -> "Waiting for Vaani…"
            state.choices.isNotEmpty() -> "Choose a number"
            !state.voiceAvailable -> "On-device voice unavailable"
            muted -> "Microphone muted"
            state.notice != null -> "Microphone paused"
            else -> "Ready to listen"
        }
    }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(colors.surface).safeDrawingPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Vaani Live", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconToggleButton(checked = captions, onCheckedChange = { captions = it }) {
                Icon(Icons.Filled.ClosedCaption, "Live captions")
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveWave((state.listening && state.microphoneReady) || state.waiting)
                AnimatedContent(status, label = "Live status") { label ->
                    Text(label, style = MaterialTheme.typography.headlineMedium)
                }
                AnimatedVisibility(captions) { (state.partial.ifBlank { state.lines.lastOrNull()?.text.orEmpty() })
                    .takeIf(String::isNotBlank)?.let {
                        Text(AssistantPrivacy.maskPhoneNumbersForDisplay(it), style = MaterialTheme.typography.bodyLarge)
                    } }
                val target = state.proposal?.recipient?.number ?: state.dialedNumber
                target?.let { Text(PhoneNumberUtils.maskPhoneNumber(it), style = MaterialTheme.typography.titleLarge) }
                (state.proposal as? com.kanhaji.vaani.domain.assistant.AssistantProposal.Call)?.let {
                    Text(if (it.goal.isEmpty()) "You’ll speak" else it.goal)
                }
                if (state.proposal != null) {
                    TextButton(onClick = onKeyboard) { Text("Review on screen") }
                }
                state.notice?.let { Text(it) }
                state.choices.forEach { choice ->
                    OutlinedButton(onClick = { onChoice(choice) }, enabled = ready && !state.waiting) {
                        Text("${choice.name} · ${choice.label} · ${PhoneNumberUtils.maskPhoneNumber(choice.number)}")
                    }
                }
                if (state.connection == AssistantConnection.NO_KEY) TextButton(onClick = onSettings) { Text("Open settings") }
                if (!ready && state.connection !in setOf(AssistantConnection.NO_KEY, AssistantConnection.CONNECTING)) {
                    TextButton(onClick = onRetry) { Text("Reconnect") }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp).background(colors.surfaceContainer, CircleShape).padding(8.dp)) {
            FilledTonalIconButton(onClick = onKeyboard, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Filled.Keyboard, "Open text chat")
            }
            FilledTonalIconButton(onClick = onMic, enabled = ready && state.voiceAvailable,
                modifier = Modifier.size(66.dp)) {
                Icon(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    if (state.listening || (state.waiting && !muted)) "Mute microphone" else "Resume listening")
            }
            FilledIconButton(onClick = onEnd, modifier = Modifier.size(56.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.error, contentColor = colors.onError)) {
                Icon(Icons.Filled.CallEnd, "End Live session")
            }
        }
    }
}
