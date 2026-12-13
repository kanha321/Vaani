package com.kanhaji.vaani.ai.assistant

import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import com.kanhaji.vaani.domain.assistant.personalAssistantInstructions
import com.kanhaji.vaani.domain.assistant.AssistantRecipient
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.GeminiConfig
import java.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class AssistantLiveSession(
    private val client: OkHttpGeminiLiveClient,
    private val monitor: AssistantPlayback,
    private val settings: GeminiSettingsRepository
) {
    val events = client.events

    suspend fun connect(clock: Clock, references: com.kanhaji.vaani.domain.library.SessionReferences): Boolean {
        val key = settings.readApiKey()?.takeIf { it.isNotBlank() } ?: return false
        val config = settings.config.value
        val model = config.modelId.takeUnless { it.isBlank() || it.contains("translate", ignoreCase = true) }
            ?: GeminiConfig.DEFAULT_MODEL
        return client.connect(key, references.configure(GeminiSetupConfig(
            modelId = model,
            thinkingLevel = config.thinkingLevel,
            voiceName = config.voiceName,
            systemInstruction = personalAssistantInstructions(clock, config.personalInstructions),
            personalAssistant = true
        ))) is DialerResult.Success
    }

    fun sendPrivateTurn(payload: String) = client.sendRealtimeText(payload)

    fun send(text: String) = client.sendRealtimeText(AssistantPrivacy.redact(text))

    fun sendSelection(recipient: AssistantRecipient, request: String = "Continue the previous request or ask what the user wants to do.") =
        client.sendRealtimeText("Recipient selected locally: ${recipient.toRemoteReference()}. ${AssistantPrivacy.redact(request)}")

    suspend fun reply(id: String, name: String, response: String) = client.sendToolResponse(id, name, response)

    fun play(event: GeminiServerEvent.AudioChunk24k) = monitor.play(event.pcm24k)
    fun enablePlayback() = monitor.start()
    suspend fun drain() = monitor.drain()
    fun silence() = monitor.stop()
    suspend fun close() = withContext(NonCancellable) {
        silence()
        client.disconnect()
    }
}
