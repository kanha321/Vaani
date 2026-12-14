package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

internal object SchedulePolicy {
    private val e164 = Regex("""\+[1-9][0-9]{6,14}""")
    private val morning = LocalTime.of(9, 0)
    private val night = LocalTime.of(21, 0)

    fun validate(draft: ScheduleDraft, now: Long): String? = when {
        !e164.matches(draft.number) -> "Enter a valid phone number."
        draft.subscriptionId < 0 -> "Choose a calling SIM."
        draft.startsAt <= now -> "Choose a start time in the future."
        draft.endsAt <= draft.startsAt -> "End time must be after start time."
        !draft.overrideQuietHours && !isCallingTime(draft, draft.startsAt) ->
            "Choose a start time between 9 a.m. and 9 p.m. or allow quiet hours."
        draft.taskEndAt != null && (draft.taskStartAt == null || draft.taskEndAt <= draft.taskStartAt) ->
            "The proposed time window must end after it starts."
        draft.taskStartAt == null && (!draft.taskTimeText.isNullOrBlank() || TaskTime.needsConfirmation(draft.goal)) -> "Confirm the date and time to discuss."
        draft.goal.isBlank() || draft.endCondition.isBlank() -> "Enter a goal and an end condition."
        draft.maxAttempts !in 1..3 -> "Choose between one and three attempts."
        else -> null
    }

    fun isCallingTime(draft: ScheduleDraft, now: Long): Boolean {
        if (draft.overrideQuietHours) return true
        val time = Instant.ofEpochMilli(now).atZone(ZoneId.of(draft.zoneId)).toLocalTime()
        return time >= morning && time < night
    }

    fun nextAllowedTime(draft: ScheduleDraft, now: Long): Long {
        if (isCallingTime(draft, now)) return now
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.of(draft.zoneId))
        val date = if (local.toLocalTime() >= night) local.toLocalDate().plusDays(1) else local.toLocalDate()
        return date.atTime(morning).atZone(local.zone).toInstant().toEpochMilli()
    }
}
