package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class CallLogFilterTest {

    @Test fun groupByNumber_repeatedAttemptsAndPrivateCalls_keepCountsAndSeparatePrivateRows() {
        fun attempt(id: Long, key: String) = CallLogEntry(id, number = key, direction = CallDirection.OUTGOING, timestampMs = id, durationSeconds = 0)
        val cards = CallLogFilter.groupByNumber(listOf(attempt(5, "+441234567890"), attempt(4, ""),
            attempt(3, "+441234567890"), attempt(2, ""), attempt(1, "+331234567890")))
        assertThat(cards.map { it.count }).containsExactly(2, 1, 1, 1).inOrder()
        assertThat(cards.first().rowIds).containsExactly(5L)
    }

    @Test
    fun groupByDateAndConsecutiveNumber_sameNumberOnDifferentDays_countsPerDay() {
        // Arrange
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 12)
        fun call(id: Long, date: LocalDate) = CallLogEntry(
            id = id,
            number = "5551234",
            direction = CallDirection.OUTGOING,
            timestampMs = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            durationSeconds = 20
        )
        val calls = listOf(call(3, today), call(2, today), call(1, today.minusDays(1)))

        // Act
        val groups = CallLogFilter.groupByDateAndConsecutiveNumber(calls, zone)

        // Assert
        assertThat(groups.map { it.count }).containsExactly(2, 1).inOrder()
        assertThat(groups.map { it.id }).containsExactly(3L, 1L).inOrder()
    }

    @Test
    fun groupByDateAndConsecutiveNumber_sameNumberInterrupted_startsNewCount() {
        // Arrange
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 12)
        fun call(id: Long, number: String, hour: Int) = CallLogEntry(
            id = id,
            number = number,
            direction = CallDirection.OUTGOING,
            timestampMs = today.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
            durationSeconds = 20
        )
        val calls = listOf(
            call(5, "111", 12),
            call(4, "111", 11),
            call(3, "222", 10),
            call(2, "111", 9)
        )

        // Act
        val groups = CallLogFilter.groupByDateAndConsecutiveNumber(calls, zone)

        // Assert
        assertThat(groups.map { it.number }).containsExactly("111", "222", "111").inOrder()
        assertThat(groups.map { it.count }).containsExactly(2, 1, 1).inOrder()
    }

    @Test
    fun collapseDuplicateEntries_withDuplicateOemRows_mergesIntoSingleEntry() {
        // Arrange
        val entries = listOf(
            CallLogEntry(id = 10L, number = "+919876543210", displayName = null, direction = CallDirection.MISSED, timestampMs = 10_000L, durationSeconds = 0L),
            CallLogEntry(id = 11L, number = "9876543210", displayName = "Alice", direction = CallDirection.MISSED, timestampMs = 10_400L, durationSeconds = 0L),
            CallLogEntry(id = 12L, number = "5551234", displayName = "Bob", direction = CallDirection.OUTGOING, timestampMs = 5_000L, durationSeconds = 42L)
        )

        // Act
        val collapsed = CallLogFilter.collapseDuplicateEntries(entries)

        // Assert
        assertThat(collapsed).hasSize(2)
        assertThat(collapsed[0].rowIds).containsExactly(11L, 10L)
        assertThat(collapsed[0].displayName).isEqualTo("Alice")
    }

    @Test
    fun filter_withMissedFilter_includesMissedAndRejectedOnly() {
        // Arrange
        val entries = listOf(
            CallLogEntry(id = 1L, number = "111", direction = CallDirection.MISSED, timestampMs = 3000L, durationSeconds = 0L),
            CallLogEntry(id = 2L, number = "222", direction = CallDirection.REJECTED, timestampMs = 2000L, durationSeconds = 0L),
            CallLogEntry(id = 3L, number = "333", direction = CallDirection.INCOMING, timestampMs = 1000L, durationSeconds = 12L)
        )

        // Act
        val result = CallLogFilter.filter(entries, CallHistoryFilter.MISSED, "")

        // Assert
        assertThat(result.map { it.id }).containsExactly(1L, 2L).inOrder()
    }
}
