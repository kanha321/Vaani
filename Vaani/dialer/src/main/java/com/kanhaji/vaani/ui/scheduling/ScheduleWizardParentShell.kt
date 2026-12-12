package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.design.SuiteScrollScaffold

@Composable
internal fun ScheduleWizardParentShell(
    route: ScheduleWizardNavScreen,
    onBack: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    SuiteScrollScaffold(
        title = if (route.originalId == null) "Schedule a call" else "Edit scheduled call",
        showBack = true,
        onBack = onBack,
        expandable = false
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Step ${route.step.ordinal + 1} of ${ScheduleWizardStep.entries.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    progress = { (route.step.ordinal + 1f) / ScheduleWizardStep.entries.size },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    route.step.heading,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1
                )
                Text(
                    route.step.hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                content(Modifier.fillMaxSize())
            }
        }
    }
}
