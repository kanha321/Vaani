package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PhoneNumberUtilsTest {

    @Test
    fun extractDigits_withFormattingAndCountryPrefix_stripsNonDigits() {
        // Arrange
        val input = "+91 (987) 654-3210"

        // Act
        val result = PhoneNumberUtils.extractDigits(input)

        // Assert
        assertThat(result).isEqualTo("919876543210")
    }

    @Test
    fun normalizeDialInput_withDtmfAndPauseChars_preservesDialSymbols() {
        // Arrange
        val input = "+91 98765-43210,*123#;"

        // Act
        val result = PhoneNumberUtils.normalizeDialInput(input)

        // Assert
        assertThat(result).isEqualTo("+919876543210,*123#;")
    }

    @Test
    fun numbersLikelyMatch_withCountryCodeAndLocalTenDigit_returnsTrue() {
        // Arrange
        val a = "+91 98765 43210"
        val b = "09876543210"

        // Act
        val matches = PhoneNumberUtils.numbersLikelyMatch(a, b)

        // Assert
        assertThat(matches).isTrue()
    }

    @Test
    fun numbersLikelyMatch_withDistinctNumbers_returnsFalse() {
        // Arrange
        val a = "+91 98765 43210"
        val b = "+91 98765 43211"

        // Act
        val matches = PhoneNumberUtils.numbersLikelyMatch(a, b)

        // Assert
        assertThat(matches).isFalse()
    }

    @Test
    fun formatCallDuration_underOneHour_formatsMinutesAndSeconds() {
        // Arrange
        val seconds = 125L

        // Act
        val formatted = PhoneNumberUtils.formatCallDuration(seconds)

        // Assert
        assertThat(formatted).isEqualTo("2:05")
    }

    @Test
    fun formatCallDuration_overOneHour_formatsHoursMinutesSeconds() {
        // Arrange
        val seconds = 3725L

        // Act
        val formatted = PhoneNumberUtils.formatCallDuration(seconds)

        // Assert
        assertThat(formatted).isEqualTo("1:02:05")
    }

    @Test
    fun isUssdCode_withMmiCode_returnsTrue() {
        // Arrange
        val code = "*#06#"

        // Act
        val isUssd = PhoneNumberUtils.isUssdCode(code)

        // Assert
        assertThat(isUssd).isTrue()
    }

    @Test
    fun isUssdCode_withStandardNumber_returnsFalse() {
        // Arrange
        val number = "+919876543210"

        // Act
        val isUssd = PhoneNumberUtils.isUssdCode(number)

        // Assert
        assertThat(isUssd).isFalse()
    }
}
