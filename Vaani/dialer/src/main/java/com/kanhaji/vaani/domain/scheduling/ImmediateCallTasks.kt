package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall

/** Called under the scheduler lock. Only an explicit request can place an immediate task. */
internal class ImmediateCallTasks(
    private val store: ScheduledCallStore,
    private val telecom: ScheduledTelecom,
    private val verification: ScheduledVerification,
    private val now: () -> Long,
    private val hasGeminiKey: () -> Boolean
) {
    suspend fun start(draft: ScheduleDraft): String? {
        val number = telecom.normalizeNumber(draft.number, draft.subscriptionId)
            ?.takeIf { it.matches(Regex("""\+[1-9][0-9]{6,14}""")) }
            ?: return "Enter a valid regular phone number."
        val task = store.saveImmediate(draft.copy(number = number, maxAttempts = 1), now())
            ?: return "Could not save the call task."
        return place(task)
    }

    suspend fun retry(call: ScheduledCall, revision: Long): String? {
        if (call.revision != revision || call.status != ScheduleStatus.WAITING_CALLBACK) {
            return "This task is no longer waiting for a callback."
        }
        if (!store.transition(call, ScheduleStatus.REVIEW_REQUIRED, now())) return "This task has changed."
        return place(call.copy(status = ScheduleStatus.REVIEW_REQUIRED))
    }

    suspend fun recover(number: String?) {
        for (call in store.unconfirmedImmediateTasks(number)) {
            if (verification.reconcile(call, now())) continue
            store.updateProgress(call, ScheduleStatus.WAITING_CALLBACK, call.progress.copy(liveCallId = null), now())
        }
    }

    private suspend fun place(call: ScheduledCall): String? {
        check(call.origin == CallTaskOrigin.IMMEDIATE)
        val error = when {
            !hasGeminiKey() -> "Add a Gemini API key in Settings."
            else -> telecom.checkReady(call) ?: telecom.place(call)
        }
        verification.recordRequest(call, ScheduleStatus.WAITING_CALLBACK, error, now())
        return error?.let { "$it The task is saved in Tasks and will wait for a callback." }
    }
}
