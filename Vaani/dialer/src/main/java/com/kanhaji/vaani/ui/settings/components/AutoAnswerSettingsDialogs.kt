package com.kanhaji.vaani.ui.settings.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.runtime.Composable
import com.kanhaji.core.ui.components.dialog.DialogOptionItem
import com.kanhaji.core.ui.components.dialog.SingleChoiceDialog
import com.kanhaji.core.ui.components.dialog.SliderSettingDialog
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.ui.settings.VaaniSettingsUiState
import com.kanhaji.vaani.ui.settings.VaaniSettingsViewModel
import kotlin.math.roundToInt

@Composable
fun AutoAnswerSettingsDialogs(
    state: VaaniSettingsUiState,
    viewModel: VaaniSettingsViewModel
) {
    if (state.showAutoAnswerDelayDialog) {
        SliderSettingDialog(
            title = "Ring Delay Before Answer",
            currentValue = state.config.autoAnswerDelaySeconds.toFloat(),
            valueRange = GeminiConfig.MIN_AUTO_ANSWER_DELAY_SECONDS.toFloat()..
                GeminiConfig.MAX_AUTO_ANSWER_DELAY_SECONDS.toFloat(),
            statLabel = { value ->
                val sec = value.roundToInt()
                if (sec == 0) "Instant (0s)" else "$sec seconds"
            },
            statSubtitle = "Time before Gemini picks up",
            sliderIcon = Icons.Outlined.Timer,
            minLabel = "0s",
            maxLabel = "30s",
            description = "Set below your carrier's voicemail/not-answering timeout (usually 20–30s) so Gemini answers first.",
            onApply = { viewModel.selectAutoAnswerDelay(it.roundToInt()) },
            onReset = { viewModel.selectAutoAnswerDelay(GeminiConfig.DEFAULT_AUTO_ANSWER_DELAY_SECONDS) },
            onDismiss = { viewModel.showAutoAnswerDelayDialog(false) }
        )
    }

    if (state.showAutoAnswerScopeDialog) {
        SingleChoiceDialog(
            title = "Auto-Answer Callers",
            options = AutoAnswerScope.entries.map { scope ->
                DialogOptionItem(
                    value = scope.name,
                    title = scope.label,
                    description = scope.description
                )
            },
            currentValue = state.config.autoAnswerScope.name,
            onSelect = { selected ->
                val parsed = AutoAnswerScope.entries.firstOrNull { it.name == selected } ?: AutoAnswerScope.ALL
                viewModel.selectAutoAnswerScope(parsed)
            },
            onDismiss = { viewModel.showAutoAnswerScopeDialog(false) }
        )
    }
}
