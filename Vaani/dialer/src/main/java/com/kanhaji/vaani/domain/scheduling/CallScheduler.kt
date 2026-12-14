package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class CallScheduler(
    private val store: ScheduledCallStore,
    private val alarms: ScheduleAlarms,
    private val alerts: ScheduleAlerts,
    private val telecom: ScheduledTelecom,
    private val now: () -> Long,
    private val hasGeminiKey: () -> Boolean = { true }
) {
    private val mutex = Mutex()

    private val verification = ScheduledVerification(store, alarms, alerts)
    private val immediate = ImmediateCallTasks(store, telecom, verification, now, hasGeminiKey)
    val continuation = ScheduledContinuation(store, alarms, now, mutex)
    val schedules = store.schedules
    fun events(id: Long) = store.events(id)
    fun availableSims() = telecom.availableSims()
    fun hasAlarmAccess() = alarms.hasAccess()
    suspend fun save(id: Long?, revision: Long?, draft: ScheduleDraft): String? = mutex.withLock {
        if (!hasGeminiKey()) return "Add a Gemini API key in Settings before scheduling a call."
        if (!alarms.hasAccess()) return "Allow exact alarms in Tasks before saving a scheduled call."
        if (telecom.availableSims().none { it.subscriptionId == draft.subscriptionId }) {
            return "Choose an available calling SIM."
        }
        val number = telecom.normalizeNumber(draft.number, draft.subscriptionId)
            ?: return "Enter a valid regular phone number."
        val validated = draft.copy(number = number)
        val time = now()
        SchedulePolicy.validate(validated, time)?.let { return it }
        val previous = id?.let { store.get(it) }
        val saved = store.save(id, revision, validated, time) ?: return "This schedule has changed. Reopen it."
        previous?.let { alarms.cancel(it) }
        alerts.clear(saved.id)
        reconcileCall(saved, time)
        null
    }
    suspend fun cancel(id: Long, revision: Long) = mutex.withLock {
        val call = store.get(id) ?: return@withLock
        if (call.revision != revision || call.status !in openStatuses + ScheduledContinuation.waiting) return@withLock
        if (store.transition(call, ScheduleStatus.CANCELLED, now())) {
            alarms.cancel(call)
            alerts.clear(id)
        }
    }

    suspend fun reconcile() {
        continuation.recoverFailedAttempts()
        if (telecom.hasActiveCalls() == false) continuation.recoverOrphans()
        mutex.withLock {
            immediate.recover(null)
            store.openSchedules().forEach { reconcileCall(it, now()) }
        }
    }
    suspend fun onAlarm(id: Long, revision: Long) = mutex.withLock {
        val call = store.get(id) ?: return@withLock
        if (call.origin == CallTaskOrigin.SCHEDULED && call.revision == revision && (call.status in openStatuses || ScheduledVerification.deadline(call) != null)) reconcileCall(call, now())
    }
    suspend fun dialManually(id: Long, revision: Long): String? = mutex.withLock {
        val call = store.get(id) ?: return "This schedule is unavailable."
        if (call.origin == CallTaskOrigin.IMMEDIATE) immediate.retry(call, revision) else dial(call, revision)
    }

    suspend fun placeImmediate(draft: ScheduleDraft): String? = mutex.withLock { immediate.start(draft) }

    suspend fun claimCallback(number: String, callId: String): List<ScheduledCall> =
        continuation.claim(number, callId) { immediate.recover(number) }

    suspend fun refreshImmediateTasks() = mutex.withLock { immediate.recover(null) }


    private suspend fun dial(call: ScheduledCall, revision: Long): String? {
        val id = call.id
        val time = now()
        if (call.revision != revision || call.status !in openStatuses) return "This schedule is no longer active."
        if (call.status == ScheduleStatus.RETRY_SCHEDULED && time < (call.progress.retryAt ?: Long.MAX_VALUE)) return "The retry is not due yet."
        if (time !in call.draft.startsAt until call.draft.endsAt || !SchedulePolicy.isCallingTime(call.draft, time)) {
            return "This call is outside its allowed window."
        }
        if (!hasGeminiKey()) return "Add a Gemini API key in Settings."
        telecom.checkReady(call)?.let { return it }
        // Persist review first. A process death around Telecom must never cause another dial.
        if (!store.transition(call, ScheduleStatus.REVIEW_REQUIRED, time)) return "This schedule has changed."
        alarms.cancel(call)
        alerts.clear(id)
        val claimed = call.copy(status = ScheduleStatus.REVIEW_REQUIRED)
        val readyAt = now()
        if (readyAt !in call.draft.startsAt until call.draft.endsAt || !SchedulePolicy.isCallingTime(call.draft, readyAt)) {
            if (store.transition(claimed, call.status, readyAt)) {
                alarms.register(call, minOf(SchedulePolicy.nextAllowedTime(call.draft, readyAt), call.draft.endsAt))
            }
            return "This call is outside its allowed window."
        }
        val error = telecom.place(call)
        verification.recordRequest(claimed, call.status, error, now())
        return error
    }

    suspend fun markTelecomVerified(id: Long, revision: Long, callId: String = "attempt_${id}_$revision"): ScheduledCall? = mutex.withLock {
        val call = store.get(id) ?: return@withLock null
        if (call.revision != revision || call.status !in ScheduledVerification.requestedStatuses) return@withLock null
        if (!store.recordAttempt(call, callId, now())) return@withLock null
        if (call.origin == CallTaskOrigin.SCHEDULED) alarms.cancel(call)
        call
    }

    private suspend fun reconcileCall(call: ScheduledCall, time: Long) {
        if (verification.reconcile(call, time)) return
        val draft = call.draft
        val target = SchedulePolicy.nextAllowedTime(draft, maxOf(time, draft.startsAt, call.progress.retryAt ?: 0L))
        when {
            time >= draft.endsAt -> {
                val status = when (call.status) {
                    ScheduleStatus.AUTO_PENDING, ScheduleStatus.RETRY_SCHEDULED -> ScheduleStatus.WAITING_CALLBACK
                    else -> ScheduleStatus.EXPIRED
                }
                if (store.transition(call, status, time)) {
                    alarms.cancel(call)
                    alerts.show(call.copy(status = status))
                }
            }
            target > time -> alarms.register(call, minOf(target, draft.endsAt))
            call.status == ScheduleStatus.AUTO_PENDING || call.status == ScheduleStatus.RETRY_SCHEDULED -> {
                if (dial(call, call.revision) != null) {
                    val latest = store.get(call.id)
                    if (latest == call) alarms.register(call, minOf(time + 60_000, draft.endsAt))
                    else if (latest != null && latest.status in setOf(ScheduleStatus.REVIEW_REQUIRED, ScheduleStatus.WAITING_CALLBACK)) alerts.show(latest)
                }
            }
            call.status == ScheduleStatus.DUE -> alarms.register(call, draft.endsAt)
            store.transition(call, ScheduleStatus.DUE, time) -> {
                alerts.show(call.copy(status = ScheduleStatus.DUE))
                // Reuse the revision's alarm identity to expire the reminder at the window boundary.
                alarms.register(call, draft.endsAt)
            }
        }
    }

    private companion object {
        val openStatuses = setOf(ScheduleStatus.AUTO_PENDING, ScheduleStatus.PENDING, ScheduleStatus.DUE, ScheduleStatus.RETRY_SCHEDULED)
    }
}
