package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import org.junit.Test

class T9MatcherTest {

    private val contacts = listOf(
        Contact("1", "Alice", listOf(ContactPhone("9876543210"))),
        Contact("2", "Bob", listOf(ContactPhone("1234567890")))
    )

    @Test
    fun toT9Digits_withAlphabeticName_mapsToKeypadDigits() {
        // Arrange
        val name = "Alice"

        // Act
        val t9 = T9Matcher.toT9Digits(name)

        // Assert
        assertThat(t9).isEqualTo("25423")
    }

    @Test
    fun filterSuggestions_withT9Digits_matchesContactByName() {
        // Arrange
        val query = "254"

        // Act
        val matches = T9Matcher.filterSuggestions(contacts, query)

        // Assert
        assertThat(matches.map { it.id }).containsExactly("1")
    }

    @Test
    fun filterSuggestions_withPhoneDigits_matchesContactByNumber() {
        // Arrange
        val query = "6789"

        // Act
        val matches = T9Matcher.filterSuggestions(contacts, query)

        // Assert
        assertThat(matches.map { it.id }).containsExactly("2")
    }

    @Test
    fun filterSuggestions_withBlankQuery_returnsEmpty() {
        // Arrange & Act
        val matches = T9Matcher.filterSuggestions(contacts, "   ")

        // Assert
        assertThat(matches).isEmpty()
    }
}
