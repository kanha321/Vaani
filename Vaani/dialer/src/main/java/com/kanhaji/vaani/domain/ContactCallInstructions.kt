package com.kanhaji.vaani.domain

internal data class ContactCallInstruction(val contactKey: String, val text: String)

internal interface ContactCallInstructions {
    suspend fun forParty(party: CellularParty): ContactCallInstruction?
    suspend fun forContact(key: String): ContactCallInstruction?
}

internal fun uniqueExactContact(number: String, candidates: Iterable<Pair<String, String?>>): String? =
    candidates.asSequence().filter { it.second == number }.map { it.first }.distinct().take(2).toList().singleOrNull()
