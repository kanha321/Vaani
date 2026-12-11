package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.model.Contact
import java.util.UUID

internal class ContactCandidates(val matcher: ContactMatcher = ContactMatcher()) {
    var aliasLookup: () -> Map<String, String> = { emptyMap() }
    var frequencies: () -> Map<String, Int> = { emptyMap() }
    var onConfirmed: (String, String?, String) -> Unit = { _, _, _ -> }
    private val groups = mutableMapOf<String, List<AssistantRecipient>>()
    private var lastQuery = ""
    private var correction: String? = null
    fun corrected(key: String) {
        if (lastQuery.isNotEmpty() && NameNormalizer.key(key) == NameNormalizer.key(lastQuery)) correction = lastQuery
    }
    fun confirmed(recipient: AssistantRecipient) {
        recipient.contactId?.let { onConfirmed(lastQuery, correction, it) }
        correction = null
    }
    var onResolution: (String, List<ContactMatcher.Candidate>, String) -> Unit = { _, _, _ -> }
    var choices = emptyList<AssistantRecipient>()
    private val refs = mutableMapOf<String, AssistantRecipient>()
    fun get(ref: String) = refs[ref]
    fun clear() { refs.clear(); groups.clear(); choices = emptyList(); lastQuery = ""; correction = null }
    fun register(name: String, label: String, number: String, contactId: String? = null): AssistantRecipient {
        return AssistantRecipient("r_${UUID.randomUUID()}", name, label, number, contactId).also { refs[it.ref] = it }
    }
    fun lookup(name: String, contacts: List<Contact>): String {
        val query = name.replace(Regex("""^(?:mr|mrs|ms|dr)\.?\s+""", RegexOption.IGNORE_CASE), "").trim()
        if (query.length !in 1..120) return "Ask for a contact name."
        matcher.rebuild(contacts)
        lastQuery = query
        val frequency = frequencies()
        val alias = aliasLookup()[NameNormalizer.key(query)]?.let { id -> contacts.find { it.lookupKey == id } }
        val ranked = alias?.let { listOf(ContactMatcher.Candidate(it, 100)) } ?: matcher.rank(query)
        val matches = matcher.alternatives(ranked)
        val clear = matcher.clear(ranked)
        val people = matches.sortedByDescending { candidate ->
            if (matches.first().score - candidate.score <= 5) candidate.contact.phones.sumOf {
                frequency[it.number.filter(Char::isDigit)] ?: 0
            } else -1
        }.map { candidate ->
            val c = candidate.contact
            val phones = c.phones.singleOrNull { it.isPrimary }?.let(::listOf) ?: c.phones
            candidate.score to phones.map { register(c.displayName, it.label, it.number, c.lookupKey) }
        }
        val options = people.flatMap { it.second }
        choices = if (clear && options.size == 1) emptyList() else options
        groups.clear()
        val result = when {
            options.isEmpty() -> "NotFound. Ask for a surname, spelling or private number in their own words."
            choices.isEmpty() -> options.single().toRemoteReference()
            people.size == 1 && clear -> numberChoices(options)
            else -> people.mapIndexed { index, (score, phones) ->
                val entry = phones.first()
                val ref = if (phones.size == 1) entry.ref else "person_${UUID.randomUUID()}".also { groups[it] = phones }
                val hint = if (phones.size == 1) " ending ${AssistantPrivacy.suffix(entry.number).orEmpty()}" else ""
                "option ${index + 1}: $ref, ${AssistantPrivacy.contactLabel(entry.name)}$hint (score $score)"
            }.joinToString("; ", prefix = "Ambiguous. Ask about the person; after the reply use their r_ ref or choose_person for a person_ ref: ")
        }
        onResolution(query, ranked.take(3), if (options.isEmpty()) "not found" else if (choices.isEmpty()) "resolved" else "clarify")
        return result
    }
    fun choosePerson(ref: String): String {
        val phones = groups[ref] ?: return "That candidate expired. Resolve the name again."
        choices = phones
        groups.clear()
        return numberChoices(phones)
    }

    private fun numberChoices(phones: List<AssistantRecipient>) = phones.mapIndexed { i, p ->
        "option ${i + 1}: ${p.ref}, ${AssistantPrivacy.contactLabel(p.label)}, ending ${AssistantPrivacy.suffix(p.number).orEmpty()}"
    }.joinToString("; ", prefix = "NeedsNumber. Ask which number to use: ")

}
