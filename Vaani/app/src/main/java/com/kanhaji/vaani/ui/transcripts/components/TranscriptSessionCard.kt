package com.kanhaji.vaani.ui.transcripts.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import com.kanhaji.vaani.ui.incall.components.TranscriptLineBubble

@Composable
fun TranscriptSessionCard(
    session: SavedCallTranscript,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onDelete: () -> Unit
) {
    val title = session.contactName?.takeIf { it.isNotBlank() } ?: session.number.ifBlank { "Unknown caller" }
    val durationSec = maxOf(0L, (session.endedAtMs - session.startedAtMs) / 1_000L)
    val whenText = DateUtils.getRelativeTimeSpanString(session.startedAtMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val meta = "$whenText · ${PhoneNumberUtils.formatCallDuration(durationSec)} · ${session.lines.size} turns"

    Surface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (session.endedByGemini) {
                        Text("Ended by Gemini", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete transcript")
                }
            }
            if (expanded) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    session.lines.forEach { line ->
                        TranscriptLineBubble(isGemini = line.speaker == SavedTranscriptSpeaker.GEMINI, text = line.text)
                    }
                }
            }
        }
    }
}
