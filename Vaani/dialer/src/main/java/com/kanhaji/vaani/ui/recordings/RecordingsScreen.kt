package com.kanhaji.vaani.ui.recordings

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.animations.animatedListItem
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.ui.components.UndoSnackbarHost
import com.kanhaji.vaani.ui.components.showUndoDeleteSnackbar
import com.kanhaji.vaani.ui.recordings.components.RecordingRowCard
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun RecordingsScreen(
    initialRecordingId: String? = null,
    viewModel: RecordingsViewModel = koinViewModel()
) {
    val error by viewModel.error.collectAsStateWithLifecycle(null)
    val loading by viewModel.isLoading.collectAsStateWithLifecycle(true)
    val hasMore by viewModel.hasMore.collectAsStateWithLifecycle(false)
    val clearing by viewModel.isClearing.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var restoreScrollId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(initialRecordingId) { initialRecordingId?.let { viewModel.reveal(it) } }
    var openedTarget by androidx.compose.runtime.saveable.rememberSaveable(initialRecordingId) { mutableStateOf(false) }
    LaunchedEffect(recordings.size, initialRecordingId) {
        if (initialRecordingId != null && !openedTarget) {
            val index = recordings.indexOfFirst { it.id == initialRecordingId }
            if (index >= 0) { listState.scrollToItem(index); openedTarget = true }
        }
    }
    LaunchedEffect(recordings, restoreScrollId) {
        val id = restoreScrollId ?: return@LaunchedEffect
        val idx = recordings.indexOfFirst { it.id == id }
        if (idx >= 0) {
            if (idx <= listState.firstVisibleItemIndex) listState.animateScrollToItem(idx)
            restoreScrollId = null
        }
    }

    SuiteScrollScaffold(
        title = "Call Recordings",
        loading = loading || clearing,
        showBack = true,
        onBack = LocalSuiteBack.current,
        canExpand = { !listState.canScrollBackward },
        actions = { compact ->
            if (!compact && !loading && !clearing && recordings.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text("Clear") }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            if ((loading || clearing) && recordings.isEmpty()) {
                com.kanhaji.vaani.ui.components.VaaniLoadingScreen("Loading recordings", Modifier.padding(innerPadding))
            } else if (error != null) {
                Text(error.orEmpty(), modifier = Modifier.padding(innerPadding).padding(16.dp))
            } else if (recordings.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No call recordings yet", style = MaterialTheme.typography.titleMedium)
                        Text("Tap Record during any active call or enable Auto-Record All Calls in Settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(recordings, key = { it.id }) { recording ->
                        RecordingRowCard(
                            recording = recording,
                            playback = playback,
                            highlighted = initialRecordingId == recording.id,
                            onTogglePlay = { viewModel.togglePlay(recording) },
                            onDelete = {
                                viewModel.stageDelete(recording)
                                val label = recording.contactName?.takeIf(String::isNotBlank) ?: recording.number.ifBlank { "recording" }
                                scope.launch {
                                    snackbarHostState.showUndoDeleteSnackbar(
                                        message = "Deleted $label",
                                        item = recording,
                                        onUndo = { restored ->
                                            viewModel.restoreDeleted(restored)
                                            restoreScrollId = restored.id
                                        },
                                        onCommit = viewModel::commitDelete
                                    )
                                }
                            },
                            modifier = Modifier.animatedListItem(this)
                        )
                    }
                    if (hasMore) item {
                        TextButton(viewModel::loadMore) { Text("Show older recordings") }
                    }
                }
            }
            UndoSnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = innerPadding.calculateBottomPadding() + 16.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all recordings?") },
            text = { Text("This permanently deletes all saved call audio files from this device.") },
            confirmButton = { TextButton(onClick = { viewModel.clearAll(); confirmClear = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}
