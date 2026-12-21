package com.kanhaji.vaani.ui.incall

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.ai.AiCallSessionOrchestrator
import com.kanhaji.vaani.ai.AudioDiagnosticsController
import com.kanhaji.vaani.ai.AutoAnswerCoordinator
import com.kanhaji.vaani.ai.CallRecorderCoordinator
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.model.AudioTestMode
import com.kanhaji.vaani.model.CallRecordingStatus
import com.kanhaji.vaani.testutil.FakeCallAudioBridge
import com.kanhaji.vaani.testutil.FakeCallAudioFileWriter
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallRecordingRepository
import com.kanhaji.vaani.testutil.FakeGeminiLiveClient
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.FakeLocalMonitor
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.testutil.TestDispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class InCallViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private data class VmHarness(
        val vm: InCallViewModel,
        val orchestrator: AiCallSessionOrchestrator,
        val bridge: FakeCallAudioBridge,
        val autoAnswer: AutoAnswerCoordinator
    )

    private fun createVm(
        controller: FakeCallController = FakeCallController(),
        settingsRepo: FakeGeminiSettingsRepository = FakeGeminiSettingsRepository()
    ): VmHarness {
        val bridge = FakeCallAudioBridge()
        val monitor = FakeLocalMonitor()
        val dispatchers = TestDispatchers(mainDispatcherRule.testDispatcher)
        val orchestrator = AiCallSessionOrchestrator(
            callController = controller,
            settingsRepository = settingsRepo,
            audioBridge = bridge,
            clientFactory = { FakeGeminiLiveClient() },
            localMonitor = monitor,
            dispatchers = dispatchers
        )
        val diagnostics = AudioDiagnosticsController(
            audioBridge = bridge,
            localMonitor = monitor,
            dispatchers = dispatchers
        )
        val autoAnswer = AutoAnswerCoordinator(
            settingsRepository = settingsRepo,
            aiOrchestrator = orchestrator,
            audioDiagnostics = diagnostics,
            dispatchers = dispatchers
        )
        val recorder = CallRecorderCoordinator(
            audioBridge = bridge,
            repository = FakeCallRecordingRepository(),
            settingsRepository = settingsRepo,
            dispatchers = dispatchers,
            writerFactory = { FakeCallAudioFileWriter() }
        )
        return VmHarness(
            InCallViewModel(controller, orchestrator, settingsRepo, diagnostics, autoAnswer, recorder) { 10_000L },
            orchestrator,
            bridge,
            autoAnswer
        )
    }

    @Test
    fun onAudioButtonClicked_twoRoutes_togglesBetweenEarpieceAndSpeaker() = runTest {
        val controller = FakeCallController().apply {
            setActiveCall(
                ActiveCallState(
                    callId = "c1",
                    number = "9876543210",
                    phase = ActiveCallPhase.ACTIVE,
                    activeRoute = AudioRoute.EARPIECE,
                    availableRoutes = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER)
                )
            )
        }
        val (vm, _, _) = createVm(controller)

        vm.onAudioButtonClicked()

        assertThat(controller.selectedRoute).isEqualTo(AudioRoute.SPEAKER)
    }

    @Test
    fun onAudioButtonClicked_threeRoutes_opensRouteSelectionDialog() = runTest {
        val controller = FakeCallController().apply {
            setActiveCall(
                ActiveCallState(
                    callId = "c1",
                    number = "9876543210",
                    phase = ActiveCallPhase.ACTIVE,
                    activeRoute = AudioRoute.EARPIECE,
                    availableRoutes = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER, AudioRoute.BLUETOOTH)
                )
            )
        }
        val (vm, _, _) = createVm(controller)

        vm.uiState.test {
            awaitItem()
            vm.onAudioButtonClicked()
            assertThat(expectMostRecentItem().showAudioRouteDialog).isTrue()
        }
    }

    @Test
    fun pressDtmf_validDigit_appendsDigitAndForwardsToController() = runTest {
        val controller = FakeCallController()
        val (vm, _, _) = createVm(controller)

        vm.uiState.test {
            awaitItem()
            vm.pressDtmf('5')
            val state = expectMostRecentItem()
            assertThat(state.dtmfDigits).isEqualTo("5")
            assertThat(controller.dtmfPlayed).containsExactly('5')
        }
    }

    @Test
    fun toggleGeminiAssistant_whenActive_startsAndStopsAiSessionCleanly() = runTest {
        val controller = FakeCallController().apply {
            setActiveCall(ActiveCallState("c1", "9876543210", phase = ActiveCallPhase.ACTIVE))
        }
        val (vm, _, bridge) = createVm(controller)

        vm.uiState.test {
            assertThat(awaitItem().aiSession.status).isEqualTo(AiCallStatus.IDLE)
            vm.toggleGeminiAssistant()
            assertThat(expectMostRecentItem().aiSession.status).isEqualTo(AiCallStatus.LISTENING)
            vm.toggleGeminiAssistant()
            assertThat(expectMostRecentItem().aiSession.status).isEqualTo(AiCallStatus.IDLE)
            assertThat(bridge.startCount).isEqualTo(1)
            assertThat(bridge.stopCount).isEqualTo(1)
        }
    }

    @Test
    fun rejectOrDisconnect_whileAiRunning_stopsAiBeforeDisconnecting() = runTest {
        val controller = FakeCallController().apply {
            setActiveCall(ActiveCallState("c1", "9876543210", phase = ActiveCallPhase.ACTIVE))
        }
        val (vm, _, bridge) = createVm(controller)
        vm.toggleGeminiAssistant()

        vm.rejectOrDisconnect()

        assertThat(bridge.stopCount).isEqualTo(1)
        assertThat(controller.rejectedCount).isEqualTo(1)
    }

    @Test
    fun toggleDiagnosticsThenStartGemini_detachesDiagnosticsWithoutStoppingNewBridge() = runTest {
        val controller = FakeCallController().apply {
            setActiveCall(ActiveCallState("c1", "9876543210", phase = ActiveCallPhase.ACTIVE))
        }
        val (vm, _, bridge) = createVm(controller)

        vm.uiState.test {
            awaitItem()
            vm.toggleDiagnosticsTest(AudioTestMode.RX_CAPTURE)
            val afterDiag = expectMostRecentItem()
            assertThat(afterDiag.diagnostics.activeTest).isEqualTo(AudioTestMode.RX_CAPTURE)
            assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.RX_ONLY)

            vm.toggleGeminiAssistant()
            val afterGemini = expectMostRecentItem()
            assertThat(afterGemini.diagnostics.activeTest).isEqualTo(AudioTestMode.NONE)
            assertThat(afterGemini.aiSession.status).isEqualTo(AiCallStatus.LISTENING)
            assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.DUPLEX)
            assertThat(bridge.stopCount).isEqualTo(0)

            vm.toggleGeminiAssistant()
            assertThat(expectMostRecentItem().aiSession.status).isEqualTo(AiCallStatus.IDLE)
            assertThat(bridge.stopCount).isEqualTo(1)
        }
    }

    @Test
    fun ringingWithAutoAnswer_exposesCountdownAndClearsOnCancel() = runTest {
        val call = ActiveCallState("ring-1", "9876543210", phase = ActiveCallPhase.RINGING)
        val controller = FakeCallController().apply { setActiveCall(call) }
        val settings = FakeGeminiSettingsRepository().apply {
            setAutoAnswerEnabled(true)
            updateAutoAnswerDelaySeconds(15)
        }
        val h = createVm(controller, settings)

        h.autoAnswer.onCallStateUpdated(call, hasOtherActiveCall = false)
        h.vm.uiState.test {
            val armed = expectMostRecentItem()
            assertThat(armed.autoAnswerSecondsLeft).isEqualTo(15)
            assertThat(armed.autoAnswerTotalSeconds).isEqualTo(15)

            h.vm.cancelAutoAnswer()
            assertThat(expectMostRecentItem().autoAnswerSecondsLeft).isNull()
        }
    }

    @Test
    fun toggleRecording_whenActive_startsRecordUlDlAndStopsOnSecondTap() = runTest {
        val controller = FakeCallController().apply {
            setActiveCall(ActiveCallState("rec-1", "9876543210", phase = ActiveCallPhase.ACTIVE))
        }
        val h = createVm(controller)

        h.vm.uiState.test {
            awaitItem()
            h.vm.toggleRecording()
            val recState = expectMostRecentItem()
            assertThat(recState.recording.status).isEqualTo(CallRecordingStatus.RECORDING)
            assertThat(h.bridge.lastStartMode).isEqualTo(BridgeMode.RECORD_UL_DL)

            h.vm.toggleRecording()
            assertThat(expectMostRecentItem().recording.status).isEqualTo(CallRecordingStatus.IDLE)
            assertThat(h.bridge.stopCount).isEqualTo(1)
        }
    }
}
