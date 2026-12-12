package com.kanhaji.vaani.data

import androidx.room.*
import com.kanhaji.vaani.model.CallLogEntry
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "call_history", indices = [Index("numberKey", "timestampMs"), Index("contactKey", "timestampMs")])
internal data class HistoryEntry(
    @PrimaryKey val id: Long, val number: String, val numberKey: String, val contactKey: String?,
    val numberLabel: String?, val timestampMs: Long, val direction: String, val outcome: String, val simSlot: Int,
    val durationSeconds: Long
) {
    constructor(call: CallLogEntry) : this(call.id, call.number, call.numberKey, call.contactKey, call.numberLabel,
        call.timestampMs, call.direction.name, call.outcome, call.simSlot, call.durationSeconds)
}

@Dao
internal interface CallHistoryIndex {
    @Query("SELECT * FROM call_history WHERE numberKey=:number OR contactKey=:contact ORDER BY timestampMs DESC, id DESC LIMIT :limit")
    fun page(number: String, contact: String?, limit: Int): Flow<List<HistoryEntry>>
    @Query("DELETE FROM call_history") suspend fun clear()
    @Insert suspend fun add(rows: List<HistoryEntry>)
    @Transaction suspend fun replace(rows: List<HistoryEntry>) {
        clear()
        add(rows)
    }
}
