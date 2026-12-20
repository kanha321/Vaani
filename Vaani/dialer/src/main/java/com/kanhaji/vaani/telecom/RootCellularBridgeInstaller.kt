package com.kanhaji.vaani.telecom

import android.content.Context
import android.os.Build
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.BridgeInstallStatus
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CellularBridgeInstaller
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val CELLULAR_BRIDGE_PATH = "/data/adb/ksu/bin/vaani_audio_bridge"

internal class RootCellularBridgeInstaller(
    private val context: Context,
    private val dispatchers: AppDispatchers,
    private val calls: CallController
) : CellularBridgeInstaller {
    private val mutex = Mutex()

    override suspend fun install(): BridgeInstallStatus = withContext(dispatchers.io) {
        mutex.withLock {
            when {
                calls.callState.value != null -> BridgeInstallStatus.IN_CALL
                ARM64 !in Build.SUPPORTED_64_BIT_ABIS -> BridgeInstallStatus.UNSUPPORTED_DEVICE
                else -> installBundledBridge()
            }
        }
    }

    private fun installBundledBridge(): BridgeInstallStatus {
        var staged: File? = null
        return try {
            val script = context.assets.open("cellular-bridge/install.sh").bufferedReader().use { it.readText() }
            val binary = context.assets.open("cellular-bridge/$ARM64/vaani_audio_bridge").use { it.readBytes() }
            val digest = MessageDigest.getInstance("SHA-256").digest(binary).joinToString("") { "%02x".format(it) }
            val payload = File.createTempFile("cellular-bridge-", ".bin", context.cacheDir)
            staged = payload
            payload.writeBytes(binary)
            runRootInstaller("set -- '$CELLULAR_BRIDGE_PATH' '$digest'\n$script", payload)
        } catch (_: IOException) {
            BridgeInstallStatus.INSTALL_FAILED
        } finally {
            staged?.delete()
        }
    }

    private fun runRootInstaller(command: String, payload: File): BridgeInstallStatus {
        val process = try {
            ProcessBuilder("su", "-c", command)
                .redirectInput(payload)
                .redirectErrorStream(true)
                .redirectOutput(File("/dev/null"))
                .start()
        } catch (_: IOException) {
            return BridgeInstallStatus.ROOT_REQUIRED
        }
        return try {
            if (process.waitFor(90, TimeUnit.SECONDS)) toBridgeInstallStatus(process.exitValue())
            else BridgeInstallStatus.TIMED_OUT
        } finally {
            process.destroyForcibly()
        }
    }

    private companion object {
        const val ARM64 = "arm64-v8a"
    }
}

internal fun toBridgeInstallStatus(exitCode: Int): BridgeInstallStatus = when (exitCode) {
    0 -> BridgeInstallStatus.INSTALLED
    1, 10, 126, 127 -> BridgeInstallStatus.ROOT_REQUIRED
    11 -> BridgeInstallStatus.UNSUPPORTED_DEVICE
    12 -> BridgeInstallStatus.PROBE_FAILED
    else -> BridgeInstallStatus.INSTALL_FAILED
}
