package com.kanhaji.vaani.data.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.kanhaji.vaani.domain.library.ReferenceAccessException
import com.kanhaji.vaani.domain.library.ReferenceImport

internal fun readChapterFolder(resolver: ContentResolver, folder: Uri): List<Uri> {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
    val chapters = resolver.query(children, columns, null, null, null)?.use { cursor ->
        buildList<Uri> {
            while (cursor.moveToNext()) {
                val name = cursor.getString(1) ?: continue
                if (cursor.getString(2) != Document.MIME_TYPE_DIR && ReferenceImport.supportsName(name)) {
                    add(DocumentsContract.buildDocumentUriUsingTree(folder, cursor.getString(0)))
                }
            }
        }
    } ?: throw ReferenceAccessException("Could not read the selected folder.")
    if (chapters.isEmpty()) throw ReferenceAccessException("No Markdown or text chapters were found in this folder.")
    return chapters.distinct()
}
