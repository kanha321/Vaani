package com.kanhaji.vaani.data

import androidx.room.*
import com.kanhaji.vaani.model.SavedCallRecording
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recordings", primaryKeys = ["id"], indices = [Index("startedAtMs"), Index("callId"), Index("providerId")])
internal data class RecordingRow(
    @Embedded val recording: SavedCallRecording,
    val providerId: Long? = null,
    val storage: String,
    val operation: String = "ready", val pendingUri: String? = null, val stagingPath: String? = null
)

@Entity(tableName = "catalog_import")
internal data class CatalogImport(@PrimaryKey val name: String)

@Entity(tableName = "call_observations", indices = [Index("created"), Index("providerId")])
internal data class CallObservation(
    @PrimaryKey val identity: String, val created: Long, val number: String, val account: String,
    val outgoing: Boolean, val fromStart: Boolean, val connected: Boolean, val cause: Int, val failure: String?,
    val providerId: Long? = null
)

internal data class UnlinkedRecording(val id: String, val number: String, val callId: String)

@Dao
internal interface HistoryDao {
    @Query("SELECT * FROM recordings ORDER BY startedAtMs DESC, id DESC")
    fun recordings(): Flow<List<RecordingRow>>
    @Query("SELECT COUNT(*) FROM recordings") fun count(): Flow<Int>
    @Query("SELECT * FROM recordings ORDER BY startedAtMs DESC, id DESC LIMIT :limit")
    fun page(limit: Int): Flow<List<RecordingRow>>
    @Query("SELECT COUNT(*) FROM recordings WHERE startedAtMs > (SELECT startedAtMs FROM recordings WHERE id=:id) OR (startedAtMs = (SELECT startedAtMs FROM recordings WHERE id=:id) AND id >= :id)")
    suspend fun position(id: String): Int
    @Query("SELECT * FROM recordings WHERE providerId IN (:ids) ORDER BY startedAtMs")
    fun attachments(ids: List<Long>): Flow<List<RecordingRow>>
    @Query("SELECT providerId FROM call_observations WHERE created=:at AND number=:number AND providerId IS NOT NULL")
    suspend fun linked(at: Long, number: String): List<Long>
    @Query("SELECT id,number,callId FROM recordings WHERE providerId IS NULL") suspend fun unlinked(): List<UnlinkedRecording>
    @Query("UPDATE recordings SET providerId=:provider WHERE id=:id") suspend fun bindRecording(id: String, provider: Long)
    @Query("SELECT * FROM recordings WHERE id=:id") suspend fun recording(id: String): RecordingRow?
    @Query("SELECT * FROM recordings") suspend fun all(): List<RecordingRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(row: RecordingRow)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAll(rows: List<RecordingRow>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun importRows(rows: List<RecordingRow>)
    @Query("DELETE FROM recordings WHERE id=:id") suspend fun remove(id: String)
    @Query("SELECT EXISTS(SELECT 1 FROM catalog_import WHERE name='json')") suspend fun imported(): Boolean
    @Insert suspend fun mark(marker: CatalogImport)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun observeCall(row: CallObservation)
    @Query("SELECT * FROM call_observations") suspend fun observations(): List<CallObservation>
    @Query("UPDATE call_observations SET providerId=:id WHERE identity=:identity")
    suspend fun bind(identity: String, id: Long)
    @Query("UPDATE recordings SET providerId=:id WHERE callId=:callId AND number=:number AND providerId IS NULL")
    suspend fun link(callId: String, number: String, id: Long)
}
