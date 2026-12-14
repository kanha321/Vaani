package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall

/** Keeps an unconfirmed Telecom request recoverable without authorizing another dial. */
internal class ScheduledVerification(
    private val store: ScheduledCallStore,
    private val alarms: ScheduleAlarms,
    private val alerts: ScheduleAlerts
) {
    suspend fun recordRequest(claimed: ScheduledCall, prior: ScheduleStatus, error: String?, now: Long) {
        val status = when {
            error != null -> ScheduleStatus.WAITING_CALLBACK
            prior == ScheduleStatus.AUTO_PENDING || prior == ScheduleStatus.RETRY_SCHEDULED -> ScheduleStatus.AUTO_DIALED
            else -> ScheduleStatus.MANUALLY_DIALED
        }
        val deadline = if (error == null) now + VERIFICATION_TIMEOUT_MS else null
        val progress = claimed.progress.copy(retryAt = null, liveCallId = deadline?.let { "$REQUEST_PREFIX$it" })
        if (store.updateProgress(claimed, status, progress, now) && deadline != null && claimed.origin == CallTaskOrigin.SCHEDULED) {
            alarms.register(claimed, deadline)
        }
    }

    suspend fun reconcile(call: ScheduledCall, now: Long): Boolean {
        val timeout = deadline(call) ?: return false
        if (now < timeout) {
            if (call.origin == CallTaskOrigin.SCHEDULED) alarms.register(call, timeout)
        }
        else if (store.updateProgress(call, ScheduleStatus.WAITING_CALLBACK, call.progress.copy(liveCallId = null), now)) {
            alarms.cancel(call)
            alerts.show(call.copy(status = ScheduleStatus.WAITING_CALLBACK))
        }
        return true
    }

    companion object {
        private const val VERIFICATION_TIMEOUT_MS = 20_000L
        private const val REQUEST_PREFIX = "requested_"
        val requestedStatuses = setOf(ScheduleStatus.AUTO_DIALED, ScheduleStatus.MANUALLY_DIALED)

        fun deadline(call: ScheduledCall): Long? {
            if (call.status !in requestedStatuses) return null
            val id = call.progress.liveCallId ?: return null
            return id.takeIf { it.startsWith(REQUEST_PREFIX) }?.removePrefix(REQUEST_PREFIX)?.toLongOrNull()
        }
    }
}
