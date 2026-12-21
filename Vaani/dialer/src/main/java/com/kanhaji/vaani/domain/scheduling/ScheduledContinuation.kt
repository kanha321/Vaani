package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class ScheduledDisconnect { UNANSWERED, BUSY, FAILED, CONNECTED, UNCERTAIN }

internal class ScheduledContinuation(
    private val store: ScheduledCallStore,
    private val alarms: ScheduleAlarms,
    private val now: () -> Long,
    private val mutex: Mutex
) {
    private val createdAt = now()

    suspend fun endOutgoing(callId: String, outcome: ScheduledDisconnect) = mutex.withLock {
        val call = store.forLiveCall(callId).singleOrNull { it.status == ScheduleStatus.TELECOM_VERIFIED }
            ?: return@withLock
        val time = now()
        val retry = if (outcome == ScheduledDisconnect.UNANSWERED && call.origin == CallTaskOrigin.SCHEDULED) {
            SchedulePolicy.nextAllowedTime(call.draft, time + RETRY_DELAY_MS)
                .takeIf { it < call.draft.endsAt && call.progress.attempts < call.draft.maxAttempts }
        } else null
        val status = if (retry == null) ScheduleStatus.WAITING_CALLBACK else ScheduleStatus.RETRY_SCHEDULED
        if (store.finishAttempt(call, status, retry, outcome.name, time) && retry != null) {
            alarms.register(call, retry)
        }
    }

    suspend fun recoverFailedAttempts() = mutex.withLock { restoreFailedAttempts(null) }

    private suspend fun restoreFailedAttempts(number: String?) {
        for (call in store.failedAttemptsRequiringReview(number)) {
            store.updateProgress(call, ScheduleStatus.WAITING_CALLBACK,
                call.progress.copy(retryAt = null, liveCallId = null, resumeStatus = null), now())
        }
    }

    suspend fun claim(number: String, callId: String, recover: suspend () -> Unit = {}): List<ScheduledCall> = mutex.withLock {
        recover()
        restoreFailedAttempts(number)
        store.callbackCandidates(number).mapNotNull { call ->
            if (call.progress.liveCallId == callId) return@mapNotNull call
            if (call.status !in waiting) return@mapNotNull null
            val progress = call.progress.copy(liveCallId = callId, resumeStatus = call.status)
            if (!store.updateProgress(call, ScheduleStatus.CALLBACK_IN_PROGRESS, progress, now())) return@mapNotNull null
            alarms.cancel(call)
            call.copy(status = ScheduleStatus.CALLBACK_IN_PROGRESS, progress = progress)
        }
    }

    suspend fun candidates(callId: String): List<ScheduledCall> = mutex.withLock {
        store.forLiveCall(callId).filter { it.status == ScheduleStatus.CALLBACK_IN_PROGRESS }
    }

    suspend fun ownsVerifiedAttempt(id: Long, revision: Long, callId: String): Boolean = mutex.withLock {
        store.get(id)?.let {
            it.revision == revision && it.status == ScheduleStatus.TELECOM_VERIFIED && it.progress.liveCallId == callId
        } == true
    }

    suspend fun closeByUser(id: Long, revision: Long, callId: String? = null) = mutex.withLock {
        val call = store.get(id) ?: return@withLock
        if (call.revision != revision) return@withLock
        val eligible = if (callId == null) call.status in waiting else
            call.status == ScheduleStatus.CALLBACK_IN_PROGRESS && call.progress.liveCallId == callId
        if (eligible) close(call, ScheduleStatus.HANDLED_BY_USER)
    }

    suspend fun resumeTask(callId: String, id: Long, revision: Long): Boolean = mutex.withLock {
        val call = store.get(id) ?: return@withLock false
        if (call.revision != revision || call.progress.liveCallId != callId ||
            call.status != ScheduleStatus.CALLBACK_IN_PROGRESS) return@withLock false
        val progress = call.progress.copy(resumeStatus = ScheduleStatus.WAITING_CALLBACK, retryAt = null)
        if (progress == call.progress) true
        else store.updateProgress(call, call.status, progress, now())
    }

    suspend fun report(callId: String, id: Long, revision: Long, completed: Boolean): Boolean = mutex.withLock {
        val call = store.get(id) ?: return@withLock false
        if (call.revision != revision || call.progress.liveCallId != callId) return@withLock false
        val status = if (completed) ScheduleStatus.COMPLETED_BY_VAANI else ScheduleStatus.RECIPIENT_DECLINED
        if (call.status == ScheduleStatus.TELECOM_VERIFIED) store.finishAttempt(call, status, null, status.name, now())
        else if (call.status == ScheduleStatus.CALLBACK_IN_PROGRESS) close(call, status)
        else false
    }

    suspend fun release(callId: String) = mutex.withLock {
        val time = now()
        store.forLiveCall(callId).filter { it.status == ScheduleStatus.CALLBACK_IN_PROGRESS }.forEach { call ->
            val retry = call.progress.retryAt?.let { SchedulePolicy.nextAllowedTime(call.draft, maxOf(time, it)) }
                ?.takeIf { it < call.draft.endsAt && call.progress.resumeStatus == ScheduleStatus.RETRY_SCHEDULED }
            val progress = call.progress.copy(liveCallId = null, resumeStatus = null, retryAt = retry)
            val status = if (retry == null) ScheduleStatus.WAITING_CALLBACK else ScheduleStatus.RETRY_SCHEDULED
            if (store.updateProgress(call, status, progress, time) && retry != null) alarms.register(call, retry)
        }
    }

    suspend fun recoverOrphans() {
        val stale = mutex.withLock { store.claimedCalls() }
        stale.mapNotNull { it.progress.liveCallId }.distinct().forEach { id ->
            if ((id.removePrefix("call_").toLongOrNull() ?: Long.MAX_VALUE) >= createdAt) return@forEach
            endOutgoing(id, ScheduledDisconnect.UNCERTAIN)
            release(id)
        }
    }

    private suspend fun close(call: ScheduledCall, status: ScheduleStatus): Boolean {
        val progress = call.progress.copy(liveCallId = null, retryAt = null, resumeStatus = null)
        return store.updateProgress(call, status, progress, now()).also { if (it) alarms.cancel(call) }
    }

    companion object {
        private const val RETRY_DELAY_MS = 15 * 60_000L
        val waiting = setOf(ScheduleStatus.RETRY_SCHEDULED, ScheduleStatus.WAITING_CALLBACK)
    }
}
