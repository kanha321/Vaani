package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data class ReferenceFileNavScreen(val id: String) : NavScreen {
    @Composable
    override fun Content() {
        val model: ReferenceLibraryViewModel = koinViewModel()
        val theme: SettingsViewModel = koinViewModel()
        val documents by model.documents.collectAsStateWithLifecycle(initialValue = emptyList())
        val draft by model.draft.collectAsStateWithLifecycle()
        val status by model.status.collectAsStateWithLifecycle()
        val busy by model.busy.collectAsStateWithLifecycle()
        val appearance by theme.uiState.collectAsStateWithLifecycle()
        val expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING
        val navigator = LocalNavigator.current
        val back = LocalSuiteBack.current
        val finish: () -> Unit = { if (navigator.currentRoute == this) back() }
        LaunchedEffect(model, id) {
            if (model.draft.value?.id != id) model.edit(id)
        }
        val current = draft
        if (current != null) {
            ReferenceEditorWithRemoval(
                current, documents.mapNotNull { it.book }.distinct(), status, busy, expandable, model, finish
            )
        } else {
            SuiteScrollScaffold("Edit reference", showBack = true, onBack = back, expandable = expandable) { padding ->
                Column(Modifier.padding(padding).padding(16.dp)) {
                    val error = status
                    if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else Text(error)
                }
            }
        }
    }
}
