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
    val status: String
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

    @Query("SELECT * FROM scheduled_calls WHERE status IN ('AUTO_PENDING', 'PENDING', 'DUE') ORDER BY draft_startsAt, id")
    suspend fun openSchedules(): List<ScheduleRow>

    @Insert
    suspend fun insert(row: ScheduleRow): Long

    @Update
    suspend fun update(row: ScheduleRow)

    @Insert
    suspend fun insertEvent(row: ScheduleEventRow)
}

@Database(entities = [ScheduleRow::class, ScheduleEventRow::class, ContactAlias::class, ResolutionRecord::class, CallObservation::class, RecordingRow::class, CatalogImport::class, HistoryEntry::class, ReferenceRow::class], autoMigrations = [androidx.room.AutoMigration(from = 1, to = 2), androidx.room.AutoMigration(from = 2, to = 3), androidx.room.AutoMigration(from = 3, to = 4), androidx.room.AutoMigration(from = 4, to = 5), androidx.room.AutoMigration(from = 5, to = 6)], version = 6, exportSchema = true)
internal abstract class ScheduleDatabase : RoomDatabase() {
    abstract fun references(): ReferenceLibraryDao
    abstract fun callIndex(): CallHistoryIndex
    abstract fun history(): HistoryDao
    abstract fun resolution(): ResolutionDao
    abstract fun schedules(): ScheduleDao

    companion object {
        const val NAME = "scheduled-calls.db"
    }
}
