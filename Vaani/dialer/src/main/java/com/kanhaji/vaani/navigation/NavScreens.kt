package com.kanhaji.vaani.navigation

import androidx.compose.runtime.Composable
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.ui.home.DialerHomeScreen
import com.kanhaji.vaani.ui.recordings.RecordingsScreen
import com.kanhaji.vaani.ui.settings.VaaniSettingsScreen
import com.kanhaji.vaani.ui.transcripts.TranscriptHistoryScreen
import kotlinx.serialization.Serializable

@Serializable
data class DialerHomeNavScreen(
    val number: String? = null,
    val recents: Boolean = false,
    val numbers: List<String> = emptyList(),
    val keypadRequestId: String? = null
) : NavScreen {
    @Composable
    override fun Content() {
        DialerHomeScreen(
            initialNumber = number.takeUnless { recents },
            keypadRequestId = keypadRequestId,
            contactNumbers = numbers
        )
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

@Serializable
data object InstructionsNavScreen : NavScreen {
    @Composable
    override fun Content() {
        com.kanhaji.vaani.ui.settings.AssistantInstructionsScreen()
    }
}
