package com.kanhaji.vaani.model.scheduling

import kotlinx.serialization.Serializable

enum class ScheduleStatus { AUTO_PENDING, AUTO_DIALED, PENDING, DUE, CANCELLED, EXPIRED, MANUALLY_DIALED, TELECOM_VERIFIED, REVIEW_REQUIRED }

@Serializable
data class ScheduleDraft(
    val number: String,
    val subscriptionId: Int,
    val startsAt: Long,
    val endsAt: Long,
    val zoneId: String,
    val goal: String,
    val allowedInfo: String,
    val endCondition: String,
    val voicemail: String,
    val maxAttempts: Int,
    val overrideQuietHours: Boolean
)

data class ScheduledCall(
    val id: Long,
    val revision: Long,
    val draft: ScheduleDraft,
    val status: ScheduleStatus
)

data class ScheduleEvent(val status: ScheduleStatus, val timestamp: Long)

data class ScheduledSim(val subscriptionId: Int, val label: String)
