package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconBox
import com.kanhaji.vaani.ui.components.VaaniStatusPill

@Composable
internal fun ScheduleOverviewCard() {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VaaniOutlinedIconBox(icon = Icons.Outlined.CalendarMonth, size = 48.dp, iconSize = 24.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("A call with a plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Choose a time window and tell Vaani what to handle. One automatic call is authorized.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ScheduleAccessCard(
    needsExactAlarmAccess: Boolean,
    needsNotificationAccess: Boolean,
    onAllowExactAlarms: () -> Unit,
    onAllowNotifications: () -> Unit
) {
    if (!needsExactAlarmAccess && !needsNotificationAccess) return
    VaaniOutlinedCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Finish setup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (needsExactAlarmAccess) {
                ScheduleAccessRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Exact alarms",
                    description = "Needed to notify you within the selected call window.",
                    action = "Allow",
                    onClick = onAllowExactAlarms
                )
            }
            if (needsNotificationAccess) {
                ScheduleAccessRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Notifications",
                    description = "Needed to show call reminders.",
                    action = "Allow",
                    onClick = onAllowNotifications
                )
            }
        }
    }
}

@Composable
private fun ScheduleAccessRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    action: String,
    onClick: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        VaaniOutlinedIconBox(icon = icon, size = 38.dp, iconSize = 19.dp, tint = MaterialTheme.colorScheme.tertiary)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        VaaniOutlinedButton(onClick = onClick, active = true) { Text(action) }
    }
}

@Composable
internal fun ScheduleListHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("Your schedule", style = MaterialTheme.typography.titleLarge)
        VaaniStatusPill("$count ${if (count == 1) "call" else "calls"}")
    }
}

@Composable
internal fun ScheduleEmptyState(onAdd: () -> Unit) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VaaniOutlinedIconBox(icon = Icons.Outlined.CalendarMonth, size = 48.dp, iconSize = 24.dp)
            Text("Nothing scheduled yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Add a call with a time window and a clear goal for Vaani.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            VaaniOutlinedButton(onClick = onAdd, active = true) { Text("Schedule a call") }
        }
    }
}

@Composable
internal fun ScheduleFeedback(feedback: String?) {
    feedback?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}
