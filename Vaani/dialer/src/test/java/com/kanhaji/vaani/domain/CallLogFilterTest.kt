package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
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
