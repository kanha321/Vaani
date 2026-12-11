package com.kanhaji.vaani.ui.messages

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.HorizontalDivider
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
import com.kanhaji.vaani.ui.components.VaaniPermissionCard
import org.koin.androidx.compose.koinViewModel

@Composable
fun SmsThreadScreen(
    address: String,
    initialDisplayName: String? = null,
    viewModel: SmsThreadViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val shell = LocalShellController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(address, initialDisplayName) { viewModel.openThread(address, initialDisplayName) }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { shell.showSnackbar(it); viewModel.clearError() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val title = state.displayName?.takeIf { it.isNotBlank() } ?: state.address
    ScreenScaffold(
        topBar = {
            StandardTopBar(
                title = title,
                showBack = true,
                onBack = { navigator.pop() },
                actions = {
                    IconButton(onClick = rememberHapticClick(viewModel::dialContact)) {
                        Icon(Icons.Filled.Call, contentDescription = "Call")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            if (!state.displayName.isNullOrBlank()) {
                Text(
                    text = state.address,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                )
            }

            if (!state.hasSmsPermissions) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    VaaniPermissionCard(
                        title = "SMS Permissions Needed",
                        description = "Allow Vaani to read your message history and send SMS replies in-app.",
                        onGrant = { permLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)) }
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (state.messages.isEmpty()) {
                        Text(
                            text = "No messages yet",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        val reversed = state.messages.asReversed()
                        LazyColumn(
                            reverseLayout = true,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(reversed, key = { it.id }) { msg ->
                                SmsMessageBubble(
                                    message = msg,
                                    onRetry = { viewModel.retryMessage(msg.id) },
                                    onDismiss = { viewModel.dismissFailed(msg.id) }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                SmsComposerBar(
                    draftText = state.draftText,
                    onDraftChange = viewModel::updateDraft,
                    selectedSimLabel = state.selectedSim?.label,
                    canCycleSim = state.availableSims.size > 1,
                    onCycleSim = viewModel::cycleSim,
                    onSend = viewModel::sendMessage
                )
            }
        }
    }
}
