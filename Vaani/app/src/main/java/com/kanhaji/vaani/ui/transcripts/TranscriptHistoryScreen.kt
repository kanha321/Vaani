package com.kanhaji.vaani.ui.transcripts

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.ui.ScreenScaffold
import com.kanhaji.core.shell.ui.StandardTopBar
import com.kanhaji.vaani.ui.transcripts.components.TranscriptSessionCard
import org.koin.androidx.compose.koinViewModel

@Composable
fun TranscriptHistoryScreen(
    initialSessionId: String? = null,
    viewModel: TranscriptHistoryViewModel = koinViewModel()
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    var expandedId by rememberSaveable(initialSessionId) { mutableStateOf(initialSessionId) }
    var confirmClear by remember { mutableStateOf(false) }

    ScreenScaffold(
        topBar = {
            StandardTopBar(
                title = "AI Transcripts",
                showBack = true,
                onBack = { navigator.pop(); Unit },
                actions = {
                    if (sessions.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }) { Text("Clear") }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No saved AI transcripts yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Conversations handled by Gemini Live appear here automatically after calls end.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val activeExpanded = expandedId ?: sessions.first().sessionId
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(sessions, key = { it.sessionId }) { session ->
                    TranscriptSessionCard(
                        session = session,
                        expanded = activeExpanded == session.sessionId,
                        onToggleExpand = { expandedId = if (activeExpanded == session.sessionId) "" else session.sessionId },
                        onDelete = { viewModel.deleteSession(session.sessionId) }
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all transcripts?") },
            text = { Text("This deletes all saved AI call transcripts from this device.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearAll(); confirmClear = false }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}
