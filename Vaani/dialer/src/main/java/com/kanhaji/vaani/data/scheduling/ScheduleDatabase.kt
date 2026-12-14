package com.kanhaji.vaani.data.scheduling

import com.kanhaji.vaani.data.assistant.*
import com.kanhaji.vaani.data.*
import com.kanhaji.vaani.data.library.ReferenceRow
import com.kanhaji.vaani.data.library.ReferenceLibraryDao
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scheduled_calls")
internal data class ScheduleRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val revision: Long,
    @Embedded(prefix = "draft_") val draft: ScheduleDraft,
    val status: String,
    @androidx.room.ColumnInfo(defaultValue = "0") val attempts: Int = 0,
    val retryAt: Long? = null,
    val liveCallId: String? = null,
    val resumeStatus: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "'SCHEDULED'") val origin: String = "SCHEDULED",
    val createdAt: Long? = null
)

@Entity(
    tableName = "schedule_events",
    foreignKeys = [ForeignKey(entity = ScheduleRow::class, parentColumns = ["id"], childColumns = ["scheduleId"])],
    indices = [Index("scheduleId")]
)
internal data class ScheduleEventRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long,
    val status: String,
    val timestamp: Long
)

@Dao
internal interface ScheduleDao {
    @Query("SELECT * FROM scheduled_calls ORDER BY draft_startsAt, id")
    fun observe(): Flow<List<ScheduleRow>>

    @Query("SELECT * FROM schedule_events WHERE scheduleId = :id ORDER BY id DESC")
    fun events(id: Long): Flow<List<ScheduleEventRow>>

    @Query("SELECT * FROM scheduled_calls WHERE id = :id")
    suspend fun get(id: Long): ScheduleRow?

    @Query("SELECT * FROM scheduled_calls WHERE status IN ('AUTO_PENDING', 'PENDING', 'DUE', 'RETRY_SCHEDULED') ORDER BY draft_startsAt, id")
    suspend fun openSchedules(): List<ScheduleRow>

    @Query("SELECT * FROM scheduled_calls WHERE draft_number = :number AND status IN ('RETRY_SCHEDULED', 'WAITING_CALLBACK', 'CALLBACK_IN_PROGRESS') ORDER BY id DESC")
    suspend fun callbackCandidates(number: String): List<ScheduleRow>

    @Query("""
        SELECT * FROM scheduled_calls WHERE origin = 'IMMEDIATE'
        AND (:number IS NULL OR draft_number = :number)
        AND status IN ('REVIEW_REQUIRED', 'MANUALLY_DIALED')
    """)
    suspend fun unconfirmedImmediateTasks(number: String?): List<ScheduleRow>

    @Query("SELECT * FROM scheduled_calls WHERE liveCallId = :callId")
    suspend fun forLiveCall(callId: String): List<ScheduleRow>

    @Query("SELECT * FROM scheduled_calls WHERE liveCallId IS NOT NULL")
    suspend fun claimedCalls(): List<ScheduleRow>

    @Query("""
        SELECT schedule.* FROM scheduled_calls schedule
        WHERE schedule.status = 'REVIEW_REQUIRED' AND schedule.liveCallId IS NULL
          AND (:number IS NULL OR schedule.draft_number = :number)
          AND EXISTS (
            SELECT 1 FROM scheduled_attempts attempt
            WHERE attempt.scheduleId = schedule.id AND attempt.revision = schedule.revision
              AND attempt.outcome = 'UNCERTAIN' AND attempt.endedAt IS NOT NULL
          )
    """)
    suspend fun failedAttemptsRequiringReview(number: String?): List<ScheduleRow>

    @Insert
    suspend fun insert(row: ScheduleRow): Long

    @Update
    suspend fun update(row: ScheduleRow)

    @Insert
    suspend fun insertEvent(row: ScheduleEventRow)
}

@Database(entities = [ScheduleRow::class, ScheduleEventRow::class, ContactAlias::class, ResolutionRecord::class, CallObservation::class, RecordingRow::class, CatalogImport::class, HistoryEntry::class, ReferenceRow::class, ScheduledAttemptRow::class], autoMigrations = [androidx.room.AutoMigration(from = 1, to = 2), androidx.room.AutoMigration(from = 2, to = 3), androidx.room.AutoMigration(from = 3, to = 4), androidx.room.AutoMigration(from = 4, to = 5), androidx.room.AutoMigration(from = 5, to = 6), androidx.room.AutoMigration(from = 6, to = 7), androidx.room.AutoMigration(from = 7, to = 8)], version = 8, exportSchema = true)
internal abstract class ScheduleDatabase : RoomDatabase() {
    abstract fun attempts(): ScheduledAttemptDao
    abstract fun references(): ReferenceLibraryDao
    abstract fun callIndex(): CallHistoryIndex
    abstract fun history(): HistoryDao
    abstract fun resolution(): ResolutionDao
    abstract fun schedules(): ScheduleDao

    companion object {
        const val NAME = "scheduled-calls.db"
    }
}
