package com.kanhaji.vaani.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.feature.settings.presentation.screen.SettingsScreen
import com.kanhaji.vaani.ui.home.DialerHomeScreen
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
        SettingsScreen()
    }
}
