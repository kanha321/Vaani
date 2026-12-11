package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.model.Contact
import java.text.Normalizer
import java.util.Locale

internal object NameNormalizer {
    private val rules = listOf("ph" to "f", "bh" to "b", "dh" to "d", "th" to "t", "kh" to "k",
        "gh" to "g", "sh" to "s", "ch" to "c", "ck" to "k", "w" to "v", "z" to "j", "q" to "k",
        "aa" to "a", "ee" to "i", "oo" to "u", "y" to "i")
    private val duplicated = Regex("(.)\\1+")
    fun raw(name: String) = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    fun key(name: String): String {
        var value = raw(name)
        rules.forEach { (a, b) -> value = value.replace(a, b) }
        return value.replace(duplicated, "$1").split(' ').joinToString(" ") { it.trimEnd('h') }
    }
}

internal class ContactMatcher(private val latin: (String) -> String = { it }) {
    data class Candidate(val contact: Contact, val score: Int)
    private data class Entry(val contact: Contact, val raw: Set<String>, val key: Set<String>, val words: List<String>)
    private var source: List<Contact>? = null
    private var index = emptyList<Entry>()

    @Synchronized fun rebuild(contacts: List<Contact>) {
        if (contacts === source) return
        index = contacts.filter { it.phones.isNotEmpty() }.map {
            val name = latin(it.displayName)
            val raw = NameNormalizer.raw(name)
            Entry(it, tokens(raw), tokens(NameNormalizer.key(name)), raw.split(' '))
        }
        source = contacts
    }

    @Synchronized fun rank(query: String): List<Candidate> {
        val name = latin(query)
        val normalized = NameNormalizer.raw(name)
        val joined = normalized.replace(" ", "")
        val raw = tokens(normalized)
        val key = tokens(NameNormalizer.key(name))
        if (raw.isEmpty()) return emptyList()
        return index.map { entry ->
            val spelling = if (matchesWholeWords(joined, entry.words)) 100 else FuzzyNameScore.score(raw, entry.raw)
            val score = if (spelling == 100 || (key == raw && entry.key == entry.raw)) spelling
                else maxOf(spelling, FuzzyNameScore.score(key, entry.key))
            Candidate(entry.contact, score)
        }
            .filter { it.score >= 60 }.sortedByDescending { it.score }
    }

    fun alternatives(ranked: List<Candidate>): List<Candidate> {
        val best = ranked.firstOrNull() ?: return emptyList()
        if (best.score < 70) return emptyList()
        if (clear(ranked)) return listOf(best)
        val minimum = if (best.score >= 85) 85 else maxOf(70, best.score - 5)
        return ranked.takeWhile { it.score >= minimum }.take(3)
    }

    fun clear(ranked: List<Candidate>) = ranked.firstOrNull()?.let {
        it.score >= 90 && it.score - (ranked.getOrNull(1)?.score ?: 0) >= 10
    } == true

    // Speech can split or join a name, and a saved display name can include extra labels.
    private fun matchesWholeWords(query: String, words: List<String>): Boolean {
        for (start in words.indices) {
            var offset = 0
            for (index in start until words.size) {
                val word = words[index]
                if (!query.startsWith(word, offset)) break
                offset += word.length
                if (offset == query.length) return true
            }
        }
        return false
    }

    private fun tokens(s: String) = s.split(' ').filter(String::isNotBlank).toSortedSet()
}
