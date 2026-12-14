package com.kanhaji.vaani.model.scheduling

import kotlinx.serialization.Serializable

enum class ScheduleStatus { AUTO_PENDING, AUTO_DIALED, PENDING, DUE, CANCELLED, EXPIRED, MANUALLY_DIALED, TELECOM_VERIFIED, REVIEW_REQUIRED, RETRY_SCHEDULED, WAITING_CALLBACK, CALLBACK_IN_PROGRESS, HANDLED_BY_USER, COMPLETED_BY_VAANI, RECIPIENT_DECLINED }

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
    val overrideQuietHours: Boolean,
    val taskTimeText: String? = null,
    val taskStartAt: Long? = null,
    val taskEndAt: Long? = null
)

enum class CallTaskOrigin { SCHEDULED, IMMEDIATE }

data class ScheduledCall(
    val id: Long,
    val revision: Long,
    val draft: ScheduleDraft,
    val status: ScheduleStatus,
    val progress: ScheduleProgress = ScheduleProgress(),
    val origin: CallTaskOrigin = CallTaskOrigin.SCHEDULED,
    val createdAt: Long? = null
)

data class ScheduleEvent(val status: ScheduleStatus, val timestamp: Long)

data class ScheduledSim(val subscriptionId: Int, val label: String)
