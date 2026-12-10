package com.kanhaji.vaani.ui.recordings.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

@Composable
fun RecordingRowCard(
    recording: SavedCallRecording,
    playback: RecordingPlaybackState,
    highlighted: Boolean,
    onTogglePlay: () -> Unit,
    onDelete: () -> Unit
) {
    val isActive = playback.activeId == recording.id
    val isPlaying = isActive && playback.isPlaying
    val title = recording.contactName?.takeIf { it.isNotBlank() } ?: recording.number.ifBlank { "Unknown caller" }
    val whenText = DateUtils.getRelativeTimeSpanString(recording.startedAtMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val sizeLabel = PhoneNumberUtils.formatFileSize(recording.sizeBytes)
    val meta = "$whenText · ${PhoneNumberUtils.formatCallDuration(recording.durationSeconds)} · $sizeLabel"

    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = if (highlighted) 4.dp else 2.dp,
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalIconButton(onClick = onTogglePlay) {
                    Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (recording.includesGemini) {
                        Text("Includes Gemini AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete recording")
                }
            }
            if (isActive && playback.durationMs > 0L) {
                val progress = (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "${PhoneNumberUtils.formatCallDuration(playback.positionMs / 1_000L)} / ${PhoneNumberUtils.formatCallDuration(playback.durationMs / 1_000L)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
