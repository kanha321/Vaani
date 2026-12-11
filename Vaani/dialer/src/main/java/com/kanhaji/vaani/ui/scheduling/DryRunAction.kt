package com.kanhaji.vaani.ui.scheduling

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.model.scheduling.ScheduleDraft

@Composable
internal fun DryRunAction(viewModel: ScheduledCallsViewModel, currentDraft: () -> ScheduleDraft) {
    val context = LocalContext.current
    val status by viewModel.dryRun.collectAsStateWithLifecycle()
    val active by viewModel.rehearsing.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startDryRun(currentDraft())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.stopDryRun() }

    TextButton(onClick = {
        when {
            active -> viewModel.stopDryRun()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                viewModel.startDryRun(currentDraft())
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }) { Text(if (active) "Stop dry run" else "Dry run with microphone") }
    status?.let { Text(it) }
}
