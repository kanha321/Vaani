package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import org.junit.Test

class ScheduleRecipientSearchTest {
    @Test
    fun suggestions_transposedName_returnsFuzzyContact() {
        val contact = contact("Pawan Sharma")

        val matches = ScheduleRecipientSearch().suggestions("Pawna", listOf(contact))

        assertThat(matches.map { it.contact }).containsExactly(contact)
    }

    @Test
    fun suggestions_shortPrefix_returnsLiveSuggestions() {
        val contact = contact("Pawan Sharma")

        val matches = ScheduleRecipientSearch().suggestions("Pa", listOf(contact))

        assertThat(matches.map { it.contact }).containsExactly(contact)
    }

    @Test
    fun suggestions_contactWithoutNumber_isExcluded() {
        val contact = Contact("1", "Pawan Sharma", emptyList())

        val matches = ScheduleRecipientSearch().suggestions("Pawan", listOf(contact))

        assertThat(matches).isEmpty()
    }

    private fun contact(name: String) = Contact(name, name, listOf(ContactPhone("9876543210")))
}
