package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ScheduledCallOwnershipTest {
    private val verified = ScheduledCallIdentity("attempt-token", "+919876543210", 2)

    @Test
    fun match_wrongAccountOrToken_doesNotClaimScheduledCall() {
        val ownership = ScheduledCallOwnership { 0 }
        ownership.register(23, 2, verified)

        assertThat(ownership.match(verified.copy(subscriptionId = 1))).isNull()
        assertThat(ownership.match(verified.copy(token = "other"))).isNull()
        assertThat(ownership.match(verified.copy(number = "+919111111111"))).isNull()
        assertThat(ownership.match(verified)?.id).isEqualTo(23)
        assertThat(ownership.match(verified)).isNull()
    }

    @Test
    fun match_expiredAttempt_rejectsLateCall() {
        var elapsed = 0L
        val ownership = ScheduledCallOwnership { elapsed }
        ownership.register(23, 2, verified)

        elapsed = 15_000

        assertThat(ownership.match(verified)).isNull()
    }
}
