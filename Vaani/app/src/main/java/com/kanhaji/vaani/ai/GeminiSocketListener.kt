package com.kanhaji.vaani.ai

import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

internal class GeminiSocketListener(
    private val setup: GeminiSetupConfig,
    private val deferred: CompletableDeferred<DialerResult<Unit>>,
    private val replaceExisting: Boolean,
    private val logger: GeminiLogger,
    private val onActivated: (WebSocket, Boolean) -> Unit,
    private val onResumptionHandle: (String) -> Unit,
    private val onGoAway: () -> Unit,
    private val onEvent: (GeminiServerEvent) -> Unit,
    private val isManualClose: () -> Boolean,
    private val onSocketEnded: (WebSocket, String?) -> Unit
) : WebSocketListener() {

    override fun onOpen(webSocket: WebSocket, response: Response) {
        onActivated(webSocket, replaceExisting)
        val payload = GeminiProtocol.buildSetupJson(setup)
        logger.d(VaaniConstants.TAG_GEMINI, "WS open -> setup: $payload")
        if (!webSocket.send(payload)) {
            logger.w(VaaniConstants.TAG_GEMINI, "Failed to enqueue setup frame")
            deferred.complete(DialerResult.Failure(DialerError.PlatformFailure("Failed to send setup")))
        }
    }

    override fun onMessage(webSocket: WebSocket, text: String) = dispatchJson(text)

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) = dispatchJson(bytes.utf8())

    private fun dispatchJson(raw: String) {
        val parsed = GeminiProtocol.parseServerEvents(raw)
        if (parsed.isEmpty() && !GeminiProtocol.isIgnorableAck(raw)) {
            logger.w(VaaniConstants.TAG_GEMINI, "Unparsed WS frame: $raw")
        }
        for (event in parsed) {
            when (event) {
                is GeminiServerEvent.SetupComplete -> {
                    logger.d(VaaniConstants.TAG_GEMINI, "WS setupComplete")
                    deferred.complete(DialerResult.Success(Unit))
                }
                is GeminiServerEvent.SessionResumptionUpdate -> onResumptionHandle(event.handle)
                is GeminiServerEvent.ServerError -> {
                    logger.w(VaaniConstants.TAG_GEMINI, "WS serverError: $raw")
                    deferred.complete(DialerResult.Failure(DialerError.PlatformFailure(event.message)))
                }
                is GeminiServerEvent.GoAway -> {
                    logger.d(VaaniConstants.TAG_GEMINI, "WS goAway timeLeft=${event.timeLeft}")
                    onGoAway()
                }
                else -> Unit
            }
            onEvent(event)
        }
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        if (!isManualClose()) logger.w(VaaniConstants.TAG_GEMINI, "WS closing code=$code reason=$reason")
        webSocket.close(1000, null)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        val message = reason.ifBlank { "WS closed ($code)" }
        if (isManualClose()) logger.d(VaaniConstants.TAG_GEMINI, "WS closed cleanly ($code)")
        else logger.w(VaaniConstants.TAG_GEMINI, "WS closed code=$code reason=$reason")
        deferred.complete(DialerResult.Failure(DialerError.PlatformFailure(message)))
        onSocketEnded(webSocket, message)
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        if (isManualClose()) {
            deferred.complete(DialerResult.Failure(DialerError.PlatformFailure("Connection closed")))
            onSocketEnded(webSocket, null)
            return
        }
        val bodySnippet = response?.let { runCatching { it.peekBody(1024).string() }.getOrNull() }
        val message = response?.let {
            val detail = bodySnippet?.takeIf { b -> b.isNotBlank() } ?: it.message
            "HTTP ${it.code}: $detail"
        } ?: (t.message ?: "WebSocket error")
        logger.w(VaaniConstants.TAG_GEMINI, "WS failure: $message", t)
        deferred.complete(DialerResult.Failure(DialerError.PlatformFailure(message)))
        onSocketEnded(webSocket, message)
    }
}
