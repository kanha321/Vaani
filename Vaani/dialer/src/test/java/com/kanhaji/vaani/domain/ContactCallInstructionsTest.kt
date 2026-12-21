package com.kanhaji.vaani.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactCallInstructionsTest {
    private val number = "+919876543210"

    @Test
    fun uniqueExactContact_duplicateRowsForOneContact_matchesThatContact() {
        val rows = listOf("owner" to number, "owner" to number, "similar" to "+449876543210")

        assertEquals("owner", uniqueExactContact(number, rows))
    }

    @Test
    fun uniqueExactContact_exactNumberOnTwoContacts_returnsNoContact() {
        assertNull(uniqueExactContact(number, listOf("first" to number, "second" to number)))
    }

    @Test
    fun uniqueExactContact_onlySuffixMatches_returnsNoContact() {
        assertNull(uniqueExactContact(number, listOf("other" to "+449876543210", "invalid" to null)))
    }
}
