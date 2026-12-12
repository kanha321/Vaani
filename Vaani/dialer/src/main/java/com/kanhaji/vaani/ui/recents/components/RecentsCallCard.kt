package com.kanhaji.vaani.ui.recents.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen
import com.kanhaji.vaani.ui.components.showUndoDeleteSnackbar
import com.kanhaji.vaani.ui.recents.RecentsUiState
import com.kanhaji.vaani.ui.recents.RecentsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun RecentsCallCard(
    entry: CallLogEntry,
    state: RecentsUiState,
    viewModel: RecentsViewModel,
    snackbarHostState: SnackbarHostState,
    undoScope: CoroutineScope,
    expanded: Boolean,
    onToggle: () -> Unit,
    onUndo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    SwipeToDeleteRow(
        itemKey = entry.id,
        onDelete = {
            viewModel.stageDelete(entry)
            val label = entry.displayName?.takeIf(String::isNotBlank) ?: entry.number.ifBlank { "call entry" }
            undoScope.launch {
                snackbarHostState.showUndoDeleteSnackbar(
                    message = "Deleted latest call with $label",
                    item = entry,
                    onUndo = { restored ->
                        viewModel.restoreDeleted(restored)
                        onUndo(restored.id)
                    },
                    onCommit = viewModel::commitDelete
                )
            }
        },
        modifier = modifier
    ) {
        CallLogEntryRow(entry, state, viewModel, expanded, onToggle, onDial = { viewModel.dial(entry.number) })
    }
}

@Composable
internal fun CallLogEntryRow(
    entry: CallLogEntry,
    state: RecentsUiState,
    viewModel: RecentsViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDial: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectNumber: (() -> Unit)? = null
) {
    val navigator = LocalNavigator.current
    val transcript = state.transcriptMatches[entry.id]
    val recording = state.recordingMatches[entry.id]
    RecentCallRow(
        entry = entry,
        expanded = expanded,
        onToggle = onToggle,
        onDial = onDial,
        modifier = modifier,
        onSelectNumber = onSelectNumber,
        recording = recording,
        playback = state.playback,
        onTogglePlayRecording = { recording?.let(viewModel::togglePlayRecording) },
        onOpenRecording = recording?.let { rec -> { navigator.navigate(RecordingsHistoryNavScreen(selectedRecordingId = rec.id)) } },
        transcript = transcript,
        onOpenTranscript = transcript?.let { sess -> { navigator.navigate(TranscriptHistoryNavScreen(selectedSessionId = sess.sessionId)) } }
    )
}
