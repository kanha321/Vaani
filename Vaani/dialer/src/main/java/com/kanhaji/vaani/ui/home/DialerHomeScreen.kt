package com.kanhaji.vaani.ui.home

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.design.SlidingActionButton
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.design.rememberScrollVisibilityConnection
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import com.kanhaji.vaani.navigation.SettingsNavScreen
import com.kanhaji.vaani.telecom.AndroidDialerRoleChecker
import com.kanhaji.vaani.ui.home.components.DialerTopBarActions
import com.kanhaji.vaani.ui.home.components.SetupBanners
import com.kanhaji.vaani.ui.incall.InCallActivity
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.recents.RecentsTab
import org.koin.androidx.compose.koinViewModel

@Composable
fun DialerHomeScreen(
    initialNumber: String? = null,
    keypadRequestId: String? = null,
    contactNumbers: List<String> = emptyList(),
    homeViewModel: DialerHomeViewModel = koinViewModel(),
    keypadViewModel: KeypadViewModel = koinViewModel()
) {
    val state by homeViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val navigator = LocalNavigator.current
    val shell = LocalShellController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val recentsList = rememberLazyListState()

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { homeViewModel.refreshEnvironment() }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { homeViewModel.refreshEnvironment() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) homeViewModel.refreshEnvironment()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var keypadOpen by rememberSaveable(keypadRequestId, initialNumber) {
        mutableStateOf(keypadRequestId != null || initialNumber != null)
    }
    LaunchedEffect(keypadRequestId, initialNumber) {
        val requestId = keypadRequestId ?: initialNumber
        if (requestId != null) keypadViewModel.openRequest(requestId, initialNumber)
    }

    BackHandler(enabled = keypadOpen) { keypadOpen = false }

    val fabScroll = rememberScrollVisibilityConnection(recentsList)
    SuiteScrollScaffold(
        title = "vDialer",
        keepCollapsed = keypadOpen,
        canExpand = { !recentsList.canScrollBackward },
        actions = { DialerTopBarActions() },
        floatingActionButton = {
            SlidingActionButton(
                visible = !keypadOpen && fabScroll.visible,
                icon = Icons.Filled.Dialpad,
                label = "Open keypad",
                onClick = {
                    focusManager.clearFocus()
                    keypadOpen = true
                }
            )
        }
    ) { innerPadding ->
        val setup: @Composable () -> Unit = {
            SetupBanners(
                state = state,
                onReturnToCall = {
                    context.startActivity(
                        Intent(context, InCallActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        }
                    )
                },
                onRequestDefaultDialer = {
                    AndroidDialerRoleChecker.createRequestDefaultDialerIntent(context)
                        ?.let(roleLauncher::launch)
                },
                onRequestPermissions = {
                    permissionsLauncher.launch(VaaniConstants.RUNTIME_PERMISSIONS.toTypedArray())
                },
                onOpenSettings = { navigator.navigate(SettingsNavScreen) }
            )
        }
        RecentsTab(
            contactNumbers = contactNumbers,
            modifier = if (keypadOpen) Modifier else Modifier.nestedScroll(fabScroll),
            keypadOpen = keypadOpen,
            isLoadingCallHistory = state.isLoadingCallHistory && state.isDefaultDialer && state.hasCallLogPermission,
            keypadViewModel = keypadViewModel,
            onCloseKeypad = { keypadOpen = false },
            listState = recentsList,
            scaffoldPadding = innerPadding,
            setup = setup,
            onOpenContacts = {
                if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.CONTACTS))) {
                    shell.showSnackbar("No contacts app found")
                }
            }
        )
    }
}
