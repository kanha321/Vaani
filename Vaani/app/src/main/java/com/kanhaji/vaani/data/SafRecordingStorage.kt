package com.kanhaji.vaani.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.kanhaji.vaani.domain.CallRecordingNaming
import com.kanhaji.vaani.domain.CallRecordingStorageBridge
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import java.io.FileOutputStream

/** Manages SAF folder permissions, document creation/export, and lifecycle operations for recordings. */
object SafRecordingStorage {
    private const val RW_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun takeFolderPermission(context: Context, newTreeUri: Uri, oldTreeUriString: String?): Boolean {
        val resolver = context.contentResolver
        if (runCatching { resolver.takePersistableUriPermission(newTreeUri, RW_FLAGS) }.isFailure) {
            return false
        }
        val oldUri = oldTreeUriString?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (oldUri != null && oldUri != newTreeUri) {
            runCatching { resolver.releasePersistableUriPermission(oldUri, RW_FLAGS) }
        }
        return true
    }

    fun releaseFolderPermission(context: Context, oldTreeUriString: String?) {
        val oldUri = oldTreeUriString?.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return
        runCatching { context.contentResolver.releasePersistableUriPermission(oldUri, RW_FLAGS) }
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

    fun exportM4aToTree(
        context: Context,
        treeUriString: String,
        localFile: File,
        recording: SavedCallRecording,
        logger: GeminiLogger
    ): SavedCallRecording? {
        val treeUri = Uri.parse(treeUriString)
        val resolver = context.contentResolver
        val hasPerm = resolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPerm) {
            logger.w(VaaniConstants.TAG_TELECOM, "Recording folder permission missing; keeping internal file")
            return null
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val baseName = CallRecordingNaming.buildBaseFileName(recording)
        val docUri = runCatching {
            DocumentsContract.createDocument(resolver, parentUri, "audio/mp4", baseName)
        }.getOrNull() ?: return null

        return runCatching {
            var copied = 0L
            resolver.openOutputStream(docUri, "wt")?.use { out ->
                localFile.inputStream().use { input -> copied = input.copyTo(out) }
                out.flush()
                (out as? FileOutputStream)?.fd?.sync()
            } ?: error("Unable to open SAF output stream")
            require(copied > 0L) { "Exported audio is empty" }
            localFile.delete()
            recording.copy(filePath = docUri.toString(), sizeBytes = copied)
        }.onFailure { err ->
            logger.w(VaaniConstants.TAG_TELECOM, "Recording export to folder failed: ${err.message}", err)
            runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
        }.getOrNull()
    }
}

class AndroidCallRecordingStorageBridge(
    private val context: Context,
    private val settingsRepository: GeminiSettingsRepository,
    private val logger: GeminiLogger = GeminiLogger.NoOp
) : CallRecordingStorageBridge {

    override fun finalizeFile(localFile: File, recording: SavedCallRecording): SavedCallRecording {
        val treeUri = settingsRepository.config.value.recordingDirUri?.takeIf { it.isNotBlank() } ?: return recording
        return SafRecordingStorage.exportM4aToTree(context, treeUri, localFile, recording, logger) ?: recording
    }

    override fun exists(filePath: String): Boolean {
        if (!filePath.startsWith("content://")) return File(filePath).exists()
        return try {
            context.contentResolver.query(
                Uri.parse(filePath),
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { it.moveToFirst() } ?: false
        } catch (_: SecurityException) {
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun delete(filePath: String) {
        if (!filePath.startsWith("content://")) {
            runCatching { File(filePath).delete() }
        } else {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(filePath)) }
        }
    }
}
