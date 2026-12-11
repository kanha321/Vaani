package com.kanhaji.vaani.data

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.CallRecordingStorageBridge
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.testutil.TestDispatchers
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class FileCallRecordingRepositoryTest {

    @get:Rule val tempFolder = TemporaryFolder()
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun saveReloadDeleteAndClear_removesUnderlyingAudioFiles() = runTest {
        val index = File(tempFolder.root, "recordings.json")
        val audioDir = File(tempFolder.root, "audio")
        val dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler))
        val repo = FileCallRecordingRepository(index, audioDir, dispatchers)

        val f1 = repo.createOutputFile("s1").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val f2 = repo.createOutputFile("s2").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        repo.saveRecording(SavedCallRecording("s1", "c1", "111", "Rajat", 1_000L, 5_000L, 4L, f1.absolutePath, 3L))
        repo.saveRecording(SavedCallRecording("s2", "c2", "222", null, 2_000L, 8_000L, 6L, f2.absolutePath, 3L, includesGemini = true))

        val reloaded = FileCallRecordingRepository(index, audioDir, dispatchers)
        assertThat(reloaded.recordings.value.map { it.id }).containsExactly("s2", "s1").inOrder()

        reloaded.deleteRecording("s1")
        assertThat(f1.exists()).isFalse()
        assertThat(f2.exists()).isTrue()

        reloaded.clearAll()
        assertThat(reloaded.recordings.value).isEmpty()
        assertThat(f2.exists()).isFalse()
    }

    @Test
    fun customStorageBridge_relocatesFileUriAndDelegatesExistsAndDelete() = runTest {
        val index = File(tempFolder.root, "recordings_saf.json")
        val audioDir = File(tempFolder.root, "audio_saf")
        val dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler))
        val exported = mutableSetOf<String>()
        val bridge = object : CallRecordingStorageBridge {
            override fun finalizeFile(localFile: File, recording: SavedCallRecording): SavedCallRecording {
                localFile.delete()
                val uri = "content://com.android.externalstorage.documents/document/${recording.id}"
                exported.add(uri)
                return recording.copy(filePath = uri, sizeBytes = 4096L)
            }
            override fun exists(filePath: String) = filePath in exported
            override fun delete(filePath: String) { exported.remove(filePath) }
        }
        val repo = FileCallRecordingRepository(index, audioDir, dispatchers, bridge)
        val staging = repo.createOutputFile("saf1").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        repo.saveRecording(SavedCallRecording("saf1", "c1", "555", "Sam", 1_000L, 4_000L, 3L, staging.absolutePath, 3L))
        assertThat(staging.exists()).isFalse()
        assertThat(repo.recordings.value.single().filePath).startsWith("content://")
        assertThat(repo.recordings.value.single().sizeBytes).isEqualTo(4096L)

        val reloaded = FileCallRecordingRepository(index, audioDir, dispatchers, bridge)
        assertThat(reloaded.recordings.value).hasSize(1)
        reloaded.deleteRecording("saf1")
        assertThat(exported).isEmpty()
    }
}
