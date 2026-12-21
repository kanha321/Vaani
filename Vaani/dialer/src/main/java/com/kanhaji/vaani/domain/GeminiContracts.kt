package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.GeminiConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject

data class GeminiSetupConfig(
    val modelId: String,
    val thinkingLevel: String,
    val voiceName: String,
    val systemInstruction: String,
    val resumptionHandle: String? = null,
    val outbound: Boolean = false,
    val personalAssistant: Boolean = false,
    val turnTaking: TurnTakingConfig? = null,
    val referenceLibrary: Boolean = false,
    val callHistoryTool: Boolean = false,
    val callbackTaskTool: Boolean = false,
    val scheduledOutcomeTool: Boolean = false
)

data class GeminiFunctionCall(
    val id: String,
    val name: String,
    val reason: String? = null,
    val arguments: JsonObject? = null
)

sealed interface GeminiServerEvent {
    data object SetupComplete : GeminiServerEvent
    data class AudioChunk24k(val pcm24k: ByteArray) : GeminiServerEvent
    data class CallerTranscript(val text: String) : GeminiServerEvent
    data class ModelTranscript(val text: String) : GeminiServerEvent
    data class ToolCall(val calls: List<GeminiFunctionCall>) : GeminiServerEvent
    data class ToolCallCancellation(val ids: List<String>) : GeminiServerEvent
    data object Interrupted : GeminiServerEvent
    data object TurnComplete : GeminiServerEvent
    data class SessionResumptionUpdate(val handle: String) : GeminiServerEvent
    data class GoAway(val timeLeft: String?) : GeminiServerEvent
    data class ServerError(val message: String) : GeminiServerEvent
    data class Disconnected(val reason: String?) : GeminiServerEvent
}

interface GeminiSettingsRepository {
    val config: StateFlow<GeminiConfig>
    fun readApiKey(): String?
    fun saveApiKey(apiKey: String)
    fun clearApiKey()
    fun updateModel(modelId: String)
    fun updateThinkingLevel(level: String)
    fun updateVoice(voiceName: String)
    fun updateSystemPrompt(prompt: String)
    fun updatePersonalInstructions(prompt: String) = Unit
    fun updateCallReferences(ids: Set<String>) = Unit
    fun setUsePreviousCallTranscripts(enabled: Boolean) = Unit
    fun setMonitorLocally(enabled: Boolean)
    fun setAutoMuteMic(enabled: Boolean)
    fun setLegacyMicrophoneMute(enabled: Boolean)
    fun setAutoAnswerEnabled(enabled: Boolean)
    fun updateAutoAnswerDelaySeconds(seconds: Int)
    fun updateAutoAnswerScope(scope: AutoAnswerScope)
    fun setAutoRecordCalls(enabled: Boolean)
    fun setRecordingDirUri(uri: String?)
}

enum class BridgeMode(val cliArg: String) {
    DUPLEX("duplex"),
    DUPLEX_LEGACY_MUTE("duplex-legacy-mute"),
    TX_ONLY("tx"),
    RX_ONLY("rx"),
    RECORD_UL_DL("record")
}

interface CallAudioBridge {
    val supportsPhysicalMicAutoMute: Boolean get() = true
    val supportsLegacyMicrophoneMute: Boolean get() = false
    val legacyMicrophoneMuted: Flow<Boolean?> get() = kotlinx.coroutines.flow.flowOf(null)
    val rxPcm16k: Flow<ByteArray>
    val errors: Flow<String>
    val isConnected: StateFlow<Boolean>
    suspend fun start(mode: BridgeMode = BridgeMode.DUPLEX): DialerResult<Unit>
    fun enqueueTx48k(pcm48k: ByteArray)
    fun flushTx()
    fun toggleLegacyMicrophoneMute(): Boolean = false
    suspend fun stop()
}

interface GeminiLiveClient {
    val isConnected: Boolean get() = true
    fun setCellularActive(active: Boolean) = Unit
    val events: Flow<GeminiServerEvent>
    suspend fun connect(apiKey: String, setup: GeminiSetupConfig): DialerResult<Unit>
    suspend fun sendAudio16k(pcm16k: ByteArray)
    suspend fun sendCallOpening(prompt: String) = sendClientGreeting(prompt)
    suspend fun sendClientGreeting(prompt: String)
    suspend fun sendToolResponse(id: String, name: String, result: String)
    suspend fun disconnect()
}

interface LocalMonitor {
    fun setEnabled(enable: Boolean)
    fun write24k(pcm24k: ByteArray)
    fun write16k(pcm16k: ByteArray)
    fun flush()
    fun stop()
}

interface GeminiLogger {
    fun d(tag: String, message: String)
    fun w(tag: String, message: String, error: Throwable? = null)

    object NoOp : GeminiLogger {
        override fun d(tag: String, message: String) = Unit
        override fun w(tag: String, message: String, error: Throwable?) = Unit
    }
}
