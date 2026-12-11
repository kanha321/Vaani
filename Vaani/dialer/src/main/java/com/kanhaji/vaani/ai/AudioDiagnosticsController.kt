package com.kanhaji.vaani.ai

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.AudioResampler
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.model.AudioDiagnosticsState
import com.kanhaji.vaani.model.AudioTestMode
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

class AudioDiagnosticsController(
    private val audioBridge: CallAudioBridge,
    private val localMonitor: LocalMonitor,
    private val dispatchers: AppDispatchers,
    private val logger: GeminiLogger = GeminiLogger.NoOp
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _state = MutableStateFlow(AudioDiagnosticsState())
    val state: StateFlow<AudioDiagnosticsState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var cleanupJob: Job? = null

    @Volatile
    private var sessionToken = 0L

    fun startTxToneTest() = launchMode(AudioTestMode.TX_TONE, BridgeMode.TX_ONLY) { streamTxTone() }

    fun startRxCaptureTest() = launchMode(AudioTestMode.RX_CAPTURE, BridgeMode.RX_ONLY) { streamRx(echoToTx = false) }

    fun startEchoLoopTest() = launchMode(AudioTestMode.ECHO_LOOP, BridgeMode.DUPLEX) { streamRx(echoToTx = true) }

    fun toggleMonitorRxLocally() {
        val next = !_state.value.monitorRxLocally
        _state.update { it.copy(monitorRxLocally = next) }
        localMonitor.setEnabled(next)
        if (!next) localMonitor.flush()
    }

    fun clearError() = _state.update { it.copy(errorMessage = null) }

    fun stop() {
        if (activeJob == null && _state.value.activeTest == AudioTestMode.NONE) return
        finishSession(errorMessage = null, releaseBridge = true)
    }

    fun detachForHandoff() {
        if (activeJob == null && _state.value.activeTest == AudioTestMode.NONE) return
        finishSession(errorMessage = null, releaseBridge = false)
    }

    private fun launchMode(mode: AudioTestMode, bridgeMode: BridgeMode, runner: suspend () -> Unit) {
        val token = ++sessionToken
        val prevJob = activeJob
        val prevCleanup = cleanupJob
        prevJob?.cancel()
        _state.value = AudioDiagnosticsState(activeTest = mode)
        activeJob = scope.launch {
            runCatching { prevCleanup?.join() }
            runCatching { prevJob?.cancelAndJoin() }
            if (token != sessionToken) return@launch
            when (val started = audioBridge.start(bridgeMode)) {
                is DialerResult.Failure -> {
                    val msg = started.error.toUserMessage()
                    logger.w(TAG, "Diagnostics start failed ($mode): $msg")
                    if (token == sessionToken) finishSession(msg, releaseBridge = true)
                    return@launch
                }
                is DialerResult.Success -> logger.d(TAG, "Diagnostics started: $mode ($bridgeMode)")
            }
            try {
                coroutineScope {
                    val errJob = launch {
                        audioBridge.errors.collect { msg ->
                            logger.w(TAG, "Diagnostics bridge error: $msg")
                            if (token == sessionToken) finishSession(msg, releaseBridge = true)
                        }
                    }
                    runner(); errJob.cancel()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                logger.w(TAG, "Diagnostics failed unexpectedly", error)
                if (token == sessionToken) finishSession(error.message ?: "Audio bridge diagnostics failed", releaseBridge = true)
            }
        }
    }

    private suspend fun streamTxTone() {
        var phase = 0.0
        while (coroutineContext.isActive) {
            val (frame, nextPhase) = AudioResampler.generateSineFrame48k(TONE_HZ, phase)
            phase = nextPhase
            audioBridge.enqueueTx48k(frame)
            _state.update { it.copy(txChunks = it.txChunks + 1L) }
            delay(FRAME_DELAY_MS)
        }
    }

    private suspend fun streamRx(echoToTx: Boolean) {
        audioBridge.rxPcm16k.collect { pcm16k ->
            val rms = AudioResampler.computeRms(pcm16k)
            if (_state.value.monitorRxLocally) localMonitor.write16k(pcm16k)
            val txDelta = if (echoToTx) { audioBridge.enqueueTx48k(AudioResampler.upsample16kTo48kMono(pcm16k)); 1L } else 0L
            _state.update { it.copy(rxChunks = it.rxChunks + 1L, txChunks = it.txChunks + txDelta, rxRms = rms) }
        }
    }

    private fun finishSession(errorMessage: String?, releaseBridge: Boolean) {
        sessionToken++
        val jobToCancel = activeJob; activeJob = null
        val prevCleanup = cleanupJob; jobToCancel?.cancel()
        _state.update { it.copy(activeTest = AudioTestMode.NONE, monitorRxLocally = false, errorMessage = errorMessage ?: it.errorMessage) }
        cleanupJob = scope.launch {
            runCatching { prevCleanup?.join() }; runCatching { jobToCancel?.cancelAndJoin() }
            runCatching { localMonitor.setEnabled(false); localMonitor.stop() }
            if (releaseBridge) runCatching { audioBridge.stop() }
        }
    }

    private companion object { const val TAG = "AudioDiagnostics"; const val FRAME_DELAY_MS = 20L; const val TONE_HZ = 880.0 }
}
