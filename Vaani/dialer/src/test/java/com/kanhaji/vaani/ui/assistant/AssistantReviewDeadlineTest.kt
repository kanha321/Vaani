package com.kanhaji.vaani.ui.assistant

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantReviewDeadlineTest {
    @Test fun microphoneReady_slowStartup_givesFullWindowAndIgnoresDuplicateReady() = runTest {
        val deadline = AssistantReviewDeadline()
        val expired = mutableListOf<String>()
        deadline.start(this, "first", expired::add)
        advanceTimeBy(5000)
        deadline.microphoneReady("first")
        advanceTimeBy(7000)
        deadline.microphoneReady("first")
        assertTrue(expired.isEmpty())
        advanceTimeBy(1001)
        assertEquals(listOf("first"), expired)
    }

    @Test fun speechStarted_yesNearTimeout_allowsFinalRecognitionToFinish() = runTest {
        val deadline = AssistantReviewDeadline()
        var expired = false
        deadline.start(this, "draft") { expired = true }
        deadline.microphoneReady("draft")
        advanceTimeBy(7900)
        deadline.speechStarted("draft")
        advanceTimeBy(4000)
        assertFalse(expired)
        deadline.cancel()
        deadline.microphoneReady("draft")
        advanceUntilIdle()
        assertFalse(expired)
    }
}
