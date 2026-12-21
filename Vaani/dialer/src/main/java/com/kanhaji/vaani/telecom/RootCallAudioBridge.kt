package com.kanhaji.vaani.telecom

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.util.Log
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import java.io.DataInputStream
import java.io.EOFException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RootCallAudioBridge(
    private val dispatchers: AppDispatchers
) : CallAudioBridge {

    override val supportsPhysicalMicAutoMute: Boolean get() = !isRealmeXt
    override val supportsLegacyMicrophoneMute: Boolean get() = isRealmeXt
    private val legacyMute = LegacyMicrophoneControl()
    override val legacyMicrophoneMuted = legacyMute.muted
    override fun toggleLegacyMicrophoneMute(): Boolean = legacyMute.toggle(txChannel)
    companion object {
        private const val ACCEPT_TIMEOUT_MS = 5_000L
    }
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val lifecycleMutex = Mutex()
    private val _rxPcm16k = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val rxPcm16k: Flow<ByteArray> = _rxPcm16k.asSharedFlow()
    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val errors: Flow<String> = _errors.asSharedFlow()
    private val _isConnected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile private var txChannel: BridgeTransmitQueue? = null
    @Volatile private var serverSocket: LocalServerSocket? = null
    @Volatile private var clientSocket: LocalSocket? = null
    @Volatile private var rootProcess: Process? = null
    @Volatile private var manualStop = false
    private var readerJob: Job? = null
    private var writerJob: Job? = null
    private var logJob: Job? = null

    override suspend fun start(mode: BridgeMode): DialerResult<Unit> = lifecycleMutex.withLock {
        withContext(dispatchers.io) {
            stopLocked()
            manualStop = false
            val socketName = "vaani_bridge_${UUID.randomUUID()}"
            val channel = BridgeTransmitQueue()
            runCatching {
                val server = LocalServerSocket(socketName).also { serverSocket = it }
                Log.d(VaaniConstants.TAG_TELECOM, "Starting root bridge socket=$socketName mode=${mode.cliArg}")
                val cmd = "pkill -INT -x vaani_audio_bridge 2>/dev/null; exec $CELLULAR_BRIDGE_PATH --socket $socketName --mode ${mode.cliArg}"
                val proc = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start().also { rootProcess = it }
                logJob = scope.launch {
                    runCatching { proc.inputStream.bufferedReader().forEachLine { Log.w(VaaniConstants.TAG_TELECOM, "bridge: $it") } }
                }
                val watchdog = scope.launch { delay(ACCEPT_TIMEOUT_MS); if (!_isConnected.value) runCatching { server.close() } }
                val accepted = try { server.accept() } finally { watchdog.cancel() }
                if (accepted.peerCredentials.uid != 0) { accepted.close(); throw SecurityException("Rejected non-root bridge peer") }
                clientSocket = accepted
                val usesLegacyMute = mode == BridgeMode.DUPLEX_LEGACY_MUTE
                if (isRealmeXt) awaitRealmeXtAudio(accepted, usesLegacyMute)
                Log.d(VaaniConstants.TAG_TELECOM, "Root bridge connected uid=0 (${mode.cliArg})")
                txChannel = channel; _isConnected.value = true
                if (usesLegacyMute) legacyMute.update(true)
                startIoLoops(accepted, channel)
            }.fold(
                onSuccess = { DialerResult.Success(Unit) },
                onFailure = { error ->
                    Log.w(VaaniConstants.TAG_TELECOM, "Failed to start root audio bridge", error)
                    stopLocked()
                    DialerResult.Failure(DialerError.PlatformFailure(error.message ?: "Bridge start failed"))
                }
            )
        }
    }

    override fun enqueueTx48k(pcm48k: ByteArray) {
        val ch = txChannel ?: return
        if (!_isConnected.value || pcm48k.isEmpty()) return
        if (!ch.enqueue(pcm48k) && _isConnected.value) _errors.tryEmit("Call audio queue is full")
    }

    override fun flushTx() {
        val ch = txChannel ?: return
        if (_isConnected.value) ch.flush()
    }

    override suspend fun stop() = lifecycleMutex.withLock { withContext(dispatchers.io) { stopLocked() } }

    private fun stopLocked() {
        manualStop = true; _isConnected.value = false
        legacyMute.update(null)
        val ch = txChannel; txChannel = null; ch?.close()
        readerJob?.cancel(); writerJob?.cancel(); logJob?.cancel()
        runCatching { clientSocket?.close() }; runCatching { serverSocket?.close() }
        clientSocket = null; serverSocket = null
        val process = rootProcess
        rootProcess = null
        if (process != null && !process.waitFor(800, TimeUnit.MILLISECONDS)) process.destroyForcibly()
    }

    private fun startIoLoops(socket: LocalSocket, channel: BridgeTransmitQueue) {
        readerJob = scope.launch {
            var reportedError = false
            runCatching {
                val input = DataInputStream(socket.inputStream)
                while (_isConnected.value) {
                    val frame = BridgeSocketFramer.readFrame(input) ?: break
                    when (frame.type) {
                        BridgeSocketFramer.MSG_RX_PCM -> if (frame.payload.isNotEmpty()) _rxPcm16k.tryEmit(frame.payload)
                        BridgeSocketFramer.MSG_LEGACY_MUTE_STATE -> frame.payload.singleOrNull()?.let(legacyMute::acknowledge)
                        BridgeSocketFramer.MSG_ERROR -> { reportedError = true; _errors.tryEmit(frame.payload.decodeToString().ifBlank { "Native audio bridge error" }) }
                    }
                }
            }.onFailure { err ->
                if (!manualStop && !reportedError) {
                    reportedError = true
                    val msg = if (err is EOFException) "Native audio bridge exited unexpectedly" else (err.message ?: "Bridge read failed")
                    Log.w(VaaniConstants.TAG_TELECOM, msg, err); _errors.tryEmit(msg)
                }
            }
            if (!manualStop && !reportedError) _errors.tryEmit("Native audio bridge disconnected")
            _isConnected.value = false
        }
        writerJob = scope.launch {
            runCatching {
                channel.writeTo(socket.outputStream)
            }.onFailure { err -> if (!manualStop) Log.w(VaaniConstants.TAG_TELECOM, "Bridge writer stopped", err) }
        }
    }
}
