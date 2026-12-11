package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.SavedCallRecording
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pure helpers for human-readable recording folder labels and safe output filenames. */
object CallRecordingNaming {
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"

    fun buildBaseFileName(recording: SavedCallRecording): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(recording.startedAtMs))
        val rawCaller = recording.contactName?.takeIf { it.isNotBlank() }
            ?: recording.number.takeIf { it.isNotBlank() }
            ?: "unknown"
        val cleanCaller = rawCaller.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .ifEmpty { "call" }
            .take(40)
        val suffix = if (recording.includesGemini) "_AI" else ""
        return "${stamp}_${cleanCaller}$suffix"
    }

    fun formatRecordingDirDisplay(uriString: String?): String {
        val raw = uriString?.trim()?.takeIf { it.isNotEmpty() } ?: return "App private storage (default)"
        if (raw.startsWith("file://")) return raw.removePrefix("file://")
        if (!raw.startsWith("content://")) return raw

        val withoutScheme = raw.removePrefix("content://")
        val authority = withoutScheme.substringBefore('/', "")
        val pathPart = withoutScheme.substringAfter('/', "")
        val segments = pathPart.split('/').filter { it.isNotEmpty() }
        val rawDocId = when {
            segments.size >= 4 && segments[0] == "tree" && segments[2] == "document" -> segments[3]
            segments.size >= 2 && (segments[0] == "tree" || segments[0] == "document") -> segments[1]
            else -> return raw
        }
        val decodedDoc = runCatching { URLDecoder.decode(rawDocId, StandardCharsets.UTF_8.name()) }
            .getOrDefault(rawDocId)

        return when (authority) {
            EXTERNAL_STORAGE_AUTHORITY -> formatExternalStorageDocId(decodedDoc)
            DOWNLOADS_AUTHORITY -> "Downloads ($decodedDoc)"
            else -> "[$authority] $decodedDoc"
        }
    }

    private fun formatExternalStorageDocId(docId: String): String {
        val volume = docId.substringBefore(':', docId)
        val relPath = docId.substringAfter(':', "").trim('/')
        val rootLabel = if (volume.equals("primary", ignoreCase = true)) "Internal storage" else "Storage ($volume)"
        return if (relPath.isEmpty()) rootLabel else "$rootLabel / ${relPath.replace("/", " / ")}"
    }
}
