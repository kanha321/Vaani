package com.kanhaji.vaani.ui.scheduling

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.kanhaji.vaani.domain.scheduling.ScheduleSimSelection
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.time.ZoneId

internal data class ScheduleWizardDraftSession(
    val draft: ScheduleDraft,
    val window: ScheduleWindowSelection,
    val hasValidWindow: Boolean,
    val timeError: String?,
    val onDraftChange: (ScheduleDraft) -> Unit,
    val onWindowChange: (ScheduleWindowSelection) -> Unit,
    val onInvalidWindow: () -> Unit
)

@Composable
internal fun rememberScheduleWizardDraftSession(
    route: ScheduleWizardNavScreen,
    sims: List<ScheduledSim>
): ScheduleWizardDraftSession {
    val zone = remember(route.flowId) { ZoneId.of(route.draft.zoneId) }
    var simId by rememberSaveable(route.flowId, route.entryId) { mutableIntStateOf(route.draft.subscriptionId) }
    val selectedSimId = ScheduleSimSelection.resolve(sims, simId) ?: simId
    val startLocal = scheduleLocalDateTime(route.draft.startsAt, zone)
    val endLocal = scheduleLocalDateTime(route.draft.endsAt, zone)
    var startDate by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(startLocal.toLocalDate().toString()) }
    var startTime by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(startLocal.toLocalTime().toString().take(5)) }
    var endDate by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(endLocal.toLocalDate().toString()) }
    var endTime by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(endLocal.toLocalTime().toString().take(5)) }
    var goal by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.goal) }
    var facts by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.allowedInfo) }
    var endCondition by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.endCondition) }
    var voicemail by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.voicemail) }
    var attempts by rememberSaveable(route.flowId, route.entryId) { mutableIntStateOf(route.draft.maxAttempts) }
    var quietHours by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.overrideQuietHours) }
    var timeError by rememberSaveable(route.flowId, route.entryId) { mutableStateOf<String?>(null) }
    var taskTimeText by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.taskTimeText) }
    var taskStartAt by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.taskStartAt) }
    var taskEndAt by rememberSaveable(route.flowId, route.entryId) { mutableStateOf(route.draft.taskEndAt) }
    val start = resolveScheduleTime(startDate, startTime, zone, route.draft.startsAt)
    val end = resolveScheduleTime(endDate, endTime, zone, route.draft.endsAt)
    val draft = route.draft.copy(
        subscriptionId = selectedSimId,
        startsAt = start ?: route.draft.startsAt,
        endsAt = end ?: route.draft.endsAt,
        goal = goal,
        allowedInfo = facts,
        endCondition = endCondition,
        voicemail = voicemail,
        maxAttempts = attempts,
        overrideQuietHours = quietHours, taskTimeText = taskTimeText, taskStartAt = taskStartAt, taskEndAt = taskEndAt
    )
    return ScheduleWizardDraftSession(
        draft = draft,
        window = ScheduleWindowSelection(startDate, startTime, endDate, endTime),
        hasValidWindow = start != null && end != null,
        timeError = timeError,
        onDraftChange = {
            simId = it.subscriptionId
            goal = it.goal
            facts = it.allowedInfo
            endCondition = it.endCondition
            voicemail = it.voicemail
            attempts = it.maxAttempts
            quietHours = it.overrideQuietHours
            taskTimeText = it.taskTimeText
            taskStartAt = it.taskStartAt
            taskEndAt = it.taskEndAt
        },
        onWindowChange = {
            startDate = it.startDate
            startTime = it.startTime
            endDate = it.endDate
            endTime = it.endTime
            timeError = null
        },
        onInvalidWindow = { timeError = "Choose a valid, unambiguous date and time." }
    )
}
