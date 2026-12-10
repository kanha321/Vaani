package com.kanhaji.vaani.ui.recents.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

@Composable
fun RecentCallRow(
    entry: CallLogEntry,
    onDial: () -> Unit,
    recording: SavedCallRecording? = null,
    playback: RecordingPlaybackState = RecordingPlaybackState(),
    onTogglePlayRecording: () -> Unit = {},
    onOpenRecording: (() -> Unit)? = null,
    transcript: SavedCallTranscript? = null,
    onOpenTranscript: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var transcriptExpanded by rememberSaveable(entry.id) { mutableStateOf(false) }
    val title = entry.displayName?.takeIf { it.isNotBlank() } ?: entry.number.ifBlank { "Unknown" }
    val isMissed = entry.direction == CallDirection.MISSED || entry.direction == CallDirection.REJECTED
    val icon = when (entry.direction) {
        CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
        CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
        CallDirection.MISSED, CallDirection.REJECTED -> Icons.AutoMirrored.Filled.CallMissed
        CallDirection.UNKNOWN -> Icons.Filled.Call
    }
    val tint = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val timeText = DateUtils.getRelativeTimeSpanString(entry.timestampMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val meta = buildString {
        append(timeText)
        if (entry.durationSeconds > 0L) append(" · ${PhoneNumberUtils.formatCallDuration(entry.durationSeconds)}")
        if (entry.simSlot >= 0) append(" · SIM ${entry.simSlot + 1}")
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(imageVector = icon, contentDescription = entry.direction.name, tint = tint, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!entry.displayName.isNullOrBlank() && entry.number.isNotBlank()) {
                        Text(
                            text = entry.number,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(text = meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(
                    onClick = onDial,
                    enabled = entry.number.isNotBlank(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(Icons.Filled.Call, contentDescription = "Call")
                }
            }
            if (recording != null) {
                InlineCallRecordingStrip(
                    recording = recording,
                    playback = playback,
                    onTogglePlay = onTogglePlayRecording,
                    onOpenRecording = onOpenRecording
                )
            }
            if (transcript != null) {
                InlineCallTranscriptCard(
                    transcript = transcript,
                    expanded = transcriptExpanded,
                    onToggleExpand = { transcriptExpanded = !transcriptExpanded },
                    onOpenTranscript = onOpenTranscript
                )
            }
        }
    }
}
