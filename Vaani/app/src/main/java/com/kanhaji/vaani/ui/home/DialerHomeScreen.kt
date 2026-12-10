package com.kanhaji.vaani.ui.home

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.ui.ScreenScaffold
import com.kanhaji.core.shell.ui.StandardTopBar
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.model.DialerTab
import com.kanhaji.vaani.navigation.LocalPendingDial
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.SettingsNavScreen
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen
import com.kanhaji.vaani.telecom.AndroidDialerRoleChecker
import com.kanhaji.vaani.ui.contacts.ContactsTab
import com.kanhaji.vaani.ui.home.components.DialerBottomBar
import com.kanhaji.vaani.ui.home.components.SetupBanners
import com.kanhaji.vaani.ui.incall.InCallActivity
import com.kanhaji.vaani.ui.keypad.KeypadTab
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.recents.RecentsTab
import org.koin.androidx.compose.koinViewModel

@Composable
fun DialerHomeScreen(
    homeViewModel: DialerHomeViewModel = koinViewModel(),
    keypadViewModel: KeypadViewModel = koinViewModel()
) {
    val state by homeViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val pendingDial = LocalPendingDial.current
    val lifecycleOwner = LocalLifecycleOwner.current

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

    LaunchedEffect(pendingDial.number) {
        val num = pendingDial.number ?: return@LaunchedEffect
        keypadViewModel.setNumber(num)
        homeViewModel.selectTab(DialerTab.KEYPAD)
        pendingDial.consume()
    }

    ScreenScaffold(
        topBar = {
            StandardTopBar(
                title = "Vaani",
                showBack = false,
                onBack = {},
                actions = {
                    IconButton(onClick = rememberHapticClick { navigator.navigate(RecordingsHistoryNavScreen()) }) {
                        Icon(Icons.Outlined.GraphicEq, contentDescription = "Call Recordings")
                    }
                    IconButton(onClick = rememberHapticClick { navigator.navigate(TranscriptHistoryNavScreen()) }) {
                        Icon(Icons.Outlined.Description, contentDescription = "AI Transcripts")
                    }
                    IconButton(onClick = rememberHapticClick { navigator.navigate(SettingsNavScreen) }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            DialerBottomBar(
                selectedTab = state.selectedTab,
                onSelectTab = homeViewModel::selectTab
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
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
            when (state.selectedTab) {
                DialerTab.KEYPAD -> KeypadTab(viewModel = keypadViewModel, modifier = Modifier.weight(1f))
                DialerTab.RECENTS -> RecentsTab(modifier = Modifier.weight(1f))
                DialerTab.CONTACTS -> ContactsTab(modifier = Modifier.weight(1f))
            }
        }
    }
}
