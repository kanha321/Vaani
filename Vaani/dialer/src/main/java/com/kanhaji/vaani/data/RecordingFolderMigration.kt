package com.kanhaji.vaani.data

import android.net.Uri
import android.util.Log
import java.io.File
import kotlinx.coroutines.CancellationException

internal data class RecordingFolderMigrationResult(val moved: Int, val failed: Int)

internal object RecordingMigrationPlan {
    fun groups(rows: List<RecordingRow>, sourceIdentity: (RecordingRow) -> String): List<List<RecordingRow>> =
        rows.groupBy(sourceIdentity).values.toList()
}

internal class RecordingFolderMigration(
    private val files: RecordingFiles,
    private val dao: HistoryDao
) {
    suspend fun recover(row: RecordingRow) {
        when (row.operation) {
            "migration_copying", "migration_copy_failed" -> {
                val removed = row.pendingUri == null || files.deleteDocument(row.pendingUri)
                dao.put(row.copy(
                    operation = if (removed) "ready" else "migration_copy_failed",
                    pendingUri = if (removed) null else row.pendingUri
                ))
            }
            "migration_cleanup_file", "migration_cleanup_file_failed",
            "migration_cleanup_document", "migration_cleanup_document_failed" -> finishSourceCleanup(listOf(row))
        }
    }

    suspend fun migrate(folder: Uri): RecordingFolderMigrationResult {
        val eligible = dao.all().filter { it.operation == "ready" || it.operation == "migration_failed" }
        val groups = RecordingMigrationPlan.groups(eligible, files::sourceIdentity)
        var moved = 0
        var failed = 0
        groups.forEach { group ->
            val first = group.first()
            if (first.storage == "document" && files.isInFolder(first.recording.filePath, folder.toString())) {
                dao.putAll(group.map { it.copy(operation = "ready", pendingUri = null, stagingPath = null) })
            } else if (migrateGroup(group, folder)) {
                moved++
            } else {
                failed++
            }
        }
        return RecordingFolderMigrationResult(moved, failed)
    }

    fun status(row: RecordingRow): String? = when (row.operation) {
        "delete_failed" -> "Deletion failed"
        "migration_failed", "migration_copy_failed" -> "Could not move recording; original kept"
        "migration_cleanup_file_failed", "migration_cleanup_document_failed" ->
            "Moved, but the original copy could not be removed"
        else -> files.status(row)
    }

    private suspend fun migrateGroup(group: List<RecordingRow>, folder: Uri): Boolean {
        val source = group.first()
        val destination = try {
            files.createDocument(folder, source.recording, files.sourceDisplayName(source))
        } catch (failure: Exception) {
            recordCopyFailure(group, null, failure)
            return false
        }
        val copying = group.map { it.copy(operation = "migration_copying", pendingUri = destination.toString()) }
        val copiedBytes = try {
            dao.putAll(copying)
            files.copyToDocument(source, destination)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            recordCopyFailure(group, destination, failure)
            return false
        }
        val isDocumentSource = source.storage == "document"
        val cleanupOperation = if (isDocumentSource) "migration_cleanup_document" else "migration_cleanup_file"
        val committed = group.map { row ->
            val sourceFile = files.sourceFile(row)
            row.copy(
                recording = row.recording.copy(filePath = destination.toString(), sizeBytes = copiedBytes),
                storage = "document",
                operation = cleanupOperation,
                pendingUri = if (isDocumentSource) row.recording.filePath else null,
                stagingPath = sourceFile?.absolutePath
            )
        }
        dao.putAll(committed)
        return finishSourceCleanup(committed)
    }

    private suspend fun recordCopyFailure(
        originalRows: List<RecordingRow>,
        destination: Uri?,
        failure: Exception
    ) {
        val removed = destination == null || files.deleteDocument(destination.toString())
        val failedRows = if (removed) {
            originalRows.map { it.copy(operation = "migration_failed", pendingUri = null, stagingPath = null) }
        } else {
            originalRows.map {
                it.copy(operation = "migration_copy_failed", pendingUri = destination.toString())
            }
        }
        dao.putAll(failedRows)
        Log.e(TAG, "Could not copy ${originalRows.size} recording entries to the selected folder", failure)
    }

    private suspend fun finishSourceCleanup(rows: List<RecordingRow>): Boolean {
        val source = rows.first()
        val removed = when {
            source.operation.startsWith("migration_cleanup_file") -> source.stagingPath
                ?.let(::File)
                ?.let { !it.exists() || it.delete() } ?: true
            source.operation.startsWith("migration_cleanup_document") ->
                source.pendingUri?.let(files::deleteDocument) ?: true
            else -> true
        }
        val updated = rows.map { row ->
            if (removed) row.copy(operation = "ready", pendingUri = null, stagingPath = null)
            else row.copy(operation = failedCleanupOperation(row.operation))
        }
        dao.putAll(updated)
        if (!removed) Log.e(TAG, "Could not remove the original source for ${rows.size} recording entries")
        return removed
    }

    private fun failedCleanupOperation(operation: String): String = when (operation) {
        "migration_cleanup_file" -> "migration_cleanup_file_failed"
        "migration_cleanup_document" -> "migration_cleanup_document_failed"
        else -> operation
    }

    private companion object {
        const val TAG = "VaaniRecordings"
    }
}
