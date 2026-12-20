package com.kanhaji.vaani.domain

fun interface CellularBridgeInstaller {
    suspend fun install(): BridgeInstallStatus
}

enum class BridgeInstallStatus {
    IDLE, INSTALLING, INSTALLED, IN_CALL, ROOT_REQUIRED, UNSUPPORTED_DEVICE, PROBE_FAILED, INSTALL_FAILED, TIMED_OUT
}
