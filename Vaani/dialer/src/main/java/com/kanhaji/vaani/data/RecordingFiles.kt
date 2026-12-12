package com.kanhaji.vaani.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.kanhaji.vaani.domain.CallRecordingNaming
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import java.io.FileNotFoundException

internal class RecordingFiles(private val context: Context) {
    val directory = File(context.filesDir, "call_recordings")
    private val resolver = context.contentResolver

    fun row(record: SavedCallRecording): RecordingRow {
        if (record.filePath.startsWith("content://")) return RecordingRow(record, storage = "document")
        val file = File(record.filePath)
        if (file.canonicalFile.parentFile != directory.canonicalFile) return RecordingRow(record, storage = "legacy")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".recordings", file)
        return RecordingRow(record.copy(filePath = uri.toString()), storage = "private")
    }

    fun createDocument(tree: Uri, recording: SavedCallRecording): Uri {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return requireNotNull(DocumentsContract.createDocument(resolver, parent, "audio/mp4", CallRecordingNaming.buildBaseFileName(recording)))
    }

    fun export(source: File, uri: Uri) {
        val size = source.length()
        require(size > 0)
        val copied = requireNotNull(resolver.openOutputStream(uri, "wt")).use { out ->
            source.inputStream().use { it.copyTo(out) }
        }
        require(copied == size)
        resolver.openFileDescriptor(uri, "r")?.use { require(it.statSize == -1L || it.statSize == size) }
    }

    fun status(row: RecordingRow): String? {
        if (row.storage == "private") return if (localFile(row).isFile) null else "File missing"
        if (row.storage == "legacy") return "File unavailable"
        return try {
            resolver.query(Uri.parse(row.recording.filePath), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null, null, null).let { cursor ->
                if (cursor == null) "Storage unavailable" else cursor.use { if (it.moveToFirst()) null else "File missing" }
            }
        } catch (_: SecurityException) { "Folder access needed" }
        catch (_: FileNotFoundException) { "File missing" }
        catch (_: Exception) { "Storage unavailable" }
    }

    fun localFile(row: RecordingRow) = File(directory, Uri.parse(row.recording.filePath).lastPathSegment.orEmpty())

    fun delete(row: RecordingRow): Boolean = runCatching {
        when (row.storage) {
            "private" -> localFile(row).let { file -> !file.exists() || file.delete() }
            "document" -> deleteDocument(row.recording.filePath)
            else -> !File(row.recording.filePath).exists()
        }
    }.getOrDefault(false)

    fun deleteDocument(address: String): Boolean = try {
        DocumentsContract.deleteDocument(resolver, Uri.parse(address))
    } catch (_: FileNotFoundException) { true } catch (_: Exception) { false }
}
