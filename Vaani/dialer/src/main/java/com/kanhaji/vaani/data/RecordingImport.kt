package com.kanhaji.vaani.data

import android.content.Context
import androidx.room.withTransaction
import com.kanhaji.vaani.data.scheduling.ScheduleDatabase
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import kotlinx.serialization.json.Json

internal suspend fun importRecordings(context: Context, db: ScheduleDatabase, files: RecordingFiles) {
    val dao = db.history()
    if (dao.imported()) return
    val index = File(context.filesDir, "vaani_call_recordings.json")
    val entries = legacyRecordings(index, files.directory)
    val rows = entries.map(files::row)
    db.withTransaction {
        if (!dao.imported()) {
            dao.importRows(rows)
            dao.mark(CatalogImport("json"))
        }
    }
}

internal fun legacyRecordings(index: File, directory: File): List<SavedCallRecording> {
    val indexed = if (index.exists()) Json { ignoreUnknownKeys = true }
        .decodeFromString<List<SavedCallRecording>>(index.readText().ifBlank { "[]" }) else emptyList()
    val ids = indexed.mapTo(mutableSetOf()) { it.id }
    val restored = directory.listFiles().orEmpty().mapNotNull { file ->
        if (!file.isFile || !file.name.startsWith("call_") || file.extension != "m4a" || file.length() == 0L) return@mapNotNull null
        val id = file.nameWithoutExtension.removePrefix("call_")
        if (id in ids) return@mapNotNull null
        SavedCallRecording(id, "", "", null, file.lastModified(), file.lastModified(), 0L, file.absolutePath, file.length())
    }
    return (indexed + restored).distinctBy { it.id }
}
