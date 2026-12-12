package com.kanhaji.vaani.data

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingImportTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun legacyRecordings_largeIndex_keepsMissingPrivateAndExternalRowsAndFindsOrphans() {
        val rows = (1..210).map {
            val path = if (it == 1) "content://provider/document/recording" else "/missing/call_$it.m4a"
            SavedCallRecording("$it", "session", "", null, 0, 0, 0, path, 10)
        }
        val index = folder.newFile("index.json").apply { writeText(Json.encodeToString(rows + rows.first())) }
        val directory = folder.newFolder("audio")
        val orphan = File(directory, "call_other.m4a").apply { writeBytes(byteArrayOf(1, 2)) }
        val imported = legacyRecordings(index, directory)
        assertThat(imported).hasSize(211)
        assertThat(imported.take(210)).containsExactlyElementsIn(rows)
        assertThat(imported.last().filePath).isEqualTo(orphan.absolutePath)
        assertThat(orphan.length()).isEqualTo(2)
    }
}
