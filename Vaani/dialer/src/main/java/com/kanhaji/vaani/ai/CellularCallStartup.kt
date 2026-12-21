package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.library.CallReferences
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.GeminiConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class ResolvedCellularCall(
    val setup: CellularSetup,
    val config: GeminiConfig,
    val activation: CallActivation,
    val references: CallReferences,
    val context: LiveCallContext
)

internal class CellularCallStartup(
    private val calls: CallController,
    private val preparations: CellularLivePreparation,
    private val logger: GeminiLogger,
    private val main: CoroutineDispatcher
) {
    suspend fun run(
        call: ActiveCallState,
        pickup: Boolean,
        autoEligible: (() -> Boolean)?,
        warm: CellularConnection?,
        current: () -> Boolean,
        commitPickup: () -> Unit,
        resolve: suspend (ActiveCallState) -> ResolvedCellularCall?,
        onError: (String) -> Unit,
        onReady: suspend (ActiveCallState, ResolvedCellularCall, GeminiLiveClient) -> Unit
    ) {
        var connection = warm
        var reused = warm != null
        var openedCold = false
        var connected = !pickup
        suspend fun select(setup: CellularSetup): CellularConnection? {
            connection?.let { existing ->
                if (existing.setup.await()?.matches(setup) == true) return existing
                existing.close()
            }
            connection = null
            if (openedCold) return null
            openedCold = true
            reused = false
            return preparations.open { setup }.also { connection = it }
        }
        suspend fun ready(setup: CellularSetup, retry: Boolean = true): Boolean {
            val selected = select(setup) ?: return false
            if (selected.result.await() is DialerResult.Success && selected.client.isConnected) return true
            if (!reused || !retry) return false
            selected.close()
            connection = null
            val cold = select(setup) ?: return false
            return cold.result.await() is DialerResult.Success && cold.client.isConnected
        }
        try {
            if (pickup) {
                if (autoEligible != null) {
                    val canAnswer = withTimeoutOrNull(AUTO_ANSWER_GRACE_MS) {
                        val resolved = resolve(call) ?: return@withTimeoutOrNull false
                        if (!ready(resolved.setup, retry = false) || !autoEligible()) return@withTimeoutOrNull false
                        val ringing = calls.callState.value?.takeIf {
                            it.callId == call.callId && it.phase == ActiveCallPhase.RINGING
                        } ?: return@withTimeoutOrNull false
                        resolve(ringing)?.setup?.matches(resolved.setup) == true
                    } == true
                    if (!canAnswer || !autoEligible()) {
                        logger.cellularTiming("autoAnswerSkipped reason=setupOrEligibility")
                        return
                    }
                } else if (connection == null) {
                    openedCold = true
                    connection = preparations.open { resolve(call)?.setup }
                }
                val answered = withContext(main) {
                    if (!current() || autoEligible?.invoke() == false) return@withContext false
                    commitPickup()
                    calls.answerForVaani(call.callId)
                }
                if (!answered) return
            }
            val active = if (pickup) withTimeoutOrNull(10_000) {
                calls.callState.first { it?.callId != call.callId ||
                    it.phase == ActiveCallPhase.ACTIVE || it.phase == ActiveCallPhase.DISCONNECTED }
            } else calls.callState.value
            if (!current() || active?.callId != call.callId || active.phase != ActiveCallPhase.ACTIVE) return
            connected = true
            logger.cellularTiming("callActive")
            val resolved = withTimeoutOrNull(CONNECTED_SETUP_MS) {
                val latest = resolve(active) ?: return@withTimeoutOrNull null
                if (ready(latest.setup)) latest else null
            }
            if (!current() || calls.callState.value?.let { it.callId == call.callId && it.phase == ActiveCallPhase.ACTIVE } != true) return
            val client = connection?.client
            if (resolved == null || client == null || !client.isConnected) {
                onError("Vaani Live could not get ready. You can continue this call yourself.")
                return
            }
            logger.cellularTiming("sessionActivated reused=$reused")
            client.setCellularActive(true)
            onReady(active, resolved, client)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            logger.cellularTiming("startupFailed reason=${failure.javaClass.simpleName}")
            if (connected || autoEligible == null) onError("Vaani Live could not get ready. You can continue this call yourself.")
        } finally {
            connection?.close()
        }
    }
}
