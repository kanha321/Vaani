package com.kanhaji.vaani.ui.scheduling

import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskSectionsTest {
    @Test fun groupTasks_withImmediateAndScheduledTasks_keepsWaitingAndActivitySeparate() {
        val draft = ScheduleDraft("+919876543210", 1, 100, 200, "UTC", "Ask", "", "Answer", "", 1, false)
        val scheduled = ScheduledCall(1, 1, draft, ScheduleStatus.AUTO_PENDING)
        val waiting = scheduled.copy(id = 2, status = ScheduleStatus.WAITING_CALLBACK, origin = CallTaskOrigin.IMMEDIATE)
        val completed = waiting.copy(id = 3, status = ScheduleStatus.COMPLETED_BY_VAANI)

        val sections = groupTasks(listOf(completed, scheduled, waiting))

        assertEquals(listOf(scheduled), sections[TaskSection.SCHEDULED])
        assertEquals(listOf(waiting), sections[TaskSection.CALLBACK])
        assertEquals(listOf(completed), sections[TaskSection.ACTIVITY])
        assertEquals(4, taskListPosition(sections, waiting.id))
    }
}
