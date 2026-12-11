package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.GeminiConfig
import org.junit.Test

class AutoAnswerPolicyTest {

    private fun ringingCall(contactName: String? = "Rohan") = ActiveCallState(
        callId = "c1",
        number = "+919876543210",
        contactName = contactName,
        phase = ActiveCallPhase.RINGING
    )

    private fun armedConfig(scope: AutoAnswerScope = AutoAnswerScope.ALL) = GeminiConfig(
        hasApiKey = true,
        autoAnswerEnabled = true,
        autoAnswerDelaySeconds = 15,
        autoAnswerScope = scope
    )

    @Test
    fun shouldAutoAnswer_guardsApiKeyOtherCallsDismissedAndPhase() {
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(ringingCall(), armedConfig(), false, false)).isTrue()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(ringingCall(), armedConfig().copy(hasApiKey = false), false, false)).isFalse()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(ringingCall(), armedConfig().copy(autoAnswerEnabled = false), false, false)).isFalse()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(ringingCall(), armedConfig(), hasOtherActiveCall = true, false)).isFalse()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(ringingCall(), armedConfig(), false, isDismissed = true)).isFalse()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(ringingCall().copy(phase = ActiveCallPhase.ACTIVE), armedConfig(), false, false)).isFalse()
    }

    @Test
    fun matchesScope_respectsContactsOnlyAndUnknownOnly() {
        val known = ringingCall("Rohan")
        val unknown = ringingCall(null)

        assertThat(AutoAnswerPolicy.shouldAutoAnswer(known, armedConfig(AutoAnswerScope.CONTACTS_ONLY), false, false)).isTrue()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(unknown, armedConfig(AutoAnswerScope.CONTACTS_ONLY), false, false)).isFalse()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(known, armedConfig(AutoAnswerScope.UNKNOWN_ONLY), false, false)).isFalse()
        assertThat(AutoAnswerPolicy.shouldAutoAnswer(unknown, armedConfig(AutoAnswerScope.UNKNOWN_ONLY), false, false)).isTrue()
    }
}
