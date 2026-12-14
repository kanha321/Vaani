package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniStatusPill
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun ScheduleCallExpandedContent(
    call: ScheduledCall,
    viewModel: ScheduledCallsViewModel,
    working: Boolean,
    onCallNow: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit
) {
    val draft = call.draft
    val history = remember(call.id) { viewModel.events(call.id) }
    val events by history.collectAsStateWithLifecycle(emptyList())
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        draft.taskStartAt?.let { start ->
            val end = draft.taskEndAt?.let { " – " + formatScheduleTime(it, draft.zoneId) }.orEmpty()
            ScheduleDetail("Time to discuss", formatScheduleTime(start, draft.zoneId) + end)
        }
        call.progress.retryAt?.let { ScheduleDetail("Next retry", formatScheduleTime(it, draft.zoneId)) }
        if (call.status in com.kanhaji.vaani.domain.scheduling.ScheduledContinuation.waiting) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VaaniOutlinedButton(onClick = { viewModel.markHandled(call) }, enabled = !working) { Text("Mark handled") }
                VaaniOutlinedButton(onClick = onCancel, enabled = !working) { Text("Cancel task") }
            }
            if (call.origin == CallTaskOrigin.IMMEDIATE) {
                VaaniOutlinedButton(onClick = onCallNow, enabled = !working) { Text("Retry with Vaani") }
            }
        }
        if (draft.allowedInfo.isNotBlank()) {
            ScheduleDetail("Facts Vaani may share", draft.allowedInfo)
        }
        if (draft.endCondition.isNotBlank()) {
            ScheduleDetail("Finish when", draft.endCondition)
        }
        if (draft.voicemail.isNotBlank()) {
            ScheduleDetail("Voicemail", draft.voicemail)
        }
        if (call.origin == CallTaskOrigin.SCHEDULED) {
            Text(
                "${draft.maxAttempts} automated ${if (draft.maxAttempts == 1) "attempt" else "attempts"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (events.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ACTIVITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                events.forEach { event ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VaaniStatusPill(event.status.label(), tint = event.status.tint())
                        Text(
                            formatScheduleTime(event.timestamp, draft.zoneId),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        if (call.status.canManage) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (call.status == com.kanhaji.vaani.model.scheduling.ScheduleStatus.DUE) {
                    VaaniOutlinedButton(onClick = onCallNow, enabled = !working) { Text("Call now") }
                }
                VaaniOutlinedButton(onClick = onEdit, enabled = !working) { Text("Edit") }
                VaaniOutlinedButton(
                    onClick = onCancel,
                    enabled = !working,
                    accentColor = MaterialTheme.colorScheme.error
                ) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun ScheduleDetail(title: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
