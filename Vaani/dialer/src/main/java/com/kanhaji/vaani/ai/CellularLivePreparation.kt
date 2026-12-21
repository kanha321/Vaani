package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.*

internal const val AUTO_ANSWER_WARM_SECONDS = 3
internal const val AUTO_ANSWER_GRACE_MS = 2_000L
internal const val CONNECTED_SETUP_MS = 3_000L

internal class CellularSetup(
    private val apiKey: String,
    private val config: GeminiSetupConfig,
    private val party: String?,
    private val taskVersions: List<Pair<Long, Long>>,
    private val instructionContactKey: String? = null
) {
    fun matches(other: CellularSetup): Boolean =
        apiKey == other.apiKey && config == other.config && party == other.party &&
            taskVersions == other.taskVersions && instructionContactKey == other.instructionContactKey

    suspend fun connect(client: GeminiLiveClient) = client.connect(apiKey, config)
}

internal class CellularConnection(
    scope: CoroutineScope,
    val client: GeminiLiveClient,
    build: suspend () -> CellularSetup?,
    logger: GeminiLogger
) {
    val setup = scope.async { build() }
    val result = scope.async {
        val request = setup.await() ?: return@async DialerResult.Failure(DialerError.PlatformFailure("Call is no longer eligible for Vaani"))
        client.setCellularActive(false)
        request.connect(client).also {
            if (it is DialerResult.Success) logger.cellularTiming("setupComplete")
        }
    }

    suspend fun close() = withContext(NonCancellable) {
        result.cancel()
        setup.cancelAndJoin()
        result.join()
        client.disconnect()
    }
}

/** Owns only unclaimed connections. The call session owns a connection after take(). */
internal class CellularLivePreparation(
    private val scope: CoroutineScope,
    private val factory: () -> GeminiLiveClient,
    private val logger: GeminiLogger
) {
    private data class Entry(val callId: String, val connection: CellularConnection, val expiry: Job)
    private var pending: Entry? = null

    @Synchronized
    fun prepare(callId: String, build: suspend () -> CellularSetup?) {
        if (pending?.callId == callId) return
        cancel(reason = "replaced")
        logger.cellularTiming("prewarmRequested")
        val connection = open(build)
        val expiry = scope.launch {
            delay(30_000)
            expire(connection)
        }
        pending = Entry(callId, connection, expiry)
    }

    @Synchronized
    fun take(callId: String): CellularConnection? {
        val entry = pending?.takeIf { it.callId == callId } ?: return null
        pending = null
        entry.expiry.cancel()
        return entry.connection
    }

    @Synchronized
    fun cancel(callId: String? = null, reason: String = "callChanged") {
        val entry = pending?.takeIf { callId == null || it.callId == callId } ?: return
        take(entry.callId)
        logger.cellularTiming("prewarmCancelled reason=$reason")
        scope.launch { entry.connection.close() }
    }

    @Synchronized
    private fun expire(connection: CellularConnection) {
        if (pending?.connection === connection) cancel(reason = "expired")
    }

    fun open(build: suspend () -> CellularSetup?) = CellularConnection(scope, factory(), build, logger)
}

internal fun GeminiLogger.cellularTiming(event: String) =
    d("VaaniTiming", "$event monotonicMs=${System.nanoTime() / 1_000_000}")
