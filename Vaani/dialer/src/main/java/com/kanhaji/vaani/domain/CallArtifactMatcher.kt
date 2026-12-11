package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import kotlin.math.abs

/** Matches call recordings and AI transcripts cleanly to their closest call log entry without duplicates. */
object CallArtifactMatcher {
    private const val START_LEAD_TOLERANCE_MS = 30_000L
    private const val END_TRAIL_TOLERANCE_MS = 90_000L

    fun <T> findForCall(
        entry: CallLogEntry,
        items: List<T>,
        itemNumber: (T) -> String,
        itemStartedAtMs: (T) -> Long
    ): T? {
        if (!isEligible(entry) || items.isEmpty()) return null
        return items
            .filter { matchesWindow(entry, itemNumber(it), itemStartedAtMs(it)) }
            .minByOrNull { abs(itemStartedAtMs(it) - entry.timestampMs) }
    }

    fun <T> matchEntries(
        entries: List<CallLogEntry>,
        items: List<T>,
        itemNumber: (T) -> String,
        itemStartedAtMs: (T) -> Long
    ): Map<Long, T> {
        val eligible = entries.filter(::isEligible)
        if (eligible.isEmpty() || items.isEmpty()) return emptyMap()
        data class Candidate<T>(val entry: CallLogEntry, val itemIdx: Int, val item: T, val deltaMs: Long)
        val candidates = buildList {
            eligible.forEach { entry ->
                items.forEachIndexed { idx, item ->
                    val startedAt = itemStartedAtMs(item)
                    if (matchesWindow(entry, itemNumber(item), startedAt)) {
                        add(Candidate(entry, idx, item, abs(startedAt - entry.timestampMs)))
                    }
                }
            }
        }.sortedWith(compareBy<Candidate<T>>({ it.deltaMs }, { if (it.entry.durationSeconds > 0L) 0 else 1 }))

        val matched = LinkedHashMap<Long, T>()
        val usedItems = HashSet<Int>()
        for (c in candidates) {
            if (c.entry.id !in matched && usedItems.add(c.itemIdx)) {
                matched[c.entry.id] = c.item
            }
        }
        return matched
    }

    private fun isEligible(entry: CallLogEntry): Boolean {
        if (entry.number.isBlank()) return false
        val unreached = entry.direction == CallDirection.MISSED || entry.direction == CallDirection.REJECTED
        return !(unreached && entry.durationSeconds <= 0L)
    }

    private fun matchesWindow(entry: CallLogEntry, number: String, startedAtMs: Long): Boolean {
        if (!PhoneNumberUtils.numbersLikelyMatch(number, entry.number)) return false
        val windowStart = entry.timestampMs - START_LEAD_TOLERANCE_MS
        val callEnd = entry.timestampMs + maxOf(0L, entry.durationSeconds) * 1_000L
        return startedAtMs in windowStart..(callEnd + END_TRAIL_TOLERANCE_MS)
    }
}
