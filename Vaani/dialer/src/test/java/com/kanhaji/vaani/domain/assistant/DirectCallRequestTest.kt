package com.kanhaji.vaani.domain.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DirectCallRequestTest {
    @Test fun parse_inlineNumber_keepsTaskAndRemovesNumber() {
        val result = DirectCallRequest.parse("Call 98743987 and ask where he is going tomorrow")!!
        assertThat(result.number).isEqualTo("98743987")
        assertThat(result.redactedRequest).isEqualTo("Call the selected recipient and ask where he is going tomorrow")
    }

    @Test fun parse_dictatedDigits_extractsDestination() {
        val result = DirectCallRequest.parse("Dial nine eight seven four three nine eight seven now")!!
        assertThat(result.number).isEqualTo("98743987")
    }

    @Test fun userWillSpeak_explicitTakeover_selectsPersonalCall() {
        assertThat(DirectCallRequest.userWillSpeak("I am going to take over this call")).isTrue()
        assertThat(DirectCallRequest.userWillSpeak("I'll talk directly")).isTrue()
        assertThat(DirectCallRequest.userWillSpeak("Ask when he is going tomorrow")).isFalse()
    }
}
