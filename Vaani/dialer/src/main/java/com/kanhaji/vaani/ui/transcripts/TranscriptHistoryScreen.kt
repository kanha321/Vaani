package com.kanhaji.vaani.ui.transcripts

import com.kanhaji.vaani.design.LocalSuiteBack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.animations.animatedListItem
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.ui.components.UndoSnackbarHost
import com.kanhaji.vaani.ui.components.showUndoDeleteSnackbar
import com.kanhaji.vaani.ui.transcripts.components.TranscriptSessionCard
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun TranscriptHistoryScreen(
    initialSessionId: String? = null,
    viewModel: TranscriptHistoryViewModel = koinViewModel()
) {
    val loading by viewModel.isLoading.collectAsStateWithLifecycle(true)
    val clearing by viewModel.isClearing.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var restoreScrollId by remember { mutableStateOf<String?>(null) }
    var expandedId by rememberSaveable(initialSessionId) { mutableStateOf(initialSessionId) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(sessions, restoreScrollId) {
        val id = restoreScrollId ?: return@LaunchedEffect
        val idx = sessions.indexOfFirst { it.sessionId == id }
        if (idx >= 0) {
            if (idx <= listState.firstVisibleItemIndex) listState.animateScrollToItem(idx)
            restoreScrollId = null
        }
    }

    SuiteScrollScaffold(
        title = "AI Transcripts",
        loading = loading || clearing,
        showBack = true,
        onBack = LocalSuiteBack.current,
        canExpand = { !listState.canScrollBackward },
        actions = { compact ->
            if (!compact && !loading && !clearing && sessions.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text("Clear") }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            if ((loading || clearing) && sessions.isEmpty()) {
                com.kanhaji.vaani.ui.components.VaaniLoadingScreen("Loading transcripts", Modifier.padding(innerPadding))
            } else if (sessions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No saved AI transcripts yet", style = MaterialTheme.typography.titleMedium)
                        Text("Conversations handled by Vaani Live appear here automatically after calls end.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                val activeExpanded = expandedId ?: sessions.first().sessionId
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sessions, key = { it.sessionId }) { session ->
                        TranscriptSessionCard(
                            session = session,
                            expanded = activeExpanded == session.sessionId,
                            onToggleExpand = { expandedId = if (activeExpanded == session.sessionId) "" else session.sessionId },
                            onDelete = {
                                viewModel.stageDelete(session)
                                val label = session.contactName?.takeIf(String::isNotBlank) ?: session.number.ifBlank { "transcript" }
                                scope.launch {
                                    snackbarHostState.showUndoDeleteSnackbar(
                                        message = "Deleted $label",
                                        item = session,
                                        onUndo = { restored ->
                                            viewModel.restoreDeleted(restored)
                                            restoreScrollId = restored.sessionId
                                        },
                                        onCommit = viewModel::commitDelete
                                    )
                                }
                            },
                            modifier = Modifier.animatedListItem(this)
                        )
                    }
                }
            }
            UndoSnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = innerPadding.calculateBottomPadding() + 16.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all transcripts?") },
            text = { Text("This deletes all saved AI call transcripts from this device.") },
            confirmButton = { TextButton(onClick = { viewModel.clearAll(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}
