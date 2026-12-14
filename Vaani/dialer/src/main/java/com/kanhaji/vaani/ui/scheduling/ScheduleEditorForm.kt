package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.scheduling.OutboundPrompt
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import java.time.ZoneId

@Composable
internal fun ScheduleEditorForm(
    draft: ScheduleDraft,
    sims: List<ScheduledSim>,
    window: ScheduleWindowSelection,
    zone: ZoneId,
    preview: Boolean,
    formError: String?,
    feedback: String?,
    viewModel: ScheduledCallsViewModel,
    allowDryRun: Boolean,
    onDraftChange: (ScheduleDraft) -> Unit,
    onWindowChange: (ScheduleWindowSelection) -> Unit,
    onTogglePreview: () -> Unit
) {
    val promptDraft = draft.copy(
        goal = draft.goal.trim(),
        allowedInfo = draft.allowedInfo.trim(),
        endCondition = draft.endCondition.trim(),
        voicemail = draft.voicemail.trim()
    )
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScheduleEditorSection("Destination", Icons.Outlined.Call) {
            ScheduleField("Phone number", draft.number, { onDraftChange(draft.copy(number = it)) }, limit = 32)
            ContactNumberAction(onNumber = { onDraftChange(draft.copy(number = it)) })
            Text("Calling SIM", style = MaterialTheme.typography.labelLarge)
            when (sims.size) {
                0 -> Text("No calling SIM is available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                1 -> Text("Using ${sims.single().label}", style = MaterialTheme.typography.bodyMedium)
                else -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sims.forEach { account ->
                        FilterChip(
                            selected = draft.subscriptionId == account.subscriptionId,
                            onClick = { onDraftChange(draft.copy(subscriptionId = account.subscriptionId)) },
                            label = { Text(account.label) }
                        )
                    }
                }
            }
        }
        ScheduleEditorSection("Call window", Icons.Outlined.CalendarMonth) {
            ScheduleDateTimeField("Starts", window.startDate, window.startTime, {
                onWindowChange(window.copy(startDate = it))
            }, {
                onWindowChange(window.copy(startTime = it))
            })
            ScheduleDateTimeField("Ends", window.endDate, window.endTime, {
                onWindowChange(window.copy(endDate = it))
            }, {
                onWindowChange(window.copy(endTime = it))
            })
            Text("Time zone · ${zone.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ScheduleEditorSection("Vaani's task", Icons.Outlined.AutoAwesome) {
            Text("Saving authorizes one automatic call during this window.", style = MaterialTheme.typography.bodySmall)
            ScheduleField("Goal", draft.goal, { onDraftChange(draft.copy(goal = it)) }, minLines = 2)
            ScheduleField("Facts Vaani may share", draft.allowedInfo, {
                onDraftChange(draft.copy(allowedInfo = it))
            }, minLines = 2)
            ScheduleField("When to finish", draft.endCondition, {
                onDraftChange(draft.copy(endCondition = it))
            }, minLines = 2)
            ScheduleTaskTimeField(draft, onDraftChange)
            ScheduleField("Voicemail message (optional)", draft.voicemail, {
                onDraftChange(draft.copy(voicemail = it))
            }, minLines = 2)
        }
        ScheduleEditorSection("Call limits", Icons.Outlined.Tune) {
            Text("Maximum automated attempts", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..3).forEach { count ->
                    FilterChip(
                        selected = draft.maxAttempts == count,
                        onClick = { onDraftChange(draft.copy(maxAttempts = count)) },
                        label = { Text("$count") }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Allow quiet hours", fontWeight = FontWeight.Medium)
                    Text(
                        "Permit calls before 9 a.m. or after 9 p.m.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = draft.overrideQuietHours,
                    onCheckedChange = { onDraftChange(draft.copy(overrideQuietHours = it)) }
                )
            }
        }
        ScheduleEditorSection("Review", Icons.Outlined.AutoAwesome) {
            VaaniOutlinedButton(onClick = onTogglePreview, modifier = Modifier.fillMaxWidth()) {
                Text(if (preview) "Hide prompt preview" else "Preview Vaani's prompt")
            }
            if (preview) {
                Text(
                    OutboundPrompt.build(promptDraft),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp)
                )
            }
            if (allowDryRun) DryRunAction(viewModel) { promptDraft }
            (formError ?: feedback)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
