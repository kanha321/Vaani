package com.kanhaji.vaani.model.scheduling

data class ScheduleProgress(
    val attempts: Int = 0,
    val retryAt: Long? = null,
    val liveCallId: String? = null,
    val resumeStatus: ScheduleStatus? = null
)
