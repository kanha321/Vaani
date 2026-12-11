package com.kanhaji.vaani.ui.transcripts.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import com.kanhaji.vaani.ui.components.AnimatedExpandChevron
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniStatusPill
import com.kanhaji.vaani.ui.incall.components.TranscriptLineBubble

@Composable
fun TranscriptSessionCard(
    session: SavedCallTranscript,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = session.contactName?.takeIf { it.isNotBlank() } ?: session.number.ifBlank { "Unknown caller" }
    val durationSec = maxOf(0L, (session.endedAtMs - session.startedAtMs) / 1_000L)
    val whenText = DateUtils.getRelativeTimeSpanString(session.startedAtMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
    val meta = "$whenText · ${PhoneNumberUtils.formatCallDuration(durationSec)}"

    VaaniOutlinedCard(onClick = onToggleExpand, highlighted = expanded, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        VaaniStatusPill(text = "${session.lines.size} turns")
                        if (session.endedByGemini) VaaniStatusPill(text = "AI Ended", tint = Color(0xFF4CAF50))
                    }
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AnimatedExpandChevron(expanded = expanded, contentDescription = if (expanded) "Collapse transcript" else "Expand transcript")
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete transcript", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ExpandableContent(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    session.lines.forEach { line ->
                        TranscriptLineBubble(isGemini = line.speaker == SavedTranscriptSpeaker.GEMINI, text = line.text)
                    }
                }
            }
        }
    }
}
