package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kanhaji.vaani.domain.scheduling.OutboundPrompt
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.time.ZoneId

@Composable
internal fun ScheduleEditor(
    original: ScheduledCall?,
    sims: List<ScheduledSim>,
    working: Boolean,
    feedback: String?,
    viewModel: ScheduledCallsViewModel,
    onDismiss: () -> Unit,
    onSave: (ScheduleDraft) -> Unit,
    initialDraft: ScheduleDraft? = null
) {
    val prior = original?.draft ?: initialDraft
    val zone = ZoneId.of(prior?.zoneId ?: ZoneId.systemDefault().id)
    val startLocal = prior?.let { scheduleLocalDateTime(it.startsAt, zone) }
    val endLocal = prior?.let { scheduleLocalDateTime(it.endsAt, zone) }
    var number by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.number.orEmpty()) }
    var sim by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.subscriptionId ?: -1) }
    var startDate by rememberEditorField(initialDraft != null) {
        mutableStateOf(startLocal?.toLocalDate()?.toString().orEmpty())
    }
    var startTime by rememberEditorField(initialDraft != null) {
        mutableStateOf(startLocal?.toLocalTime()?.toString()?.take(5).orEmpty())
    }
    var endDate by rememberEditorField(initialDraft != null) {
        mutableStateOf(endLocal?.toLocalDate()?.toString().orEmpty())
    }
    var endTime by rememberEditorField(initialDraft != null) {
        mutableStateOf(endLocal?.toLocalTime()?.toString()?.take(5).orEmpty())
    }
    var goal by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.goal.orEmpty()) }
    var facts by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.allowedInfo.orEmpty()) }
    var endCondition by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.endCondition.orEmpty()) }
    var voicemail by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.voicemail.orEmpty()) }
    var attempts by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.maxAttempts ?: 3) }
    var quietOverride by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.overrideQuietHours ?: false) }
    var taskTimeText by rememberSaveable { mutableStateOf(prior?.taskTimeText) }
    var taskStartAt by rememberSaveable { mutableStateOf(prior?.taskStartAt) }
    var taskEndAt by rememberSaveable { mutableStateOf(prior?.taskEndAt) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberEditorField(initialDraft != null) { mutableStateOf(false) }

    fun formDraft() = ScheduleDraft(
        number, sim, 0, 0, zone.id, goal, facts, endCondition, voicemail, attempts, quietOverride, taskTimeText, taskStartAt, taskEndAt
    )
    fun draft(startsAt: Long, endsAt: Long) = formDraft().copy(
        startsAt = startsAt,
        endsAt = endsAt,
        goal = goal.trim(),
        allowedInfo = facts.trim(),
        endCondition = endCondition.trim(),
        voicemail = voicemail.trim()
    )

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(if (original == null) "Schedule a call" else "Edit scheduled call") },
        text = {
            ScheduleEditorForm(
                draft = formDraft(),
                sims = sims,
                window = ScheduleWindowSelection(startDate, startTime, endDate, endTime),
                zone = zone,
                preview = preview,
                formError = formError,
                feedback = feedback,
                viewModel = viewModel,
                allowDryRun = initialDraft == null,
                onDraftChange = {
                    number = it.number
                    sim = it.subscriptionId
                    goal = it.goal
                    facts = it.allowedInfo
                    endCondition = it.endCondition
                    voicemail = it.voicemail
                    attempts = it.maxAttempts
                    quietOverride = it.overrideQuietHours
                    taskTimeText = it.taskTimeText
                    taskStartAt = it.taskStartAt
                    taskEndAt = it.taskEndAt
                },
                onWindowChange = {
                    startDate = it.startDate
                    startTime = it.startTime
                    endDate = it.endDate
                    endTime = it.endTime
                },
                onTogglePreview = { preview = !preview }
            )
        },
        confirmButton = {
            TextButton(enabled = !working, onClick = {
                val startsAt = resolveScheduleTime(startDate, startTime, zone, prior?.startsAt)
                val endsAt = resolveScheduleTime(endDate, endTime, zone, prior?.endsAt)
                if (startsAt == null || endsAt == null) {
                    formError = "Choose valid, unambiguous start and end times."
                } else {
                    formError = null
                    onSave(draft(startsAt, endsAt))
                }
            }) { Text(if (working) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !working, onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun <T : Any> rememberEditorField(privateDraft: Boolean, init: () -> T): T =
    if (privateDraft) remember(calculation = init) else rememberSaveable(init = init)
