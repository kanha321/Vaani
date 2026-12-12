package com.kanhaji.vaani.ui.recents

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.design.*
import com.kanhaji.vaani.domain.*
import com.kanhaji.vaani.navigation.*
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import kotlinx.serialization.Serializable
import com.kanhaji.vaani.ui.components.VaaniLoading
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.text.DateFormat
import java.util.Date

@Serializable
internal data class CallHistoryScreen(val numberKey: String, val contactKey: String?, val title: String) : NavScreen {
    @Composable override fun Content() {
        val model: CallHistoryViewModel = org.koin.androidx.compose.koinViewModel()
        val transcripts by model.sessions.collectAsStateWithLifecycle()
        var expandedId by rememberSaveable(numberKey, contactKey) { mutableStateOf<Long?>(null) }
        val playback by model.playback.collectAsStateWithLifecycle()
        DisposableEffect(model) { onDispose { model.stopPlayback() } }
        var limit by rememberSaveable { mutableIntStateOf(50) }
        var attempt by remember { mutableIntStateOf(0) }
        var status by remember { mutableStateOf("Loading call history…") }
        LaunchedEffect(attempt) {
            status = model.refresh()
        }
        val calls by remember(model, numberKey, contactKey, limit) { model.page(numberKey, contactKey, limit + 1) }.collectAsStateWithLifecycle(emptyList())
        val ids = remember(calls) { calls.take(limit).map { it.id } }
        val recordings by remember(ids) { model.attachments(ids) }.collectAsStateWithLifecycle(emptyList())
        val recordingsByCall = remember(recordings) { recordings.groupBy { it.callLogId } }
        val list = rememberLazyListState()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val nav = LocalNavigator.current
        SuiteScrollScaffold(title = title, showBack = true, onBack = LocalSuiteBack.current, canExpand = { !list.canScrollBackward }) { padding ->
            LazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status.isNotEmpty()) item {
                    if (status.startsWith("Loading")) VaaniLoading("Loading call history") else Text(status)
                    if (!status.startsWith("Loading")) TextButton({ attempt++ }) { Text("Retry") }
                }
                if (status.isEmpty() && calls.isEmpty()) item { Text("No calls") }
                calls.take(if (status.isEmpty()) limit else 0).groupBy { Instant.ofEpochMilli(it.timestampMs).atZone(zone).toLocalDate() }.forEach { (day, rows) ->
                    item(key = "day:$day") {
                        val label = when (day) {
                            today -> "Today"
                            today.minusDays(1) -> "Yesterday"
                            else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        }
                        Text(label, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                    }
                    items(rows, key = { it.id }) { call ->
                        val transcript = transcripts.singleOrNull { it.callId == "call_${call.timestampMs}" && it.number == call.number }
                        HistoryAttemptCard(call, recordingsByCall[call.id].orEmpty(), transcript, playback,
                            expanded = expandedId == call.id,
                            onToggle = {
                                model.stopPlayback()
                                expandedId = if (expandedId == call.id) null else call.id
                            },
                            onPlay = model::toggleRecording,
                            onRecording = { nav.navigate(RecordingsHistoryNavScreen(it)) },
                            onTranscript = transcript?.let { { nav.navigate(TranscriptHistoryNavScreen(it.sessionId)) } })

                    }
                }
                if (calls.size > limit) item { TextButton({ limit += 50 }) { Text("Show older calls") } }
            }
        }
    }
}
