package com.kanhaji.vaani.transfer

import com.kanhaji.core.shell.state.TopBarStyle
import com.kanhaji.core.theme.background.BackgroundType
import com.kanhaji.core.theme.background.RandomInterval
import com.kanhaji.core.theme.manager.ThemeType
import com.kanhaji.feature.settings.domain.model.ThemeSettings
import com.kanhaji.feature.settings.presentation.event.SettingsUiEvent
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.GeminiConfig
import com.materialkolor.PaletteStyle
import kotlinx.serialization.Serializable

@Serializable
internal data class TransferDialerSettings(
    val model: String, val thinking: String, val voice: String, val prompt: String,
    val monitor: Boolean, val mute: Boolean, val answer: Boolean, val delay: Int,
    val scope: String, val record: Boolean
) {
    constructor(config: GeminiConfig) : this(
        config.modelId, config.thinkingLevel, config.voiceName, config.systemPrompt,
        config.monitorLocally, config.autoMuteMic, config.autoAnswerEnabled, config.autoAnswerDelaySeconds,
        config.autoAnswerScope.name, config.autoRecordCalls
    )

    fun restore(repository: GeminiSettingsRepository) {
        repository.updateModel(model)
        repository.updateThinkingLevel(thinking)
        repository.updateVoice(voice)
        repository.updateSystemPrompt(prompt)
        repository.setMonitorLocally(monitor)
        repository.setAutoMuteMic(mute)
        repository.updateAutoAnswerDelaySeconds(delay)
        AutoAnswerScope.entries.find { it.name == scope }?.let(repository::updateAutoAnswerScope)
        repository.setAutoRecordCalls(record)
        repository.setAutoAnswerEnabled(answer)
    }
}

@Serializable
internal data class TransferAppearance(
    val theme: String, val dynamic: Boolean, val seed: String, val palette: String, val black: Boolean,
    val scale: Float, val background: String, val parallax: Boolean, val interval: String, val topBar: String
) {
    constructor(settings: ThemeSettings) : this(
        settings.themeType.name, settings.isDynamicColor, settings.seedColorHex, settings.paletteStyle.name,
        settings.pureBlack, settings.uiScale, settings.backgroundType.name, settings.enableParallax,
        settings.randomInterval.name, settings.topBarStyle.name
    )

    fun events(): List<SettingsUiEvent> = listOfNotNull(
        ThemeType.entries.find { it.name == theme }?.let(SettingsUiEvent::SetThemeType),
        SettingsUiEvent.SetDynamicColor(dynamic),
        seed.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) }?.let(SettingsUiEvent::SetSeedColor),
        PaletteStyle.entries.find { it.name == palette }?.let(SettingsUiEvent::SetPaletteStyle),
        SettingsUiEvent.SetPureBlack(black), SettingsUiEvent.SetUiScale(scale),
        BackgroundType.entries.find { it.name == background }?.let(SettingsUiEvent::SetBackgroundType),
        SettingsUiEvent.SetEnableParallax(parallax),
        RandomInterval.entries.find { it.name == interval }?.let(SettingsUiEvent::SetRandomInterval),
        TopBarStyle.entries.find { it.name == topBar }?.let(SettingsUiEvent::SetTopBarStyle)
    )
}
