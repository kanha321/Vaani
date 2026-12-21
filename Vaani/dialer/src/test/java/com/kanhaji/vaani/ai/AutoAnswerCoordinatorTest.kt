package com.kanhaji.vaani.ai

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.testutil.FakeCallAudioBridge
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeGeminiLiveClient
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.FakeLocalMonitor
import com.kanhaji.vaani.testutil.TestDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoAnswerCoordinatorTest {

    private data class Harness(
        val coordinator: AutoAnswerCoordinator,
        val controller: FakeCallController,
        val orchestrator: AiCallSessionOrchestrator,
        val client: FakeGeminiLiveClient,
        val settings: FakeGeminiSettingsRepository,
        val bridge: FakeCallAudioBridge
    )

    private fun TestScope.createHarness(delaySec: Int = 3): Harness {
        val dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler))
        val controller = FakeCallController()
        val settings = FakeGeminiSettingsRepository().apply {
            setAutoAnswerEnabled(true)
            updateAutoAnswerDelaySeconds(delaySec)
        }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val monitor = FakeLocalMonitor()
        val orchestrator = AiCallSessionOrchestrator(controller, settings, bridge, { client }, monitor, dispatchers)
        val diagnostics = AudioDiagnosticsController(bridge, monitor, dispatchers)
        val coordinator = AutoAnswerCoordinator(settings, orchestrator, diagnostics, dispatchers)
        return Harness(coordinator, controller, orchestrator, client, settings, bridge)
    }

    private fun ringingCall(id: String = "call-1") = ActiveCallState(
        callId = id,
        number = "+919876543210",
        contactName = "Rohan",
        phase = ActiveCallPhase.RINGING
    )

    @Test
    fun countdownElapses_answersCallWithGeminiAndUsesAutoAnsweredGreeting() = runTest {
        val h = createHarness(delaySec = 3)
        val call = ringingCall()
        h.controller.setActiveCall(call)

        h.coordinator.onCallStateUpdated(call, hasOtherActiveCall = false)
        assertThat(h.coordinator.state.value.secondsRemaining).isEqualTo(3)
        assertThat(h.client.connectCalls).hasSize(1)
        assertThat(h.bridge.startCount).isEqualTo(0)
        assertThat(h.client.sentAudio16k).isEmpty()
        assertThat(h.client.sentGreetings).isEmpty()

        advanceTimeBy(1_000L); runCurrent()
        assertThat(h.coordinator.state.value.secondsRemaining).isEqualTo(2)

        advanceTimeBy(2_000L); runCurrent()
        assertThat(h.coordinator.state.value.secondsRemaining).isNull()
        assertThat(h.controller.answeredCount).isEqualTo(1)
        assertThat(h.orchestrator.state.value.status).isEqualTo(AiCallStatus.PREPARING)

        h.controller.setActiveCall(call.copy(phase = ActiveCallPhase.ACTIVE))
        runCurrent()
        assertThat(h.client.connectCalls.single().second.systemInstruction).contains("rang unanswered")

        h.orchestrator.stopSession()
    }

    @Test
    fun zeroSecondDelay_triggersImmediateAnswerWithGemini() = runTest {
        val h = createHarness(delaySec = 0)
        val call = ringingCall()
        h.controller.setActiveCall(call)

        h.coordinator.onCallStateUpdated(call, hasOtherActiveCall = false)
        runCurrent()

        assertThat(h.controller.answeredCount).isEqualTo(1)
        h.orchestrator.stopSession()
    }

    @Test
    fun cancelForCurrentCall_suppressesCurrentCallWithoutBlockingNextCall() = runTest {
        val h = createHarness(delaySec = 2)
        val call1 = ringingCall("c1")
        h.controller.setActiveCall(call1)

        h.coordinator.onCallStateUpdated(call1, hasOtherActiveCall = false)
        h.coordinator.cancelForCurrentCall()
        h.coordinator.onCallStateUpdated(call1, hasOtherActiveCall = false)
        advanceTimeBy(3_000L); runCurrent()

        assertThat(h.controller.answeredCount).isEqualTo(0)
        assertThat(h.coordinator.state.value.secondsRemaining).isNull()

        val call2 = ringingCall("c2")
        h.controller.setActiveCall(call2)
        h.coordinator.onCallStateUpdated(call2, hasOtherActiveCall = false)
        assertThat(h.coordinator.state.value.targetCallId).isEqualTo("c2")
        assertThat(h.coordinator.state.value.secondsRemaining).isEqualTo(2)
        h.coordinator.onNoCalls()
    }

    @Test
    fun activeTransition_stopsCountdownBeforeAutoAnswering() = runTest {
        val h = createHarness(delaySec = 2)
        val call = ringingCall()
        h.controller.setActiveCall(call)

        h.coordinator.onCallStateUpdated(call, hasOtherActiveCall = false)
        h.coordinator.onCallStateUpdated(call.copy(phase = ActiveCallPhase.ACTIVE), hasOtherActiveCall = false)
        advanceTimeBy(3_000L); runCurrent()

        assertThat(h.controller.answeredCount).isEqualTo(0)
        assertThat(h.orchestrator.state.value.status).isEqualTo(AiCallStatus.IDLE)
    }

    @Test
    fun countdownElapses_setupReadyDuringGrace_answersWhileStillRinging() = runTest {
        val h = createHarness()
        val setup = CompletableDeferred<Unit>()
        h.client.awaitSetup = { setup.await() }
        val call = ringingCall()
        h.controller.setActiveCall(call)
        h.coordinator.onCallStateUpdated(call, false)

        advanceTimeBy(4_000); runCurrent()
        assertThat(h.controller.answeredCount).isEqualTo(0)
        setup.complete(Unit); runCurrent()

        assertThat(h.controller.answeredCount).isEqualTo(1)
        assertThat(h.client.connectCalls).hasSize(1)
        h.orchestrator.stopSession()
    }

    @Test
    fun countdownElapses_setupExceedsGrace_closesSocketWithoutAnswering() = runTest {
        val h = createHarness()
        val setup = CompletableDeferred<Unit>()
        h.client.awaitSetup = { setup.await() }
        val call = ringingCall()
        h.controller.setActiveCall(call)
        h.coordinator.onCallStateUpdated(call, false)

        advanceTimeBy(5_000); runCurrent()
        setup.complete(Unit); runCurrent()

        assertThat(h.controller.answeredCount).isEqualTo(0)
        assertThat(h.bridge.startCount).isEqualTo(0)
        assertThat(h.client.disconnectCount).isEqualTo(1)
    }

    @Test
    fun cancelForCurrentCall_duringGrace_closesSetupWithoutLatePickup() = runTest {
        val h = createHarness()
        val setup = CompletableDeferred<Unit>()
        h.client.awaitSetup = { setup.await() }
        val call = ringingCall()
        h.controller.setActiveCall(call)
        h.coordinator.onCallStateUpdated(call, false)
        advanceTimeBy(3_500); runCurrent()

        h.coordinator.cancelForCurrentCall()
        setup.complete(Unit); runCurrent()

        assertThat(h.controller.answeredCount).isEqualTo(0)
        assertThat(h.client.disconnectCount).isEqualTo(1)
    }
}
