package com.kanhaji.vaani.ui.recents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.animations.animatedListItem
import com.kanhaji.vaani.ui.components.UndoSnackbarHost
import com.kanhaji.vaani.ui.components.VaaniLoading
import com.kanhaji.vaani.ui.keypad.InlineKeypad
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.domain.keypadSearch
import com.kanhaji.vaani.ui.recents.components.keypadSearchCards
import com.kanhaji.vaani.ui.recents.components.RecentsCallCard
import com.kanhaji.vaani.ui.recents.components.RecentsFilterChips
import com.kanhaji.vaani.ui.recents.components.RecentsSearch
import com.kanhaji.vaani.ui.recents.components.expansionKey
import org.koin.androidx.compose.koinViewModel
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun RecentsTab(
    contactNumbers: List<String>,
    listState: LazyListState,
    scaffoldPadding: PaddingValues,
    setup: @Composable () -> Unit,
    onOpenContacts: () -> Unit,
    onCloseKeypad: () -> Unit,
    keypadOpen: Boolean,
    isLoadingCallHistory: Boolean,
    keypadViewModel: KeypadViewModel,
    modifier: Modifier = Modifier,
    viewModel: RecentsViewModel = koinViewModel()
) {
    val keypad by keypadViewModel.uiState.collectAsStateWithLifecycle()
    val searching = keypadOpen && keypad.input.isNotEmpty()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val inlineListState = rememberLazyListState()
    val activeList = if (keypadOpen) inlineListState else listState
    var expandedKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val toggle: (String) -> Unit = { key -> expandedKey = key.takeUnless { it == expandedKey } }
    val entries = state.entries
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val dateGroups = remember(entries, zone) { groupCallsByDate(entries, zone) }
    val matches = remember(searching, keypad.input, entries, keypad.suggestions) {
        if (searching) keypadSearch(keypad.input, entries, keypad.suggestions) else null
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val undoScope = rememberCoroutineScope()
    var restoreScrollId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(contactNumbers) { viewModel.setContactNumbers(contactNumbers) }
    LaunchedEffect(keypadOpen) { viewModel.setTextSearchEnabled(!keypadOpen) }
    LaunchedEffect(keypadOpen, searching, state.filter) {
        if (keypadOpen && inlineListState.canScrollBackward) inlineListState.animateScrollToItem(0)
    }
    LaunchedEffect(entries, restoreScrollId, keypadOpen) {
        val targetId = restoreScrollId ?: return@LaunchedEffect
        val index = entries.indexOfFirst { it.id == targetId }
        if (index >= 0) {
            val dateHeaderCount = if (matches == null) {
                dateGroups.indexOfFirst { group -> group.entries.any { it.id == targetId } } + 1
            } else {
                0
            }
            val leadingItems = 1 +
                (if (isLoadingCallHistory || state.isRefreshing) 1 else 0) +
                (if (state.errorMessage != null) 1 else 0)
            val listIndex = index + dateHeaderCount + leadingItems
            if (listIndex <= activeList.firstVisibleItemIndex) activeList.animateScrollToItem(listIndex)
        }
        restoreScrollId = null
    }

    RecentsLayout(
        modifier = modifier,
        padding = scaffoldPadding,
        keypadOpen = keypadOpen,
        filters = { RecentsFilterChips(state.filter, viewModel::selectFilter) },
        keypad = { maxHeight ->
            InlineKeypad(keypad, keypadViewModel, onCloseKeypad, Modifier.heightIn(max = maxHeight))
        }
    ) { listTop, listBottom ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = activeList,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = listTop, bottom = listBottom),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "recents_header") {
                    AnimatedVisibility(
                        visible = !keypadOpen,
                        enter = KeypadHeaderEnter,
                        exit = KeypadHeaderExit
                    ) {
                        Column {
                            setup()
                            RecentsSearch(state.query, viewModel::updateQuery, onOpenContacts)
                            RecentsFilterChips(state.filter, viewModel::selectFilter)
                        }
                    }
                }
                val loading = isLoadingCallHistory || state.isRefreshing
                if (loading) item(key = "loading_calls") { VaaniLoading("Loading call history") }
                state.errorMessage?.let { error -> item {
                    androidx.compose.material3.TextButton(viewModel::refresh) { androidx.compose.material3.Text("$error · Retry") }
                } }
                if (matches != null) {
                    keypadSearchCards(matches, state, viewModel, keypadViewModel, expandedKey, toggle, showEmpty = !loading)
                } else {
                    if (!loading && entries.isEmpty()) item(key = "no_recents") {
                        EmptyRecents("No recent calls", Modifier.animatedListItem(this))
                    }
                    dateGroups.forEach { group ->
                        item(key = "date:${group.date}") {
                            CallDateSectionHeader(group.date, today)
                        }
                        items(group.entries, key = { it.id }) { entry ->
                            RecentsCallCard(
                                entry, state, viewModel, snackbarHostState, undoScope,
                                expanded = expandedKey == entry.expansionKey, onToggle = { toggle(entry.expansionKey) },
                                onUndo = { restoreScrollId = it },
                                modifier = Modifier.animatedListItem(this)
                            )
                        }
                    }
                }
            }
            UndoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(bottom = listBottom))
        }
    }
}

@Composable
private fun EmptyRecents(message: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(message, style = MaterialTheme.typography.bodyLarge)
    }
}
