package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.core.ui.components.item.*
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data object ReferenceLibraryNavScreen : NavScreen {
    @Composable override fun Content() = ReferenceLibraryScreen()
}

@Composable
private fun ReferenceLibraryScreen(model: ReferenceLibraryViewModel = koinViewModel()) {
    val docs by model.documents.collectAsStateWithLifecycle(initialValue = null)
    val navigator = LocalNavigator.current
    val theme: SettingsViewModel = koinViewModel()
    val appearance by theme.uiState.collectAsStateWithLifecycle()
    val expandable = appearance.settings.topBarStyle == TopBarStyle.COLLAPSING
    val list = rememberLazyListState()
    val shelf = rememberLazyListState()
    val books = docs.orEmpty().filter { it.book != null }.groupBy { requireNotNull(it.book) }
    val standalone = docs.orEmpty().filter { it.book == null }
    val inset = Modifier.padding(horizontal = 16.dp)
    SuiteScrollScaffold(title = "Reference library", showBack = true, onBack = LocalSuiteBack.current,
        expandable = expandable, canExpand = { !list.canScrollBackward }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = list,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item {
                Column(inset, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsCardGroup {
                        SettingsActionItem("Import book", icon = Icons.Outlined.NoteAdd,
                            subtitle = "Choose one index and at least one chapter",
                            onClick = { navigator.navigate(ReferenceBookFormNavScreen()) })
                    }
                    if (docs == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (docs?.isEmpty() == true) Text("Your library is empty.")
                }
            }
            if (books.isNotEmpty()) {
                item(key = "shelf") {
                    Text("Books", inset.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    ReferenceBookShelf(books, shelf) { navigator.navigate(ReferenceBookNavScreen(it)) }
                }
            }
            referenceFiles("Standalone files", standalone, { navigator.navigate(ReferenceFileNavScreen(it)) }, inset)
        }
    }
}
