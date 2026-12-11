package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult

interface ContactWriteRepository {
    fun hasWritePermission(): Boolean
    suspend fun loadDraft(contactId: String): DialerResult<ContactDraft>
    suspend fun saveDraft(draft: ContactDraft): DialerResult<String>
    suspend fun setStarred(contactId: String, starred: Boolean): DialerResult<Unit>
    suspend fun deleteContact(contactId: String): DialerResult<Unit>

    object NoOp : ContactWriteRepository {
        override fun hasWritePermission() = false

        override suspend fun loadDraft(contactId: String): DialerResult<ContactDraft> =
            DialerResult.Failure(DialerError.PlatformFailure("Not supported"))

        override suspend fun saveDraft(draft: ContactDraft): DialerResult<String> =
            DialerResult.Failure(DialerError.PlatformFailure("Not supported"))

        override suspend fun setStarred(contactId: String, starred: Boolean): DialerResult<Unit> =
            DialerResult.Success(Unit)

        override suspend fun deleteContact(contactId: String): DialerResult<Unit> =
            DialerResult.Success(Unit)
    }
}

object ContactDraftValidator {
    fun sanitize(draft: ContactDraft): ContactDraft = draft.copy(
        givenName = draft.givenName.trim(),
        familyName = draft.familyName.trim(),
        company = draft.company.trim(),
        jobTitle = draft.jobTitle.trim(),
        note = draft.note.trim(),
        phones = draft.phones
            .map { it.copy(number = it.number.trim()) }
            .filter { it.number.isNotEmpty() },
        emails = draft.emails
            .map { it.copy(address = it.address.trim()) }
            .filter { it.address.isNotEmpty() }
    )

    fun validate(draft: ContactDraft): DialerResult<ContactDraft> {
        val cleaned = sanitize(draft)
        val hasName = cleaned.givenName.isNotEmpty() || cleaned.familyName.isNotEmpty()
        val hasOrg = cleaned.company.isNotEmpty() || cleaned.jobTitle.isNotEmpty()
        val hasPhone = cleaned.phones.isNotEmpty()
        val hasEmail = cleaned.emails.isNotEmpty()
        if (!hasName && !hasOrg && !hasPhone && !hasEmail) {
            return DialerResult.Failure(DialerError.PlatformFailure("Enter a name, phone number, or company"))
        }
        return DialerResult.Success(cleaned)
    }
}
