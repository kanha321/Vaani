package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.AudioResampler
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.model.AiCallStatus
import com.kanhaji.vaani.model.TranscriptSpeaker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

internal class CallRelayEvents(
    private val audioBridge: CallAudioBridge,
    private val localMonitor: LocalMonitor,
    private val recorderCoordinator: CallRecorderCoordinator?
) {
    private val upsampler = AudioResampler.LiveUpsampler()
    fun resetAudio() = upsampler.reset()

    suspend fun handle(
        event: GeminiServerEvent,
        endCall: EndCallCoordinator,
        streamScope: CoroutineScope,
        onStatus: (AiCallStatus) -> Unit,
        onTranscript: (TranscriptSpeaker, String) -> Unit,
        onFlushTranscripts: () -> Unit,
        onEndedByGemini: () -> Unit = {},
        onError: (String) -> Unit,
        disconnect: suspend () -> Unit
    ) {
        when (event) {
            is GeminiServerEvent.AudioChunk24k -> {
                onStatus(AiCallStatus.SPEAKING)
                endCall.recordAudioQueued(event.pcm24k.size)
                recorderCoordinator?.onAiGeminiPcm24k(event.pcm24k)
                audioBridge.enqueueTx48k(upsampler.convert(event.pcm24k))
                localMonitor.write24k(event.pcm24k)
            }
            is GeminiServerEvent.Interrupted -> {
                onFlushTranscripts(); onStatus(AiCallStatus.LISTENING)
            }
            is GeminiServerEvent.TurnComplete -> {
                resetAudio()
                endCall.recordTurnComplete(); onFlushTranscripts(); onStatus(AiCallStatus.LISTENING)
            }
            is GeminiServerEvent.CallerTranscript -> onTranscript(TranscriptSpeaker.CALLER, event.text)
            is GeminiServerEvent.ModelTranscript -> onTranscript(TranscriptSpeaker.GEMINI, event.text)
            is GeminiServerEvent.ToolCall ->
                endCall.handleToolCalls(event.calls, streamScope, onFlushTranscripts, onEndedByGemini, disconnect)
            is GeminiServerEvent.ToolCallCancellation -> endCall.cancelIfMatching(event.ids)
            is GeminiServerEvent.ServerError -> { onError(event.message); streamScope.cancel(CancellationException(event.message)) }
            is GeminiServerEvent.Disconnected -> {
                val msg = event.reason ?: "Vaani Live disconnected"
                onError(msg); streamScope.cancel(CancellationException(msg))
            }
            else -> Unit
        }
    }
}
