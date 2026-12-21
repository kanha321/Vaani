package com.kanhaji.vaani.ui.messages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.messages.RolePrompt
import com.kanhaji.vaani.routes.ContactLookup
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.design.SuiteScrollScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun SmsThreadScreen(
    address: String,
    initialDisplayName: String? = null,
    initialDraft: String? = null,
    viewModel: SmsThreadViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = LocalSuiteBack.current
    val context = LocalContext.current
    val shell = LocalShellController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(address, initialDisplayName, initialDraft) { viewModel.openThread(address, initialDisplayName, initialDraft) }
    val latestUnread = state.messages.lastOrNull { it.unread }?.id
    LaunchedEffect(latestUnread) {
        if (latestUnread != null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.markRead()
        }
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { shell.showSnackbar(it); viewModel.clearError() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasSingleNumber = state.address.isNotBlank() && state.address.none { it == ',' || it == ';' }
    val title = state.displayName?.takeIf { it.isNotBlank() } ?: state.address.ifBlank { "Conversation" }
    val listState = rememberLazyListState()
    SuiteScrollScaffold(
        title = title,
        loading = state.isLoading,
        showBack = true,
        onBack = back,
        expandedHeight = 116.dp,
        scrollKey = address,
        canExpand = { !listState.canScrollBackward },
        reverseLayout = true,
        actions = { _ ->
            IconButton(enabled = hasSingleNumber, onClick = rememberHapticClick {
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { ContactLookup.byNumber(context.contentResolver, state.address) }
                    val route = if (uri == null) SuiteRoute(SuiteScreen.CONTACT_NEW, state.address)
                        else SuiteRoute(SuiteScreen.CONTACT_VIEW, uri.toString())
                    if (!SuiteIntents.open(context, route)) shell.showSnackbar("No contacts app found")
                }
            }) {
                Icon(Icons.Outlined.Person, contentDescription = "Open contact")
            }
            IconButton(enabled = hasSingleNumber, onClick = rememberHapticClick {
                if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.KEYPAD, state.address))) {
                    shell.showSnackbar("No dialer found")
                }
            }) {
                Icon(Icons.Filled.Call, contentDescription = "Call")
            }
        }
    ) { innerPadding ->
        val direction = LocalLayoutDirection.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(direction),
                    end = innerPadding.calculateEndPadding(direction),
                    bottom = innerPadding.calculateBottomPadding()
                )
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            if (!state.hasSmsPermissions) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = innerPadding.calculateTopPadding()).padding(16.dp), contentAlignment = Alignment.Center) {
                    RolePrompt(
                        route = SuiteRoute(SuiteScreen.COMPOSE, address.takeUnless { it.startsWith("thread:") }, draft = initialDraft),
                        onChanged = viewModel::refreshPermissions
                    )
                }
            } else {
                MessageTimeline(state, viewModel, listState, innerPadding.calculateTopPadding(), Modifier.weight(1f))
                MessageComposer(state, viewModel)
            }
        }
    }
}
