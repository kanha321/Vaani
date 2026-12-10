package com.kanhaji.vaani.ui.recents.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.CallHistoryFilter

@Composable
fun RecentsFilterChips(
    selected: CallHistoryFilter,
    onSelect: (CallHistoryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selected == CallHistoryFilter.ALL,
            onClick = { onSelect(CallHistoryFilter.ALL) },
            label = { Text("All") }
        )
        FilterChip(
            selected = selected == CallHistoryFilter.MISSED,
            onClick = { onSelect(CallHistoryFilter.MISSED) },
            label = { Text("Missed") }
        )
        FilterChip(
            selected = selected == CallHistoryFilter.INCOMING,
            onClick = { onSelect(CallHistoryFilter.INCOMING) },
            label = { Text("Incoming") }
        )
        FilterChip(
            selected = selected == CallHistoryFilter.OUTGOING,
            onClick = { onSelect(CallHistoryFilter.OUTGOING) },
            label = { Text("Outgoing") }
        )
    }
}
