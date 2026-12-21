package com.kanhaji.vaani.design

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.feature.settings.presentation.screen.SettingsContent
import com.kanhaji.feature.settings.presentation.screen.SettingsDialogs
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun SuiteAppearanceSettings(viewModel: SettingsViewModel = koinViewModel(), actions: @Composable () -> Unit = {}) {
    val uiState by viewModel.uiState.collectAsState()
    val scroll = rememberScrollState()
    SuiteScrollScaffold(
        title = "Settings",
        showBack = true,
        onBack = LocalSuiteBack.current,
        actions = { _ -> actions() },
        expandable = uiState.settings.topBarStyle == TopBarStyle.COLLAPSING,
        canExpand = { !scroll.canScrollBackward }
    ) { padding ->
        SettingsContent(uiState.settings, scroll, padding, viewModel::onEvent)
    }
    SettingsDialogs(uiState, viewModel::onEvent)
}
