package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone

internal data class KeypadContactMatch(val contact: Contact, val phone: ContactPhone)

internal data class KeypadSearchResults(
    val calls: List<CallLogEntry>,
    val contacts: List<KeypadContactMatch>
)

internal fun keypadSearch(
    input: String,
    entries: List<CallLogEntry>,
    suggestions: List<Contact>
): KeypadSearchResults {
    val query = PhoneNumberUtils.normalizeDialInput(input)
    if (query.isEmpty()) return KeypadSearchResults(emptyList(), emptyList())

    fun matchesNumber(number: String) = PhoneNumberUtils.normalizeDialInput(number).contains(query)

    val contacts = suggestions.flatMap { contact ->
        val nameMatches = T9Matcher.matchesT9(contact.copy(phones = emptyList()), query)
        contact.phones.filter { it.number.isNotBlank() && (nameMatches || matchesNumber(it.number)) }
            .map { KeypadContactMatch(contact, it) }
    }
    val calls = entries.filter { entry ->
        matchesNumber(entry.number) ||
            (query.all(Char::isDigit) && T9Matcher.toT9Digits(entry.displayName.orEmpty()).contains(query)) ||
            contacts.any { PhoneNumberUtils.numbersLikelyMatch(it.phone.number, entry.number) }
    }
    return KeypadSearchResults(
        calls = calls,
        contacts = contacts.filterNot { match ->
            calls.any { PhoneNumberUtils.numbersLikelyMatch(match.phone.number, it.number) }
        }.distinctBy { it.contact.id to PhoneNumberUtils.normalizeDialInput(it.phone.number) }
    )
}
