package com.kanhaji.vaani.ui.scheduling

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.kanhaji.vaani.domain.scheduling.TaskTime
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun ScheduleTaskTimeField(draft: ScheduleDraft, onChange: (ScheduleDraft) -> Unit) {
    val zone = ZoneId.of(draft.zoneId)
    var error by rememberSaveable { mutableStateOf(false) }
    val fallback = draft.startsAt.takeIf { it > 0 } ?: System.currentTimeMillis()
    val start = Instant.ofEpochMilli(draft.taskStartAt ?: fallback).atZone(zone).toLocalDateTime()
    var show by rememberSaveable { mutableStateOf(draft.taskStartAt != null) }
    if (!show) {
        TextButton(onClick = { show = true }) { Text("Add time to discuss") }
        return
    }
    ScheduleField("Original wording", draft.taskTimeText.orEmpty(), { onChange(draft.copy(taskTimeText = it)) })
    ScheduleDateTimeField("Proposed start", start.toLocalDate().toString(), start.toLocalTime().toString().take(5),
        { date ->
            val value = TaskTime.resolve("${date}T${start.toLocalTime()}", zone)
            error = value == null
            if (value != null) onChange(draft.copy(taskStartAt = value, taskEndAt = draft.taskEndAt?.takeIf { it > value }))
        },
        { time ->
            val value = TaskTime.resolve("${start.toLocalDate()}T$time", zone)
            error = value == null
            if (value != null) onChange(draft.copy(taskStartAt = value, taskEndAt = draft.taskEndAt?.takeIf { it > value }))
        })
    if (draft.taskStartAt == null) TextButton(onClick = { onChange(draft.copy(taskStartAt = fallback)) }) { Text("Confirm proposed start") }
    if (draft.taskStartAt != null) {
        val end = Instant.ofEpochMilli(draft.taskEndAt ?: draft.taskStartAt + 3_600_000L).atZone(zone).toLocalDateTime()
        val updateEnd: (String) -> Unit = { local ->
            val value = TaskTime.resolve(local, zone)?.takeIf { it > draft.taskStartAt }
            error = value == null
            if (value != null) onChange(draft.copy(taskEndAt = value))
        }
        if (draft.taskEndAt == null) {
            TextButton(onClick = { updateEnd(end.toString()) }) { Text("Add a proposed time window") }
        } else {
            ScheduleDateTimeField("Proposed end", end.toLocalDate().toString(), end.toLocalTime().toString().take(5),
                { updateEnd("${it}T${end.toLocalTime()}") }, { updateEnd("${end.toLocalDate()}T$it") })
        }
    }
    if (error) Text("Choose an unambiguous time. The end must follow the start.")
    TextButton(onClick = {
        onChange(draft.copy(taskTimeText = null, taskStartAt = null, taskEndAt = null))
        error = false
        show = false
    }) { Text("Remove time to discuss") }
}
