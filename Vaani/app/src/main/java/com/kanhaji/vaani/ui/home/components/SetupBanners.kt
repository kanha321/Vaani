package com.kanhaji.vaani.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.ui.home.DialerHomeUiState

@Composable
fun SetupBanners(
    state: DialerHomeUiState,
    onReturnToCall: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.activeCall?.let { active ->
            ActiveCallReturnBanner(call = active, onClick = onReturnToCall)
        }
        if (!state.isDefaultDialer) {
            PromptCard(
                title = "Set Vaani as Default Phone App",
                body = "Required to answer, manage, and display incoming and ongoing calls.",
                buttonLabel = "Set Default",
                onClick = onRequestDefaultDialer
            )
        }
        if (state.needsRuntimePermissions) {
            PromptCard(
                title = "Permissions Needed",
                body = "Allow Contacts, Call Log, and Phone access to place calls and view history.",
                buttonLabel = "Grant",
                onClick = onRequestPermissions
            )
        }
        if (state.autoAnswerArmed || state.autoAnswerMissingKey) {
            PromptCard(
                title = if (state.autoAnswerArmed) "Gemini Auto-Answer Armed" else "Auto-Answer Needs API Key",
                body = if (state.autoAnswerArmed) {
                    "Answers after ${state.autoAnswerDelaySeconds}s (${state.autoAnswerScopeLabel})."
                } else {
                    "Add a Gemini API key in Settings to enable auto-answer."
                },
                buttonLabel = "Settings",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun ActiveCallReturnBanner(
    call: ActiveCallState,
    onClick: () -> Unit
) {
    val label = call.contactName?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Active call" }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Call,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Tap to return to call",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun PromptCard(
    title: String,
    body: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(onClick = onClick) {
                Text(buttonLabel)
            }
        }
    }
}
