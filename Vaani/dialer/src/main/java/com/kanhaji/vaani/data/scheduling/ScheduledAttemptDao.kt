package com.kanhaji.vaani.data.scheduling

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(
    tableName = "scheduled_attempts",
    foreignKeys = [ForeignKey(entity = ScheduleRow::class, parentColumns = ["id"], childColumns = ["scheduleId"])],
    indices = [Index("scheduleId")]
)
internal data class ScheduledAttemptRow(
    @PrimaryKey val callId: String,
    val scheduleId: Long,
    val revision: Long,
    val startedAt: Long,
    val outcome: String? = null,
    val endedAt: Long? = null
)

@Dao
internal interface ScheduledAttemptDao {
    @Insert suspend fun insert(row: ScheduledAttemptRow)

    @Query("UPDATE scheduled_attempts SET outcome = :outcome, endedAt = :endedAt WHERE callId = :callId AND endedAt IS NULL")
    suspend fun finish(callId: String, outcome: String, endedAt: Long)
}
