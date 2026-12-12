package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

object CallLogFilter {

    private const val DUPLICATE_WINDOW_MS = 2_000L

    fun groupByNumber(entries: List<CallLogEntry>): List<CallLogEntry> =
        entries.groupBy { it.numberKey.ifBlank { "private:${it.id}" } }.values.map { attempts ->
            attempts.first().copy(count = attempts.size)
        }

    fun groupByDateAndConsecutiveNumber(entries: List<CallLogEntry>, zone: ZoneId): List<CallLogEntry> =
        entries.groupBy { entry ->
            Instant.ofEpochMilli(entry.timestampMs).atZone(zone).toLocalDate()
        }.values.flatMap(::groupConsecutiveByNumber)

    private fun groupConsecutiveByNumber(entries: List<CallLogEntry>): List<CallLogEntry> {
        val groups = mutableListOf<CallLogEntry>()
        var previousKey: String? = null
        entries.forEach { entry ->
            val key = entry.numberKey.ifBlank { "private:${entry.id}" }
            val previous = groups.lastOrNull()
            if (previous != null && key == previousKey) {
                groups[groups.lastIndex] = previous.copy(count = previous.count + 1)
            } else {
                groups += entry.copy(count = 1)
            }
            previousKey = key
        }
        return groups
    }

    fun collapseDuplicateEntries(entries: List<CallLogEntry>): List<CallLogEntry> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries.sortedByDescending { it.timestampMs }
        val result = mutableListOf<CallLogEntry>()
        for (entry in sorted) {
            val prev = result.lastOrNull()
            val isDuplicate = prev != null &&
                prev.direction == entry.direction &&
                abs(prev.timestampMs - entry.timestampMs) <= DUPLICATE_WINDOW_MS &&
                PhoneNumberUtils.numbersLikelyMatch(prev.number, entry.number)
            if (isDuplicate) {
                val mergedIds = (prev!!.rowIds + entry.rowIds).distinct()
                val preferredName = prev.displayName ?: entry.displayName
                val preferredPhoto = prev.photoUri ?: entry.photoUri
                result[result.lastIndex] = prev.copy(
                    rowIds = mergedIds,
                    displayName = preferredName,
                    photoUri = preferredPhoto
                )
            } else {
                result.add(entry)
            }
        }
        return result
    }

    fun filter(
        entries: List<CallLogEntry>,
        filter: CallHistoryFilter,
        query: String
    ): List<CallLogEntry> {
        val byType = when (filter) {
            CallHistoryFilter.ALL -> entries
            CallHistoryFilter.MISSED -> entries.filter {
                it.direction == CallDirection.MISSED || it.direction == CallDirection.REJECTED
            }
            CallHistoryFilter.INCOMING -> entries.filter { it.direction == CallDirection.INCOMING }
            CallHistoryFilter.OUTGOING -> entries.filter { it.direction == CallDirection.OUTGOING }
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return byType
        val queryDigits = PhoneNumberUtils.extractDigits(trimmed)
        return byType.filter { entry ->
            entry.displayName?.contains(trimmed, ignoreCase = true) == true ||
                entry.number.contains(trimmed, ignoreCase = true) ||
                (queryDigits.isNotEmpty() && PhoneNumberUtils.extractDigits(entry.number).contains(queryDigits))
        }
    }
}
