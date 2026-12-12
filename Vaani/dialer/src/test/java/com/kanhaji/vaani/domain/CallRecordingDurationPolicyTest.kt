package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SavedCallRecording
import org.junit.Test

class CallRecordingDurationPolicyTest {

    @Test
    fun shouldKeep_belowOneSecond_rejects() {
        assertThat(CallRecordingDurationPolicy.shouldKeep(3_072L)).isFalse()
    }

    @Test
    fun shouldKeep_atOneSecond_accepts() {
        assertThat(CallRecordingDurationPolicy.shouldKeep(CallRecordingDurationPolicy.MINIMUM_SAMPLE_COUNT)).isTrue()
    }

    @Test
    fun durationSeconds_forFractionalSeconds_floorsSamples() {
        val samples = CallRecordingDurationPolicy.SAMPLE_RATE_HZ * 2 + 8_000L

        assertThat(CallRecordingDurationPolicy.durationSeconds(samples)).isEqualTo(2L)
    }

    @Test
    fun isKnownShortCatalogEntry_withCallMetadata_matches() {
        val recording = recording(durationSeconds = 0L, callId = "call_123", number = "123")

        assertThat(CallRecordingDurationPolicy.isKnownShortCatalogEntry(recording)).isTrue()
    }

    @Test
    fun isKnownShortCatalogEntry_withoutCallMetadata_preservesRecoveredFile() {
        val recording = recording(durationSeconds = 0L, callId = "", number = "")

        assertThat(CallRecordingDurationPolicy.isKnownShortCatalogEntry(recording)).isFalse()
    }

    private fun recording(durationSeconds: Long, callId: String, number: String) = SavedCallRecording(
        id = "recording",
        callId = callId,
        number = number,
        contactName = null,
        startedAtMs = 0L,
        endedAtMs = 0L,
        durationSeconds = durationSeconds,
        filePath = "/tmp/recording.m4a",
        sizeBytes = 4_891L
    )
}
