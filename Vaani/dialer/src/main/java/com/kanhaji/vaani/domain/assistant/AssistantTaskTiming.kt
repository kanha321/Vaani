package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.domain.scheduling.TaskTime
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import java.time.Instant
import java.time.ZoneId

internal data class AssistantTaskTiming(val wording: String?, val startAt: Long, val endAt: Long? = null) {
    fun describe(zoneId: String): String {
        val zone = ZoneId.of(zoneId)
        val end = endAt?.let { " to ${Instant.ofEpochMilli(it).atZone(zone)}" }.orEmpty()
        return " Time to discuss: ${Instant.ofEpochMilli(startAt).atZone(zone)}$end."
    }
}

internal fun ScheduleDraft.assistantTiming(): AssistantTaskTiming? =
    taskStartAt?.let { AssistantTaskTiming(taskTimeText, it, taskEndAt) }

internal fun resolveAssistantTaskTiming(
    goal: String,
    wording: String,
    startLocal: String,
    endLocal: String,
    prior: AssistantTaskTiming?,
    zone: ZoneId,
    anchor: Long,
    requireRelativeConfirmation: Boolean = true
): Result<AssistantTaskTiming?> {
    val start = if (startLocal.isBlank() && (wording.isBlank() || wording == prior?.wording))
        prior?.startAt else TaskTime.resolveAnchored(startLocal, zone, wording, anchor)
    val end = if (endLocal.isNotBlank()) TaskTime.resolve(endLocal, zone) else prior?.endAt.takeIf { startLocal.isBlank() }
    if ((startLocal.isNotBlank() || wording.isNotBlank() || requireRelativeConfirmation && TaskTime.needsConfirmation(goal)) && start == null ||
        endLocal.isNotBlank() && end == null || end != null && (start == null || end <= start)) {
        return Result.failure(IllegalArgumentException("Confirm the exact, unambiguous date and time to discuss with the user."))
    }
    val savedWording = AssistantPrivacy.redact(wording).ifBlank { prior?.wording.orEmpty() }.ifBlank { null }
    return Result.success(start?.let { AssistantTaskTiming(savedWording, it, end) })
}
