package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import org.junit.Test

class ScheduleDraftDefaultsTest {
    @Test
    fun create_duringCallingHours_usesEditableNearFutureWindowAndSafeTaskDefaults() {
        val now = Instant.parse("2026-12-12T06:38:00Z").toEpochMilli()
        val zone = ZoneId.of("Asia/Kolkata")

        val draft = ScheduleDraftDefaults.create(now, zone, 4)

        assertThat(draft.startsAt).isEqualTo(now + 15 * 60_000L)
        assertThat(draft.endsAt - draft.startsAt).isEqualTo(10 * 60_000L)
        assertThat(draft.subscriptionId).isEqualTo(4)
        assertThat(draft.goal).isNotEmpty()
        assertThat(draft.endCondition).isNotEmpty()
        assertThat(draft.maxAttempts).isEqualTo(1)
        assertThat(draft.overrideQuietHours).isFalse()
    }

    @Test
    fun create_duringQuietHours_movesStartToNextAllowedMorning() {
        val now = Instant.parse("2026-12-12T16:00:00Z").toEpochMilli()
        val zone = ZoneId.of("Asia/Kolkata")

        val draft = ScheduleDraftDefaults.create(now, zone, 1)

        assertThat(Instant.ofEpochMilli(draft.startsAt).atZone(zone).toLocalTime().toString()).isEqualTo("09:00")
        assertThat(draft.startsAt).isGreaterThan(now)
        assertThat(draft.overrideQuietHours).isFalse()
    }
}
