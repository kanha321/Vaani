package com.kanhaji.vaani.ui.recents

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript

@Composable
internal fun RecentCallInfoDialog(
    entry: CallLogEntry,
    recording: SavedCallRecording?,
    transcript: SavedCallTranscript?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        title = { Text("Call details") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                entry.displayName?.takeIf(String::isNotBlank)?.let { InfoDetail("Contact", it) }
                InfoDetail("Phone number", entry.number.ifBlank { "Private or unavailable" })
                entry.numberLabel?.takeIf(String::isNotBlank)?.let { InfoDetail("Number type", it) }
                InfoDetail("Direction", entry.direction.label())
                InfoDetail("Outcome", entry.outcome.ifBlank { "Unavailable" })
                InfoDetail(
                    "Date and time",
                    DateUtils.formatDateTime(
                        context,
                        entry.timestampMs,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME
                    )
                )
                InfoDetail("Duration", PhoneNumberUtils.formatCallDuration(entry.durationSeconds))
                InfoDetail("Calls on this day", entry.count.toString())
                InfoDetail("SIM", entry.simSlot.takeIf { it >= 0 }?.let { "SIM ${it + 1}" } ?: "Unavailable")
                entry.account.takeIf(String::isNotBlank)?.let { InfoDetail("Phone account", it) }
                RecordingDetails(recording)
                TranscriptDetails(transcript)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun RecordingDetails(recording: SavedCallRecording?) {
    if (recording == null) {
        InfoDetail("Recording", "Unavailable")
        return
    }
    InfoDetail(
        "Recording",
        "${PhoneNumberUtils.formatCallDuration(recording.durationSeconds)} · ${PhoneNumberUtils.formatFileSize(recording.sizeBytes)}"
    )
    if (recording.includesGemini) InfoDetail("Recording audio", "Includes Gemini")
    recording.storageStatus?.takeIf(String::isNotBlank)?.let { InfoDetail("Recording status", it) }
}

@Composable
private fun TranscriptDetails(transcript: SavedCallTranscript?) {
    if (transcript == null) {
        InfoDetail("Transcript", "Unavailable")
        return
    }
    InfoDetail("Transcript", "${transcript.lines.size} turns")
    InfoDetail("Call ended by Vaani", if (transcript.endedByGemini) "Yes" else "No")
}

@Composable
private fun InfoDetail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun CallDirection.label(): String = when (this) {
    CallDirection.INCOMING -> "Incoming"
    CallDirection.OUTGOING -> "Outgoing"
    CallDirection.MISSED -> "Missed"
    CallDirection.REJECTED -> "Declined"
    CallDirection.UNKNOWN -> "Unknown"
}
