package com.kanhaji.vaani.ui.settings

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.BridgeInstallStatus
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class BridgeSetupViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun install_whileRootRequestIsPending_ignoresRepeatedTapAndReportsResult() = runTest {
        val pending = CompletableDeferred<BridgeInstallStatus>()
        var attempts = 0
        val viewModel = BridgeSetupViewModel {
            attempts++
            pending.await()
        }

        viewModel.install()
        viewModel.install()
        assertThat(viewModel.installStatus.value).isEqualTo(BridgeInstallStatus.INSTALLING)
        pending.complete(BridgeInstallStatus.ROOT_REQUIRED)
        testScheduler.runCurrent()

        assertThat(attempts).isEqualTo(1)
        assertThat(viewModel.installStatus.value).isEqualTo(BridgeInstallStatus.ROOT_REQUIRED)
    }
}
