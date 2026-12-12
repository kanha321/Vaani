package com.kanhaji.vaani.ui.recents

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.ui.components.AnimatedExpandChevron
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.recents.components.CallAttachmentIcons
import com.kanhaji.vaani.ui.recents.components.InlineCallRecordingStrip
import com.kanhaji.vaani.ui.recents.components.InlineCallTranscriptCard
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.data.HistoryEntry
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconBox
import java.text.DateFormat
import java.util.Date

@Composable
internal fun HistoryAttemptCard(call: HistoryEntry, recordings: List<SavedCallRecording>,
    transcript: SavedCallTranscript?, playback: RecordingPlaybackState, expanded: Boolean,
    onToggle: () -> Unit, onPlay: (SavedCallRecording) -> Unit,
    onRecording: (String) -> Unit, onTranscript: (() -> Unit)?) {
    val missed = call.direction in listOf("MISSED", "REJECTED")
    val direction = when (call.direction) {
        "OUTGOING" -> "Outgoing"
        "INCOMING", "MISSED", "REJECTED" -> "Incoming"
        else -> "Call"
    }
    val icon = when {
        missed -> Icons.AutoMirrored.Filled.CallMissed
        direction == "Outgoing" -> Icons.AutoMirrored.Filled.CallMade
        direction == "Incoming" -> Icons.AutoMirrored.Filled.CallReceived
        else -> Icons.Outlined.Call
    }
    val hasAttachments = recordings.isNotEmpty() || transcript != null
    VaaniOutlinedCard(Modifier.fillMaxWidth(), onClick = onToggle.takeIf { hasAttachments }, highlighted = expanded && hasAttachments) {
        Column {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VaaniOutlinedIconBox(icon, direction, tint = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(call.outcome.ifBlank { direction }, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        CallAttachmentIcons(recordings.isNotEmpty(), transcript != null)
                        Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(call.timestampMs)), style = MaterialTheme.typography.labelMedium)
                        if (hasAttachments) AnimatedExpandChevron(expanded, if (expanded) "Collapse details" else "Expand details")
                    }
                    Text(listOfNotNull(call.number.ifBlank { "Unknown number" }, call.numberLabel).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(listOfNotNull(direction, "SIM ${call.simSlot + 1}".takeIf { call.simSlot >= 0 },
                        PhoneNumberUtils.formatCallDuration(call.durationSeconds).takeIf { call.durationSeconds > 0 }).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ExpandableContent(visible = expanded && hasAttachments) {
                Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (recording in recordings) {
                        InlineCallRecordingStrip(recording, playback, { onPlay(recording) }, { onRecording(recording.id) })
                    }
                    if (transcript != null) {
                        var showLines by rememberSaveable(transcript.sessionId) { mutableStateOf(true) }
                        InlineCallTranscriptCard(transcript, showLines, { showLines = !showLines }, onTranscript)
                    }
                }
            }
        }
    }
}
