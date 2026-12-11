package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.EditableEmailField
import com.kanhaji.vaani.model.EditablePhoneField
import org.junit.Test

class ContactDraftValidatorTest {

    @Test
    fun validate_emptyDraft_returnsInvalidInputFailure() {
        val result = ContactDraftValidator.validate(ContactDraft())

        assertThat(result).isInstanceOf(DialerResult.Failure::class.java)
        val err = (result as DialerResult.Failure).error
        assertThat(err).isInstanceOf(DialerError.PlatformFailure::class.java)
    }

    @Test
    fun validate_withWhitespaceAndBlankEntries_trimsAndDropsBlanks() {
        val draft = ContactDraft(
            givenName = "  Alice  ",
            phones = listOf(EditablePhoneField("1", " 9876543210 "), EditablePhoneField("2", "   ")),
            emails = listOf(EditableEmailField("e1", ""), EditableEmailField("e2", " a@b.com "))
        )

        val result = ContactDraftValidator.validate(draft) as DialerResult.Success

        assertThat(result.value.givenName).isEqualTo("Alice")
        assertThat(result.value.phones.map { it.number }).containsExactly("9876543210")
        assertThat(result.value.emails.map { it.address }).containsExactly("a@b.com")
    }
}
