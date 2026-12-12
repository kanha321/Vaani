package com.kanhaji.vaani.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** Manages SAF folder permissions, document creation/export, and lifecycle operations for recordings. */
object SafRecordingStorage {
    private const val RW_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun takeFolderPermission(context: Context, newTreeUri: Uri): Boolean {
        val resolver = context.contentResolver
        if (runCatching { resolver.takePersistableUriPermission(newTreeUri, RW_FLAGS) }.isFailure) {
            return false
        }
        return true
    }

    fun openFolderIntent(treeUriString: String): Intent? {
        val treeUri = Uri.parse(treeUriString)
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val docUri = DocumentsContract.buildDocumentUri(treeUri.authority, docId)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

}
