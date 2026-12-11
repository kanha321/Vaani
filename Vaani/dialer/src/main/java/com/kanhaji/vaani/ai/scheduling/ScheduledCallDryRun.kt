package com.kanhaji.vaani.ai.scheduling

import com.kanhaji.vaani.ai.LocalAudioMonitor
import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.domain.scheduling.OutboundPrompt
import com.kanhaji.vaani.domain.scheduling.SimulatedOutboundTools
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class ScheduledCallDryRun(
    private val settings: GeminiSettingsRepository,
    private val microphone: DryRunMicrophone,
    private val clientFactory: () -> OkHttpGeminiLiveClient
) {
    suspend fun run(draft: ScheduleDraft, onListening: () -> Unit): String = coroutineScope {
        val key = settings.readApiKey() ?: return@coroutineScope "Add a Gemini API key in Settings."
        val config = settings.config.value
        if (config.modelId.contains("translate", ignoreCase = true)) {
            return@coroutineScope "Choose a conversational Gemini Live model."
        }
        val client = clientFactory()
        val monitor = LocalAudioMonitor()
        val tools = SimulatedOutboundTools()
        try {
            val connection = withTimeoutOrNull(10_000) {
                client.connect(key, GeminiSetupConfig(
                    config.modelId, config.thinkingLevel, config.voiceName, OutboundPrompt.build(draft), outbound = true
                ))
            }
            if (connection !is DialerResult.Success) return@coroutineScope "Could not connect to Gemini Live."
            monitor.setEnabled(true)
            onListening()
            val capture = launch(start = CoroutineStart.UNDISPATCHED) { microphone.stream(client) }
            val ended = try {
                withTimeoutOrNull(5 * 60_000L) {
                    client.events.first { event ->
                        when (event) {
                            is GeminiServerEvent.AudioChunk24k -> monitor.write24k(event.pcm24k)
                            GeminiServerEvent.Interrupted -> monitor.flush()
                            is GeminiServerEvent.ToolCall -> event.calls.forEach {
                                client.sendToolResponse(it.id, it.name, tools.handle(it))
                            }
                            is GeminiServerEvent.Disconnected, is GeminiServerEvent.ServerError -> return@first true
                            GeminiServerEvent.TurnComplete -> if (tools.complete) return@first true
                            else -> Unit
                        }
                        false
                    }
                }
            } finally {
                capture.cancel()
            }
            when {
                tools.complete -> "Dry run complete."
                ended == null -> "Dry run reached the time limit."
                else -> "Gemini Live disconnected."
            }
        } finally {
            monitor.stop()
            withContext(NonCancellable) { client.disconnect() }
        }
    }
}
