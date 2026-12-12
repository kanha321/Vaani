package com.kanhaji.vaani.ui.recents

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptLine
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallLogRepository
import com.kanhaji.vaani.testutil.FakeCallRecordingRepository
import com.kanhaji.vaani.testutil.FakeCallTranscriptRepository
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
    fun setTextSearchEnabled_keypadOpenedAndClosed_restoresTextQuery() = runTest {
        val first = CallLogEntry(1L, number = "111", direction = CallDirection.MISSED, timestampMs = 2L, durationSeconds = 0L)
        val second = CallLogEntry(2L, number = "222", direction = CallDirection.MISSED, timestampMs = 1L, durationSeconds = 0L)
        val vm = RecentsViewModel(FakeCallLogRepository(listOf(first, second)), FakeCallController())

        vm.uiState.test {
            awaitItem()
            vm.updateQuery("111")
            assertThat(expectMostRecentItem().entries).containsExactly(first)

            vm.setTextSearchEnabled(false)
            assertThat(expectMostRecentItem().entries).containsExactly(first, second).inOrder()

            vm.setTextSearchEnabled(true)
            val restored = expectMostRecentItem()
            assertThat(restored.entries).containsExactly(first)
            assertThat(restored.query).isEqualTo("111")
        }
    }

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
        vm.stageDelete(entry)
        vm.commitDelete(entry)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // Assert
        assertThat(repo.deletedRowIds).containsExactly(listOf(10L, 11L))
        assertThat(repo.calls.value).isEmpty()
    }

    @Test
    fun savedTranscript_matchingCallNumberAndWindow_linksSessionIdInRecentsState() = runTest {
        val entry = CallLogEntry(5L, number = "+91 98765 43210", direction = CallDirection.INCOMING, timestampMs = 100_000L, durationSeconds = 60L)
        val repo = FakeCallLogRepository(listOf(entry))
        val transcriptRepo = FakeCallTranscriptRepository().apply {
            saveSession(
                SavedCallTranscript(
                    sessionId = "sess-42",
                    callId = "c5",
                    number = "9876543210",
                    contactName = "Rohan",
                    startedAtMs = 110_000L,
                    endedAtMs = 150_000L,
                    lines = listOf(SavedTranscriptLine(1L, SavedTranscriptSpeaker.CALLER, "Hello", 111_000L))
                )
            )
        }
        val recRepo = FakeCallRecordingRepository().apply {
            saveRecording(SavedCallRecording("rec-42", "c5", "9876543210", "Rohan", 112_000L, 150_000L, 38L, "/tmp/x.m4a", 512L, callLogId = 5L))
        }
        val vm = RecentsViewModel(repo, FakeCallController(), transcriptRepo, recRepo)

        vm.uiState.test {
            val state = expectMostRecentItem()
            assertThat(state.transcriptMatches[5L]?.sessionId).isEqualTo("sess-42")
            assertThat(state.transcriptMatches[5L]?.lines).hasSize(1)
            assertThat(state.recordingMatches[5L]?.id).isEqualTo("rec-42")
        }
    }

    @Test
    fun adjacentMissedAndAnsweredCalls_attachesArtifactsOnlyToAnsweredCall() = runTest {
        val missed = CallLogEntry(1L, number = "+91 98765 43210", direction = CallDirection.MISSED, timestampMs = 95_000L, durationSeconds = 0L)
        val answered = CallLogEntry(2L, number = "+91 98765 43210", direction = CallDirection.INCOMING, timestampMs = 110_000L, durationSeconds = 40L)
        val repo = FakeCallLogRepository(listOf(answered, missed))
        val transcriptRepo = FakeCallTranscriptRepository().apply {
            saveSession(
                SavedCallTranscript(
                    sessionId = "sess-2",
                    callId = "c2",
                    number = "9876543210",
                    contactName = "Rohan",
                    startedAtMs = 112_000L,
                    endedAtMs = 148_000L,
                    lines = emptyList()
                )
            )
        }
        val recRepo = FakeCallRecordingRepository().apply {
            saveRecording(SavedCallRecording("rec-2", "c2", "9876543210", "Rohan", 111_000L, 149_000L, 38L, "/tmp/y.m4a", 1024L, callLogId = 2L))
        }
        val vm = RecentsViewModel(repo, FakeCallController(), transcriptRepo, recRepo)

        vm.uiState.test {
            val state = expectMostRecentItem()
            assertThat(state.transcriptMatches).doesNotContainKey(1L)
            assertThat(state.recordingMatches).doesNotContainKey(1L)
            assertThat(state.transcriptMatches[2L]?.sessionId).isEqualTo("sess-2")
            assertThat(state.recordingMatches[2L]?.id).isEqualTo("rec-2")
        }
    }

    @Test
    fun stageDeleteAndRestore_addsEntryBackWithoutDeletingFromRepository() = runTest {
        val e1 = CallLogEntry(10L, rowIds = listOf(10L), number = "999", displayName = "Amit", direction = CallDirection.INCOMING, timestampMs = 5000L, durationSeconds = 12L)
        val e2 = CallLogEntry(20L, rowIds = listOf(20L), number = "888", displayName = "Neha", direction = CallDirection.OUTGOING, timestampMs = 4000L, durationSeconds = 20L)
        val repo = FakeCallLogRepository(listOf(e1, e2))
        val vm = RecentsViewModel(repo, FakeCallController())

        vm.uiState.test {
            awaitItem()
            vm.stageDelete(e1)
            val staged = expectMostRecentItem()
            assertThat(staged.entries.map { it.id }).containsExactly(20L)
            assertThat(repo.deletedRowIds).isEmpty()

            vm.restoreDeleted(e1)
            val restored = expectMostRecentItem()
            assertThat(restored.entries.map { it.id }).containsExactly(10L, 20L).inOrder()

            // Even after restore, committing e1 is a safe no-op because it was un-staged.
            vm.commitDelete(e1)
            mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
            assertThat(repo.deletedRowIds).isEmpty()
        }
    }
}
