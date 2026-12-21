package com.kanhaji.vaani.testutil

import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.CallAudioFileWriter
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeGeminiSettingsRepository(
    initialKey: String? = "AIzaTestSecretKey1234",
    initialConfig: GeminiConfig = GeminiConfig(
        apiKeyMasked = if (initialKey.isNullOrBlank()) "" else "AIza••••1234",
        hasApiKey = !initialKey.isNullOrBlank()
    )
) : GeminiSettingsRepository {

    private var secretKey: String? = initialKey
    private val _config = MutableStateFlow(initialConfig)
    override val config: StateFlow<GeminiConfig> = _config.asStateFlow()

    override fun readApiKey(): String? = secretKey

    override fun saveApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        secretKey = cleaned.takeIf { it.isNotEmpty() }
        val masked = if (cleaned.length >= 8) "${cleaned.take(4)}••••${cleaned.takeLast(4)}" else "••••"
        _config.update {
            it.copy(
                apiKeyMasked = if (cleaned.isEmpty()) "" else masked,
                hasApiKey = cleaned.isNotEmpty()
            )
        }
    }

    override fun clearApiKey() {
        secretKey = null
        _config.update { it.copy(apiKeyMasked = "", hasApiKey = false) }
    }

    override fun updateModel(modelId: String) {
        _config.update { it.copy(modelId = modelId) }
    }

    override fun updateThinkingLevel(level: String) {
        _config.update { it.copy(thinkingLevel = level) }
    }

    override fun updateVoice(voiceName: String) {
        _config.update { it.copy(voiceName = voiceName) }
    }

    override fun updateSystemPrompt(prompt: String) {
        _config.update { it.copy(systemPrompt = prompt) }
    }

    override fun setMonitorLocally(enabled: Boolean) {
        _config.update { it.copy(monitorLocally = enabled) }
    }

    override fun setAutoMuteMic(enabled: Boolean) {
        _config.update { it.copy(autoMuteMic = enabled) }
    }
    override fun setLegacyMicrophoneMute(enabled: Boolean) {
        _config.update { it.copy(legacyMicrophoneMute = enabled) }
    }

    override fun setAutoAnswerEnabled(enabled: Boolean) {
        _config.update { it.copy(autoAnswerEnabled = enabled) }
    }

    override fun updateAutoAnswerDelaySeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            GeminiConfig.MIN_AUTO_ANSWER_DELAY_SECONDS,
            GeminiConfig.MAX_AUTO_ANSWER_DELAY_SECONDS
        )
        _config.update { it.copy(autoAnswerDelaySeconds = clamped) }
    }

    override fun updateAutoAnswerScope(scope: AutoAnswerScope) {
        _config.update { it.copy(autoAnswerScope = scope) }
    }

    override fun setAutoRecordCalls(enabled: Boolean) {
        _config.update { it.copy(autoRecordCalls = enabled) }
    }

    override fun setRecordingDirUri(uri: String?) {
        _config.update { it.copy(recordingDirUri = uri?.trim()?.takeIf { value -> value.isNotEmpty() }) }
    }
}

class FakeCallAudioBridge : CallAudioBridge {
    override var supportsPhysicalMicAutoMute = true
    override var supportsLegacyMicrophoneMute = false
    private val _rx = MutableSharedFlow<ByteArray>(extraBufferCapacity = 32)
    override val rxPcm16k: Flow<ByteArray> = _rx.asSharedFlow()
    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val errors: Flow<String> = _errors.asSharedFlow()
    private val _connected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> = _connected.asStateFlow()

    var startResult: DialerResult<Unit> = DialerResult.Success(Unit)
    var lastStartMode: BridgeMode? = null
    var startCount = 0
    var stopCount = 0
    var flushCount = 0
    val txChunks48k = mutableListOf<ByteArray>()

    suspend fun emitRx16k(pcm16k: ByteArray) = _rx.emit(pcm16k)

    suspend fun emitError(message: String) = _errors.emit(message)

    override suspend fun start(mode: BridgeMode): DialerResult<Unit> {
        startCount++
        lastStartMode = mode
        if (startResult is DialerResult.Success) _connected.value = true
        return startResult
    }

    override fun enqueueTx48k(pcm48k: ByteArray) {
        txChunks48k.add(pcm48k)
    }

    override fun flushTx() {
        flushCount++
    }

    override suspend fun stop() {
        stopCount++
        _connected.value = false
    }
}

data class FakeToolResponse(val id: String, val name: String, val result: String)

