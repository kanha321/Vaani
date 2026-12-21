package com.kanhaji.vaani.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Telecom owns this identity. A model tool never accepts it as an argument. */
internal data class CellularParty(val number: String, val region: String, val incoming: Boolean)

internal class CellularPartyDirectory {
    private val parties = MutableStateFlow<Map<String, CellularParty>>(emptyMap())
    private val firstParty = mutableMapOf<String, CellularParty>()
    private val changed = mutableSetOf<String>()
    private val completed = LinkedHashMap<String, String?>()

    @Synchronized
    fun update(callId: String, party: CellularParty?) {
        val first = firstParty[callId]
        if (first == null && party != null) firstParty[callId] = party
        if (first != null && first != party) changed.add(callId)
        parties.update { if (party == null || callId in changed) it - callId else it + (callId to party) }
    }

    @Synchronized
    fun remove(callId: String) {
        if (callId in completed) return
        completed[callId] = parties.value[callId]?.number
        if (completed.size > 100) completed.remove(completed.keys.first())
        parties.update { it - callId }
        firstParty.remove(callId)
        changed.remove(callId)
    }

    @Synchronized
    fun historyNumber(callId: String): String? = parties.value[callId]?.number ?: completed[callId]

    fun activeIds(): Set<String> = parties.value.keys

    fun get(callId: String): CellularParty? = parties.value[callId]

    fun observe(callId: String) = parties.map { it[callId] }
}
