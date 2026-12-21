package com.kanhaji.vaani.ui.scheduling

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.ui.library.CallReferencePreference

@Composable
internal fun DryRunAction(viewModel: ScheduledCallsViewModel, currentDraft: () -> ScheduleDraft) {
    PracticeCallAction(viewModel) { CallActivation.Scheduled(currentDraft()) }
}

@Composable
internal fun PracticeCallAction(viewModel: ScheduledCallsViewModel, contactKey: String? = null, activation: () -> CallActivation) {
    val library: com.kanhaji.vaani.ui.library.ReferenceLibraryViewModel = org.koin.androidx.compose.koinViewModel()
    val savingReferences by library.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val status by viewModel.dryRun.collectAsStateWithLifecycle()
    val active by viewModel.rehearsing.collectAsStateWithLifecycle()
    var permissionDenied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) viewModel.startDryRun(activation(), contactKey)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.stopDryRun() }

    DisposableEffect(viewModel) { onDispose { viewModel.stopDryRun() } }
    if (!active) CallReferencePreference(library)
    TextButton(enabled = active || !savingReferences, onClick = {
        when {
            active -> viewModel.stopDryRun()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                viewModel.startDryRun(activation(), contactKey)
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }) { Text(if (active) "End practice call" else "Start practice call") }
    if (permissionDenied) Text("Microphone access is needed to speak to Vaani.")
    status?.let { Text(it) }
}
