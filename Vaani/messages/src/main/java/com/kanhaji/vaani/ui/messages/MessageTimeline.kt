package com.kanhaji.vaani.ui.messages

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import java.time.Instant
import java.time.ZoneId
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.shell.controller.LocalShellController

@Composable
internal fun MessageTimeline(
    state: SmsThreadUiState,
    viewModel: SmsThreadViewModel,
    listState: LazyListState,
    topInset: Dp,
    modifier: Modifier
) {
    val context = LocalContext.current
    val shell = LocalShellController.current
    val downloading by viewModel.downloadingMms.collectAsStateWithLifecycle(emptySet())
    Box(modifier.fillMaxWidth()) {
        if (state.messages.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(top = topInset), contentAlignment = Alignment.Center) {
                if (state.isLoading) com.kanhaji.vaani.ui.components.VaaniLoadingScreen("Loading messages")
                else Text(
                    state.loadError ?: "No messages yet",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val zone = remember { ZoneId.systemDefault() }
            val newestFirst = remember(state.messages) { state.messages.asReversed() }
            LazyColumn(state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = topInset + 12.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(newestFirst, key = { _, message -> message.id }) { index, message ->
                    val date = Instant.ofEpochMilli(message.timestampMs).atZone(zone).toLocalDate()
                    val older = newestFirst.getOrNull(index + 1)
                    val olderDate = older?.let { Instant.ofEpochMilli(it.timestampMs).atZone(zone).toLocalDate() }
                    Column(Modifier.fillMaxWidth()) {
                        if (date != olderDate) {
                            Text(
                                DateUtils.getRelativeTimeSpanString(
                                    message.timestampMs, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
                                ).toString(),
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SmsMessageBubble(message, { viewModel.retryMessage(message.id) }, { viewModel.dismissFailed(message.id) })
                        if (message.downloadPending) {
                            val busy = message.id in downloading
                            TextButton(onClick = { viewModel.downloadMessage(message.id) }, enabled = !busy) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier.width(128.dp), contentAlignment = Alignment.Center
                                ) {
                                    if (busy) androidx.compose.material3.CircularProgressIndicator(
                                        Modifier.size(20.dp), strokeWidth = 2.dp
                                    ) else Text("Download MMS")
                                }
                            }
                        }
                        message.attachments.forEachIndexed { index, attachment ->
                            TextButton(onClick = {
                                val uri = Uri.parse(attachment)
                                val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri))
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                if (runCatching { context.startActivity(view) }.isFailure) shell.showSnackbar("No app can open this attachment")
                            }) { Text("Open attachment ${index + 1}") }
                        }
                    }
                }
                if (!state.displayName.isNullOrBlank() && state.address.isNotBlank()) {
                    item(key = "conversation_identity") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                state.address,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MessageComposer(state: SmsThreadUiState, viewModel: SmsThreadViewModel) {
    var attachment by rememberSaveable(state.address) { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        attachment = it?.toString()
    }
    Column {
        if (state.address.isBlank() && state.messages.isNotEmpty()) {
            Text("Android did not provide recipients for this conversation.", Modifier.padding(16.dp))
        }
        if (attachment != null) {
            AssistChip(
                onClick = { attachment = null },
                label = { Text("Image attached · Remove") },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        SmsComposerBar(
            draftText = state.draftText,
            onDraftChange = viewModel::updateDraft,
            selectedSimLabel = state.selectedSim?.label,
            canCycleSim = state.availableSims.size > 1,
            onCycleSim = viewModel::cycleSim,
            onSend = { viewModel.sendMessage(attachment); attachment = null },
            onAttach = { picker.launch("image/*") },
            canSendAttachment = attachment != null,
            sendEnabled = state.address.isNotBlank(),
            isSending = state.isSending
        )
    }
}