class FakeGeminiLiveClient : GeminiLiveClient {
    private val _events = MutableSharedFlow<GeminiServerEvent>(extraBufferCapacity = 32)
    override val events: Flow<GeminiServerEvent> = _events.asSharedFlow()

    var connectResult: DialerResult<Unit> = DialerResult.Success(Unit)
    var awaitSetup: suspend () -> Unit = {}
    val connectCalls = mutableListOf<Pair<String, GeminiSetupConfig>>()
    val sentAudio16k = mutableListOf<ByteArray>()
    val sentGreetings = mutableListOf<String>()
    val sentToolResponses = mutableListOf<FakeToolResponse>()
    var disconnectCount = 0

    suspend fun emitEvent(event: GeminiServerEvent) = _events.emit(event)

    override suspend fun connect(apiKey: String, setup: GeminiSetupConfig): DialerResult<Unit> {
        connectCalls.add(apiKey to setup)
        awaitSetup()
        return connectResult
    }

    override suspend fun sendAudio16k(pcm16k: ByteArray) {
        sentAudio16k.add(pcm16k)
    }

    override suspend fun sendClientGreeting(prompt: String) {
        sentGreetings.add(prompt)
    }

    override suspend fun sendToolResponse(id: String, name: String, result: String) {
        sentToolResponses.add(FakeToolResponse(id, name, result))
    }

    override suspend fun disconnect() {
        disconnectCount++
    }
}

class FakeLocalMonitor : LocalMonitor {
    var monitorEnabled = false
    val writtenChunks24k = mutableListOf<ByteArray>()
    val writtenChunks16k = mutableListOf<ByteArray>()
    var flushCount = 0
    var stopCount = 0

    override fun setEnabled(enable: Boolean) {
        monitorEnabled = enable
    }

    override fun write24k(pcm24k: ByteArray) {
        writtenChunks24k.add(pcm24k)
    }

    override fun write16k(pcm16k: ByteArray) {
        writtenChunks16k.add(pcm16k)
    }

    override fun flush() {
        flushCount++
    }

    override fun stop() {
        stopCount++
        monitorEnabled = false
    }
}

class FakeCallTranscriptRepository : CallTranscriptRepository {
    private val _sessions = MutableStateFlow<List<SavedCallTranscript>>(emptyList())
    override val sessions: StateFlow<List<SavedCallTranscript>> = _sessions.asStateFlow()

    override suspend fun saveSession(session: SavedCallTranscript) {
        _sessions.value = (listOf(session) + _sessions.value.filterNot { it.sessionId == session.sessionId })
            .sortedByDescending { it.startedAtMs }
    }

    override suspend fun deleteSession(sessionId: String) {
        _sessions.value = _sessions.value.filterNot { it.sessionId == sessionId }
    }

    override suspend fun clearAll() {
        _sessions.value = emptyList()
    }
}

class FakeCallRecordingRepository(
    private val tempDir: File = File("/tmp/vaani_fake_rec")
) : CallRecordingRepository {
    private val _recordings = MutableStateFlow<List<SavedCallRecording>>(emptyList())
    override val recordings: StateFlow<List<SavedCallRecording>> = _recordings.asStateFlow()

    override fun createOutputFile(sessionId: String): File = File(tempDir, "call_$sessionId.m4a")

    override suspend fun saveRecording(recording: SavedCallRecording) {
        _recordings.value = (listOf(recording) + _recordings.value.filterNot { it.id == recording.id })
            .sortedByDescending { it.startedAtMs }
    }

    override suspend fun deleteRecording(recordingId: String) {
        _recordings.value = _recordings.value.filterNot { it.id == recordingId }
    }

    override suspend fun clearAll() {
        _recordings.value = emptyList()
    }
}

class FakeCallAudioFileWriter(
    var finishReturnsSaved: Boolean = true
) : CallAudioFileWriter {
    var startedFile: File? = null
    val writtenChunks = mutableListOf<ByteArray>()
    var finishCount = 0
    var finishKeepFile: Boolean? = null

    override fun start(outputFile: File) {
        startedFile = outputFile
    }

    override fun writePcm16k(pcm16k: ByteArray): Long {
        writtenChunks.add(pcm16k.copyOf())
        return pcm16k.size / 2L
    }

    override fun finish(keepFile: Boolean): Boolean {
        finishCount++
        finishKeepFile = keepFile
        return keepFile && finishReturnsSaved && writtenChunks.isNotEmpty()
    }
}
