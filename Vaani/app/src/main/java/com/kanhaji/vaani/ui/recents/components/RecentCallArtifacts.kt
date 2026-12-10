package com.kanhaji.vaani.ui.recents.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import com.kanhaji.vaani.ui.incall.components.TranscriptLineBubble
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

@Composable
fun InlineCallRecordingStrip(
    recording: SavedCallRecording,
    playback: RecordingPlaybackState,
    onTogglePlay: () -> Unit,
    onOpenRecording: (() -> Unit)?
) {
    val isActive = playback.activeId == recording.id
    val isPlaying = isActive && playback.isPlaying
    val title = if (recording.includesGemini) "AI + Call Recording" else "Call Recording"
    val durationLabel = if (isActive && playback.durationMs > 0L) {
        "${PhoneNumberUtils.formatCallDuration(playback.positionMs / 1_000L)} / ${PhoneNumberUtils.formatCallDuration(playback.durationMs / 1_000L)}"
    } else {
        "${PhoneNumberUtils.formatCallDuration(recording.durationSeconds)} · ${PhoneNumberUtils.formatFileSize(recording.sizeBytes)}"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalIconButton(onClick = onTogglePlay, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause recording" else "Play recording"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(durationLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onOpenRecording != null) {
                    TextButton(onClick = onOpenRecording, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Open")
                    }
                }
            }
            if (isActive && playback.durationMs > 0L) {
                LinearProgressIndicator(
                    progress = { (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                )
            }
        }
    }
}

@Composable
fun InlineCallTranscriptCard(
    transcript: SavedCallTranscript,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenTranscript: (() -> Unit)?
) {
    val summary = buildString {
        append("AI Transcript · ${transcript.lines.size} turns")
        if (transcript.endedByGemini) append(" · Ended by AI")
    }
    val preview = transcript.lines.firstOrNull()?.let { line ->
        val speaker = if (line.speaker == SavedTranscriptSpeaker.GEMINI) "Gemini" else "Caller"
        "$speaker: ${line.text}"
    }

    Surface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(summary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Hide transcript" else "Show transcript",
                    modifier = Modifier.size(20.dp)
                )
            }
            if (!expanded && preview != null) {
                Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (expanded) {
                HorizontalDivider()
                if (transcript.lines.isEmpty()) {
                    Text("No spoken turns captured.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        transcript.lines.forEach { line ->
                            TranscriptLineBubble(isGemini = line.speaker == SavedTranscriptSpeaker.GEMINI, text = line.text)
                        }
                    }
                }
                if (onOpenTranscript != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onOpenTranscript, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Open history")
                        }
                    }
                }
            }
        }
    }
}
