package com.kanhaji.vaani.data

import android.telecom.DisconnectCause
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import org.junit.Test

class ObservedOutcomeTest {
    private val call = CallLogEntry(1, number = "555", direction = CallDirection.OUTGOING,
        timestampMs = 100, durationSeconds = 0, outcome = "Outcome unavailable")
    private val observation = CallObservation("session", 100, "555", "SIM", true, true, false,
        DisconnectCause.REMOTE, null)

    @Test fun observedOutcome_remoteDisconnect_usesConnectionEvidence() {
        assertThat(observedOutcome(call, observation)).isEqualTo("Not answered")
        assertThat(observedOutcome(call, observation.copy(connected = true))).isEqualTo("Connected")
        assertThat(observedOutcome(call, observation.copy(fromStart = false))).isEqualTo("Outcome unavailable")
    }

    @Test fun observedOutcome_explicitCauses_showsSpecificResult() {
        assertThat(observedOutcome(call, observation.copy(cause = DisconnectCause.BUSY))).isEqualTo("Busy")
        assertThat(observedOutcome(call, observation.copy(cause = DisconnectCause.CANCELED))).isEqualTo("Cancelled")
        assertThat(observedOutcome(call, observation.copy(cause = DisconnectCause.ERROR, failure = "Unreachable")))
            .isEqualTo("Failed · Unreachable")
        assertThat(observedOutcome(call.copy(outcome = "Blocked"), observation)).isEqualTo("Blocked")
    }
}
