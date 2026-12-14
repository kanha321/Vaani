package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleEvent
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduleProgress
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.flow.Flow

internal interface ScheduledCallStore {
    val schedules: Flow<List<ScheduledCall>>
    fun events(id: Long): Flow<List<ScheduleEvent>>
    suspend fun get(id: Long): ScheduledCall?
    suspend fun openSchedules(): List<ScheduledCall>
    suspend fun save(id: Long?, expectedRevision: Long?, draft: ScheduleDraft, now: Long): ScheduledCall?
    suspend fun saveImmediate(draft: ScheduleDraft, now: Long): ScheduledCall? = null
    suspend fun unconfirmedImmediateTasks(number: String?): List<ScheduledCall> = emptyList()
    suspend fun transition(call: ScheduledCall, status: ScheduleStatus, now: Long): Boolean
    suspend fun updateProgress(call: ScheduledCall, status: ScheduleStatus, progress: ScheduleProgress, now: Long): Boolean =
        transition(call, status, now)
    suspend fun recordAttempt(call: ScheduledCall, callId: String, now: Long): Boolean =
        updateProgress(call, ScheduleStatus.TELECOM_VERIFIED, call.progress.copy(attempts = call.progress.attempts + 1, liveCallId = callId), now)
    suspend fun finishAttempt(call: ScheduledCall, status: ScheduleStatus, retryAt: Long?, outcome: String, now: Long): Boolean =
        updateProgress(call, status, call.progress.copy(retryAt = retryAt, liveCallId = null), now)
    suspend fun callbackCandidates(number: String): List<ScheduledCall> = emptyList()
    suspend fun forLiveCall(callId: String): List<ScheduledCall> = emptyList()
    suspend fun failedAttemptsRequiringReview(number: String?): List<ScheduledCall> = emptyList()
    suspend fun claimedCalls(): List<ScheduledCall> = emptyList()
}
