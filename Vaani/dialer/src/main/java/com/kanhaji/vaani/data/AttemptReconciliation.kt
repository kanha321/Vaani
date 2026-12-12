package com.kanhaji.vaani.data

import android.telecom.DisconnectCause
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry

internal suspend fun reconcileAttempts(entries: List<CallLogEntry>, dao: HistoryDao, country: String): List<CallLogEntry> {
    val observations = dao.observations()
    val byNumber = entries.groupBy { it.numberKey to it.account }
    val assignments = observations.mapNotNull { observation ->
        if (observation.number.isBlank() || observation.account.isBlank()) return@mapNotNull null
        val key = CallLogQueryHelper.canonical(observation.number, country)
        val nearby = byNumber[key to observation.account].orEmpty().filter {
            (it.direction == CallDirection.OUTGOING) == observation.outgoing &&
                kotlin.math.abs(it.timestampMs - observation.created) <= 2000 &&
                (observation.providerId == null || observation.providerId == it.id)
        }
        nearby.singleOrNull()?.let { it.id to observation }
    }.groupBy({ it.first }, { it.second })
    // Imported recordings predate Telecom observations. Only bind a unique matching attempt.
    val unlinked = dao.unlinked()
    val byTime = entries.groupBy { it.timestampMs }
    for (recording in unlinked) {
        val timestamp = recording.callId.removePrefix("call_").toLongOrNull() ?: continue
        val key = CallLogQueryHelper.canonical(recording.number, country)
        val entry = byTime[timestamp]?.singleOrNull { key.isNotBlank() && it.numberKey == key } ?: continue
        dao.bindRecording(recording.id, entry.id)
    }
    return entries.map { entry ->
        val observation = assignments[entry.id]?.singleOrNull() ?: return@map entry
        if (observation.providerId == null) dao.bind(observation.identity, entry.id)
        dao.link("call_${observation.created}", observation.number, entry.id)
        entry.copy(outcome = observedOutcome(entry, observation))
    }
}

internal fun observedOutcome(entry: CallLogEntry, observation: CallObservation): String = when {
            entry.outcome != "Outcome unavailable" -> entry.outcome
            observation.connected -> "Connected"
            observation.cause == DisconnectCause.BUSY -> "Busy"
            observation.cause == DisconnectCause.CANCELED -> "Cancelled"
            observation.cause == DisconnectCause.REMOTE && observation.fromStart -> "Not answered"
            observation.cause == DisconnectCause.ERROR -> observation.failure?.let { "Failed · $it" } ?: "Failed"
            else -> entry.outcome
        }
