package com.kanhaji.vaani.ui.home.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.SettingsNavScreen
import com.kanhaji.vaani.ui.scheduling.ScheduledCallsNavScreen
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen

@Composable
internal fun DialerTopBarActions() {
    val navigator = LocalNavigator.current
    IconButton(onClick = rememberHapticClick { navigator.navigate(RecordingsHistoryNavScreen()) }) {
        Icon(Icons.Outlined.GraphicEq, contentDescription = "Call recordings")
    }
    IconButton(onClick = rememberHapticClick { navigator.navigate(TranscriptHistoryNavScreen()) }) {
        Icon(Icons.Outlined.Description, contentDescription = "AI transcripts")
    }
    IconButton(onClick = rememberHapticClick { navigator.navigate(ScheduledCallsNavScreen()) }) {
        Icon(Icons.Outlined.Schedule, contentDescription = "Scheduled calls")
    }
    IconButton(onClick = rememberHapticClick { navigator.navigate(SettingsNavScreen) }) {
        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
    }
}
