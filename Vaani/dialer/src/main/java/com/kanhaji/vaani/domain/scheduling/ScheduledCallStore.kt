package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleEvent
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.flow.Flow

internal interface ScheduledCallStore {
    val schedules: Flow<List<ScheduledCall>>
    fun events(id: Long): Flow<List<ScheduleEvent>>
    suspend fun get(id: Long): ScheduledCall?
    suspend fun openSchedules(): List<ScheduledCall>
    suspend fun save(id: Long?, expectedRevision: Long?, draft: ScheduleDraft, now: Long): ScheduledCall?
    suspend fun transition(call: ScheduledCall, status: ScheduleStatus, now: Long): Boolean
}
