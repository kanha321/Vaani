package com.kanhaji.vaani.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import com.kanhaji.vaani.design.LocalSuiteBack
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data class ReferenceBookNavScreen(val title: String) : NavScreen {
    @Composable
    override fun Content() = ReferenceBookScreen(title)
}

@Composable
private fun ReferenceBookScreen(
    title: String,
    model: ReferenceLibraryViewModel = koinViewModel(),
    theme: SettingsViewModel = koinViewModel()
) {
    val documents by model.documents.collectAsStateWithLifecycle(initialValue = null)
    val status by model.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val appearance by theme.uiState.collectAsStateWithLifecycle()
    val expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING
    val list = rememberLazyListState()
    val navigator = LocalNavigator.current
    val back = LocalSuiteBack.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = busy) {}
    ReferenceBookContents(
        title, documents?.filter { it.book == title }, list, expandable, busy, status,
        onBack = { if (!busy) back() },
        onOpenFile = { if (!busy) navigator.navigate(ReferenceFileNavScreen(it)) },
        onUpdate = { if (!busy) navigator.navigate(ReferenceBookFormNavScreen(title)) },
        onDelete = { if (!busy) confirmDelete = true }
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete $title?") },
            text = { Text("This removes the book’s index and chapters from Vaani’s library.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    model.removeBook(title) { if (navigator.currentRoute == ReferenceBookNavScreen(title)) back() }
                }) { Text("Delete book") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
