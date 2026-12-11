package com.kanhaji.vaani.ui.messages

import android.text.format.DateUtils
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType

@Composable
internal fun SmsMessageBubble(
    message: SmsMessageItem,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showActions by remember(message.id) { mutableStateOf(false) }
    val isOutgoing = message.type == SmsMessageType.OUTGOING
    val isFailed = message.status == SmsDeliveryStatus.FAILED
    val colors = MaterialTheme.colorScheme
    val (fill, foreground) = when {
        isFailed -> colors.errorContainer to colors.onErrorContainer
        isOutgoing -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.surfaceContainerHigh to colors.onSurface
    }
    val bubbleShape = RoundedCornerShape(
        topStart = 21.dp,
        topEnd = 21.dp,
        bottomStart = if (isOutgoing) 21.dp else 8.dp,
        bottomEnd = if (isOutgoing) 8.dp else 21.dp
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
            color = fill,
            contentColor = foreground,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(
                modifier = Modifier.combinedClickable(
                    enabled = message.body.isNotBlank(),
                    onClick = {},
                    onLongClickLabel = "Message actions",
                    onLongClick = { showActions = true }
                ).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(message.body, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (message.status == SmsDeliveryStatus.SENDING) {
                        CircularProgressIndicator(Modifier.size(12.dp), color = foreground, strokeWidth = 2.dp)
                    }
                    Text(statusText, style = MaterialTheme.typography.labelSmall, color = foreground)
                }
                DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                    DropdownMenuItem(
                        text = { Text("Copy text") },
                        onClick = {
                            clipboard.setText(AnnotatedString(message.body))
                            showActions = false
                        }
                    )
                }
                if (isFailed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Retry", color = foreground) }
                        TextButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Dismiss", color = foreground) }
                    }
                }
            }
        }
    }
}
