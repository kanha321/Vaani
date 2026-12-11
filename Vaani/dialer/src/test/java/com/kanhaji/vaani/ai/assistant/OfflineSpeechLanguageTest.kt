package com.kanhaji.vaani.ai.assistant

import org.junit.Assert.*
import org.junit.Test

class OfflineSpeechLanguageTest {
    @Test fun awaitingDownload_onlyIndiaPending_ignoresOtherPack() {
        assertFalse(OfflineSpeechLanguage.awaitingDownload(emptyList(), listOf("en-IN")))
    }

    @Test fun awaitingDownload_usPending_reportsExistingRequest() {
        assertTrue(OfflineSpeechLanguage.awaitingDownload(listOf("en-IN"), listOf("en-us")))
    }

    @Test fun awaitingDownload_usInstalled_prefersLocalModel() {
        assertFalse(OfflineSpeechLanguage.awaitingDownload(listOf("en-US"), listOf("en-US")))
    }
}
