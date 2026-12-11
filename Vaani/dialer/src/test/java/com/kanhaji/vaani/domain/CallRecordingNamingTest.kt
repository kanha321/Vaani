package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SavedCallRecording
import org.junit.Test

class CallRecordingNamingTest {

    @Test
    fun formatRecordingDirDisplay_parsesSafTreeAndDefaultPathsCleanly() {
        assertThat(CallRecordingNaming.formatRecordingDirDisplay(null)).isEqualTo("App private storage (default)")
        assertThat(CallRecordingNaming.formatRecordingDirDisplay("  ")).isEqualTo("App private storage (default)")
        assertThat(
            CallRecordingNaming.formatRecordingDirDisplay(
                "content://com.android.externalstorage.documents/tree/primary%3ARecordings%2FVaani"
            )
        ).isEqualTo("Internal storage / Recordings / Vaani")
        assertThat(
            CallRecordingNaming.formatRecordingDirDisplay(
                "content://com.android.externalstorage.documents/tree/primary%3A"
            )
        ).isEqualTo("Internal storage")
        assertThat(
            CallRecordingNaming.formatRecordingDirDisplay(
                "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ACalls"
            )
        ).isEqualTo("Storage (1A2B-3C4D) / Calls")
    }

    @Test
    fun buildBaseFileName_sanitizesCallerAndMarksGeminiSessions() {
        val normal = SavedCallRecording("r1", "c1", "+91 9876543210", "Rajat / Work", 1_700_000_000_000L, 1_700_000_010_000L, 10L, "/tmp/x.m4a", 100L, includesGemini = false)
        val ai = normal.copy(contactName = null, includesGemini = true)

        assertThat(CallRecordingNaming.buildBaseFileName(normal)).endsWith("_Rajat_Work")
        assertThat(CallRecordingNaming.buildBaseFileName(normal)).doesNotContain("/")
        assertThat(CallRecordingNaming.buildBaseFileName(ai)).endsWith("_+91_9876543210_AI")
    }
}
