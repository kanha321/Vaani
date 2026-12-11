package com.kanhaji.vaani.design

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollVisibilityThresholdTest {
    @Test
    fun onScroll_forwardDistanceReachesThreshold_hidesButton() {
        val state = ScrollVisibilityThreshold(thresholdPx = 32f)

        state.onScroll(-20f)
        assertTrue(state.visible)

        state.onScroll(-12f)
        assertFalse(state.visible)
    }

    @Test
    fun onScroll_backwardDistanceReachesThreshold_showsButton() {
        val state = ScrollVisibilityThreshold(thresholdPx = 32f)
        state.onScroll(-70f)

        state.onScroll(20f)
        assertFalse(state.visible)

        state.onScroll(12f)
        assertTrue(state.visible)
    }

    @Test
    fun onScroll_smallBackAndForthDeltas_keepsButtonVisible() {
        val state = ScrollVisibilityThreshold(thresholdPx = 32f)

        repeat(4) {
            state.onScroll(-12f)
            state.onScroll(12f)
        }

        assertTrue(state.visible)
    }

    @Test
    fun resetDistance_betweenScrolls_discardsPartialDistance() {
        val state = ScrollVisibilityThreshold(thresholdPx = 32f)
        state.onScroll(-24f)

        state.resetDistance()
        state.onScroll(-24f)

        assertTrue(state.visible)
    }

    @Test
    fun showAtTop_hiddenButton_showsButtonWithoutWaitingForThreshold() {
        val state = ScrollVisibilityThreshold(thresholdPx = 32f)
        state.onScroll(-32f)
        state.onScroll(5f)

        state.showAtTop()

        assertTrue(state.visible)
    }
}
