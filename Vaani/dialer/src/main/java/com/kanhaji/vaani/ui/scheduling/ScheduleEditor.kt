package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kanhaji.vaani.domain.scheduling.OutboundPrompt
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val inputFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)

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
    fun format(epoch: Long?) = epoch?.let { inputFormat.format(Instant.ofEpochMilli(it).atZone(zone)) }.orEmpty()
    fun parse(text: String): Long? = runCatching {
        val local = LocalDateTime.parse(text, inputFormat)
        val offset = zone.rules.getValidOffsets(local).single()
        local.toInstant(offset).toEpochMilli()
    }.getOrNull()
    var number by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.number.orEmpty()) }
    var sim by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.subscriptionId ?: -1) }
    var start by rememberEditorField(initialDraft != null) { mutableStateOf(format(prior?.startsAt)) }
    var end by rememberEditorField(initialDraft != null) { mutableStateOf(format(prior?.endsAt)) }
    var goal by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.goal.orEmpty()) }
    var facts by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.allowedInfo.orEmpty()) }
    var endCondition by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.endCondition.orEmpty()) }
    var voicemail by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.voicemail.orEmpty()) }
    var attempts by rememberEditorField(initialDraft != null) { mutableStateOf((prior?.maxAttempts ?: 3).toString()) }
    var quietOverride by rememberEditorField(initialDraft != null) { mutableStateOf(prior?.overrideQuietHours ?: false) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberEditorField(initialDraft != null) { mutableStateOf(false) }

    fun draft(startsAt: Long, endsAt: Long) = ScheduleDraft(
        number, sim, startsAt, endsAt, zone.id, goal.trim(), facts.trim(),
        endCondition.trim(), voicemail.trim(), attempts.toIntOrNull() ?: 0, quietOverride
    )

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(if (original == null) "Schedule a call" else "Edit scheduled call") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ScheduleField("Phone number", number, { number = it }, limit = 32)
                ContactNumberAction(onNumber = { number = it })
                Text("Saving authorizes vDialer to call automatically and discuss this goal.")
                Text("Calling SIM")
                sims.forEach { account ->
                    FilterChip(selected = sim == account.subscriptionId, onClick = { sim = account.subscriptionId }, label = { Text(account.label) })
                }
                if (sims.isEmpty()) Text("Allow phone access to choose a SIM.")
                Text("Time zone · ${zone.id}")
                ScheduleField("Start · YYYY-MM-DD HH:MM", start, { start = it }, limit = 16)
                ScheduleField("End · YYYY-MM-DD HH:MM", end, { end = it }, limit = 16)
                ScheduleField("Goal", goal, { goal = it })
                ScheduleField("Facts Vaani may share", facts, { facts = it })
                ScheduleField("When to finish", endCondition, { endCondition = it })
                ScheduleField("Voicemail message (optional)", voicemail, { voicemail = it })
                ScheduleField("Maximum automated attempts (1–3)", attempts, { attempts = it }, limit = 1)
                Row {
                    Checkbox(checked = quietOverride, onCheckedChange = { quietOverride = it })
                    TextButton(onClick = { quietOverride = !quietOverride }) { Text("Allow quiet hours") }
                }
                TextButton(onClick = { preview = !preview }) { Text(if (preview) "Hide prompt" else "Preview prompt") }
                if (preview) Text(OutboundPrompt.build(draft(0, 0)))
                if (initialDraft == null) DryRunAction(viewModel) { draft(0, 0) }
                (formError ?: feedback)?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !working, onClick = {
                val startsAt = prior?.startsAt?.takeIf { start == format(it) } ?: parse(start)
                val endsAt = prior?.endsAt?.takeIf { end == format(it) } ?: parse(end)
                if (startsAt == null || endsAt == null) {
                    formError = "Enter valid, unambiguous local start and end times."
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
private fun ScheduleField(label: String, value: String, change: (String) -> Unit, limit: Int = 2000) {
    OutlinedTextField(
        value = value, onValueChange = { change(it.take(limit)) },
        modifier = Modifier.fillMaxWidth(), label = { Text(label) }
    )
}

@Composable
private fun <T : Any> rememberEditorField(privateDraft: Boolean, init: () -> T): T =
    if (privateDraft) remember(calculation = init) else rememberSaveable(init = init)
