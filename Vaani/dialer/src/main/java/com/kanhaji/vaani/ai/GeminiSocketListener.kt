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
    private val attempt: Int,
    private val deferred: CompletableDeferred<DialerResult<Unit>>,
    private val logger: GeminiLogger,
    private val onReady: (WebSocket) -> Boolean,
    private val isActiveSocket: (WebSocket) -> Boolean,
    private val onResumptionHandle: (String) -> Unit,
    private val onGoAway: () -> Unit,
    private val onEvent: (GeminiServerEvent) -> Unit,
    private val isManualClose: () -> Boolean,
    private val onSocketEnded: (WebSocket, String?) -> Unit
) : WebSocketListener() {

    override fun onOpen(webSocket: WebSocket, response: Response) {
        val payload = GeminiProtocol.buildSetupJson(setup)
        logger.d(VaaniConstants.TAG_GEMINI, "socket=$attempt opened resumeHandlePresent=${setup.resumptionHandle != null} referencesEnabled=${setup.referenceLibrary}")
        if (!webSocket.send(payload)) {
            logger.w(VaaniConstants.TAG_GEMINI, "socket=$attempt setupEnqueueFailed")
            deferred.complete(DialerResult.Failure(DialerError.PlatformFailure("Failed to send setup")))
        }
    }

    override fun onMessage(webSocket: WebSocket, text: String) = dispatchJson(webSocket, text)

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) = dispatchJson(webSocket, bytes.utf8())

    private fun dispatchJson(webSocket: WebSocket, raw: String) {
        val parsed = GeminiProtocol.parseServerEvents(raw)
        if (parsed.isEmpty() && !GeminiProtocol.isIgnorableAck(raw)) {
            logger.w(VaaniConstants.TAG_GEMINI, "socket=$attempt unparsedFrame bytes=${raw.length}")
        }
        for (event in parsed) {
            if (event != GeminiServerEvent.SetupComplete && event !is GeminiServerEvent.ServerError && !isActiveSocket(webSocket)) continue
            when (event) {
                is GeminiServerEvent.SetupComplete -> {
                    if (!onReady(webSocket)) {
                        deferred.complete(DialerResult.Failure(DialerError.PlatformFailure("Connection superseded")))
                        webSocket.close(1000, "Superseded")
                        return
                    }
                    logger.d(VaaniConstants.TAG_GEMINI, "socket=$attempt setupComplete")
                    deferred.complete(DialerResult.Success(Unit))
                }
                is GeminiServerEvent.SessionResumptionUpdate -> onResumptionHandle(event.handle)
                is GeminiServerEvent.ServerError -> {
                    logger.w(VaaniConstants.TAG_GEMINI, "socket=$attempt serverError")
                    deferred.complete(DialerResult.Failure(DialerError.PlatformFailure(event.message)))
                }
                is GeminiServerEvent.GoAway -> {
                    logger.d(VaaniConstants.TAG_GEMINI, "socket=$attempt goAway")
                    onGoAway()
                }
                else -> Unit
            }
            if (isActiveSocket(webSocket)) onEvent(event)
        }
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        if (!isManualClose()) logger.w(VaaniConstants.TAG_GEMINI, "socket=$attempt closing code=$code")
        webSocket.close(1000, null)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        val message = reason.ifBlank { "WS closed ($code)" }
        if (isManualClose()) logger.d(VaaniConstants.TAG_GEMINI, "socket=$attempt closed code=$code manual=true")
        else logger.w(VaaniConstants.TAG_GEMINI, "socket=$attempt closed code=$code manual=false")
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
        logger.w(VaaniConstants.TAG_GEMINI, "socket=$attempt failure type=${t.javaClass.simpleName} httpCode=${response?.code}")
        deferred.complete(DialerResult.Failure(DialerError.PlatformFailure(message)))
        onSocketEnded(webSocket, message)
    }
}
