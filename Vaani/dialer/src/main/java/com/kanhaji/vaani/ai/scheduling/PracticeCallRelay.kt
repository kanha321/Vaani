package com.kanhaji.vaani.ai.scheduling

import com.kanhaji.vaani.ai.AndroidGeminiLogger
import com.kanhaji.vaani.ai.CallConversation
import com.kanhaji.vaani.ai.EndCallCoordinator
import com.kanhaji.vaani.ai.assistant.AssistantPlayback
import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.library.CallReferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun runPracticeCallRelay(
    client: GeminiLiveClient,
    activation: CallActivation,
    microphone: DryRunMicrophone,
    playback: AssistantPlayback,
    transcript: PracticeTranscript,
    references: CallReferences,
    context: com.kanhaji.vaani.ai.LiveCallContext,
    onEnd: () -> Unit
): String = coroutineScope {
    val scope = this
    val logger = AndroidGeminiLogger()
    val finished = CompletableDeferred<Unit>()
    val endCall = EndCallCoordinator(client, logger, System::currentTimeMillis) { !finished.isCompleted }
    val conversation = CallConversation({
        endCall.dispose()
        endCall.resetDrainEstimate()
        playback.stopAndWait()
        playback.start()
    }, client, logger)
    val events = async {
        var error = "Vaani Live disconnected."
        client.events.first { incoming ->
            var disconnected = false
            conversation.dispatch(incoming) { current ->
                val remaining = conversation.handleCallContext(current, context) ?: return@dispatch
                val event = conversation.handleReferenceCalls(remaining, references) ?: return@dispatch
                transcript.observe(event)
                when (event) {
                    is GeminiServerEvent.AudioChunk24k -> {
                        endCall.recordAudioQueued(event.pcm24k.size)
                        playback.play(event.pcm24k)
                    }
                    is GeminiServerEvent.ToolCall -> endCall.handleToolCalls(event.calls, scope, {}, onEnd) {
                        finished.complete(Unit)
                    }
                    is GeminiServerEvent.ToolCallCancellation -> endCall.cancelIfMatching(event.ids)
                    GeminiServerEvent.TurnComplete -> {
                        playback.finishTurn()
                        endCall.recordTurnComplete()
                    }
                    is GeminiServerEvent.ServerError -> { error = event.message; disconnected = true }
                    is GeminiServerEvent.Disconnected -> { error = event.reason ?: error; disconnected = true }
                    else -> Unit
                }
            }
            disconnected
        }
        error
    }
    val capture = launch { microphone.stream(client, conversation::observe) }
    val opening = launch { conversation.open(activation) { !finished.isCompleted } }
    val silenceTimer = launch {
        while (true) {
            delay(500)
            conversation.checkIn { !finished.isCompleted }
        }
    }
    try {
        withTimeoutOrNull(5 * 60_000L) {
            select {
                events.onAwait { it }
                finished.onAwait {
                    playback.drain()
                    "Practice call complete."
                }
            }
        } ?: "Practice call reached the time limit."
    } finally {
        endCall.dispose()
        events.cancel()
        capture.cancel()
        opening.cancel()
        silenceTimer.cancel()
    }
}
