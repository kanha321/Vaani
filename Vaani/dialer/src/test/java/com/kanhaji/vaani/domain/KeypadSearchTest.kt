package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import org.junit.Test

class KeypadSearchTest {
    @Test
    fun keypadSearch_matchingContactHasCall_keepsOriginalCallAndOtherNumbers() {
        val mobile = ContactPhone("9876543210")
        val work = ContactPhone("9876500000", "Work")
        val alice = Contact("alice", "Alice", listOf(mobile, work))
        val call = CallLogEntry(
            id = 19,
            number = "+91 98765 43210",
            direction = CallDirection.INCOMING,
            timestampMs = 9000,
            durationSeconds = 65,
            simSlot = 1
        )

        val matches = keypadSearch("254", listOf(call), listOf(alice))

        assertThat(matches.calls).containsExactly(call)
        assertThat(matches.contacts).containsExactly(KeypadContactMatch(alice, work))
    }

    @Test
    fun keypadSearch_numberQuery_matchesUnsavedCallsAndSecondaryContactNumbers() {
        val work = ContactPhone("5550300", "Work")
        val contact = Contact("bob", "Bob", listOf(ContactPhone("5550100"), work))
        val unsaved = CallLogEntry(
            id = 25,
            number = "555-0325",
            direction = CallDirection.MISSED,
            timestampMs = 9000,
            durationSeconds = 0
        )

        val matches = keypadSearch("503", listOf(unsaved), listOf(contact))

        assertThat(matches.calls).containsExactly(unsaved)
        assertThat(matches.contacts).containsExactly(KeypadContactMatch(contact, work))
    }
}
