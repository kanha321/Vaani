package com.kanhaji.vaani.ui.recents

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallLogRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecentsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun selectFilter_missedSelected_showsOnlyMissedAndRejectedCalls() = runTest {
        // Arrange
        val repo = FakeCallLogRepository(
            listOf(
                CallLogEntry(1L, number = "111", direction = CallDirection.MISSED, timestampMs = 2000L, durationSeconds = 0L),
                CallLogEntry(2L, number = "222", direction = CallDirection.OUTGOING, timestampMs = 1000L, durationSeconds = 25L)
            )
        )
        val controller = FakeCallController()
        val vm = RecentsViewModel(repo, controller)

        // Act & Assert
        vm.uiState.test {
            awaitItem()
            vm.selectFilter(CallHistoryFilter.MISSED)
            val filtered = expectMostRecentItem()
            assertThat(filtered.entries.map { it.id }).containsExactly(1L)
        }
    }

    @Test
    fun deleteEntry_validEntry_deletesUnderlyingRowIds() = runTest {
        // Arrange
        val entry = CallLogEntry(10L, rowIds = listOf(10L, 11L), number = "999", direction = CallDirection.INCOMING, timestampMs = 5000L, durationSeconds = 12L)
        val repo = FakeCallLogRepository(listOf(entry))
        val controller = FakeCallController()
        val vm = RecentsViewModel(repo, controller)

        // Act
        vm.deleteEntry(entry)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Assert
        assertThat(repo.deletedRowIds).containsExactly(listOf(10L, 11L))
        assertThat(repo.calls.value).isEmpty()
    }
}
