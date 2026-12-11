package com.kanhaji.vaani.ui.messages

import androidx.compose.runtime.Composable
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.SuiteAppearanceSettings
import kotlinx.serialization.Serializable

@Serializable
data class MessageThreadScreen(val address: String, val draft: String? = null) : NavScreen {
    @Composable override fun Content() = SmsThreadScreen(address, initialDraft = draft)
}

@Serializable
data object MessageSettingsScreen : NavScreen {
    @Composable override fun Content() = SuiteAppearanceSettings()
}
