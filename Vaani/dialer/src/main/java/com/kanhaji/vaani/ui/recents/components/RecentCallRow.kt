package com.kanhaji.vaani.ui.recents.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.recents.RecentNumberActions
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

internal val CallLogEntry.expansionKey get() = numberKey.ifBlank { "row:$id" }

@Composable
internal fun RecentCallRow(
    entry: CallLogEntry,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDial: () -> Unit,
    recording: SavedCallRecording? = null,
    playback: RecordingPlaybackState = RecordingPlaybackState(),
    onTogglePlayRecording: () -> Unit = {},
    onOpenRecording: (() -> Unit)? = null,
    transcript: SavedCallTranscript? = null,
    onOpenTranscript: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onSelectNumber: (() -> Unit)? = null
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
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
        if (entry.direction == CallDirection.OUTGOING || entry.direction == CallDirection.INCOMING) append(entry.direction.name.lowercase().replaceFirstChar(Char::uppercase)).append(" · ")
        append(entry.outcome)
        append(" · ").append(timeText)
    }

    VaaniOutlinedCard(
        onClick = onToggle,
        onLongClick = if (entry.number.isNotBlank()) { {
            clipboard.setText(androidx.compose.ui.text.AnnotatedString(entry.number))
            if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "Number copied", android.widget.Toast.LENGTH_SHORT).show()
        } } else null,
        onLongClickLabel = "Copy phone number",
        highlighted = expanded || isPlayingRec,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            RecentNumberCardHeader(
                title = title,
                count = entry.count,
                expanded = expanded,
                leading = { RecentCallerAvatar(entry.photoUri, entry.displayName, icon, tint) },
                number = entry.number,
                icon = icon,
                iconDescription = entry.direction.name,
                onDial = onDial,
                tint = tint,
                titleColor = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                metadata = meta,
                recordingAvailable = recording != null,
                transcriptAvailable = transcript != null
            )
            ExpandableContent(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val details = listOfNotNull(entry.number.takeIf { it.isNotBlank() }, entry.numberLabel,
                        "SIM ${entry.simSlot + 1}".takeIf { entry.simSlot >= 0 },
                        PhoneNumberUtils.formatCallDuration(entry.durationSeconds).takeIf { entry.durationSeconds > 0 })
                    if (details.isNotEmpty()) androidx.compose.material3.Text(details.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium)
                    if (onSelectNumber != null && entry.number.isNotBlank()) {
                        androidx.compose.material3.TextButton(onClick = onSelectNumber) { androidx.compose.material3.Text("Use in keypad") }
                    }
                    if (recording != null) {
                        InlineCallRecordingStrip(recording, playback, onTogglePlayRecording, onOpenRecording)
                    }
                    if (transcript != null) {
                        InlineCallTranscriptCard(transcript, transcriptExpanded, { transcriptExpanded = !transcriptExpanded }, onOpenTranscript)
                    }
                    if (entry.number.isNotBlank()) RecentNumberActions(entry)
                }
            }
        }
    }
}
