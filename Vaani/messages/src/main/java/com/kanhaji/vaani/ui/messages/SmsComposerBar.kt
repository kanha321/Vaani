package com.kanhaji.vaani.ui.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.outlined.Add
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SmsComposerBar(
    draftText: String,
    onDraftChange: (String) -> Unit,
    selectedSimLabel: String?,
    canCycleSim: Boolean,
    onCycleSim: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    onAttach: () -> Unit,
    canSendAttachment: Boolean = false,
    sendEnabled: Boolean = true,
    isSending: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (canCycleSim && selectedSimLabel != null) {
            AssistChip(
                onClick = onCycleSim,
                label = { Text(selectedSimLabel, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Filled.SimCard, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MessageTextField(
                value = draftText,
                onValueChange = onDraftChange,
                placeholder = { Text("Text message") },
                leadingIcon = {
                    IconButton(enabled = sendEnabled, onClick = onAttach) {
                        Icon(Icons.Outlined.Add, contentDescription = "Attach image")
                    }
                },
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(
                onClick = onSend,
                enabled = sendEnabled && !isSending && (draftText.isNotBlank() || canSendAttachment),
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                if (isSending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
            }
        }
    }
}
