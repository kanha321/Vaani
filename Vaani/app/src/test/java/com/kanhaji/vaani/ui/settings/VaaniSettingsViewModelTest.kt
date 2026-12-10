package com.kanhaji.vaani.ui.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class VaaniSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun saveAndClearApiKey_updatesMaskedStatusWithoutExposingPlaintext() = runTest {
        val repo = FakeGeminiSettingsRepository(initialKey = null)
        val vm = VaaniSettingsViewModel(repo)

        vm.uiState.test {
            assertThat(awaitItem().config.hasApiKey).isFalse()

            vm.showApiKeyDialog(true)
            assertThat(expectMostRecentItem().showApiKeyDialog).isTrue()

            vm.saveApiKey("AIzaSyABC123456789")
            val savedState = expectMostRecentItem()
            assertThat(savedState.showApiKeyDialog).isFalse()
            assertThat(savedState.config.hasApiKey).isTrue()
            assertThat(savedState.config.apiKeyMasked).doesNotContain("ABC123456")

            vm.clearApiKey()
            val cleared = expectMostRecentItem()
            assertThat(cleared.config.hasApiKey).isFalse()
            assertThat(cleared.config.apiKeyMasked).isEmpty()
        }
    }

    @Test
    fun updatingModelThinkingVoiceAndToggles_reflectsInUiState() = runTest {
        val repo = FakeGeminiSettingsRepository()
        val vm = VaaniSettingsViewModel(repo)

        vm.uiState.test {
            awaitItem()
            vm.selectModel("gemini-4-live-translate")
            vm.selectThinkingLevel("OFF")
            vm.selectVoice("Kore")
            vm.savePrompt("Take a brief message.")
            vm.toggleMonitorLocally(true)
            vm.toggleAutoMuteMic(false)
            vm.toggleAutoAnswer(true)
            vm.selectAutoAnswerDelay(12)
            vm.selectAutoAnswerScope(AutoAnswerScope.UNKNOWN_ONLY)
            vm.toggleAutoRecordCalls(true)
            vm.selectRecordingDirUri("content://com.android.externalstorage.documents/tree/primary%3ARecordings")

            val state = expectMostRecentItem()
            assertThat(state.config.modelId).isEqualTo("gemini-4-live-translate")
            assertThat(state.config.thinkingLevel).isEqualTo("OFF")
            assertThat(state.config.voiceName).isEqualTo("Kore")
            assertThat(state.config.systemPrompt).isEqualTo("Take a brief message.")
            assertThat(state.config.monitorLocally).isTrue()
            assertThat(state.config.autoMuteMic).isFalse()
            assertThat(state.config.autoAnswerEnabled).isTrue()
            assertThat(state.config.autoAnswerDelaySeconds).isEqualTo(12)
            assertThat(state.config.autoAnswerScope).isEqualTo(AutoAnswerScope.UNKNOWN_ONLY)
            assertThat(state.config.autoRecordCalls).isTrue()
            assertThat(state.config.recordingDirUri).contains("primary%3ARecordings")

            vm.selectRecordingDirUri(null)
            assertThat(expectMostRecentItem().config.recordingDirUri).isNull()
        }
    }
}
