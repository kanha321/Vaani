package com.kanhaji.vaani.ui.contacts.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.core.shell.ui.ScreenScaffold
import com.kanhaji.core.shell.ui.StandardTopBar
import com.kanhaji.vaani.navigation.ContactEditNavScreen
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.SmsThreadNavScreen
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen
import com.kanhaji.vaani.ui.recents.components.RecentCallRow
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactDetailScreen(contactId: String, viewModel: ContactDetailViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val shell = LocalShellController.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(contactId) { viewModel.selectContact(contactId) }
    LaunchedEffect(state.errorMessage) { state.errorMessage?.let { shell.showSnackbar(it); viewModel.clearError() } }
    DisposableEffect(lifecycleOwner, contactId) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.selectContact(contactId) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val contact = state.contact
    val openMessage = { num: String -> if (contact != null) navigator.navigate(SmsThreadNavScreen(num, contact.displayName)) }
    ScreenScaffold(
        topBar = {
            StandardTopBar(
                title = "",
                showBack = true,
                onBack = { navigator.pop() },
                actions = {
                    if (contact != null) {
                        IconButton(onClick = rememberHapticClick { navigator.navigate(ContactEditNavScreen(contactId = contact.id)) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit contact")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (contact == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Contact not found", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item("hero") {
                    ContactDetailHeroHeader(
                        contact = contact,
                        organization = state.extraInfo.organization,
                        onCall = viewModel::requestPrimaryCall,
                        onMessage = {
                            if (contact.phones.size == 1) openMessage(contact.phones.first().number)
                            else if (contact.phones.size > 1) viewModel.requestMessageNumberPicker()
                        },
                        onToggleStarred = viewModel::toggleStarred
                    )
                }
                if (contact.phones.isNotEmpty()) {
                    item("phones") {
                        ContactPhonesCard(contact.phones, viewModel::dialNumber, openMessage) { num ->
                            context.copyPhoneToClipboard(num); shell.showSnackbar("Copied $num")
                        }
                    }
                }
                if (state.extraInfo.emails.isNotEmpty() || state.extraInfo.note != null) {
                    item("about") {
                        ContactAboutCard(state.extraInfo) { email ->
                            context.launchSafeIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}")), "No email app found")
                        }
                    }
                }
                item("history_header") {
                    val msg = if (state.recentCalls.isEmpty()) "No recent calls with ${contact.displayName}" else "Recent calls"
                    Text(msg, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
                }
                items(state.recentCalls, key = { it.id }) { entry ->
                    val rec = state.recordingMatches[entry.id]
                    val transcript = state.transcriptMatches[entry.id]
                    RecentCallRow(
                        entry = entry,
                        onDial = { viewModel.dialNumber(entry.number) },
                        recording = rec,
                        playback = state.playback,
                        onTogglePlayRecording = { rec?.let(viewModel::togglePlayRecording) },
                        onOpenRecording = rec?.let { r -> { navigator.navigate(RecordingsHistoryNavScreen(selectedRecordingId = r.id)) } },
                        transcript = transcript,
                        onOpenTranscript = transcript?.let { s -> { navigator.navigate(TranscriptHistoryNavScreen(selectedSessionId = s.sessionId)) } }
                    )
                }
            }
        }
    }

    val purpose = state.numberPickerPurpose
    if (purpose != null && contact != null) {
        val title = if (purpose == NumberPickerPurpose.CALL) "Call ${contact.displayName}" else "Message ${contact.displayName}"
        ContactNumberPickerDialog(title, contact, { num ->
            if (purpose == NumberPickerPurpose.CALL) viewModel.dialNumber(num) else { viewModel.dismissNumberPicker(); openMessage(num) }
        }, viewModel::dismissNumberPicker)
    }
}
