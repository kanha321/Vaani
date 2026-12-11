package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun formatScheduleTime(epoch: Long, zone: String): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epoch).atZone(ZoneId.of(zone)))

@Composable
internal fun ScheduledCallCard(
    call: ScheduledCall,
    viewModel: ScheduledCallsViewModel,
    expanded: Boolean,
    working: Boolean,
    onExpand: () -> Unit,
    onEdit: () -> Unit
) {
    var confirm by remember { mutableStateOf(false) }
    val draft = call.draft
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth(), onClick = onExpand) {
        Column(Modifier.padding(14.dp)) {
            Text(draft.number, style = MaterialTheme.typography.titleMedium)
            Text(call.status.label(), style = MaterialTheme.typography.labelLarge)
            Text(formatScheduleTime(draft.startsAt, draft.zoneId))
            Text(draft.goal, maxLines = if (expanded) Int.MAX_VALUE else 2)
            if (expanded) {
                val history = remember(call.id) { viewModel.events(call.id) }
                val events by history.collectAsStateWithLifecycle(emptyList())
                Text("Ends ${formatScheduleTime(draft.endsAt, draft.zoneId)}")
                events.forEach { event ->
                    Text("${event.status.label()} · ${formatScheduleTime(event.timestamp, draft.zoneId)}")
                }
            }
            if (call.status == ScheduleStatus.AUTO_PENDING || call.status == ScheduleStatus.PENDING || call.status == ScheduleStatus.DUE) {
                Row {
                    if (call.status == ScheduleStatus.DUE) {
                        TextButton(enabled = !working, onClick = { confirm = true }) { Text("Call now") }
                    }
                    TextButton(enabled = !working, onClick = onEdit) { Text("Edit") }
                    TextButton(enabled = !working, onClick = { viewModel.cancel(call) }) { Text("Cancel") }
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Place this call?") },
        text = { Text("Call ${draft.number} now using the scheduled SIM.") },
        confirmButton = { TextButton(onClick = { confirm = false; viewModel.dial(call) }) { Text("Call") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Back") } }
    )
}

private fun ScheduleStatus.label(): String = when (this) {
    ScheduleStatus.AUTO_PENDING -> "Scheduled to dial automatically"
    ScheduleStatus.AUTO_DIALED -> "Automatic dial requested"
    ScheduleStatus.PENDING -> "Reminder"
    ScheduleStatus.DUE -> "Ready to call"
    ScheduleStatus.CANCELLED -> "Cancelled"
    ScheduleStatus.EXPIRED -> "Expired"
    ScheduleStatus.TELECOM_VERIFIED -> "Call verified by Telecom"
    ScheduleStatus.MANUALLY_DIALED -> "Manual dial requested"
    ScheduleStatus.REVIEW_REQUIRED -> "Check Recents before dialing again"
}
