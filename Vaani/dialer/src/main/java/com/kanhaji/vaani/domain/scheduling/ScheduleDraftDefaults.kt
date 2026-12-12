package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import java.time.ZoneId

internal object ScheduleDraftDefaults {
    private const val START_DELAY_MILLIS = 15 * 60_000L
    private const val WINDOW_MILLIS = 10 * 60_000L

    fun create(nowMillis: Long, zone: ZoneId, subscriptionId: Int): ScheduleDraft {
        val requestedStart = nowMillis + START_DELAY_MILLIS
        val defaults = ScheduleDraft(
            number = "",
            subscriptionId = subscriptionId,
            startsAt = requestedStart,
            endsAt = requestedStart + WINDOW_MILLIS,
            zoneId = zone.id,
            goal = "Check whether they're available.",
            allowedInfo = "",
            endCondition = "End after getting an answer.",
            voicemail = "",
            maxAttempts = 1,
            overrideQuietHours = false
        )
        val start = SchedulePolicy.nextAllowedTime(defaults, requestedStart)
        return defaults.copy(startsAt = start, endsAt = start + WINDOW_MILLIS)
    }
}
