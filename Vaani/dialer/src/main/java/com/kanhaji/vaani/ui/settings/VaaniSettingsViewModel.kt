package com.kanhaji.vaani.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.model.AutoAnswerScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class VaaniSettingsViewModel(
    private val repository: GeminiSettingsRepository
) : ViewModel() {

    private val dialogState = MutableStateFlow(VaaniSettingsUiState())

    val uiState: StateFlow<VaaniSettingsUiState> = combine(
        repository.config,
        dialogState
    ) { config, dialogs ->
        dialogs.copy(config = config)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000L),
        VaaniSettingsUiState(config = repository.config.value)
    )

    fun showApiKeyDialog(show: Boolean) {
        dialogState.value = dialogState.value.copy(showApiKeyDialog = show)
    }

    fun showModelDialog(show: Boolean) {
        dialogState.value = dialogState.value.copy(showModelDialog = show)
    }

    fun showThinkingDialog(show: Boolean) {
        dialogState.value = dialogState.value.copy(showThinkingDialog = show)
    }

    fun showVoiceDialog(show: Boolean) {
        dialogState.value = dialogState.value.copy(showVoiceDialog = show)
    }

    fun saveApiKey(key: String) {
        repository.saveApiKey(key)
        showApiKeyDialog(false)
    }

    fun clearApiKey() {
        repository.clearApiKey()
        showApiKeyDialog(false)
    }

    fun selectModel(modelId: String) {
        repository.updateModel(modelId)
        showModelDialog(false)
    }

    fun selectThinkingLevel(level: String) {
        repository.updateThinkingLevel(level)
        showThinkingDialog(false)
    }

    fun selectVoice(voice: String) {
        repository.updateVoice(voice)
        showVoiceDialog(false)
    }

    fun setPreviousCallTranscripts(enabled: Boolean) = repository.setUsePreviousCallTranscripts(enabled)

    fun savePersonalInstructions(prompt: String) = repository.updatePersonalInstructions(prompt)

    fun savePrompt(prompt: String) {
        repository.updateSystemPrompt(prompt)
    }

    fun toggleMonitorLocally(enabled: Boolean) = repository.setMonitorLocally(enabled)

    fun toggleAutoMuteMic(enabled: Boolean) = repository.setAutoMuteMic(enabled)
    fun toggleLegacyMicrophoneMute(enabled: Boolean) = repository.setLegacyMicrophoneMute(enabled)

    fun showAutoAnswerDelayDialog(show: Boolean) {
        dialogState.value = dialogState.value.copy(showAutoAnswerDelayDialog = show)
    }

    fun showAutoAnswerScopeDialog(show: Boolean) {
        dialogState.value = dialogState.value.copy(showAutoAnswerScopeDialog = show)
    }

    fun toggleAutoAnswer(enabled: Boolean) = repository.setAutoAnswerEnabled(enabled)

    fun selectAutoAnswerDelay(seconds: Int) {
        repository.updateAutoAnswerDelaySeconds(seconds)
        showAutoAnswerDelayDialog(false)
    }

    fun selectAutoAnswerScope(scope: AutoAnswerScope) {
        repository.updateAutoAnswerScope(scope)
        showAutoAnswerScopeDialog(false)
    }

    fun toggleAutoRecordCalls(enabled: Boolean) = repository.setAutoRecordCalls(enabled)

    fun selectRecordingDirUri(uri: String?) = repository.setRecordingDirUri(uri)
}
