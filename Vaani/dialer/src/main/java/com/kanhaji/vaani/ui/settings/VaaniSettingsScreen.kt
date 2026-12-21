package com.kanhaji.vaani.ui.settings

import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.tokens.Metrics
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.feature.settings.presentation.components.BackgroundSection
import com.kanhaji.feature.settings.presentation.components.ScaleGroup
import com.kanhaji.feature.settings.presentation.components.SeedColorSection
import com.kanhaji.feature.settings.presentation.components.ThemeGroup
import com.kanhaji.feature.settings.presentation.components.TopBarGroup
import com.kanhaji.feature.settings.presentation.event.SettingsUiEvent
import com.kanhaji.feature.settings.presentation.screen.SettingsDialogs
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.settings.components.GeminiSettingsDialogs
import com.kanhaji.vaani.ui.settings.components.GeminiSettingsGroup
import com.kanhaji.vaani.ui.settings.components.RecordingSettingsGroup
import com.materialkolor.PaletteStyle
import org.koin.androidx.compose.koinViewModel

@Composable
fun VaaniSettingsScreen(
    vaaniViewModel: VaaniSettingsViewModel = koinViewModel(),
    themeViewModel: SettingsViewModel = koinViewModel(),
    modifier: Modifier = Modifier
) {
    val vaaniState by vaaniViewModel.uiState.collectAsStateWithLifecycle()
    val themeState by themeViewModel.uiState.collectAsStateWithLifecycle()
    val onThemeEvent = remember(themeViewModel) { { event: SettingsUiEvent -> themeViewModel.onEvent(event) } }
    val navigator = com.kanhaji.core.navigation.navigator.LocalNavigator.current
    val onBack = LocalSuiteBack.current

    val scrollState = rememberScrollState()

    SuiteScrollScaffold(
        title = "Settings",
        modifier = modifier,
        showBack = true,
        onBack = onBack,
        expandable = themeState.settings.topBarStyle == TopBarStyle.COLLAPSING,
        canExpand = { !scrollState.canScrollBackward }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = Metrics.ContentPadding)
        ) {
            GeminiSettingsGroup(
                config = vaaniState.config,
                onEditApiKey = { vaaniViewModel.showApiKeyDialog(true) },
                onEditModel = { vaaniViewModel.showModelDialog(true) },
                onEditThinkingLevel = { vaaniViewModel.showThinkingDialog(true) },
                onEditVoice = { vaaniViewModel.showVoiceDialog(true) },
                onEditPrompt = { navigator.navigate(com.kanhaji.vaani.navigation.InstructionsNavScreen) },
                onToggleMonitor = vaaniViewModel::toggleMonitorLocally,
                onToggleAutoMute = vaaniViewModel::toggleAutoMuteMic,
                onToggleLegacyMute = vaaniViewModel::toggleLegacyMicrophoneMute,
                onToggleAutoAnswer = vaaniViewModel::toggleAutoAnswer,
                onEditAutoAnswerDelay = { vaaniViewModel.showAutoAnswerDelayDialog(true) },
                onEditAutoAnswerScope = { vaaniViewModel.showAutoAnswerScopeDialog(true) },
                modifier = Modifier.padding(bottom = 20.dp)
            )
            AliasSettings()
            RecordingSettingsGroup(
                config = vaaniState.config,
                onToggleAutoRecord = vaaniViewModel::toggleAutoRecordCalls,
                onSelectRecordingDir = vaaniViewModel::selectRecordingDirUri,
                modifier = Modifier.padding(bottom = 20.dp)
            )
            ThemeGroup(
                settings = themeState.settings,
                onEvent = onThemeEvent,
                modifier = Modifier.padding(bottom = 20.dp)
            )
            ExpandableContent(
                visible = !themeState.settings.isDynamicColor &&
                    themeState.settings.paletteStyle != PaletteStyle.Monochrome
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                    SeedColorSection(settings = themeState.settings, onEvent = onThemeEvent)
                }
            }
            BackgroundSection(
                settings = themeState.settings,
                onEvent = onThemeEvent,
                modifier = Modifier.padding(bottom = 20.dp)
            )
            ScaleGroup(
                settings = themeState.settings,
                onEvent = onThemeEvent,
                modifier = Modifier.padding(bottom = 20.dp)
            )
            TopBarGroup(settings = themeState.settings, onEvent = onThemeEvent)
        }
    }

    GeminiSettingsDialogs(state = vaaniState, viewModel = vaaniViewModel)
    SettingsDialogs(uiState = themeState, onEvent = onThemeEvent)
}
