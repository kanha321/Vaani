package com.kanhaji.vaani.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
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

    fun createDocument(
        tree: Uri,
        recording: SavedCallRecording,
        displayName: String = CallRecordingNaming.buildBaseFileName(recording)
    ): Uri {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return requireNotNull(DocumentsContract.createDocument(resolver, parent, "audio/mp4", displayName))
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

    fun sourceIdentity(row: RecordingRow): String = when (row.storage) {
        "private" -> "file:${localFile(row).absolutePath}"
        "legacy" -> "file:${File(row.recording.filePath).absolutePath}"
        "document" -> "document:${row.recording.filePath}"
        else -> error("Unsupported recording storage: ${row.storage}")
    }

    fun sourceFile(row: RecordingRow): File? = when (row.storage) {
        "private" -> localFile(row)
        "legacy" -> File(row.recording.filePath)
        else -> null
    }

    fun sourceDisplayName(row: RecordingRow): String {
        sourceFile(row)?.let { return it.name }
        val source = Uri.parse(row.recording.filePath)
        val name = resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        return name?.takeIf(String::isNotBlank)
            ?: "${CallRecordingNaming.buildBaseFileName(row.recording)}_${row.recording.id.take(8)}.m4a"
    }

    fun copyToDocument(row: RecordingRow, destination: Uri): Long {
        val source = when (row.storage) {
            "private" -> localFile(row).inputStream()
            "legacy" -> File(row.recording.filePath).inputStream()
            "document" -> requireNotNull(resolver.openInputStream(Uri.parse(row.recording.filePath)))
            else -> error("Unsupported recording storage: ${row.storage}")
        }
        val expectedSize = sourceFile(row)?.length() ?: -1L
        val copied = source.use { input ->
            requireNotNull(resolver.openOutputStream(destination, "wt")).use(input::copyTo)
        }
        require(copied > 0L) { "Recording source is empty" }
        require(expectedSize < 0L || expectedSize == copied) { "Recording copy size did not match its source" }
        val destinationSize = resolver.query(
            destination,
            arrayOf(DocumentsContract.Document.COLUMN_SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
        } ?: -1L
        require(destinationSize < 0L || destinationSize == copied) { "Recording copy size did not match its destination" }
        return copied
    }

    fun isInFolder(documentAddress: String, folderAddress: String): Boolean = runCatching {
        val document = Uri.parse(documentAddress)
        val tree = Uri.parse(folderAddress)
        if (document.authority != tree.authority) return@runCatching false
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val documentId = DocumentsContract.getDocumentId(document)
        if (documentId == treeId || documentId.startsWith("$treeId/")) return@runCatching true
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
        val child = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
        DocumentsContract.isChildDocument(resolver, parent, child)
    }.getOrDefault(false)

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
        val uri = Uri.parse(address)
        DocumentsContract.deleteDocument(resolver, uri) || !documentExists(uri)
    } catch (_: FileNotFoundException) { true } catch (_: Exception) { false }

    private fun documentExists(uri: Uri): Boolean =
        resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use {
            it.moveToFirst()
        } ?: true
}
