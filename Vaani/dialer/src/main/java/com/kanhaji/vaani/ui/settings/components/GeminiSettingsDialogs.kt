package com.kanhaji.vaani.ui.settings.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.kanhaji.core.ui.components.dialog.DialogOptionItem
import com.kanhaji.core.ui.components.dialog.FormInputDialog
import com.kanhaji.core.ui.components.dialog.FormInputField
import com.kanhaji.core.ui.components.dialog.SingleChoiceDialog
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.ui.settings.VaaniSettingsUiState
import com.kanhaji.vaani.ui.settings.VaaniSettingsViewModel

@Composable
fun GeminiSettingsDialogs(
    state: VaaniSettingsUiState,
    viewModel: VaaniSettingsViewModel
) {
    if (state.showApiKeyDialog) {
        var keyDraft by remember { mutableStateOf("") }
        FormInputDialog(
            title = "Gemini API Key",
            onSave = { viewModel.saveApiKey(keyDraft) },
            onDismiss = { viewModel.showApiKeyDialog(false) },
            primaryButtonText = "Save"
        ) {
            FormInputField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                label = "API Key",
                placeholder = if (state.config.hasApiKey) {
                    "Current: ${state.config.apiKeyMasked}"
                } else {
                    "AIza..."
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false
                )
            )
            if (state.config.hasApiKey) {
                TextButton(onClick = viewModel::clearApiKey) {
                    Text("Clear saved key")
                }
            }
        }
    }

    if (state.showModelDialog) {
        SingleChoiceDialog(
            title = "Live Model",
            options = GeminiConfig.PRESET_MODELS.map { model ->
                DialogOptionItem(
                    value = model,
                    title = model,
                    description = when (model) {
                        "gemini-4-live" -> "Current flagship (Recommended)"
                        "gemini-4-live-translate" -> "Real-time voice translation"
                        else -> "Gemini 3.8 Live alternative"
                    }
                )
            },
            currentValue = state.config.modelId,
            onSelect = viewModel::selectModel,
            onDismiss = { viewModel.showModelDialog(false) }
        )
    }

    if (state.showThinkingDialog) {
        SingleChoiceDialog(
            title = "Thinking Level",
            options = GeminiConfig.THINKING_LEVELS.map { level ->
                DialogOptionItem(
                    value = level,
                    title = level,
                    description = if (level == "MINIMAL") "Lowest call latency (Recommended)" else null
                )
            },
            currentValue = state.config.thinkingLevel,
            onSelect = viewModel::selectThinkingLevel,
            onDismiss = { viewModel.showThinkingDialog(false) }
        )
    }

    if (state.showVoiceDialog) {
        SingleChoiceDialog(
            title = "Gemini Voice",
            options = GeminiConfig.PRESET_VOICES.map { voice ->
                DialogOptionItem(value = voice, title = voice)
            },
            currentValue = state.config.voiceName,
            onSelect = viewModel::selectVoice,
            onDismiss = { viewModel.showVoiceDialog(false) }
        )
    }

    if (state.showPromptDialog) {
        var promptDraft by remember(state.config.systemPrompt) { mutableStateOf(state.config.systemPrompt) }
        FormInputDialog(
            title = "Assistant Instructions",
            onSave = { viewModel.savePrompt(promptDraft) },
            onDismiss = { viewModel.showPromptDialog(false) }
        ) {
            FormInputField(
                value = promptDraft,
                onValueChange = { promptDraft = it },
                label = "System Instruction"
            )
        }
    }

    AutoAnswerSettingsDialogs(state = state, viewModel = viewModel)
}
