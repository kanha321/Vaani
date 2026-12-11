package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket

class OkHttpGeminiLiveClient(
    httpClient: OkHttpClient,
    private val dispatchers: AppDispatchers,
    private val endpointUrl: String = DEFAULT_ENDPOINT,
    private val logger: GeminiLogger = GeminiLogger.NoOp
) : GeminiLiveClient {

    private val wsClient = httpClient.newBuilder().pingInterval(20, TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _events = MutableSharedFlow<GeminiServerEvent>(extraBufferCapacity = 1024)
    override val events: Flow<GeminiServerEvent> = _events.asSharedFlow()

    private val socketLock = Any()
    private val manualClose = AtomicBoolean(false)
    private val reconnecting = AtomicBoolean(false)

    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var setupDeferred: CompletableDeferred<DialerResult<Unit>>? = null
    @Volatile private var latestHandle: String? = null
    @Volatile private var lastApiKey: String? = null
    @Volatile private var lastSetup: GeminiSetupConfig? = null

    override suspend fun connect(apiKey: String, setup: GeminiSetupConfig): DialerResult<Unit> =
        withContext(dispatchers.io) {
            closeSocketOnly()
            manualClose.set(false)
            lastApiKey = apiKey
            lastSetup = setup
            latestHandle = setup.resumptionHandle
            openAndAwaitSetup(apiKey, setup, replaceExisting = true)
        }

    override suspend fun sendAudio16k(pcm16k: ByteArray) {
        if (pcm16k.isNotEmpty()) activeSocket?.send(GeminiProtocol.buildAudioInputJson(pcm16k))
    }

    override suspend fun sendClientGreeting(prompt: String) {
        if (prompt.isNotBlank()) activeSocket?.send(GeminiProtocol.buildClientContentJson(prompt))
    }

    override suspend fun sendScheduledOpening(prompt: String) { sendRealtimeText(prompt) }
    internal fun sendRealtimeText(text: String): Boolean =
        activeSocket?.send(GeminiProtocol.buildRealtimeTextJson(text)) == true

    override suspend fun sendToolResponse(id: String, name: String, result: String) {
        if (name.isNotBlank()) activeSocket?.send(GeminiProtocol.buildToolResponseJson(id, name, result))
    }

    override suspend fun disconnect() = withContext(dispatchers.io) {
        manualClose.set(true)
        reconnecting.set(false)
        closeSocketOnly()
        if (lastSetup?.personalAssistant == true) lastApiKey = null
    }

    private suspend fun openAndAwaitSetup(
        apiKey: String,
        setup: GeminiSetupConfig,
        replaceExisting: Boolean
    ): DialerResult<Unit> {
        val deferred = CompletableDeferred<DialerResult<Unit>>()
        setupDeferred = deferred
        val listener = GeminiSocketListener(
            setup = setup,
            deferred = deferred,
            replaceExisting = replaceExisting,
            logger = logger,
            onActivated = { ws, replace ->
                if (!replace) synchronized(socketLock) { activeSocket = ws }
            },
            onResumptionHandle = { latestHandle = it },
            onGoAway = ::handleGoAway,
            onEvent = { _events.tryEmit(it) },
            isManualClose = { manualClose.get() },
            onSocketEnded = { ws, reason ->
                val wasActive = synchronized(socketLock) {
                    if (activeSocket === ws) { activeSocket = null; true } else false
                }
                if (wasActive && !manualClose.get()) _events.tryEmit(GeminiServerEvent.Disconnected(reason))
            }
        )
        logger.d(VaaniConstants.TAG_GEMINI, "Connecting WS url=$endpointUrl model=${setup.modelId}")
        val socket = wsClient.newWebSocket(Request.Builder().url(buildUrl(apiKey)).build(), listener)
        synchronized(socketLock) { if (replaceExisting || activeSocket == null) activeSocket = socket }
        return withTimeoutOrNull(SETUP_TIMEOUT_MS) { deferred.await() }
            ?: run {
                socket.close(1000, "Setup timeout")
                DialerResult.Failure(DialerError.PlatformFailure("Gemini Live setup timed out"))
            }
    }

    private fun handleGoAway() {
        val key = lastApiKey ?: return
        val setup = lastSetup ?: return
        if (setup.personalAssistant || manualClose.get() || !reconnecting.compareAndSet(false, true)) return
        scope.launch {
            try {
                val previous = activeSocket
                val result = openAndAwaitSetup(key, setup.copy(resumptionHandle = latestHandle), replaceExisting = false)
                if (result is DialerResult.Success) previous?.close(1000, "Rotated")
            } finally {
                reconnecting.set(false)
            }
        }
    }

    private fun closeSocketOnly() {
        val existing = synchronized(socketLock) { activeSocket.also { activeSocket = null } }
        existing?.close(1000, "Client closed")
        setupDeferred?.complete(DialerResult.Failure(DialerError.PlatformFailure("Connection cancelled")))
        setupDeferred = null
    }

    private fun buildUrl(apiKey: String): String {
        val separator = if ('?' in endpointUrl) '&' else '?'
        return "$endpointUrl${separator}key=${URLEncoder.encode(apiKey, "UTF-8")}"
    }

    companion object {
        const val DEFAULT_ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private const val SETUP_TIMEOUT_MS = 15_000L
    }
}
