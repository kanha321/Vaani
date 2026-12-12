package com.kanhaji.vaani.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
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

@Composable
internal fun AssistantInstructionsScreen(
    viewModel: VaaniSettingsViewModel = koinViewModel(),
    theme: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val appearance by theme.uiState.collectAsStateWithLifecycle()
    val saved = state.config.systemPrompt
    var draft by rememberSaveable { mutableStateOf(saved) }
    val back = LocalSuiteBack.current
    val scroll = rememberScrollState()
    SuiteScrollScaffold(
        title = "Assistant instructions", showBack = true, onBack = back,
        expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING,
        canExpand = { !scroll.canScrollBackward }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("How should Vaani handle your calls?", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it }, label = { Text("Instructions") },
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                    minLines = 8, maxLines = 15
                )
            }
            OutlinedButton(
                onClick = { viewModel.savePrompt(draft); back() },
                enabled = draft != saved,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            ) { Text("Save instructions") }
        }
    }
}
