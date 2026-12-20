package com.kanhaji.vaani.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.BridgeInstallStatus
import com.kanhaji.vaani.domain.CellularBridgeInstaller
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BridgeSetupViewModel(private val installer: CellularBridgeInstaller) : ViewModel() {
    private val status = MutableStateFlow(BridgeInstallStatus.IDLE)
    val installStatus = status.asStateFlow()

    fun install() {
        if (status.value == BridgeInstallStatus.INSTALLING) return
        status.value = BridgeInstallStatus.INSTALLING
        viewModelScope.launch { status.value = installer.install() }
    }
}
