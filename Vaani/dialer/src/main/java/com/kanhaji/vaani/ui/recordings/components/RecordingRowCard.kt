package com.kanhaji.vaani.ui.recordings.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.ui.components.RecordingPlaybackProgress
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconButton
import com.kanhaji.vaani.ui.components.VaaniStatusPill
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

@Composable
fun RecordingRowCard(
    recording: SavedCallRecording,
    playback: RecordingPlaybackState,
    highlighted: Boolean,
    onTogglePlay: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var accessRestored by androidx.compose.runtime.remember(recording.id) { androidx.compose.runtime.mutableStateOf(false) }
    val requestAccess: (android.net.Uri) -> Unit = { uri ->
        accessRestored = android.provider.DocumentsContract.getTreeDocumentId(uri) ==
            android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(recording.filePath)) &&
            com.kanhaji.vaani.data.SafRecordingStorage.takeFolderPermission(context, uri)
    }
    val isActive = playback.activeId == recording.id
    val isPlaying = isActive && playback.isPlaying
    val title = recording.contactName?.takeIf { it.isNotBlank() } ?: recording.number.ifBlank { "Unknown caller" }
    val whenText = DateUtils.getRelativeTimeSpanString(recording.startedAtMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val meta = "$whenText · ${PhoneNumberUtils.formatCallDuration(recording.durationSeconds)} · ${PhoneNumberUtils.formatFileSize(recording.sizeBytes)}"

    VaaniOutlinedCard(highlighted = highlighted || isActive, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isActive && playback.isPreparing) {
                    androidx.compose.foundation.layout.Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                } else {
                    VaaniOutlinedIconButton(
                        onClick = onTogglePlay,
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (recording.includesGemini) VaaniStatusPill(text = "Includes AI")
                    }
                    recording.storageStatus?.takeUnless { accessRestored && it == "Folder access needed" }?.let { status -> Text(status) }
                    if (!accessRestored && recording.storageStatus == "Folder access needed") {
                        val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
                            if (uri != null) requestAccess(uri)
                        }
                        androidx.compose.material3.TextButton({ pick.launch(android.net.Uri.parse(recording.filePath)) }) { Text("Restore folder access") }
                    }
                    Text(if (isActive && playback.isPreparing) "Loading recording…" else meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete recording", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            RecordingPlaybackProgress(
                visible = isActive && playback.durationMs > 0L,
                positionMs = playback.positionMs,
                durationMs = playback.durationMs,
                showTimeCounter = true
            )
        }
    }
}
