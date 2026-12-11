package com.kanhaji.vaani.routes

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SuiteRouteTest {
    @Test
    fun isValid_contactDetailWithoutIdentifier_rejectsRoute() {
        assertThat(SuiteRoute(SuiteScreen.CONTACT_VIEW).isValid()).isFalse()
    }

    @Test
    fun isValid_recentsWithSelectedNumbers_acceptsRouteForDialer() {
        val route = SuiteRoute(SuiteScreen.RECENTS, numbers = listOf("+14155550137", "4155550123"))

        assertThat(route.isValid()).isTrue()
        assertThat(route.screen.owner).isEqualTo(SuiteApp.DIALER)
    }

    @Test
    fun isValid_messageThreadWithOversizeDraft_rejectsRoute() {
        val route = SuiteRoute(SuiteScreen.THREAD, "+14155550137", draft = "X".repeat(30_001))

        assertThat(route.isValid()).isFalse()
    }
}
