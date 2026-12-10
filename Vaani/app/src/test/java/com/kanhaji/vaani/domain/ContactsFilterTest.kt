package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import org.junit.Test

class ContactsFilterTest {

    private val contacts = listOf(
        Contact("1", "Zara", listOf(ContactPhone("1112223333")), isStarred = false),
        Contact("2", "Bob", listOf(ContactPhone("9998887777")), isStarred = true),
        Contact("3", "Alice", listOf(ContactPhone("5556667777")), isStarred = false)
    )

    @Test
    fun filterAndSort_withBlankQuery_putsStarredFirstThenAlphabetical() {
        // Arrange & Act
        val sorted = ContactsFilter.filterAndSort(contacts, "")

        // Assert
        assertThat(sorted.map { it.displayName }).containsExactly("Bob", "Alice", "Zara").inOrder()
    }

    @Test
    fun filterAndSort_withNameQuery_filtersMatchingContacts() {
        // Arrange & Act
        val filtered = ContactsFilter.filterAndSort(contacts, "ali")

        // Assert
        assertThat(filtered.map { it.displayName }).containsExactly("Alice")
    }
}
