package com.kanhaji.vaani.data.scheduling

import androidx.room.withTransaction
import com.kanhaji.vaani.domain.scheduling.ScheduledCallStore
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleEvent
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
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
                    existing.status !in setOf(ScheduleStatus.AUTO_PENDING, ScheduleStatus.PENDING, ScheduleStatus.DUE)
                ) return@withTransaction null
                ScheduleRow(id, existing.revision + 1, draft, ScheduleStatus.AUTO_PENDING.name).also {
                    dao.update(it)
                }
            }
            dao.insertEvent(ScheduleEventRow(scheduleId = row.id, status = row.status, timestamp = now))
            row.toModel()
        }

    override suspend fun transition(call: ScheduledCall, status: ScheduleStatus, now: Long): Boolean =
        database.withTransaction {
            val current = dao.get(call.id) ?: return@withTransaction false
            if (current.revision != call.revision || current.status != call.status.name) return@withTransaction false
            dao.update(current.copy(status = status.name))
            dao.insertEvent(ScheduleEventRow(scheduleId = call.id, status = status.name, timestamp = now))
            true
        }

    private fun ScheduleRow.toModel() = ScheduledCall(id, revision, draft, ScheduleStatus.valueOf(status))
}
