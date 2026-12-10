package com.kanhaji.vaani.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.ui.ScreenScaffold
import com.kanhaji.core.shell.ui.StandardTopBar
import com.kanhaji.vaani.ui.recordings.components.RecordingRowCard
import org.koin.androidx.compose.koinViewModel

@Composable
fun RecordingsScreen(
    initialRecordingId: String? = null,
    viewModel: RecordingsViewModel = koinViewModel()
) {
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    var confirmClear by remember { mutableStateOf(false) }

    ScreenScaffold(
        topBar = {
            StandardTopBar(
                title = "Call Recordings",
                showBack = true,
                onBack = { navigator.pop(); Unit },
                actions = {
                    if (recordings.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }) { Text("Clear") }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (recordings.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No call recordings yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap Record during any active call or enable Auto-Record All Calls in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(recordings, key = { it.id }) { recording ->
                    RecordingRowCard(
                        recording = recording,
                        playback = playback,
                        highlighted = initialRecordingId == recording.id,
                        onTogglePlay = { viewModel.togglePlay(recording) },
                        onDelete = { viewModel.deleteRecording(recording.id) }
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all recordings?") },
            text = { Text("This permanently deletes all saved call audio files from this device.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearAll(); confirmClear = false }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}
