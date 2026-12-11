package com.kanhaji.vaani.data

import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.Contact

class ContactsIndex {
    @Volatile private var exactIndex: Map<String, Contact> = emptyMap()
    @Volatile private var suffixIndex: Map<String, List<Contact>> = emptyMap()

    fun rebuild(contacts: List<Contact>) {
        val exact = HashMap<String, Contact>(contacts.size * 2)
        val suffix = HashMap<String, MutableList<Contact>>(contacts.size * 2)
        for (contact in contacts) {
            for (phone in contact.phones) {
                val digits = PhoneNumberUtils.extractDigits(phone.number)
                if (digits.isNotEmpty()) {
                    exact.putIfAbsent(digits, contact)
                    if (digits.length >= 7) {
                        suffix.getOrPut(digits.takeLast(7)) { mutableListOf() }.add(contact)
                    }
                }
            }
        }
        exactIndex = exact
        suffixIndex = suffix
    }

    fun lookup(number: String): Contact? {
        val digits = PhoneNumberUtils.extractDigits(number)
        if (digits.isEmpty()) return null
        exactIndex[digits]?.let { return it }
        if (digits.length >= 7) {
            return suffixIndex[digits.takeLast(7)].orEmpty().firstOrNull { contact ->
                contact.phones.any { PhoneNumberUtils.numbersLikelyMatch(it.number, number) }
            }
        }
        return null
    }
}
