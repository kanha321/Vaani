package com.kanhaji.vaani.ui.recents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen
import com.kanhaji.vaani.ui.components.UndoSnackbarHost
import com.kanhaji.vaani.ui.components.showUndoDeleteSnackbar
import com.kanhaji.vaani.ui.recents.components.RecentCallRow
import com.kanhaji.vaani.ui.recents.components.RecentsFilterChips
import com.kanhaji.vaani.ui.recents.components.SwipeToDeleteRow
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun RecentsTab(
    viewModel: RecentsViewModel = koinViewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var restoreScrollId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.entries, restoreScrollId) {
        val targetId = restoreScrollId ?: return@LaunchedEffect
        val idx = state.entries.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            if (idx <= listState.firstVisibleItemIndex) listState.animateScrollToItem(idx)
            restoreScrollId = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::updateQuery,
            placeholder = { Text("Search recents") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateQuery("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        )

        RecentsFilterChips(selected = state.filter, onSelect = viewModel::selectFilter)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.entries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No recent calls", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.entries, key = { it.id }) { entry ->
                        val transcript = state.transcriptMatches[entry.id]
                        val recording = state.recordingMatches[entry.id]
                        SwipeToDeleteRow(
                            itemKey = entry.id,
                            onDelete = {
                                viewModel.stageDelete(entry)
                                val label = entry.displayName?.takeIf(String::isNotBlank) ?: entry.number.ifBlank { "call entry" }
                                scope.launch {
                                    snackbarHostState.showUndoDeleteSnackbar(
                                        message = "Deleted $label",
                                        item = entry,
                                        onUndo = { restored ->
                                            viewModel.restoreDeleted(restored)
                                            restoreScrollId = restored.id
                                        },
                                        onCommit = viewModel::commitDelete
                                    )
                                }
                            },
                            modifier = Modifier.animatedListItem(this)
                        ) {
                            RecentCallRow(
                                entry = entry,
                                onDial = { viewModel.dial(entry.number) },
                                recording = recording,
                                playback = state.playback,
                                onTogglePlayRecording = { recording?.let(viewModel::togglePlayRecording) },
                                onOpenRecording = recording?.let { rec -> { navigator.navigate(RecordingsHistoryNavScreen(selectedRecordingId = rec.id)) } },
                                transcript = transcript,
                                onOpenTranscript = transcript?.let { sess -> { navigator.navigate(TranscriptHistoryNavScreen(selectedSessionId = sess.sessionId)) } }
                            )
                        }
                    }
                }
            }
            UndoSnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}
