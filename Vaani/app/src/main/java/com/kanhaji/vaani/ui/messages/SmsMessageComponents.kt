package com.kanhaji.vaani.ui.messages

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconButton

@Composable
internal fun SmsMessageBubble(
    message: SmsMessageItem,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOutgoing = message.type == SmsMessageType.OUTGOING
    val isFailed = message.status == SmsDeliveryStatus.FAILED
    val borderColor = when {
        isFailed -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        isOutgoing -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val bubbleShape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (isOutgoing) 16.dp else 4.dp,
        bottomEnd = if (isOutgoing) 4.dp else 16.dp
    )
    val timeLabel = DateUtils.getRelativeTimeSpanString(message.timestampMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val statusText = when (message.status) {
        SmsDeliveryStatus.SENDING -> "Sending..."
        SmsDeliveryStatus.FAILED -> message.errorMessage ?: "Not sent"
        else -> timeLabel.toString()
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            shape = bubbleShape,
            color = Color.Transparent,
            border = BorderStroke(if (isOutgoing) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(message.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isFailed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Retry") }
                        TextButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SmsComposerBar(
    draftText: String,
    onDraftChange: (String) -> Unit,
    selectedSimLabel: String?,
    canCycleSim: Boolean,
    onCycleSim: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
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
            OutlinedTextField(
                value = draftText,
                onValueChange = onDraftChange,
                placeholder = { Text("Text message") },
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            )
            VaaniOutlinedIconButton(
                onClick = onSend,
                icon = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send SMS",
                enabled = draftText.isNotBlank(),
                size = 50.dp,
                cornerRadius = 16.dp
            )
        }
    }
}
