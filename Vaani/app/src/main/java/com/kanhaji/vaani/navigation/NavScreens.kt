package com.kanhaji.vaani.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.ui.home.DialerHomeScreen
import com.kanhaji.vaani.ui.recordings.RecordingsScreen
import com.kanhaji.vaani.ui.settings.VaaniSettingsScreen
import com.kanhaji.vaani.ui.transcripts.TranscriptHistoryScreen
import kotlinx.serialization.Serializable

data class PendingDialPayload(
    val number: String? = null,
    val consume: () -> Unit = {}
)

val LocalPendingDial = staticCompositionLocalOf { PendingDialPayload() }

@Serializable
data object DialerHomeNavScreen : NavScreen {
    @Composable
    override fun Content() {
        DialerHomeScreen()
    }
}

@Serializable
data object SettingsNavScreen : NavScreen {
    @Composable
    override fun Content() {
        VaaniSettingsScreen()
    }
}

@Serializable
data class TranscriptHistoryNavScreen(val selectedSessionId: String? = null) : NavScreen {
    @Composable
    override fun Content() {
        TranscriptHistoryScreen(initialSessionId = selectedSessionId)
    }
}

@Serializable
data class RecordingsHistoryNavScreen(val selectedRecordingId: String? = null) : NavScreen {
    @Composable
    override fun Content() {
        RecordingsScreen(initialRecordingId = selectedRecordingId)
    }
}
