package com.kanhaji.vaani.ui.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.navigation.SettingsNavScreen
import com.kanhaji.vaani.ui.components.VaaniLoading
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data object AssistantNavScreen : NavScreen {
    @Composable override fun Content() = com.kanhaji.vaani.ui.library.PersonalReferenceSetup { AssistantScreen(it) }
}

@Composable
private fun AssistantScreen(references: com.kanhaji.vaani.domain.library.SessionReferences, viewModel: AssistantViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val back = LocalSuiteBack.current
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    var live by rememberSaveable { mutableStateOf(true) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) { muted = true; viewModel.message("Allow microphone access to speak, or type your request.") } else if (!live) viewModel.speak()
    }
    var editing by remember(state.proposal?.id) { mutableStateOf(false) }
    val list = rememberLazyListState()
    val showProgress = state.connection == AssistantConnection.CONNECTING || state.waiting
    LifecycleResumeEffect(viewModel) {
        viewModel.resume(references)
        onPauseOrDispose { viewModel.pause() }
    }
    if (live) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        LaunchedEffect(state.readyForLiveVoice, muted, granted) {
            if (!muted && state.readyForLiveVoice) {
                if (granted) {
                    viewModel.speak()
                } else if (!asked) {
                    asked = true
                    microphone.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        AssistantLivePanel(state, muted, onMic = {
            if (state.listening || (state.waiting && !muted)) {
                muted = true
                viewModel.stopListening()
            } else if (granted) {
                muted = false
                viewModel.speak()
            } else microphone.launch(Manifest.permission.RECORD_AUDIO)
        }, onKeyboard = { viewModel.stopListening(); live = false }, onEnd = { viewModel.pause(); back() },
            onRetry = viewModel::retry, onSettings = { navigator.navigate(SettingsNavScreen) }, onChoice = viewModel::select)
        return
    }
    LaunchedEffect(state.lines.size, state.partial.isNotBlank(), showProgress, state.choices.size, state.notice) {
        val last = list.layoutInfo.totalItemsCount - 1
        if (last >= 0) list.animateScrollToItem(last)
    }

    SuiteScrollScaffold(
        title = "Vaani Assistant",
        showBack = true,
        onBack = back,
        expandedHeight = 144.dp,
        canExpand = { !list.canScrollBackward }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
            LazyColumn(
                state = list, modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    when (state.connection) {
                        AssistantConnection.NO_KEY -> OutlinedButton(onClick = { navigator.navigate(SettingsNavScreen) }) {
                            Text("Set up Vaani in Settings")
                        }
                        AssistantConnection.ERROR -> Text("Vaani Live disconnected. Check your connection or settings.")
                        AssistantConnection.IN_CALL -> Text("Assistant is paused during calls.")
                        AssistantConnection.READY -> if (state.lines.isEmpty()) Text("Ask to make or schedule a call.")
                        else -> Unit
                    }
                }
                items(state.lines) { AssistantMessage(it) }
                if (state.partial.isNotBlank()) item { AssistantMessage(AssistantLine(true, state.partial)) }
                items(state.choices, key = { it.ref }) { choice ->
                    OutlinedButton(enabled = state.canInput, onClick = { viewModel.select(choice) }) {
                        Text(listOf(choice.name, choice.label, PhoneNumberUtils.maskPhoneNumber(choice.number)).filter(String::isNotBlank).joinToString(" · "))
                    }
                }
                if (showProgress) item { VaaniLoading(if (state.waiting) "Waiting for Vaani" else "Connecting to Vaani Live") }
                state.notice?.let { item { Text(it) } }
                if (state.connection in setOf(AssistantConnection.ERROR, AssistantConnection.IN_CALL, AssistantConnection.INACTIVE)) {
                    item { TextButton(onClick = viewModel::retry) { Text("Reconnect") } }
                }
                if (state.waiting && state.proposal == null) {
                    item { TextButton(onClick = viewModel::retry) { Text("Restart conversation") } }
                }
            }
            if (state.proposal != null) TextButton(onClick = { viewModel.interacting(); editing = true }) { Text("Review on screen") }
            TextButton(onClick = { viewModel.stopListening(); live = true; muted = false }) { Text("Return to Live") }
            AssistantComposer(state, viewModel::send, viewModel::stopListening, viewModel::interacting, viewModel::useNumber) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.speak()
                } else microphone.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
    if (editing) AssistantReview(state, viewModel)
}
