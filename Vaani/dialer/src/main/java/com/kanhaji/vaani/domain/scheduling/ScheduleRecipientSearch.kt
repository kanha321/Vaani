package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.domain.assistant.ContactMatcher
import com.kanhaji.vaani.domain.assistant.NameNormalizer
import com.kanhaji.vaani.model.Contact

internal class ScheduleRecipientSearch {
    private val matcher = ContactMatcher()

    fun suggestions(query: String, contacts: List<Contact>): List<ContactMatcher.Candidate> {
        val queryWords = NameNormalizer.raw(query).split(' ').filter(String::isNotBlank)
        if (queryWords.joinToString("").length < 2) return emptyList()

        matcher.rebuild(contacts)
        val fuzzy = matcher.rank(query)
        val prefixes = contacts.asSequence()
            .filter { it.phones.isNotEmpty() && matchesPrefixes(queryWords, NameNormalizer.raw(it.displayName).split(' ')) }
            .map { ContactMatcher.Candidate(it, PREFIX_SCORE) }
            .toList()

        return (fuzzy + prefixes)
            .distinctBy { it.contact.id }
            .sortedByDescending { it.score }
            .take(MAX_SUGGESTIONS)
    }

    private fun matchesPrefixes(queryWords: List<String>, nameWords: List<String>): Boolean {
        val remaining = nameWords.toMutableList()
        return queryWords.all { queryWord ->
            val index = remaining.indexOfFirst { it.startsWith(queryWord) }
            if (index < 0) false else {
                remaining.removeAt(index)
                true
            }
        }
    }

    private companion object {
        const val PREFIX_SCORE = 80
        const val MAX_SUGGESTIONS = 6
    }
}
