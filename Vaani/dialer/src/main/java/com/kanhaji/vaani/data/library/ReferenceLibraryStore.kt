package com.kanhaji.vaani.data.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.kanhaji.vaani.domain.library.*
import com.kanhaji.vaani.model.GeminiConfig
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ReferenceLibraryStore(
    private val dao: ReferenceLibraryDao,
    private val resolver: ContentResolver
) {
    val documents = dao.observe()

    suspend fun listChapters(folder: Uri): List<Uri> = withContext(Dispatchers.IO) {
        readChapterFolder(resolver, folder)
    }

    suspend fun importBook(name: String, selection: ReferenceBookSelection<Uri>, replacing: String?) {
        val identities = ReferenceBookSelection(
            selection.index?.let(::documentIdentity),
            selection.chapters.map(::documentIdentity)
        )
        identities.error?.let { throw ReferenceAccessException(it) }
        val index = read(requireNotNull(selection.index))
        val book = replacing ?: name.trim().ifBlank { index.title }.take(ReferenceLibrary.MAX_BOOK)
        val chapters = selection.chapters.distinctBy(::documentIdentity).map { read(it) }
        val rows = (listOf(index.copy(book = book, bookIndex = true)) +
            chapters.map { it.copy(book = book, bookIndex = false) }).map { it.toRow() }
        if (replacing == null) dao.addBook(book, rows) else dao.replaceBook(book, rows)
    }

    private fun documentIdentity(uri: Uri): String {
        if (!DocumentsContract.isTreeUri(uri)) return uri.toString()
        return DocumentsContract.buildDocumentUri(uri.authority, DocumentsContract.getDocumentId(uri)).toString()
    }

    private suspend fun read(uri: Uri): ReferenceDocument = withContext(Dispatchers.IO) {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: throw ReferenceAccessException("The selected file has no name.")
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(ReferenceLibrary.MAX_FILE_BYTES + 1)
            var length = 0
            while (length < buffer.size) {
                val count = input.read(buffer, length, buffer.size - length)
                if (count <= 0) break
                length += count
            }
            buffer.copyOf(length)
        }
            ?: throw ReferenceAccessException("Could not open the selected file.")
        try {
            ReferenceImport.parse(name, bytes, UUID.randomUUID().toString(), System.currentTimeMillis())
        } catch (error: ReferenceAccessException) {
            throw ReferenceAccessException("$name — ${error.message}")
        }
    }

    suspend fun forCalls(config: GeminiConfig): CallReferences {
        if (!ReferenceLibrary.supports(config.modelId, config.thinkingLevel) || config.callReferenceIds.isEmpty()) {
            return SessionReferences(emptyList())
        }
        return try {
            snapshot(config.callReferenceIds)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            android.util.Log.w("VaaniReference", "Call references unavailable. Review the saved selection.")
            SessionReferences(emptyList())
        }
    }

    suspend fun snapshot(ids: Set<String>): SessionReferences {
        if (ids.isEmpty()) return SessionReferences(emptyList())
        if (ids.size > ReferenceLibrary.MAX_INDEX_BYTES / 38) {
            throw ReferenceAccessException("Select fewer reference books to fit the session index.")
        }
        val rows = dao.selected(ids.toList()).associateBy { it.id }
        return SessionReferences(ids.sorted().map { id ->
            rows[id]?.toDocument() ?: throw ReferenceAccessException("A selected book changed. Choose your books again.")
        })
    }

    suspend fun get(id: String) = dao.get(id)?.toDocument()
    suspend fun save(doc: ReferenceDocument) = dao.save(doc.toRow())
    suspend fun remove(id: String) = dao.remove(id)
    suspend fun removeBook(book: String) = dao.removeBook(book)

    private fun ReferenceDocument.toRow() =
        ReferenceRow(id, title.trim(), summary.trim(), body, importedAt, book, bookIndex)
}
