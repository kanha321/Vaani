package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.Contact

object T9Matcher {

    fun charToT9Digit(ch: Char): Char? = when (ch.uppercaseChar()) {
        in '0'..'9' -> ch
        'A', 'B', 'C' -> '2'
        'D', 'E', 'F' -> '3'
        'G', 'H', 'I' -> '4'
        'J', 'K', 'L' -> '5'
        'M', 'N', 'O' -> '6'
        'P', 'Q', 'R', 'S' -> '7'
        'T', 'U', 'V' -> '8'
        'W', 'X', 'Y', 'Z' -> '9'
        else -> null
    }

    fun toT9Digits(text: String): String = buildString {
        for (ch in text) {
            charToT9Digit(ch)?.let(::append)
        }
    }

    fun matchesT9(contact: Contact, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        val queryDigits = PhoneNumberUtils.extractDigits(trimmed)
        val digitsOnlyQuery = queryDigits.isNotEmpty() && queryDigits.length == trimmed.length

        if (contact.displayName.contains(trimmed, ignoreCase = true)) return true
        if (digitsOnlyQuery && toT9Digits(contact.displayName).contains(queryDigits)) return true
        if (queryDigits.isNotEmpty() && contact.phones.any {
                PhoneNumberUtils.extractDigits(it.number).contains(queryDigits)
            }
        ) return true
        return false
    }

    fun filterSuggestions(
        contacts: List<Contact>,
        query: String,
        limit: Int = 6
    ): List<Contact> {
        if (query.isBlank() || limit <= 0) return emptyList()
        return contacts.asSequence()
            .filter { matchesT9(it, query) }
            .take(limit)
            .toList()
    }
}
