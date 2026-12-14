package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard

@Composable
internal fun ScheduleReviewStep(
    draft: ScheduleDraft,
    recipientName: String?,
    viewModel: ScheduledCallsViewModel,
    needsExactAlarmAccess: Boolean,
    checkingExactAlarmAccess: Boolean,
    needsNotificationAccess: Boolean,
    hasCallingSim: Boolean,
    feedback: String?,
    onAllowExactAlarms: () -> Unit,
    onAllowNotifications: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VaaniOutlinedCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReviewLine(Icons.Outlined.Person, "Recipient", recipientName ?: draft.number)
                ReviewLine(Icons.Outlined.Event, "Call window", formatScheduleTime(draft.startsAt, draft.zoneId))
                Text("Until ${formatScheduleTime(draft.endsAt, draft.zoneId)}", style = MaterialTheme.typography.bodySmall)
                Text("Goal", style = MaterialTheme.typography.labelLarge)
                Text(draft.goal, style = MaterialTheme.typography.bodyMedium)
                draft.taskStartAt?.let { start ->
                    val end = draft.taskEndAt?.let { " – " + formatScheduleTime(it, draft.zoneId) }.orEmpty()
                    Text("Time to discuss · ${formatScheduleTime(start, draft.zoneId)}$end")
                }
                Text(
                    "Saving authorizes one automatic call within this window.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        ScheduleAccessCard(
            needsExactAlarmAccess = needsExactAlarmAccess,
            needsNotificationAccess = needsNotificationAccess,
            onAllowExactAlarms = onAllowExactAlarms,
            onAllowNotifications = onAllowNotifications
        )
        if (checkingExactAlarmAccess) {
            Text("Checking exact alarm access…", style = MaterialTheme.typography.bodySmall)
        }
        if (!hasCallingSim) {
            Text(
                "A calling SIM is required before this schedule can be saved.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        DryRunAction(viewModel) {
            draft.copy(
                goal = draft.goal.trim(),
                allowedInfo = draft.allowedInfo.trim(),
                endCondition = draft.endCondition.trim(),
                voicemail = draft.voicemail.trim()
            )
        }
    }
}

@Composable
private fun ReviewLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
