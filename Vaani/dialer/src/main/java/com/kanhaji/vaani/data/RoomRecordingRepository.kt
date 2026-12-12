package com.kanhaji.vaani.data

import android.content.Context
import android.net.Uri
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.data.scheduling.ScheduleDatabase
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallRecordingDurationPolicy
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class RoomRecordingRepository(
    private val context: Context, private val db: ScheduleDatabase,
    dispatchers: AppDispatchers, private val settings: com.kanhaji.vaani.domain.GeminiSettingsRepository
) : CallRecordingRepository {
    private val dao = db.history()
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val lock = Mutex()
    private val files = RecordingFiles(context)
    private val folderMigration = RecordingFolderMigration(files, dao)
    private val dir = files.directory
    private val loading = MutableStateFlow(true)
    override val isLoading = loading.asStateFlow()
    private val catalogError = MutableStateFlow<String?>(null)
    override val error = catalogError.asStateFlow()
    private val initialized = scope.async {
        importRecordings(context, db, files)
        dao.all().forEach {
            when (it.operation) {
                "deleting" -> delete(it)
                "exporting" -> rollbackExport(it)
                "cleanup" -> finishExport(it)
                else -> folderMigration.recover(it)
            }
        }
        dao.all().filter { CallRecordingDurationPolicy.isKnownShortCatalogEntry(it.recording) }
            .forEach { delete(it) }
    }
    init { initialized.invokeOnCompletion { failure ->
        if (failure != null) catalogError.value = "Could not load the recording catalog. Restart vDialer to retry."
        loading.value = false
    }
        scope.launch {
            initialized.await()
            settings.config.map { it.recordingDirUri }.distinctUntilChanged().collect { folder ->
                if (folder == null) return@collect
                try {
                    lock.withLock {
                        val result = folderMigration.migrate(Uri.parse(folder))
                        if (result.failed > 0) {
                            android.util.Log.e("VaaniRecordings", "Failed to move ${result.failed} recording groups")
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    android.util.Log.e("VaaniRecordings", "Could not migrate recordings to the selected folder", failure)
                }
            }
        }
    }
    override val recordings = flow {
        try { initialized.await(); emitAll(dao.recordings().map { rows ->
            rows.map { it.recording.copy(callLogId = it.providerId, storageStatus = folderMigration.status(it)) }
        }.onEach { loading.value = false }) } finally { loading.value = false }
    }.catch { android.util.Log.e("VaaniRecordings", "Recording catalog unavailable", it) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    override fun createOutputFile(sessionId: String): File {
        dir.mkdirs()
        return File(dir, "call_${sessionId}.m4a")
    }

    private suspend fun rollbackExport(row: RecordingRow) {
        if (row.pendingUri == null || files.deleteDocument(row.pendingUri))
            dao.put(row.copy(operation = "ready", pendingUri = null))
    }

    private suspend fun finishExport(row: RecordingRow) {
        val staging = row.stagingPath?.let(::File)
        if (staging == null || !staging.exists() || staging.delete())
            dao.put(row.copy(operation = "ready", stagingPath = null))
    }

    override val count get() = dao.count()
    override fun page(limit: Int) = flow {
        initialized.await()
        emitAll(dao.page(limit).map { rows -> rows.map { row ->
            row.recording.copy(callLogId = row.providerId, storageStatus = folderMigration.status(row))
        } })
    }.catch { catalogError.value = "Could not read the recording library."; emit(emptyList()) }.flowOn(Dispatchers.IO)

    override suspend fun position(id: String): Int { initialized.await(); return dao.position(id) }

    override fun attachments(ids: List<Long>) = flow {
        initialized.await()
        if (ids.isEmpty()) emit(emptyList()) else {
            val batches = ids.distinct().chunked(800).map { dao.attachments(it) }
            emitAll(combine(batches) { pages -> pages.flatMap { rows -> rows.map { it.recording.copy(callLogId = it.providerId) } } })
        }
    }

    override suspend fun saveRecording(recording: SavedCallRecording) = withContext(scope.coroutineContext.minusKey(Job)) {
        initialized.await()
        lock.withLock {
            if (dao.recording(recording.id) != null) return@withLock
            val local = File(recording.filePath)
            val linked = recording.callId.removePrefix("call_").toLongOrNull()?.let {
                dao.linked(it, recording.number).singleOrNull()
            }
            val staged = files.row(recording).copy(providerId = linked)
            dao.put(staged)
            val folder = settings.config.value.recordingDirUri ?: return@withLock
            val document = runCatching { files.createDocument(Uri.parse(folder), recording) }.getOrNull() ?: return@withLock
            val exporting = staged.copy(operation = "exporting", pendingUri = document.toString())
            dao.put(exporting)
            if (runCatching { files.export(local, document) }.isFailure) {
                rollbackExport(exporting)
                return@withLock
            }
            val copied = staged.copy(recording = recording.copy(filePath = document.toString()), storage = "document",
                operation = "cleanup", stagingPath = local.absolutePath)
            dao.put(copied)
            finishExport(copied)
            Unit
        }
    }

    private suspend fun delete(row: RecordingRow) {
        dao.put(row.copy(operation = "deleting"))
        val success = (row.pendingUri == null || files.deleteDocument(row.pendingUri)) && files.delete(row)
        if (success) dao.remove(row.recording.id) else dao.put(row.copy(operation = "delete_failed"))
    }

    override suspend fun deleteRecording(recordingId: String) = withContext(Dispatchers.IO) {
        initialized.await()
        lock.withLock { dao.recording(recordingId)?.let { delete(it) }; Unit }
    }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        initialized.await()
        lock.withLock { dao.all().forEach { delete(it) } }
    }
}
