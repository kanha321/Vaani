package com.kanhaji.vaani.data

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptLine
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.testutil.TestDispatchers
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class FileCallTranscriptRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleSession(id: String, startedAtMs: Long, endedByGemini: Boolean = false) = SavedCallTranscript(
        sessionId = id,
        callId = "call-$id",
        number = "+919876543210",
        contactName = "Rajat",
        startedAtMs = startedAtMs,
        endedAtMs = startedAtMs + 20_000L,
        endedByGemini = endedByGemini,
        lines = listOf(
            SavedTranscriptLine(1L, SavedTranscriptSpeaker.CALLER, "Hello there", startedAtMs + 1_000L),
            SavedTranscriptLine(2L, SavedTranscriptSpeaker.GEMINI, "Hi Rajat!", startedAtMs + 2_000L)
        )
    )

    @Test
    fun saveReloadDeleteAndClear_persistsToJsonNewestFirst() = runTest {
        val file = File(tempFolder.root, "transcripts.json")
        val dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler))
        val repo = FileCallTranscriptRepository(file, dispatchers)

        repo.saveSession(sampleSession("older", 10_000L))
        repo.saveSession(sampleSession("newer", 20_000L, endedByGemini = true))

        assertThat(repo.sessions.value.map { it.sessionId }).containsExactly("newer", "older").inOrder()
        assertThat(repo.sessions.value.first().endedByGemini).isTrue()

        val reloaded = FileCallTranscriptRepository(file, dispatchers)
        assertThat(reloaded.sessions.value.map { it.sessionId }).containsExactly("newer", "older").inOrder()

        reloaded.deleteSession("older")
        assertThat(reloaded.sessions.value.map { it.sessionId }).containsExactly("newer")

        reloaded.clearAll()
        assertThat(reloaded.sessions.value).isEmpty()
    }

    @Test
    fun saveSession_beforeInitialLoadFinishes_keepsExistingSessions() = runTest {
        val file = File(tempFolder.root, "deferred-transcripts.json")
        val dispatchers = TestDispatchers(StandardTestDispatcher(testScheduler))
        FileCallTranscriptRepository(file, dispatchers).saveSession(sampleSession("existing", 1000L))
        val repo = FileCallTranscriptRepository(file, dispatchers)
        assertThat(repo.sessions.value).isEmpty()

        repo.saveSession(sampleSession("new", 2000L))

        assertThat(repo.sessions.value.map { it.sessionId }).containsExactly("new", "existing").inOrder()
    }

    @Test
    fun readInitial_corruptJsonFile_recoversCleanlyWithEmptyList() = runTest {
        val file = File(tempFolder.root, "corrupt.json").apply { writeText("{not-valid-json") }
        val repo = FileCallTranscriptRepository(file, TestDispatchers(UnconfinedTestDispatcher(testScheduler)))

        assertThat(repo.sessions.value).isEmpty()
    }
}
