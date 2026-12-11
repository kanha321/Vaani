package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.Contact

object ContactsFilter {

    fun filterAndSort(contacts: List<Contact>, query: String): List<Contact> {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            contacts
        } else {
            contacts.filter { contact ->
                contact.displayName.contains(trimmed, ignoreCase = true) ||
                    T9Matcher.matchesT9(contact, trimmed)
            }
        }
        return filtered.sortedWith(
            compareByDescending<Contact> { it.isStarred }
                .thenBy { it.displayName.lowercase() }
        )
    }
}
