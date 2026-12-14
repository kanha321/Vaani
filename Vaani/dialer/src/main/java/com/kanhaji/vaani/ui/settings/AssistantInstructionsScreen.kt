package com.kanhaji.vaani.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.kanhaji.core.ui.components.item.*
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import org.koin.androidx.compose.koinViewModel
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.ui.library.ReferenceLibraryNavScreen
import kotlinx.serialization.Serializable

@Composable
internal fun AssistantInstructionsScreen() {
    val navigator = LocalNavigator.current
    val theme: SettingsViewModel = koinViewModel()
    val appearance by theme.uiState.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    SuiteScrollScaffold(
        title = "Assistant instructions", showBack = true, onBack = LocalSuiteBack.current,
        expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING,
        canExpand = { !scroll.canScrollBackward }
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(padding).padding(16.dp)) {
            SettingsSection("Vaani preferences", icon = Icons.Outlined.ChatBubbleOutline) {
                SettingsCardGroup {
                    SettingsActionItem("Call handling", icon = Icons.Outlined.Call,
                        subtitle = "Preferences for cellular and practice calls",
                        onClick = { navigator.navigate(InstructionEditor(false)) })
                    SettingsDivider()
                    SettingsActionItem("Personal Live", icon = Icons.Outlined.RecordVoiceOver,
                        subtitle = "Preferences for conversations with you",
                        onClick = { navigator.navigate(InstructionEditor(true)) })
                    SettingsDivider()
                    SettingsActionItem("Reference library", icon = Icons.Outlined.FolderOpen,
                        subtitle = "Import and manage reference files",
                        onClick = { navigator.navigate(ReferenceLibraryNavScreen) })
                }
            }
        }
    }
}

@Serializable
private data class InstructionEditor(val personal: Boolean) : NavScreen {
    @Composable override fun Content() = InstructionEditorContent(personal)
}

@Composable
private fun InstructionEditorContent(
    personal: Boolean,
    viewModel: VaaniSettingsViewModel = koinViewModel(),
    theme: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val appearance by theme.uiState.collectAsStateWithLifecycle()
    val saved = if (personal) state.config.personalInstructions else state.config.systemPrompt
    var draft by rememberSaveable { mutableStateOf(saved) }
    val back = LocalSuiteBack.current
    val scroll = rememberScrollState()
    SuiteScrollScaffold(
        title = if (personal) "Personal Live" else "Call handling", showBack = true, onBack = back,
        expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING,
        canExpand = { !scroll.canScrollBackward }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (!personal) {
                    com.kanhaji.vaani.ui.library.CallReferencePreference()
                    SettingsCardGroup {
                        SettingsSwitchItem("Use previous call transcripts", state.config.usePreviousCallTranscripts,
                            subtitle = "Let Vaani look up up to two redacted calls with the current caller.",
                            onToggle = { viewModel.setPreviousCallTranscripts(!state.config.usePreviousCallTranscripts) })
                    }
                }
                SettingsSection("Preferences", icon = Icons.Outlined.EditNote) {
                    SettingsCardGroup {
                        Text(
                            if (personal) "Set preferences for how Vaani speaks with you in Personal Live."
                            else "Set preferences for cellular calls and Practice call.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = draft, onValueChange = { draft = it }, label = { Text("Instructions") },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
                            shape = MaterialTheme.shapes.large, minLines = 8, maxLines = 15
                        )
                        SettingsDivider()
                        SettingsActionItem("Restore default instructions", icon = Icons.Outlined.RestartAlt,
                            onClick = { draft = if (personal) "" else com.kanhaji.vaani.model.GeminiConfig.DEFAULT_SYSTEM_PROMPT })
                    }
                }
            }
            VaaniOutlinedButton(
                onClick = { if (personal) viewModel.savePersonalInstructions(draft) else viewModel.savePrompt(draft); back() },
                enabled = draft != saved,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            ) { Text("Save instructions") }
        }
    }
}
