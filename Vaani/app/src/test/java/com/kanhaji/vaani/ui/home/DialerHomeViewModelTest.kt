package com.kanhaji.vaani.ui.home

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.DialerTab
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallLogRepository
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.FakeDialerRoleChecker
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DialerHomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun selectTab_recents_updatesSelectedTab() = runTest {
        // Arrange
        val vm = DialerHomeViewModel(
            roleChecker = FakeDialerRoleChecker(),
            contactsRepository = FakeContactsRepository(),
            callLogRepository = FakeCallLogRepository(),
            callController = FakeCallController(),
            geminiSettings = FakeGeminiSettingsRepository()
        )

        // Act & Assert
        vm.uiState.test {
            awaitItem()
            vm.selectTab(DialerTab.RECENTS)
            val state = expectMostRecentItem()
            assertThat(state.selectedTab).isEqualTo(DialerTab.RECENTS)
        }
    }

    @Test
    fun refreshEnvironment_whenDefaultDialerChanges_updatesPromptState() = runTest {
        // Arrange
        val roleChecker = FakeDialerRoleChecker(defaultDialer = false)
        val settings = FakeGeminiSettingsRepository(initialKey = null)
        val vm = DialerHomeViewModel(
            roleChecker = roleChecker,
            contactsRepository = FakeContactsRepository(),
            callLogRepository = FakeCallLogRepository(),
            callController = FakeCallController(),
            geminiSettings = settings
        )

        // Act & Assert
        vm.uiState.test {
            assertThat(awaitItem().isDefaultDialer).isFalse()
            roleChecker.defaultDialer = true
            vm.refreshEnvironment()
            val updated = expectMostRecentItem()
            assertThat(updated.isDefaultDialer).isTrue()

            settings.setAutoAnswerEnabled(true)
            assertThat(expectMostRecentItem().autoAnswerMissingKey).isTrue()

            settings.saveApiKey("AIzaValidKey1234")
            settings.updateAutoAnswerDelaySeconds(10)
            val armed = expectMostRecentItem()
            assertThat(armed.autoAnswerArmed).isTrue()
            assertThat(armed.autoAnswerDelaySeconds).isEqualTo(10)
        }
    }
}
