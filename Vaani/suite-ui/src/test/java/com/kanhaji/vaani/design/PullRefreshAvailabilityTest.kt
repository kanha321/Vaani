package com.kanhaji.vaani.design

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullRefreshAvailabilityTest {
    @Test
    fun canPullRefresh_fullyExpanded_unlockedAllowsRefresh() {
        assertTrue(canPullRefresh(collapsedFraction = 0f, locked = false))
    }

    @Test
    fun canPullRefresh_collapsedOrPartlyExpanded_blocksRefresh() {
        assertFalse(canPullRefresh(collapsedFraction = 1f, locked = false))
        assertFalse(canPullRefresh(collapsedFraction = 0.01f, locked = false))
    }

    @Test
    fun canPullRefresh_toolbarLocked_blocksRefresh() {
        assertFalse(canPullRefresh(collapsedFraction = 0f, locked = true))
    }
}
