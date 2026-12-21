package com.kanhaji.vaani.ui.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PhoneCallback
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.core.ui.components.item.SettingsCardGroup
import com.kanhaji.core.ui.components.item.SettingsDivider
import com.kanhaji.core.ui.components.item.SettingsSection
import com.kanhaji.core.ui.components.item.SettingsSwitchItem
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.telecom.isRealmeXt
import com.kanhaji.vaani.ui.components.ExpandableContent

@Composable
fun GeminiSettingsGroup(
    config: GeminiConfig,
    onEditApiKey: () -> Unit,
    onEditModel: () -> Unit,
    onEditThinkingLevel: () -> Unit,
    onEditVoice: () -> Unit,
    onEditPrompt: () -> Unit,
    onToggleMonitor: (Boolean) -> Unit,
    onToggleAutoMute: (Boolean) -> Unit,
    onToggleLegacyMute: (Boolean) -> Unit,
    onToggleAutoAnswer: (Boolean) -> Unit,
    onEditAutoAnswerDelay: () -> Unit,
    onEditAutoAnswerScope: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsSection(
        title = "Vaani Live AI",
        icon = Icons.Outlined.SmartToy,
        modifier = modifier
    ) {
        SettingsCardGroup {
            SettingsActionItem(
                title = "Gemini API Key",
                subtitle = if (config.hasApiKey) "Configured (${config.apiKeyMasked})" else "Not set — tap to add API key",
                icon = Icons.Outlined.Key,
                onClick = onEditApiKey
            )
            SettingsDivider()
            SettingsActionItem(title = "Live Model", subtitle = liveModelLabel(config.modelId), icon = Icons.Outlined.SmartToy, onClick = onEditModel)
            ExpandableContent(visible = config.modelId.startsWith("gemini-4")) {
                Column {
                    SettingsDivider()
                    SettingsActionItem(title = "Thinking Level", subtitle = config.thinkingLevel, icon = Icons.Outlined.Psychology, onClick = onEditThinkingLevel)
                }
            }
            SettingsDivider()
            SettingsActionItem(title = "Voice", subtitle = config.voiceName, icon = Icons.Outlined.RecordVoiceOver, onClick = onEditVoice)
            SettingsDivider()
            SettingsActionItem(title = "Assistant Instructions", subtitle = "Call handling, Personal Live, and reference library", icon = Icons.Outlined.ChatBubbleOutline, onClick = onEditPrompt)
            SettingsDivider()
            BridgeSetup()
            SettingsDivider()
            SettingsSwitchItem(
                checked = config.autoAnswerEnabled,
                onToggle = { onToggleAutoAnswer(!config.autoAnswerEnabled) },
                title = "Auto-Answer with Vaani",
                subtitle = if (!config.hasApiKey) "Add an API key above to arm auto-answer" else "Pick up unanswered calls before carrier voicemail",
                icon = Icons.AutoMirrored.Outlined.PhoneCallback
            )
            ExpandableContent(visible = config.autoAnswerEnabled) {
                Column {
                    SettingsDivider()
                    val delayText = if (config.autoAnswerDelaySeconds == 0) "Instant (0s)" else "${config.autoAnswerDelaySeconds} seconds"
                    SettingsActionItem(
                        title = "Ring Delay Before Answer",
                        subtitle = delayText,
                        icon = Icons.Outlined.Timer,
                        onClick = onEditAutoAnswerDelay
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = "Auto-Answer Callers",
                        subtitle = config.autoAnswerScope.label,
                        icon = Icons.Outlined.FilterList,
                        onClick = onEditAutoAnswerScope
                    )
                }
            }
            SettingsDivider()
            SettingsSwitchItem(
                checked = config.monitorLocally,
                onToggle = { onToggleMonitor(!config.monitorLocally) },
                title = "Hear Vaani Locally",
                subtitle = "Play Vaani voice on local speaker/earpiece",
                icon = Icons.AutoMirrored.Outlined.VolumeUp
            )
            SettingsDivider()
            if (isRealmeXt) {
                SettingsSwitchItem(
                    checked = config.legacyMicrophoneMute,
                    onToggle = { onToggleLegacyMute(!config.legacyMicrophoneMute) },
                    title = "Legacy microphone mute",
                    subtitle = "Use mic-only mute while Vaani handles SIM 1 calls",
                    icon = Icons.Outlined.MicOff
                )
            } else {
                SettingsSwitchItem(
                    checked = config.autoMuteMic,
                    onToggle = { onToggleAutoMute(!config.autoMuteMic) },
                    title = "Mute Physical Mic During AI",
                    subtitle = "Keep background noise out while Vaani talks",
                    icon = Icons.Outlined.MicOff
                )
            }
        }
    }
}

internal fun liveModelLabel(id: String): String =
    id.removePrefix("models/")
        .split('-').joinToString(" ") { it.replaceFirstChar(Char::uppercaseChar) }
