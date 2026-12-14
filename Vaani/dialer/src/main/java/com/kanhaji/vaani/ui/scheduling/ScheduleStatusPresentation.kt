package com.kanhaji.vaani.ui.scheduling

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kanhaji.vaani.model.scheduling.ScheduleStatus

internal fun ScheduleStatus.label(): String = when (this) {
    ScheduleStatus.AUTO_PENDING -> "Auto-call scheduled"
    ScheduleStatus.AUTO_DIALED -> "Auto-dial requested"
    ScheduleStatus.PENDING -> "Reminder"
    ScheduleStatus.DUE -> "Ready to call"
    ScheduleStatus.CANCELLED -> "Cancelled"
    ScheduleStatus.EXPIRED -> "Expired"
    ScheduleStatus.MANUALLY_DIALED -> "Call requested"
    ScheduleStatus.TELECOM_VERIFIED -> "Call verified"
    ScheduleStatus.REVIEW_REQUIRED -> "Review needed"
    ScheduleStatus.RETRY_SCHEDULED -> "Retry scheduled"
    ScheduleStatus.WAITING_CALLBACK -> "Waiting for callback"
    ScheduleStatus.CALLBACK_IN_PROGRESS -> "Callback in progress"
    ScheduleStatus.HANDLED_BY_USER -> "Handled by you"
    ScheduleStatus.COMPLETED_BY_VAANI -> "Completed by Vaani"
    ScheduleStatus.RECIPIENT_DECLINED -> "Recipient declined"
}

@Composable
internal fun ScheduleStatus.tint(): Color = when (this) {
    ScheduleStatus.REVIEW_REQUIRED -> MaterialTheme.colorScheme.error
    ScheduleStatus.PENDING, ScheduleStatus.DUE -> MaterialTheme.colorScheme.tertiary
    ScheduleStatus.CANCELLED, ScheduleStatus.EXPIRED -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.primary
}

internal val ScheduleStatus.canManage: Boolean
    get() = this == ScheduleStatus.AUTO_PENDING || this == ScheduleStatus.PENDING || this == ScheduleStatus.DUE
