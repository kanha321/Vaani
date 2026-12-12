package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.SavedCallRecording

object CallRecordingDurationPolicy {
    const val SAMPLE_RATE_HZ = 16_000L
    const val MINIMUM_DURATION_SECONDS = 1L
    const val MINIMUM_SAMPLE_COUNT = SAMPLE_RATE_HZ * MINIMUM_DURATION_SECONDS

    fun shouldKeep(sampleCount: Long): Boolean = sampleCount >= MINIMUM_SAMPLE_COUNT

    fun durationSeconds(sampleCount: Long): Long =
        sampleCount.coerceAtLeast(0L) / SAMPLE_RATE_HZ

    fun isKnownShortCatalogEntry(recording: SavedCallRecording): Boolean =
        recording.durationSeconds < MINIMUM_DURATION_SECONDS &&
            recording.callId.isNotBlank() &&
            recording.number.isNotBlank()
}
