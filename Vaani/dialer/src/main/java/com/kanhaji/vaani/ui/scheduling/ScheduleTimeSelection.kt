package com.kanhaji.vaani.ui.scheduling

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

internal data class ScheduleWindowSelection(
    val startDate: String,
    val startTime: String,
    val endDate: String,
    val endTime: String
)

internal fun scheduleLocalDateTime(epochMillis: Long, zone: ZoneId) =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime()

internal fun resolveScheduleTime(
    date: String,
    time: String,
    zone: ZoneId,
    originalEpochMillis: Long?
): Long? = try {
    val selected = LocalDate.parse(date).atTime(LocalTime.parse(time))
    val original = originalEpochMillis?.let { scheduleLocalDateTime(it, zone) }
    if (selected == original) {
        originalEpochMillis
    } else {
        zone.rules.getValidOffsets(selected).singleOrNull()?.let(selected::toInstant)?.toEpochMilli()
    }
} catch (_: DateTimeException) {
    null
}
