package com.kanhaji.vaani.ui.scheduling

import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall

internal enum class TaskSection(val title: String) {
    SCHEDULED("Scheduled"),
    CALLBACK("Waiting for callback"),
    ACTIVITY("Activity")
}

internal fun ScheduledCall.taskSection(): TaskSection = when {
    status == ScheduleStatus.WAITING_CALLBACK || status == ScheduleStatus.CALLBACK_IN_PROGRESS -> TaskSection.CALLBACK
    origin == CallTaskOrigin.SCHEDULED && (status.canManage || status == ScheduleStatus.RETRY_SCHEDULED ||
        progress.liveCallId != null) -> TaskSection.SCHEDULED
    else -> TaskSection.ACTIVITY
}

internal fun groupTasks(calls: List<ScheduledCall>): Map<TaskSection, List<ScheduledCall>> =
    calls.groupBy { it.taskSection() }.mapValues { (section, tasks) ->
        if (section == TaskSection.SCHEDULED) tasks.sortedBy { it.progress.retryAt ?: it.draft.startsAt }
        else tasks.sortedByDescending { it.createdAt ?: it.draft.startsAt }
    }

internal fun taskListPosition(groups: Map<TaskSection, List<ScheduledCall>>, id: Long): Int? {
    var position = 1 // The screen controls occupy the first list item.
    for (section in TaskSection.entries) {
        val tasks = groups[section].orEmpty()
        if (tasks.isEmpty()) continue
        position++ // Section heading.
        val offset = tasks.indexOfFirst { it.id == id }
        if (offset >= 0) return position + offset
        position += tasks.size
    }
    return null
}
