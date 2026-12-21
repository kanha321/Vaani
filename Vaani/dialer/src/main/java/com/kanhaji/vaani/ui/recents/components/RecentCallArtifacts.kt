package com.kanhaji.vaani.ui.recents.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import com.kanhaji.vaani.ui.components.AnimatedExpandChevron
import com.kanhaji.vaani.ui.components.MorphExpandContent
import com.kanhaji.vaani.ui.components.RecordingPlaybackProgress
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconButton
import com.kanhaji.vaani.ui.components.VaaniStatusPill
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
    val durationLabel = if (isActive && playback.durationMs > 0L) {
        "${PhoneNumberUtils.formatCallDuration(playback.positionMs / 1_000L)} / ${PhoneNumberUtils.formatCallDuration(playback.durationMs / 1_000L)}"
    } else {
        "${PhoneNumberUtils.formatCallDuration(recording.durationSeconds)} · ${PhoneNumberUtils.formatFileSize(recording.sizeBytes)}"
    }

    VaaniOutlinedCard(
        highlighted = isActive,
        cornerRadius = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isActive && playback.isPreparing) {
                    androidx.compose.foundation.layout.Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                } else {
                    VaaniOutlinedIconButton(
                        onClick = onTogglePlay,
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                        size = 36.dp,
                        cornerRadius = 10.dp,
                        iconSize = 18.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Call Recording", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        if (recording.includesGemini) VaaniStatusPill(text = "AI")
                    }
                    Text(if (isActive && playback.isPreparing) "Loading recording…" else durationLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onOpenRecording != null) {
                    TextButton(onClick = onOpenRecording, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Open") }
                }
            }
            RecordingPlaybackProgress(isActive && playback.durationMs > 0L, playback.positionMs, playback.durationMs, showTimeCounter = false)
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
    val preview = transcript.lines.firstOrNull()?.let { line ->
        val speaker = if (line.speaker == SavedTranscriptSpeaker.GEMINI) "Vaani" else "Caller"
        "$speaker: ${line.text}"
    }

    VaaniOutlinedCard(
        onClick = onToggleExpand,
        highlighted = expanded,
        cornerRadius = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("AI Transcript", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                VaaniStatusPill(text = "${transcript.lines.size}t")
                if (transcript.endedByGemini) VaaniStatusPill(text = "AI Ended", tint = Color(0xFF4CAF50))
                Box(modifier = Modifier.weight(1f))
                AnimatedExpandChevron(expanded = expanded, contentDescription = if (expanded) "Hide transcript" else "Show transcript")
            }
            MorphExpandContent(expanded = expanded, label = "inline_transcript_expand") { isExpanded ->
                if (!isExpanded) {
                    if (preview != null) {
                        Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        Box(Modifier.fillMaxWidth())
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        if (transcript.lines.isEmpty()) {
                            Text("No spoken turns captured.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            transcript.lines.forEach { line -> TranscriptLineBubble(isGemini = line.speaker == SavedTranscriptSpeaker.GEMINI, text = line.text) }
                        }
                        if (onOpenTranscript != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = onOpenTranscript, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Open history") }
                            }
                        }
                    }
                }
            }
        }
    }
}
