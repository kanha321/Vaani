package com.kanhaji.vaani.ui.scheduling

import com.google.common.truth.Truth.assertThat
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Test

class ScheduleTimeSelectionTest {
    @Test
    fun resolveScheduleTime_uniqueLocalTime_returnsEpochMillis() {
        val zone = ZoneId.of("Asia/Kolkata")
        val local = LocalDateTime.parse("2027-01-02T10:15")

        val result = resolveScheduleTime("2027-01-02", "10:15", zone, null)

        assertThat(result).isEqualTo(local.atZone(zone).toInstant().toEpochMilli())
    }

    @Test
    fun resolveScheduleTime_daylightSavingGap_returnsNull() {
        val zone = ZoneId.of("Europe/Paris")

        val result = resolveScheduleTime("2025-03-30", "02:30", zone, null)

        assertThat(result).isNull()
    }

    @Test
    fun resolveScheduleTime_unchangedAmbiguousOriginal_preservesOriginalInstant() {
        val zone = ZoneId.of("Europe/Paris")
        val original = LocalDateTime.parse("2025-10-26T02:30").atZone(zone).toInstant().toEpochMilli()

        val result = resolveScheduleTime("2025-10-26", "02:30", zone, original)

        assertThat(result).isEqualTo(original)
    }

    @Test
    fun resolveScheduleTime_newAmbiguousLocalTime_returnsNull() {
        val zone = ZoneId.of("Europe/Paris")

        val result = resolveScheduleTime("2025-10-26", "02:30", zone, null)

        assertThat(result).isNull()
    }
}
