package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.scheduling.ScheduleDraftDefaults
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import java.time.ZoneId
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal object PracticeCallScreen : NavScreen {
    @Composable override fun Content() {
        val navigator = LocalNavigator.current
        val model: ScheduledCallsViewModel = koinViewModel()
        val active by model.rehearsing.collectAsStateWithLifecycle()
        var mode by rememberSaveable { mutableStateOf(PracticeMode.SCHEDULED) }
        var goal by rememberSaveable { mutableStateOf("") }
        var facts by rememberSaveable { mutableStateOf("") }
        var contactKey by rememberSaveable { mutableStateOf<String?>(null) }
        val scroll = rememberScrollState()
        SuiteScrollScaffold(title = "Practice call", showBack = true, onBack = { navigator.pop() },
            canExpand = { !scroll.canScrollBackward }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Speak as the other person. Practice uses the same conversation rules as a cellular call.")
                if (!active) PracticeModePicker(mode) { mode = it }
                if (!active) PracticeContactPicker(model, contactKey) { contactKey = it }
                if (mode.outbound && !active) {
                    ScheduleField("Vaani’s task", goal, { goal = it }, minLines = 2)
                    ScheduleField("Facts Vaani may share (optional)", facts, { facts = it }, minLines = 2)
                }
                PracticeCallAction(model, contactKey) {
                    val draft = ScheduleDraftDefaults.create(System.currentTimeMillis(), ZoneId.systemDefault(), -1)
                        .copy(goal = goal.trim(), allowedInfo = facts.trim())
                    mode.activation(draft)
                }
            }
        }
    }
}

private enum class PracticeMode(val label: String, val outbound: Boolean = false) {
    SCHEDULED("Scheduled outgoing call", true),
    IMMEDIATE("Immediate outgoing call", true),
    DELEGATED("Answer with Vaani"),
    UNANSWERED("Automatic answer"),
    HANDOFF("Handoff during a call"),
    CALLBACK("Callback about one task", true),
    MULTIPLE_CALLBACK("Callback about several tasks", true);

    fun activation(draft: ScheduleDraft): CallActivation = when (this) {
        SCHEDULED -> CallActivation.Scheduled(draft)
        IMMEDIATE -> CallActivation.Immediate(draft, taskId = 1, revision = 1)
        DELEGATED -> CallActivation.Delegated
        UNANSWERED -> CallActivation.Unanswered
        HANDOFF -> CallActivation.Handoff
        CALLBACK, MULTIPLE_CALLBACK -> CallActivation.Callback(buildList {
            val status = com.kanhaji.vaani.model.scheduling.ScheduleStatus.WAITING_CALLBACK
            add(com.kanhaji.vaani.model.scheduling.ScheduledCall(1, 1, draft, status))
            if (this@PracticeMode == MULTIPLE_CALLBACK) {
                add(com.kanhaji.vaani.model.scheduling.ScheduledCall(2, 1,
                    draft.copy(goal = "Ask when the parcel will be delivered.", allowedInfo = "", taskStartAt = null,
                        taskEndAt = null, taskTimeText = null), status))
            }
        })
    }
}

@Composable
private fun PracticeModePicker(mode: PracticeMode, onChange: (PracticeMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(mode.label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PracticeMode.entries.forEach { option ->
                DropdownMenuItem(text = { Text(option.label) }, onClick = {
                    onChange(option)
                    open = false
                })
            }
        }
    }
}
