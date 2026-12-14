package com.kanhaji.vaani.ui.assistant

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.domain.assistant.AssistantProposal
import com.kanhaji.vaani.ui.scheduling.ScheduleEditor
import com.kanhaji.vaani.ui.scheduling.ScheduledCallsViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun AssistantReview(state: AssistantState, assistant: AssistantViewModel) {
    val proposal = state.proposal ?: return
    key(proposal.id) {
        when (proposal) {
            is AssistantProposal.Call -> {
                var selected by remember { mutableStateOf(state.sims.singleOrNull()?.subscriptionId) }
                AlertDialog(
                    onDismissRequest = { assistant.dismiss(proposal.id) },
                    title = { Text("Review call") },
                    text = {
                        Column {
                            Text(proposal.recipient.name)
                            Text(PhoneNumberUtils.maskPhoneNumber(proposal.recipient.number))
                            Text(proposal.goal.ifBlank { "You’ll speak" })
                            if (proposal.goal.isNotBlank()) proposal.timing?.let { Text(it.describe(proposal.zoneId).trim()) }
                            if (state.sims.isEmpty()) Text("Allow phone access to select a SIM.")
                            when (state.sims.size) {
                                1 -> Text("Using ${state.sims.single().label}")
                                else -> state.sims.forEach { sim ->
                                    FilterChip(
                                        selected = selected == sim.subscriptionId,
                                        onClick = { selected = sim.subscriptionId },
                                        label = { Text(sim.label) }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = selected != null, onClick = {
                            selected?.let { assistant.confirmCall(proposal.id, it) }
                        }) { Text("Call") }
                    },
                    dismissButton = {
                        TextButton(onClick = { assistant.dismiss(proposal.id) }) { Text("Cancel") }
                    }
                )
            }
            is AssistantProposal.Schedule -> {
                val editor: ScheduledCallsViewModel = koinViewModel()
                val working by editor.working.collectAsState()
                val feedback by editor.feedback.collectAsState()
                ScheduleEditor(
                    original = null, sims = state.sims, working = working, feedback = feedback,
                    viewModel = editor, initialDraft = proposal.draft.copy(
                        subscriptionId = state.sims.singleOrNull()?.subscriptionId ?: -1
                    ),
                    onDismiss = { editor.clearFeedback(); assistant.dismiss(proposal.id) },
                    onSave = { draft ->
                        assistant.saveEdited(proposal.id, draft)
                    }
                )
            }
        }
    }
}
