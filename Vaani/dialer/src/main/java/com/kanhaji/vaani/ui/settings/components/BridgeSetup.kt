package com.kanhaji.vaani.ui.settings.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.vaani.domain.BridgeInstallStatus
import com.kanhaji.vaani.ui.settings.BridgeSetupViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun BridgeSetup(viewModel: BridgeSetupViewModel = koinViewModel()) {
    val status by viewModel.installStatus.collectAsStateWithLifecycle()
    val installing = status == BridgeInstallStatus.INSTALLING
    SettingsActionItem(
        title = "Install cellular audio bridge",
        subtitle = when (status) {
            BridgeInstallStatus.IDLE -> "Required for Vaani to hear and speak on supported cellular calls"
            BridgeInstallStatus.INSTALLING -> "Checking root access and cellular audio support"
            BridgeInstallStatus.INSTALLED -> "Installed and verified"
            BridgeInstallStatus.IN_CALL -> "End the active call, then try again"
            BridgeInstallStatus.ROOT_REQUIRED -> "Grant vDialer root access in KernelSU and try again"
            BridgeInstallStatus.UNSUPPORTED_DEVICE -> "This device’s cellular audio platform is unsupported"
            BridgeInstallStatus.PROBE_FAILED -> "The Qualcomm audio check failed on this device"
            BridgeInstallStatus.INSTALL_FAILED -> "The bridge could not be installed. Tap to retry"
            BridgeInstallStatus.TIMED_OUT -> "Installation timed out. Check the root prompt and try again"
        },
        icon = Icons.Outlined.Build,
        enabled = !installing,
        statusContent = if (installing) {
            { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
        } else null,
        onClick = viewModel::install
    )
}
