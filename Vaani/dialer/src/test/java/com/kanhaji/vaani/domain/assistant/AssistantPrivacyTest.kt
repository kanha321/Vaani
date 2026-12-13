package com.kanhaji.vaani.domain.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AssistantPrivacyTest {
    @Test
    fun redact_formattedUnicodePhone_retainsOnlySuffix() {
        val input = "Please call +९१ (९८७६५) ४३२१०"
        val result = AssistantPrivacy.redact(input)
        assertThat(result.filter(Char::isDigit)).isEqualTo("३२१०")
    }

    @Test
    fun redact_spokenEnglishHindiAndMixedNumbers_removesDigitSequences() {
        val result = AssistantPrivacy.redact("Call nine eight seven six or नौ आठ सात छह or 9 eight 7 six.")
        assertThat(result).isEqualTo("Call [spoken number removed] or [spoken number removed] or [spoken number removed].")
    }

    @Test
    fun redact_naturalSchedulingRequest_preservesTimeWindow() {
        val input = "Call Maya tomorrow from 10:30 am to 11 am"
        assertThat(AssistantPrivacy.redact(input)).isEqualTo(input)
    }

    @Test
    fun maskPhoneNumbersForDisplay_formattedNumber_replacesPrefixDigitsWithDots() {
        val input = "Call +91 (98765) 43210"
        assertThat(AssistantPrivacy.maskPhoneNumbersForDisplay(input))
            .isEqualTo("Call +.. (.....) .3210")
    }

    @Test
    fun maskPhoneNumbersForDisplay_timeWithColon_preservesTime() {
        val input = "Call me at 10:30"
        assertThat(AssistantPrivacy.maskPhoneNumbersForDisplay(input)).isEqualTo(input)
    }
}
