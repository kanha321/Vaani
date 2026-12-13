package com.kanhaji.vaani.ui.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy

@Composable
internal fun AssistantComposer(
    state: AssistantState,
    onSend: (String) -> Unit,
    onStopListening: () -> Unit,
    onEdit: () -> Unit,
    onPrivateNumber: (String) -> Boolean,
    onSpeak: () -> Unit
) {
    var input by remember(state.connection) { mutableStateOf("") }
    var enteringNumber by remember(state.connection) { mutableStateOf(false) }
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                input, { onEdit(); input = it.take(2000) }, modifier = Modifier.weight(1f),
                label = { Text("Ask Vaani") }, enabled = state.canInput, maxLines = 3
            )
            IconButton(enabled = state.canInput && input.isNotBlank(), onClick = {
                onSend(input)
                input = ""
            }) { Icon(Icons.Filled.Send, "Send request") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (state.voiceAvailable) TextButton(
                enabled = state.canInput || state.listening,
                onClick = if (state.listening) onStopListening else onSpeak
            ) { Text(if (state.listening) "Cancel listening" else "Tap to speak") }
            else Text("On-device voice unavailable", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelSmall)
            TextButton(enabled = state.canInput, onClick = { enteringNumber = true }) { Text("Private number") }
        }
    }
    if (enteringNumber && state.canInput) {
        var number by remember { mutableStateOf("") }
        var invalid by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { enteringNumber = false },
            title = { Text("Use a private number") },
            text = {
                OutlinedTextField(
                    number, { number = it.take(32); invalid = false },
                    label = { Text("Phone number") }, singleLine = true, isError = invalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    supportingText = { Text(if (invalid) "Enter a valid phone number." else "Vaani receives only the last four digits.") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (onPrivateNumber(number)) enteringNumber = false else invalid = true
                }) { Text("Use number") }
            },
            dismissButton = { TextButton(onClick = { enteringNumber = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun AssistantMessage(line: AssistantLine) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.fromAssistant) Alignment.Start else Alignment.End) {
        OutlinedCard {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(if (line.fromAssistant) "Vaani" else "You", style = MaterialTheme.typography.labelMedium)
                Text(AssistantPrivacy.maskPhoneNumbersForDisplay(line.text))
            }
        }
    }
}
