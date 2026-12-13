package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiServerEvent
import java.util.concurrent.atomic.AtomicInteger

/** Logs event boundaries and counts without recording speech or tool arguments. */
internal class CallTurnTrace(private val logger: GeminiLogger, private val clock: () -> Long) {
    private val session = nextSession.incrementAndGet()
    private var turn = 1
    private var audioBytes = 0L
    private var droppedAudioBytes = 0L
    private var callerFragments = 0
    private var modelFragments = 0
    private var toolCalls = 0

    fun log(message: String) {
        logger.d("VaaniCallTrace", "session=$session turn=$turn monotonicMs=${clock()} $message")
    }

    fun observe(event: GeminiServerEvent) {
        when (event) {
            is GeminiServerEvent.CallerTranscript -> if (++callerFragments == 1) log("callerTranscriptStart")
            is GeminiServerEvent.ModelTranscript -> if (++modelFragments == 1) log("modelTranscriptStart")
            is GeminiServerEvent.AudioChunk24k -> {
                if (audioBytes == 0L) log("modelAudioStart")
                audioBytes += event.pcm24k.size
            }
            is GeminiServerEvent.ToolCall -> {
                toolCalls += event.calls.size
                log("toolCalls count=${event.calls.size}")
            }
            is GeminiServerEvent.ToolCallCancellation -> log("toolCancellation count=${event.ids.size}")
            is GeminiServerEvent.GoAway -> log("serverGoAway")
            is GeminiServerEvent.ServerError -> log("serverError")
            is GeminiServerEvent.Disconnected -> log("disconnected")
            GeminiServerEvent.SetupComplete -> log("setupComplete")
            GeminiServerEvent.Interrupted -> finish("interrupted")
            GeminiServerEvent.TurnComplete -> finish("turnComplete")
            else -> Unit
        }
    }

    fun droppedAudio(bytes: Int) {
        if (droppedAudioBytes == 0L) log("outputSuppressed")
        droppedAudioBytes += bytes
    }

    private fun finish(event: String) {
        log("$event audioMs=${audioBytes / 48} suppressedAudioMs=${droppedAudioBytes / 48} " +
            "callerFragments=$callerFragments modelFragments=$modelFragments toolCalls=$toolCalls")
        turn++
        audioBytes = 0
        droppedAudioBytes = 0
        callerFragments = 0
        modelFragments = 0
        toolCalls = 0
    }

    private companion object {
        val nextSession = AtomicInteger()
    }
}
