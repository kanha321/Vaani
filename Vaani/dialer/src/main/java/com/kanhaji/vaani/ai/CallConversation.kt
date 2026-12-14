package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.*
import kotlinx.serialization.json.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serializes caller activity, remote generation boundaries and playback for a single session. */
internal class CallConversation(
    private val onFlush: suspend () -> Unit,
    private val client: GeminiLiveClient,
    private val logger: GeminiLogger,
    private val enabled: Boolean = com.kanhaji.vaani.dialer.BuildConfig.CONVERSATIONAL_CALLS,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private val lock = Mutex()
    private val opening = CallOpeningGate()
    private val trace = CallTurnTrace(logger, clock)
    private val referenceTurn = CallReferenceTurn()

    suspend fun open(activation: CallActivation, active: () -> Boolean = { true }) =
        opening.sendWhenReady(activation, client, active, trace::log)
    private val policy = CallTurnPolicy(clock())
    private fun metric(kind: String, now: Long) = logger.d("VaaniTiming", "$kind monotonicMs=$now")

    suspend fun observe(pcm: ByteArray) = lock.withLock {
        val now = clock()
        if (opening.observe(pcm)) trace.log("openingSuppressed by=callerAudio")
        if (policy.observe(now, AudioResampler.computeRms(pcm), pcm.size / 32) && enabled) {
            metric("localInterruption", now)
            flush()
        }
    }

    suspend fun checkIn(active: () -> Boolean = { true }) = lock.withLock {
        if (enabled && active() && policy.pollCheckIn(clock())) {
            trace.log("silenceCheckInCue")
            client.sendCallOpening("The line has been quiet. Briefly check whether the other person is still there, in their language, then listen.")
        }
    }

    suspend fun dispatch(event: GeminiServerEvent, handle: suspend (GeminiServerEvent) -> Unit) = lock.withLock {
        val now = clock()
        trace.observe(event)
        referenceTurn.observe(event)
        if (event is GeminiServerEvent.CallerTranscript && opening.suppress()) {
            trace.log("openingSuppressed by=callerTranscript")
        }
        if (event is GeminiServerEvent.AudioChunk24k || event is GeminiServerEvent.ModelTranscript || event == GeminiServerEvent.Interrupted) {
            if (opening.suppress()) trace.log("openingSuppressed by=${event.javaClass.simpleName}")
        }
        if (!enabled) {
            if (event == GeminiServerEvent.Interrupted) flush()
            if (event is GeminiServerEvent.AudioChunk24k) {
                policy.awaitingReplySince?.let { logger.d("VaaniTiming", "speechEndMs=$it firstModelMs=$now") }
                policy.markResponseMeasured()
            }
            handle(event)
            return@withLock
        }
        when (event) {
            is GeminiServerEvent.CallerTranscript -> policy.transcript(event.text, now)
            is GeminiServerEvent.AudioChunk24k -> {
                val lastSpeech = policy.awaitingReplySince
                if (!policy.audio(now, event.pcm24k.size / 48L)) {
                    trace.droppedAudio(event.pcm24k.size)
                    return@withLock
                }
                if (lastSpeech != null) logger.d("VaaniTiming", "speechEndMs=$lastSpeech firstModelMs=$now")
            }
            GeminiServerEvent.Interrupted -> { policy.interrupt(serverConfirmed = true); flush() }
            GeminiServerEvent.TurnComplete -> policy.complete()
            is GeminiServerEvent.ToolCall -> {
                val remaining = event.calls.filter { call ->
                    when {
                        !policy.permitsOutput() && call.name != CallHoldTool.NAME -> {
                            client.sendToolResponse(call.id, call.name, "The caller interrupted or asked to wait.")
                            false
                        }
                        call.name == CallHoldTool.NAME -> {
                            policy.beginHold(now, (call.arguments?.get("seconds") as? JsonPrimitive)?.intOrNull)
                            trace.log("holdToolAccepted")
                            client.sendToolResponse(call.id, call.name, "Hold active.")
                            false
                        }
                        else -> true
                    }
                }
                if (remaining.any { it.name == com.kanhaji.vaani.domain.library.ReferenceLibrary.READ || it.name == CallContextTools.HISTORY }) {
                    policy.awaitingReferenceReply(now)
                }
                if (remaining.isNotEmpty()) handle(GeminiServerEvent.ToolCall(remaining))
                return@withLock
            }
            is GeminiServerEvent.ModelTranscript -> if (!policy.permitsOutput()) return@withLock
            else -> Unit
        }
        handle(event)
    }

    suspend fun handleReferenceCalls(
        event: GeminiServerEvent,
        references: com.kanhaji.vaani.domain.library.CallReferences
    ): GeminiServerEvent? {
        if (event !is GeminiServerEvent.ToolCall) return event
        val remaining = event.calls.filterNot { call ->
            if (call.name != com.kanhaji.vaani.domain.library.ReferenceLibrary.READ) return@filterNot false
            trace.log("referenceLookupRequested")
            val result = references.read(call)
            trace.log("referenceLookupResult available=${result.startsWith('{')} responseBytes=${result.encodeToByteArray().size}")
            client.sendToolResponse(call.id, call.name, referenceTurn.continuation(result))
            true
        }
        return if (remaining.isEmpty()) null else GeminiServerEvent.ToolCall(remaining)
    }

    suspend fun handleCallContext(event: GeminiServerEvent, context: LiveCallContext): GeminiServerEvent? {
        if (event !is GeminiServerEvent.ToolCall) return event
        val remaining = event.calls.filterNot { request ->
            val result = context.handle(request) ?: return@filterNot false
            trace.log("callContextTool tool=${request.name} responseBytes=${result.encodeToByteArray().size}")
            if (context.maySend()) client.sendToolResponse(request.id, request.name, result)
            true
        }
        return if (remaining.isEmpty()) null else GeminiServerEvent.ToolCall(remaining)
    }

    private suspend fun flush() {
        onFlush()
        metric("flushRequested", clock())
        trace.log("playbackFlush")
    }
}
