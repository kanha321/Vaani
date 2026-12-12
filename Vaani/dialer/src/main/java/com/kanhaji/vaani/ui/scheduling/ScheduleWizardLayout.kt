package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun ScheduleWizardLayout(
    step: ScheduleWizardStep,
    working: Boolean,
    canContinue: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    page: @Composable () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            page()
        }
        ScheduleWizardFooter(step, working, canContinue, onBack, onContinue)
    }
}

@Composable
private fun ScheduleWizardFooter(
    step: ScheduleWizardStep,
    working: Boolean,
    canContinue: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    Surface(shadowElevation = 4.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                enabled = !working,
                modifier = Modifier.weight(1f)
            ) { Text(if (step == ScheduleWizardStep.RECIPIENT) "Cancel" else "Back") }
            Button(
                onClick = onContinue,
                enabled = canContinue && !working,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (step == ScheduleWizardStep.REVIEW) "Save schedule" else "Next")
            }
        }
    }
}
