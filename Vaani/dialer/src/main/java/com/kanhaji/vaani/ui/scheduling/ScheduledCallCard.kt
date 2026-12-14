package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniStatusPill
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun formatScheduleTime(epoch: Long, zone: String): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epoch).atZone(ZoneId.of(zone)))

internal fun formatScheduleWindow(call: ScheduledCall): String {
    val zone = ZoneId.of(call.draft.zoneId)
    val start = Instant.ofEpochMilli(call.draft.startsAt).atZone(zone)
    val end = Instant.ofEpochMilli(call.draft.endsAt).atZone(zone)
    val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val timeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val startDate = dateFormatter.format(start)
    val endDate = dateFormatter.format(end)
    return if (startDate == endDate) {
        "$startDate · ${timeFormatter.format(start)}–${timeFormatter.format(end)}"
    } else {
        "${formatScheduleTime(call.draft.startsAt, zone.id)} – ${formatScheduleTime(call.draft.endsAt, zone.id)}"
    }
}

@Composable
internal fun ScheduledCallCard(
    call: ScheduledCall,
    recipientName: String?,
    viewModel: ScheduledCallsViewModel,
    expanded: Boolean,
    working: Boolean,
    onExpand: () -> Unit,
    onEdit: () -> Unit
) {
    var confirm by remember { mutableStateOf(false) }
    val draft = call.draft
    val recipient = recipientName?.takeIf(String::isNotBlank) ?: draft.number

    VaaniOutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onExpand,
        highlighted = expanded
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(recipient, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                VaaniStatusPill(call.status.label(), tint = call.status.tint())
            }
            Text(
                if (call.origin == CallTaskOrigin.IMMEDIATE) {
                    call.createdAt?.let { "Call now · ${formatScheduleTime(it, draft.zoneId)}" } ?: "Call now"
                } else formatScheduleWindow(call),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
            ExpandableContent(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "GOAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(draft.goal)
                    }
                    ScheduleCallExpandedContent(
                        call = call,
                        viewModel = viewModel,
                        working = working,
                        onCallNow = { confirm = true },
                        onEdit = onEdit,
                        onCancel = { viewModel.cancel(call) }
                    )
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (call.origin == CallTaskOrigin.IMMEDIATE) "Retry this task?" else "Place this call?") },
            text = { Text("Call $recipient now using the selected SIM.") },
            confirmButton = {
                TextButton(
                    onClick = { confirm = false; viewModel.dial(call) },
                    enabled = !working
                ) { Text("Call") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Back") } }
        )
    }
}
