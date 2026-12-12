package com.kanhaji.vaani.model

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED,
    UNKNOWN
}

enum class CallHistoryFilter {
    ALL,
    MISSED,
    INCOMING,
    OUTGOING
}

data class CallLogEntry(
    val id: Long,
    val rowIds: List<Long> = listOf(id),
    val number: String,
    val displayName: String? = null,
    val photoUri: String? = null,
    val direction: CallDirection,
    val timestampMs: Long,
    val durationSeconds: Long,
    val simSlot: Int = -1,
    val account: String = "",
    val numberKey: String = number,
    val contactKey: String? = null,
    val outcome: String = "",
    val count: Int = 1,
    val numberLabel: String? = null
)
