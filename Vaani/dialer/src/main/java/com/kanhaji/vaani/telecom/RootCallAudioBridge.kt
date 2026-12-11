package com.kanhaji.vaani.telecom

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.util.Log
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.AudioResampler
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import java.io.DataInputStream
import java.io.EOFException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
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

    companion object {
        private const val BIN_BRIDGE = "/data/adb/ksu/bin/vaani_audio_bridge"
        private const val ACCEPT_TIMEOUT_MS = 5_000L
        private const val MAX_TX_CHUNK_BYTES = 16_384
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val lifecycleMutex = Mutex()
    private val _rxPcm16k = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val rxPcm16k: Flow<ByteArray> = _rxPcm16k.asSharedFlow()
    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val errors: Flow<String> = _errors.asSharedFlow()
    private val _isConnected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile private var txChannel: Channel<Pair<Byte, ByteArray>>? = null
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
            val channel = Channel<Pair<Byte, ByteArray>>(Channel.UNLIMITED)
            runCatching {
                val server = LocalServerSocket(socketName).also { serverSocket = it }
                Log.d(VaaniConstants.TAG_TELECOM, "Starting root bridge socket=$socketName mode=${mode.cliArg}")
                val cmd = "pkill -INT -x vaani_audio_bridge 2>/dev/null; exec $BIN_BRIDGE --socket $socketName --mode ${mode.cliArg}"
                val proc = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start().also { rootProcess = it }
                logJob = scope.launch {
                    runCatching { proc.inputStream.bufferedReader().forEachLine { Log.w(VaaniConstants.TAG_TELECOM, "bridge: $it") } }
                }
                val watchdog = scope.launch { delay(ACCEPT_TIMEOUT_MS); if (!_isConnected.value) runCatching { server.close() } }
                val accepted = try { server.accept() } finally { watchdog.cancel() }
                if (accepted.peerCredentials.uid != 0) { accepted.close(); throw SecurityException("Rejected non-root bridge peer") }
                Log.d(VaaniConstants.TAG_TELECOM, "Root bridge connected uid=0 (${mode.cliArg})")
                clientSocket = accepted; txChannel = channel; _isConnected.value = true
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
        AudioResampler.chunkFrames(pcm48k, MAX_TX_CHUNK_BYTES).forEach { ch.trySend(BridgeSocketFramer.MSG_TX_PCM to it) }
    }

    override fun flushTx() {
        val ch = txChannel ?: return
        while (ch.tryReceive().isSuccess) Unit
        if (_isConnected.value) ch.trySend(BridgeSocketFramer.MSG_FLUSH to ByteArray(0))
    }

    override suspend fun stop() = lifecycleMutex.withLock { withContext(dispatchers.io) { stopLocked() } }

    private fun stopLocked() {
        manualStop = true; _isConnected.value = false
        val ch = txChannel; txChannel = null; ch?.close()
        readerJob?.cancel(); writerJob?.cancel(); logJob?.cancel()
        runCatching { clientSocket?.close() }; runCatching { serverSocket?.close() }
        clientSocket = null; serverSocket = null
        val hadProc = rootProcess != null; rootProcess?.destroyForcibly(); rootProcess = null
        if (hadProc) runCatching { ProcessBuilder("su", "-c", "pkill -INT -x vaani_audio_bridge 2>/dev/null; true").start().waitFor() }
    }

    private fun startIoLoops(socket: LocalSocket, channel: Channel<Pair<Byte, ByteArray>>) {
        readerJob = scope.launch {
            var reportedError = false
            runCatching {
                val input = DataInputStream(socket.inputStream)
                while (_isConnected.value) {
                    val frame = BridgeSocketFramer.readFrame(input) ?: break
                    when (frame.type) {
                        BridgeSocketFramer.MSG_RX_PCM -> if (frame.payload.isNotEmpty()) _rxPcm16k.tryEmit(frame.payload)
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
                val out = socket.outputStream
                for ((type, data) in channel) {
                    BridgeSocketFramer.writeFrame(out, type, data)
                    if (type == BridgeSocketFramer.MSG_STOP) break
                }
            }.onFailure { err -> if (!manualStop) Log.w(VaaniConstants.TAG_TELECOM, "Bridge writer stopped", err) }
        }
    }
}
