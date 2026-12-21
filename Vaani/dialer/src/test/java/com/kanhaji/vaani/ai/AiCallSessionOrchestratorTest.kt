package com.kanhaji.vaani.ai

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.model.TranscriptSpeaker
import com.kanhaji.vaani.testutil.FakeCallAudioBridge
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallTranscriptRepository
import com.kanhaji.vaani.testutil.FakeGeminiLiveClient
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.FakeLocalMonitor
import com.kanhaji.vaani.testutil.FakeToolResponse
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.testutil.TestDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class AiCallSessionOrchestratorTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun ringingCall() = ActiveCallState(
        callId = "call-1",
        number = "+919876543210",
        contactName = "Rohan",
        phase = ActiveCallPhase.RINGING
    )

    @Test
    fun startOnActiveCall_withVerifiedWarmOutgoingSession_reusesConnectionWithoutEarlyAudio() = runTest {
        val dialing = ringingCall().copy(phase = ActiveCallPhase.DIALING)
        val controller = FakeCallController().apply { setActiveCall(dialing) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val ai = createOrchestrator(controller, bridge = bridge, client = client)
        val draft = com.kanhaji.vaani.model.scheduling.ScheduleDraft(
            dialing.number, 1, 0, 1_000, "UTC", "Ask about the parcel", "", "", "", 1, false
        )
        val activation = com.kanhaji.vaani.domain.CallActivation.Immediate(draft, 17, 1)

        ai.prewarm(dialing, activation)
        assertThat(client.connectCalls).hasSize(1)
        assertThat(bridge.startCount).isEqualTo(0)
        assertThat(client.sentAudio16k).isEmpty()
        assertThat(client.sentGreetings).isEmpty()
        val active = dialing.copy(phase = ActiveCallPhase.ACTIVE)
        controller.setActiveCall(active)
        ai.startOnActiveCall(active, activation)

        assertThat(client.connectCalls).hasSize(1)
        assertThat(bridge.startCount).isEqualTo(1)
        ai.stopSession()
    }

    @Test
    fun startOnActiveCall_whenVerifiedAttemptWasCancelled_doesNotActivatePreparedSession() = runTest {
        val dialing = ringingCall().copy(phase = ActiveCallPhase.DIALING)
        val controller = FakeCallController().apply { setActiveCall(dialing) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val ai = createOrchestrator(controller, bridge = bridge, client = client)
        val draft = com.kanhaji.vaani.model.scheduling.ScheduleDraft(
            dialing.number, 1, 0, 1_000, "UTC", "Ask about the parcel", "", "", "", 1, false
        )
        val activation = com.kanhaji.vaani.domain.CallActivation.Scheduled(draft, 17, 1)

        ai.prewarm(dialing, activation)
        val active = dialing.copy(phase = ActiveCallPhase.ACTIVE)
        controller.setActiveCall(active)
        ai.startOnActiveCall(active, activation) { false }

        assertThat(client.connectCalls).hasSize(1)
        assertThat(client.disconnectCount).isEqualTo(1)
        assertThat(bridge.startCount).isEqualTo(0)
    }

    @Test
    fun startOnActiveCall_whenCallMuteSilencesUplink_keepsMicUnmuted() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val settings = FakeGeminiSettingsRepository().apply { setAutoMuteMic(true) }
        val bridge = FakeCallAudioBridge().apply { supportsPhysicalMicAutoMute = false }
        val session = createOrchestrator(controller, settingsRepo = settings, bridge = bridge)

        session.startOnActiveCall(active)

        assertThat(session.state.value.status).isEqualTo(AiCallStatus.LISTENING)
        assertThat(controller.callState.value?.isMuted).isFalse()
        session.stopSession()
    }

    @Test
    fun startOnActiveCall_withLegacyMuteEnabled_usesNativeMuteInsteadOfTelecomMute() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val settings = FakeGeminiSettingsRepository().apply { setLegacyMicrophoneMute(true) }
        val bridge = FakeCallAudioBridge().apply {
            supportsPhysicalMicAutoMute = false
            supportsLegacyMicrophoneMute = true
        }
        val session = createOrchestrator(controller, settingsRepo = settings, bridge = bridge)

        session.startOnActiveCall(active)

        assertThat(bridge.lastStartMode).isEqualTo(com.kanhaji.vaani.domain.BridgeMode.DUPLEX_LEGACY_MUTE)
        assertThat(controller.callState.value?.isMuted).isFalse()
        session.stopSession()
    }

    @Test
    fun startOnActiveCall_whenRealmeCallIsMuted_reportsHowToStart() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE, isMuted = true)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val bridge = FakeCallAudioBridge().apply { supportsPhysicalMicAutoMute = false }
        val session = createOrchestrator(controller, bridge = bridge)

        session.startOnActiveCall(active)

        assertThat(session.state.value.errorMessage).contains("Unmute this call")
        assertThat(bridge.startCount).isEqualTo(0)
    }

    @Test
    fun startOnActiveCall_verifiedSchedule_loadsTaskBeforeOpeningConversation() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val client = FakeGeminiLiveClient()
        val ai = createOrchestrator(controller, client = client)
        val draft = com.kanhaji.vaani.model.scheduling.ScheduleDraft(
            active.number, 1, 0, 1000, "UTC", "Ask when the parcel arrives", "The parcel is blue",
            "Finish when a date is given", "", 1, false
        )
        ai.startOnActiveCall(active, com.kanhaji.vaani.domain.CallActivation.Scheduled(draft))
        advanceTimeBy(3001)
        val prompt = client.connectCalls.single().second.systemInstruction
        assertThat(prompt).contains(draft.goal)
        assertThat(prompt).contains(draft.allowedInfo)
        assertThat(prompt).contains(draft.endCondition)
        assertThat(prompt).doesNotContain(active.number)
        assertThat(prompt).contains("previously arranged")
        assertThat(client.sentGreetings.single()).startsWith("Private call cue:")
        client.emitEvent(GeminiServerEvent.SetupComplete)
        advanceTimeBy(3001)
        assertThat(client.sentGreetings).hasSize(1)
        ai.stopSession()
    }

    @Test fun startOnActiveCall_immediateTaskAfterHello_skipsSyntheticOpening() = runTest {
        val call = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(call) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val ai = createOrchestrator(controller, bridge = bridge, client = client)
        val draft = com.kanhaji.vaani.model.scheduling.ScheduleDraft(
            call.number, 1, 0, 1000, "UTC", "Ask about the parcel", "", "", "", 1, false)
        ai.startOnActiveCall(call, com.kanhaji.vaani.domain.CallActivation.Immediate(draft))
        val setup = client.connectCalls.single().second.systemInstruction
        assertThat(setup).contains("call now")
        assertThat(setup).contains(draft.goal)
        assertThat(setup).doesNotContain("previously arranged")
        advanceTimeBy(2900)
        bridge.emitRx16k(byteArrayOf(0, 16, 0, 16))
        advanceTimeBy(3500)
        assertThat(client.sentGreetings).isEmpty()
        ai.stopSession()
    }

    @Test fun startOnActiveCall_handoffLosesTurn_doesNotSendOpening() = runTest {
        val call = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        for (reason in listOf("model spoke", "user took over", "second call", "disconnect", "interruption")) {
            val controller = FakeCallController().apply { setActiveCall(call) }
            val client = FakeGeminiLiveClient()
            val ai = createOrchestrator(controller, client = client)
            ai.startOnActiveCall(call)
            assertThat(client.connectCalls.single().second.systemInstruction).contains("ongoing conversation")
            when (reason) {
                "model spoke" -> client.emitEvent(GeminiServerEvent.AudioChunk24k(byteArrayOf(1, 0)))
                "user took over" -> ai.stopSession()
                "second call" -> controller.setActiveCall(call.copy(callId = "other"))
                "disconnect" -> controller.setActiveCall(null)
                "interruption" -> client.emitEvent(GeminiServerEvent.Interrupted)
            }
            advanceTimeBy(3001)
            assertThat(client.sentGreetings).isEmpty()
            ai.stopSession()
        }
    }

    private fun createOrchestrator(
        callController: FakeCallController = FakeCallController(),
        settingsRepo: FakeGeminiSettingsRepository = FakeGeminiSettingsRepository(),
        bridge: FakeCallAudioBridge = FakeCallAudioBridge(),
        client: FakeGeminiLiveClient = FakeGeminiLiveClient(),
        monitor: FakeLocalMonitor = FakeLocalMonitor()
    ) = AiCallSessionOrchestrator(
        callController = callController,
        settingsRepository = settingsRepo,
        audioBridge = bridge,
        clientFactory = { client },
        localMonitor = monitor,
        dispatchers = TestDispatchers(mainDispatcherRule.testDispatcher),
        clockMs = { 5_000L }
    )

    @Test
    fun answerWithGemini_missingApiKey_setsErrorWithoutAnsweringOrStartingBridge() = runTest {
        val controller = FakeCallController()
        val bridge = FakeCallAudioBridge()
        val orchestrator = createOrchestrator(
            callController = controller,
            settingsRepo = FakeGeminiSettingsRepository(initialKey = null),
            bridge = bridge
        )

        orchestrator.answerWithGemini(ringingCall())

        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.ERROR)
        assertThat(orchestrator.state.value.errorMessage).contains("API key")
        assertThat(controller.answeredCount).isEqualTo(0)
        assertThat(bridge.startCount).isEqualTo(0)
    }

    @Test
    fun answerWithGemini_callBecomesActive_startsBridgeMutesMicAndSendsGreeting() = runTest {
        val call = ringingCall()
        val controller = FakeCallController().apply { setActiveCall(call) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val orchestrator = createOrchestrator(controller, bridge = bridge, client = client)

        orchestrator.answerWithGemini(call)
        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.PREPARING)
        assertThat(controller.answeredCount).isEqualTo(1)
        assertThat(client.connectCalls).hasSize(1)

        controller.setActiveCall(call.copy(phase = ActiveCallPhase.ACTIVE))

        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.LISTENING)
        assertThat(bridge.startCount).isEqualTo(1)
        assertThat(controller.setMutedCalls).containsExactly(true)
        assertThat(client.sentGreetings).hasSize(1)
        assertThat(client.connectCalls.single().second.systemInstruction).contains("Rohan")

        orchestrator.stopSession()
    }

    @Test
    fun answerWithGemini_callDroppedBeforeActive_disconnectsWithoutStartingBridge() = runTest {
        val call = ringingCall()
        val controller = FakeCallController().apply { setActiveCall(call) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val orchestrator = createOrchestrator(controller, bridge = bridge, client = client)

        orchestrator.answerWithGemini(call)
        controller.setActiveCall(call.copy(phase = ActiveCallPhase.DISCONNECTED))

        assertThat(bridge.startCount).isEqualTo(0)
        assertThat(client.disconnectCount).isEqualTo(1)
        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.IDLE)
    }

    @Test
    fun activeCallRelay_streamsDownlinkUpsamplesUplinkTracksTranscriptsAndFlushesOnInterrupt() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val monitor = FakeLocalMonitor()
        val orchestrator = createOrchestrator(controller, bridge = bridge, client = client, monitor = monitor)

        orchestrator.startOnActiveCall(active)
        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.LISTENING)

        val pcm16k = byteArrayOf(10, 0, 20, 0)
        bridge.emitRx16k(pcm16k)
        assertThat(client.sentAudio16k).containsExactly(pcm16k)

        orchestrator.toggleLocalMonitor()
        val pcm24k = byteArrayOf(0, 1, 0, 3)
        client.emitEvent(GeminiServerEvent.AudioChunk24k(pcm24k))
        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.SPEAKING)
        assertThat(bridge.txChunks48k.single().size).isEqualTo(pcm24k.size * 2)
        assertThat(monitor.writtenChunks24k).hasSize(1)

        client.emitEvent(GeminiServerEvent.CallerTranscript("Hello"))
        client.emitEvent(GeminiServerEvent.CallerTranscript("there"))
        client.emitEvent(GeminiServerEvent.ModelTranscript("Hi Rohan!"))
        client.emitEvent(GeminiServerEvent.Interrupted)

        assertThat(bridge.flushCount).isEqualTo(1)
        assertThat(monitor.flushCount).isEqualTo(1)
        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.LISTENING)
        assertThat(orchestrator.state.value.transcripts.map { it.speaker to it.text }).containsExactly(
            TranscriptSpeaker.CALLER to "Hello there",
            TranscriptSpeaker.GEMINI to "Hi Rohan!"
        ).inOrder()

        orchestrator.stopSession()
        assertThat(controller.setMutedCalls).containsExactly(true, false).inOrder()
        assertThat(bridge.stopCount).isEqualTo(1)
        assertThat(client.disconnectCount).isEqualTo(1)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun endCallTool_logsTranscriptsRespondsWaitsForTxDrainAndDisconnects() = runTest {
        val logged = mutableListOf<String>()
        val logger = object : GeminiLogger {
            override fun d(tag: String, message: String) { logged.add(message) }
            override fun w(tag: String, message: String, error: Throwable?) = Unit
        }
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val bridge = FakeCallAudioBridge()
        val client = FakeGeminiLiveClient()
        val transcriptRepo = FakeCallTranscriptRepository()
        val orchestrator = AiCallSessionOrchestrator(
            callController = controller,
            settingsRepository = FakeGeminiSettingsRepository(),
            audioBridge = bridge,
            clientFactory = { client },
            localMonitor = FakeLocalMonitor(),
            dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler)),
            logger = logger,
            clockMs = { testScheduler.currentTime },
            transcriptRepository = transcriptRepo
        )

        orchestrator.startOnActiveCall(active)
        client.emitEvent(GeminiServerEvent.CallerTranscript("Cut the call"))
        client.emitEvent(GeminiServerEvent.ModelTranscript("Thanks for"))
        client.emitEvent(GeminiServerEvent.ModelTranscript(" calling."))
        client.emitEvent(GeminiServerEvent.AudioChunk24k(ByteArray(96_000)))
        client.emitEvent(GeminiServerEvent.ToolCall(listOf(GeminiFunctionCall("call_1", "end_call", "user requested"))))
        runCurrent()

        assertThat(logged.filter { it.startsWith("transcript speaker=") }).containsExactly(
            "transcript speaker=CALLER characters=12",
            "transcript speaker=GEMINI characters=19"
        ).inOrder()
        assertThat(client.sentToolResponses).containsExactly(
            FakeToolResponse("call_1", "end_call", "Disconnecting call after final audio finishes.")
        )
        assertThat(controller.rejectedCount).isEqualTo(0)

        // Additional goodbye audio arrives AFTER toolCall, followed by TurnComplete
        advanceTimeBy(1_000L)
        runCurrent()
        client.emitEvent(GeminiServerEvent.ModelTranscript(" Goodbye!"))
        client.emitEvent(GeminiServerEvent.AudioChunk24k(ByteArray(72_000))) // +1500ms -> drains around t=3500ms+250ms
        client.emitEvent(GeminiServerEvent.TurnComplete)
        advanceTimeBy(1_800L) // t=2800ms: still draining trailing audio!
        runCurrent()
        assertThat(controller.rejectedCount).isEqualTo(0)

        advanceTimeBy(1_200L) // t=4000ms: past txDrainAtMs(3500)+250
        runCurrent()
        assertThat(controller.rejectedCount).isEqualTo(1)
        val saved = transcriptRepo.sessions.value.single()
        assertThat(saved.endedByGemini).isTrue()
        assertThat(saved.lines.last().text).isEqualTo("Thanks for calling. Goodbye!")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun stopSession_manualEnd_persistsTranscriptOnceWithEndedByGeminiFalse() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val client = FakeGeminiLiveClient()
        val transcriptRepo = FakeCallTranscriptRepository()
        val orchestrator = AiCallSessionOrchestrator(
            callController = controller,
            settingsRepository = FakeGeminiSettingsRepository(),
            audioBridge = FakeCallAudioBridge(),
            clientFactory = { client },
            localMonitor = FakeLocalMonitor(),
            dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler)),
            clockMs = { testScheduler.currentTime },
            transcriptRepository = transcriptRepo
        )

        orchestrator.startOnActiveCall(active)
        client.emitEvent(GeminiServerEvent.CallerTranscript("Hi"))
        orchestrator.stopSession()
        runCurrent()

        val saved = transcriptRepo.sessions.value.single()
        assertThat(saved.endedByGemini).isFalse()
        assertThat(saved.lines.single().text).isEqualTo("Hi")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun toolCallCancellation_abortsPendingEndCallDisconnect() = runTest {
        val active = ringingCall().copy(phase = ActiveCallPhase.ACTIVE)
        val controller = FakeCallController().apply { setActiveCall(active) }
        val client = FakeGeminiLiveClient()
        val orchestrator = AiCallSessionOrchestrator(
            callController = controller,
            settingsRepository = FakeGeminiSettingsRepository(),
            audioBridge = FakeCallAudioBridge(),
            clientFactory = { client },
            localMonitor = FakeLocalMonitor(),
            dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler)),
            clockMs = { testScheduler.currentTime }
        )

        orchestrator.startOnActiveCall(active)
        client.emitEvent(GeminiServerEvent.ToolCall(listOf(GeminiFunctionCall("call_9", "end_call", "bye"))))
        runCurrent()
        client.emitEvent(GeminiServerEvent.ToolCallCancellation(listOf("call_9")))
        advanceTimeBy(5_000L)
        runCurrent()

        assertThat(controller.rejectedCount).isEqualTo(0)
        assertThat(orchestrator.state.value.status).isEqualTo(AiCallStatus.LISTENING)
        orchestrator.stopSession()
    }
}
