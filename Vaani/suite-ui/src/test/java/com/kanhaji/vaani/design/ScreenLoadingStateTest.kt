package com.kanhaji.vaani.design

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLoadingStateTest {
    @Test
    fun report_concurrentOperations_staysLoadingUntilAllFinish() {
        val state = ScreenLoadingState()
        val first = Any()
        val second = Any()

        state.report(first, true)
        state.report(second, true)
        state.report(first, false)

        assertTrue(state.isLoading)
        state.report(second, false)
        assertFalse(state.isLoading)
    }

    @Test
    fun remove_loadingContributor_clearsItsFeedback() {
        val state = ScreenLoadingState()
        val token = Any()
        state.report(token, true)

        state.remove(token)

        assertFalse(state.isLoading)
    }
}
