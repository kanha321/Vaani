package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard

@Composable
internal fun ScheduleTimingStep(
    draft: ScheduleDraft,
    window: ScheduleWindowSelection,
    sims: List<ScheduledSim>,
    error: String?,
    onSimChange: (Int) -> Unit,
    onWindowChange: (ScheduleWindowSelection) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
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
            Text("Times are shown in ${draft.zoneId}.", style = MaterialTheme.typography.bodySmall)
        }
        ScheduleEditorSection("Calling SIM", Icons.Outlined.Phone) {
            when (sims.size) {
                0 -> VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No calling SIM is available.", modifier = Modifier.padding(12.dp))
                }
                1 -> Text("Using ${sims.single().label}", style = MaterialTheme.typography.bodyMedium)
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sims.forEach { sim ->
                            FilterChip(
                                selected = draft.subscriptionId == sim.subscriptionId,
                                onClick = { onSimChange(sim.subscriptionId) },
                                label = { Text(sim.label) }
                            )
                        }
                    }
                }
            }
        }
    }
}
