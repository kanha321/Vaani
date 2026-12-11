package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface ScheduleAlarms {
    fun hasAccess(): Boolean
    fun register(call: ScheduledCall, at: Long): Boolean
    fun cancel(call: ScheduledCall)
}

internal interface ScheduleAlerts {
    fun show(call: ScheduledCall)
    fun clear(id: Long)
}

internal interface ScheduledTelecom {
    fun availableSims(): List<ScheduledSim>
    fun normalizeNumber(number: String, subscriptionId: Int): String?
    fun checkReady(call: ScheduledCall): String?
    fun place(call: ScheduledCall): String?
}

internal class CallScheduler(
    private val store: ScheduledCallStore,
    private val alarms: ScheduleAlarms,
    private val alerts: ScheduleAlerts,
    private val telecom: ScheduledTelecom,
    private val now: () -> Long,
    private val hasGeminiKey: () -> Boolean = { true }
) {
    private val mutex = Mutex()

    val schedules = store.schedules
    fun events(id: Long) = store.events(id)
    fun availableSims() = telecom.availableSims()
    fun hasAlarmAccess() = alarms.hasAccess()

    suspend fun save(id: Long?, revision: Long?, draft: ScheduleDraft): String? = mutex.withLock {
        if (!hasGeminiKey()) return "Add a Gemini API key in Settings before scheduling a call."
        if (!alarms.hasAccess()) return "Allow exact alarms in Scheduled calls before saving."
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
        if (call.revision != revision || call.status !in openStatuses) return@withLock
        if (store.transition(call, ScheduleStatus.CANCELLED, now())) {
            alarms.cancel(call)
            alerts.clear(id)
        }
    }

    suspend fun reconcile() = mutex.withLock {
        val time = now()
        store.openSchedules().forEach { reconcileCall(it, time) }
    }

    suspend fun onAlarm(id: Long, revision: Long) = mutex.withLock {
        val call = store.get(id) ?: return@withLock
        if (call.revision == revision && call.status in openStatuses) reconcileCall(call, now())
    }

    suspend fun dialManually(id: Long, revision: Long): String? = mutex.withLock {
        val call = store.get(id) ?: return "This schedule is unavailable."
        dial(call, revision)
    }

    private suspend fun dial(call: ScheduledCall, revision: Long): String? {
        val id = call.id
        val time = now()
        if (call.revision != revision || call.status !in openStatuses) return "This schedule is no longer active."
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
        if (error == null) {
            store.transition(claimed, if (call.status == ScheduleStatus.AUTO_PENDING) ScheduleStatus.AUTO_DIALED else ScheduleStatus.MANUALLY_DIALED, now())
        }
        return error
    }

    suspend fun markTelecomVerified(id: Long, revision: Long): ScheduleDraft? = mutex.withLock {
        val call = store.get(id) ?: return@withLock null
        if (call.revision != revision || call.status !in setOf(ScheduleStatus.AUTO_DIALED, ScheduleStatus.MANUALLY_DIALED)) return@withLock null
        if (store.transition(call, ScheduleStatus.TELECOM_VERIFIED, now())) call.draft else null
    }

    private suspend fun reconcileCall(call: ScheduledCall, time: Long) {
        val draft = call.draft
        val target = SchedulePolicy.nextAllowedTime(draft, maxOf(time, draft.startsAt))
        when {
            time >= draft.endsAt -> {
                if (store.transition(call, ScheduleStatus.EXPIRED, time)) {
                    alarms.cancel(call)
                    alerts.show(call.copy(status = ScheduleStatus.EXPIRED))
                }
            }
            target > time -> alarms.register(call, minOf(target, draft.endsAt))
            call.status == ScheduleStatus.AUTO_PENDING -> {
                if (dial(call, call.revision) != null) {
                    val latest = store.get(call.id)
                    if (latest == call) alarms.register(call, minOf(time + 60_000, draft.endsAt))
                    else if (latest?.status == ScheduleStatus.REVIEW_REQUIRED) alerts.show(latest)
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
        val openStatuses = setOf(ScheduleStatus.AUTO_PENDING, ScheduleStatus.PENDING, ScheduleStatus.DUE)
    }
}
