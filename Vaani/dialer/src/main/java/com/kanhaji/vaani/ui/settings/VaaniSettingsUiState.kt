package com.kanhaji.vaani.ui.settings

import com.kanhaji.vaani.model.GeminiConfig

data class VaaniSettingsUiState(
    val config: GeminiConfig = GeminiConfig(),
    val showApiKeyDialog: Boolean = false,
    val showModelDialog: Boolean = false,
    val showThinkingDialog: Boolean = false,
    val showVoiceDialog: Boolean = false,
    val showPromptDialog: Boolean = false,
    val showAutoAnswerDelayDialog: Boolean = false,
    val showAutoAnswerScopeDialog: Boolean = false
)
