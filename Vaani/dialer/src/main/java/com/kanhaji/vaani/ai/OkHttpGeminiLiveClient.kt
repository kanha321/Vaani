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
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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
        if (prompt.isNotBlank()) logger.d(VaaniConstants.TAG_GEMINI,
            "clientGreeting queued=${activeSocket?.send(GeminiProtocol.buildClientContentJson(prompt)) == true}")
    }
    override suspend fun sendCallOpening(prompt: String) {
        logger.d(VaaniConstants.TAG_GEMINI, "callCue queued=${sendRealtimeText(prompt)}")
    }
    internal fun sendRealtimeText(text: String): Boolean =
        activeSocket?.send(GeminiProtocol.buildRealtimeTextJson(text)) == true
    override suspend fun sendToolResponse(id: String, name: String, result: String) {
        if (name.isNotBlank() && activeSocket?.send(GeminiProtocol.buildToolResponseJson(id, name, result)) != true)
            logger.w(VaaniConstants.TAG_GEMINI, "toolResponseEnqueueFailed")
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
        val previous = activeSocket
        val attempt = nextSocketAttempt.incrementAndGet()
        val listener = GeminiSocketListener(
            setup = setup, attempt = attempt,
            deferred = deferred,
            logger = logger,
            onReady = { ws -> synchronized(socketLock) {
                val expected = if (replaceExisting) activeSocket === ws else activeSocket === previous
                if (expected && !manualClose.get()) { activeSocket = ws; true } else false
            } },
            isActiveSocket = { activeSocket === it },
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
        logger.d(VaaniConstants.TAG_GEMINI, "socket=$attempt connecting rotation=${!replaceExisting}")
        val socket = wsClient.newWebSocket(Request.Builder().url(liveSocketUrl(endpointUrl, apiKey)).build(), listener)
        synchronized(socketLock) { if (replaceExisting) activeSocket = socket }
        val result = withTimeoutOrNull(SETUP_TIMEOUT_MS) { deferred.await() }
            ?: DialerResult.Failure(DialerError.PlatformFailure("Vaani Live setup timed out"))
        if (result is DialerResult.Failure) socket.close(1000, "Setup failed")
        return result
    }
    private fun handleGoAway() {
        val key = lastApiKey ?: return
        val setup = lastSetup ?: return
        val handle = latestHandle ?: run {
            logger.w(VaaniConstants.TAG_GEMINI, "socketRotationSkipped noResumptionHandle")
            return
        }
        if (setup.personalAssistant || manualClose.get() || !reconnecting.compareAndSet(false, true)) return
        scope.launch {
            try {
                val previous = activeSocket
                logger.d(VaaniConstants.TAG_GEMINI, "socketRotationStarted resumeHandlePresent=true")
                val result = openAndAwaitSetup(key, setup.copy(resumptionHandle = handle), replaceExisting = false)
                logger.d(VaaniConstants.TAG_GEMINI, "socketRotationFinished success=${result is DialerResult.Success}")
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
    companion object {
        private val nextSocketAttempt = AtomicInteger()
        const val DEFAULT_ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private const val SETUP_TIMEOUT_MS = 15_000L
    }
}
