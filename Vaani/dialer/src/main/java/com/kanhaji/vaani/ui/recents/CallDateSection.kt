package com.kanhaji.vaani.ui.recents

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.kanhaji.vaani.model.CallLogEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal data class CallDateGroup(
    val date: LocalDate,
    val entries: List<CallLogEntry>
)

internal fun groupCallsByDate(entries: List<CallLogEntry>, zone: ZoneId): List<CallDateGroup> =
    entries.groupBy { entry ->
        Instant.ofEpochMilli(entry.timestampMs).atZone(zone).toLocalDate()
    }.map { (date, calls) -> CallDateGroup(date, calls) }

internal fun callDateSectionLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

@Composable
internal fun CallDateSectionHeader(date: LocalDate, today: LocalDate) {
    Text(
        text = callDateSectionLabel(date, today),
        modifier = Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.titleSmall
    )
}
