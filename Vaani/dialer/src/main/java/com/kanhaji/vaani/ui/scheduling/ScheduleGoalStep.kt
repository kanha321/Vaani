package com.kanhaji.vaani.ui.scheduling

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton

@Composable
internal fun ScheduleGoalStep(draft: ScheduleDraft, onDraftChange: (ScheduleDraft) -> Unit) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScheduleEditorSection("What should Vaani do?", Icons.Outlined.AutoAwesome) {
            Text("The suggested goal is ready to use or change.", style = MaterialTheme.typography.bodySmall)
            ScheduleField("Call goal", draft.goal, { onDraftChange(draft.copy(goal = it)) }, minLines = 3)
            ScheduleTaskTimeField(draft, onDraftChange)
            VaaniOutlinedButton(onClick = { showDetails = !showDetails }) {
                Text(if (showDetails) "Hide optional details" else "Add optional details")
            }
            AnimatedVisibility(visible = showDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScheduleField("Facts Vaani may share", draft.allowedInfo, {
                        onDraftChange(draft.copy(allowedInfo = it))
                    }, minLines = 2)
                    ScheduleField("When to finish", draft.endCondition, {
                        onDraftChange(draft.copy(endCondition = it))
                    }, minLines = 2)
                    ScheduleField("Voicemail message", draft.voicemail, {
                        onDraftChange(draft.copy(voicemail = it))
                    }, minLines = 2)
                }
            }
        }
        ScheduleEditorSection("Call preferences", Icons.Outlined.Tune) {
            Text("Defaults are one attempt and normal calling hours.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..3).forEach { count ->
                    FilterChip(
                        selected = draft.maxAttempts == count,
                        onClick = { onDraftChange(draft.copy(maxAttempts = count)) },
                        label = { Text("$count ${if (count == 1) "attempt" else "attempts"}") }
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
    }
}
