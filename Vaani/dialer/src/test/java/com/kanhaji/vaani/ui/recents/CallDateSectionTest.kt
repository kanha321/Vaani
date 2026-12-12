package com.kanhaji.vaani.ui.recents

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class CallDateSectionTest {

    @Test
    fun groupCallsByDate_callsOnMultipleDays_preservesDateAndEntryOrder() {
        // Arrange
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 12)
        fun entry(id: Long, date: LocalDate) = CallLogEntry(
            id = id,
            number = "$id",
            direction = CallDirection.INCOMING,
            timestampMs = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            durationSeconds = 10
        )
        val calls = listOf(entry(3, today), entry(2, today), entry(1, today.minusDays(1)))

        // Act
        val groups = groupCallsByDate(calls, zone)

        // Assert
        assertThat(groups.map { it.date }).containsExactly(today, today.minusDays(1)).inOrder()
        assertThat(groups.first().entries.map { it.id }).containsExactly(3L, 2L).inOrder()
    }

    @Test
    fun callDateSectionLabel_todayAndYesterday_usesRelativeLabels() {
        // Arrange
        val today = LocalDate.of(2026, 12, 12)

        // Act
        val todayLabel = callDateSectionLabel(today, today)
        val yesterdayLabel = callDateSectionLabel(today.minusDays(1), today)

        // Assert
        assertThat(todayLabel).isEqualTo("Today")
        assertThat(yesterdayLabel).isEqualTo("Yesterday")
    }
}
