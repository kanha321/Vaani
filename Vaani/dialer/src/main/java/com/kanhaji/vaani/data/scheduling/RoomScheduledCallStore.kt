package com.kanhaji.vaani.data.scheduling

import androidx.room.withTransaction
import com.kanhaji.vaani.domain.scheduling.ScheduledCallStore
import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleEvent
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduleProgress
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.flow.map

internal class RoomScheduledCallStore(private val database: ScheduleDatabase) : ScheduledCallStore {
    private val dao = database.schedules()

    override val schedules = dao.observe().map { rows -> rows.map { it.toModel() } }

    override fun events(id: Long) = dao.events(id).map { rows ->
        rows.map { ScheduleEvent(ScheduleStatus.valueOf(it.status), it.timestamp) }
    }

    override suspend fun get(id: Long) = dao.get(id)?.toModel()

    override suspend fun openSchedules() = dao.openSchedules().map { it.toModel() }

    override suspend fun save(id: Long?, expectedRevision: Long?, draft: ScheduleDraft, now: Long) =
        database.withTransaction {
            val row = if (id == null) {
                val fresh = ScheduleRow(revision = 1, draft = draft, status = ScheduleStatus.AUTO_PENDING.name)
                fresh.copy(id = dao.insert(fresh))
            } else {
                val existing = dao.get(id)?.toModel() ?: return@withTransaction null
                if (existing.revision != expectedRevision ||
                    existing.origin != CallTaskOrigin.SCHEDULED || existing.status !in setOf(ScheduleStatus.AUTO_PENDING, ScheduleStatus.PENDING, ScheduleStatus.DUE)
                ) return@withTransaction null
                ScheduleRow(id, existing.revision + 1, draft, ScheduleStatus.AUTO_PENDING.name).also {
                    dao.update(it)
                }
            }
            dao.insertEvent(ScheduleEventRow(scheduleId = row.id, status = row.status, timestamp = now))
            row.toModel()
        }

    override suspend fun saveImmediate(draft: ScheduleDraft, now: Long) = database.withTransaction {
        val row = ScheduleRow(revision = 1, draft = draft, status = ScheduleStatus.REVIEW_REQUIRED.name,
            origin = CallTaskOrigin.IMMEDIATE.name, createdAt = now)
        val id = dao.insert(row)
        dao.insertEvent(ScheduleEventRow(scheduleId = id, status = row.status, timestamp = now))
        row.copy(id = id).toModel()
    }

    override suspend fun unconfirmedImmediateTasks(number: String?) =
        dao.unconfirmedImmediateTasks(number).map { it.toModel() }

    override suspend fun transition(call: ScheduledCall, status: ScheduleStatus, now: Long) =
        updateProgress(call, status, call.progress, now)

    override suspend fun updateProgress(call: ScheduledCall, status: ScheduleStatus, progress: ScheduleProgress, now: Long) =
        database.withTransaction {
            val current = dao.get(call.id) ?: return@withTransaction false
            if (current.toModel() != call) return@withTransaction false
            dao.update(current.copy(status = status.name, attempts = progress.attempts, retryAt = progress.retryAt,
                liveCallId = progress.liveCallId, resumeStatus = progress.resumeStatus?.name))
            dao.insertEvent(ScheduleEventRow(scheduleId = call.id, status = status.name, timestamp = now))
            true
        }

    override suspend fun recordAttempt(call: ScheduledCall, callId: String, now: Long) = database.withTransaction {
        val recorded = updateProgress(call, ScheduleStatus.TELECOM_VERIFIED,
            call.progress.copy(attempts = call.progress.attempts + 1, liveCallId = callId, retryAt = null), now)
        if (recorded) database.attempts().insert(ScheduledAttemptRow(callId, call.id, call.revision, now))
        recorded
    }

    override suspend fun finishAttempt(call: ScheduledCall, status: ScheduleStatus, retryAt: Long?, outcome: String, now: Long) =
        database.withTransaction {
            val callId = call.progress.liveCallId ?: return@withTransaction false
            val updated = updateProgress(call, status, call.progress.copy(liveCallId = null, retryAt = retryAt), now)
            if (updated) database.attempts().finish(callId, outcome, now)
            updated
        }

    override suspend fun callbackCandidates(number: String) = dao.callbackCandidates(number).map { it.toModel() }
    override suspend fun forLiveCall(callId: String) = dao.forLiveCall(callId).map { it.toModel() }
    override suspend fun failedAttemptsRequiringReview(number: String?) =
        dao.failedAttemptsRequiringReview(number).map { it.toModel() }

    override suspend fun claimedCalls() = dao.claimedCalls().map { it.toModel() }

    private fun ScheduleRow.toModel() = ScheduledCall(id, revision, draft, ScheduleStatus.valueOf(status),
        ScheduleProgress(attempts, retryAt, liveCallId, resumeStatus?.let(ScheduleStatus::valueOf)), CallTaskOrigin.valueOf(origin), createdAt)
}
