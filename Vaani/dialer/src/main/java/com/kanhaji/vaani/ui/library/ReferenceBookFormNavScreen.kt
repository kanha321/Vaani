package com.kanhaji.vaani.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import com.kanhaji.vaani.design.LocalSuiteBack
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data class ReferenceBookFormNavScreen(val replacing: String? = null) : NavScreen {
    @Composable
    override fun Content() {
        val model: ReferenceLibraryViewModel = koinViewModel()
        val theme: SettingsViewModel = koinViewModel()
        val appearance by theme.uiState.collectAsStateWithLifecycle()
        val chapters by model.chapters.collectAsStateWithLifecycle()
        val status by model.status.collectAsStateWithLifecycle()
        val busy by model.busy.collectAsStateWithLifecycle()
        val navigator = LocalNavigator.current
        val back = LocalSuiteBack.current
        val finish: () -> Unit = { if (navigator.currentRoute == this) back() }
        ImportReferenceBookScreen(
            replacing, chapters, status, busy,
            expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING,
            onBack = back,
            onChapterFiles = model::chooseChapterFiles,
            onChapterFolder = model::chooseChapterFolder,
            onImport = { name, selection -> model.importBook(name, selection, replacing, finish) }
        )
    }
}
