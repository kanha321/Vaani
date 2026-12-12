package com.kanhaji.vaani.ai

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.CallRecordingStatus
import com.kanhaji.vaani.testutil.FakeCallAudioBridge
import com.kanhaji.vaani.testutil.FakeCallAudioFileWriter
import com.kanhaji.vaani.testutil.FakeCallRecordingRepository
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.TestDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CallRecorderCoordinatorTest {

    @get:Rule val tempFolder = TemporaryFolder()

    private fun activeCall(id: String = "c1") = ActiveCallState(id, "+919876543210", "Rajat", ActiveCallPhase.ACTIVE)

    private fun TestScope.createCoordinator(
        bridge: FakeCallAudioBridge = FakeCallAudioBridge(),
        writer: FakeCallAudioFileWriter = FakeCallAudioFileWriter()
    ): Triple<CallRecorderCoordinator, FakeCallRecordingRepository, FakeGeminiSettingsRepository> {
        val repo = FakeCallRecordingRepository(tempFolder.root)
        val settings = FakeGeminiSettingsRepository()
        val coordinator = CallRecorderCoordinator(
            audioBridge = bridge,
            repository = repo,
            settingsRepository = settings,
            dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler)),
            clockMs = { testScheduler.currentTime },
            writerFactory = { writer }
        )
        return Triple(coordinator, repo, settings)
    }

    @Test
    fun autoRecordEnabled_startsRecordModeAndSavesOnDisconnect() = runTest {
        val bridge = FakeCallAudioBridge()
        val writer = FakeCallAudioFileWriter()
        val (coordinator, repo, settings) = createCoordinator(bridge, writer)
        settings.setAutoRecordCalls(true)

        val call = activeCall()
        coordinator.onCallStateChanged(call)
        runCurrent()

        assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.RECORD_UL_DL)
        assertThat(coordinator.state.value.status).isEqualTo(CallRecordingStatus.RECORDING)

        bridge.emitRx16k(ByteArray(32_000))
        assertThat(writer.writtenChunks).hasSize(1)

        coordinator.onCallStateChanged(call.copy(phase = ActiveCallPhase.DISCONNECTED))
        runCurrent()

        assertThat(coordinator.state.value.status).isEqualTo(CallRecordingStatus.IDLE)
        assertThat(bridge.stopCount).isEqualTo(1)
        val saved = repo.recordings.value.single()
        assertThat(saved.includesGemini).isFalse()
        assertThat(saved.number).isEqualTo("+919876543210")
        assertThat(saved.durationSeconds).isEqualTo(1L)
    }

    @Test
    fun manualRecord_belowOneSecond_discardsClip() = runTest {
        val bridge = FakeCallAudioBridge()
        val writer = FakeCallAudioFileWriter()
        val (coordinator, repo, _) = createCoordinator(bridge, writer)
        val call = activeCall()

        coordinator.toggleRecording(call)
        runCurrent()
        bridge.emitRx16k(ByteArray(6_144))
        coordinator.toggleRecording(call)
        runCurrent()

        assertThat(repo.recordings.value).isEmpty()
        assertThat(writer.finishKeepFile).isFalse()
    }

    @Test
    fun aiHandoffAndResume_preservesSingleRecordingWithMixedGeminiAudio() = runTest {
        val bridge = FakeCallAudioBridge()
        val writer = FakeCallAudioFileWriter()
        val (coordinator, repo, _) = createCoordinator(bridge, writer)
        val call = activeCall()

        coordinator.onCallStateChanged(call)
        coordinator.toggleRecording(call)
        runCurrent()
        assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.RECORD_UL_DL)

        // Gemini takes over the native bridge while recording continues seamlessly
        coordinator.prepareForAiHandoff()
        assertThat(bridge.stopCount).isEqualTo(1)
        assertThat(coordinator.state.value.status).isEqualTo(CallRecordingStatus.RECORDING)

        coordinator.onAiGeminiPcm24k(byteArrayOf(100, 0, 100, 0, 100, 0))
        coordinator.onAiCallerPcm16k(ByteArray(32_000))
        assertThat(writer.writtenChunks).hasSize(1)

        // User resumes manual call; recorder re-acquires RECORD_UL_DL cleanly
        coordinator.onAiReleasedBridge(callStillActive = true)
        runCurrent()
        assertThat(bridge.startCount).isEqualTo(2)
        assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.RECORD_UL_DL)

        coordinator.toggleRecording(call)
        runCurrent()
        assertThat(repo.recordings.value.single().includesGemini).isTrue()
    }
}
