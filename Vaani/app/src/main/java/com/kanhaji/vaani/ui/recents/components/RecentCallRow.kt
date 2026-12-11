package com.kanhaji.vaani.ui.recents.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconBox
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
    val hasExtras = recording != null || transcript != null
    var cardExpanded by rememberSaveable(entry.id) { mutableStateOf(false) }
    var transcriptExpanded by rememberSaveable(entry.id, recording == null) { mutableStateOf(recording == null) }
    val isPlayingRec = recording != null && playback.activeId == recording.id && playback.isPlaying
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

    VaaniOutlinedCard(
        onClick = if (hasExtras) { { cardExpanded = !cardExpanded } } else null,
        highlighted = (hasExtras && cardExpanded) || isPlayingRec,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VaaniOutlinedIconBox(icon = icon, contentDescription = entry.direction.name, tint = tint, size = 38.dp, iconSize = 19.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (recording != null) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = "Recording available",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (transcript != null) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = "Transcript available",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    if (!entry.displayName.isNullOrBlank() && entry.number.isNotBlank()) {
                        Text(entry.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = rememberHapticClick(onDial), enabled = entry.number.isNotBlank()) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = "Call",
                        tint = if (entry.number.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
            ExpandableContent(visible = hasExtras && cardExpanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (recording != null) {
                        InlineCallRecordingStrip(recording, playback, onTogglePlayRecording, onOpenRecording)
                    }
                    if (transcript != null) {
                        InlineCallTranscriptCard(transcript, transcriptExpanded, { transcriptExpanded = !transcriptExpanded }, onOpenTranscript)
                    }
                }
            }
        }
    }
}
