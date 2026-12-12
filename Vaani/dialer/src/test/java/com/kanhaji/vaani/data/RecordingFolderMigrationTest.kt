package com.kanhaji.vaani.data

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SavedCallRecording
import org.junit.Test

class RecordingFolderMigrationTest {
    @Test
    fun groups_sharedSourcePath_groupsRowsForOneCopy() {
        val shared = row("one", "/recordings/shared.m4a")
        val duplicate = row("two", "/recordings/shared.m4a")
        val separate = row("three", "/recordings/separate.m4a")

        val groups = RecordingMigrationPlan.groups(listOf(shared, duplicate, separate)) {
            it.recording.filePath
        }

        assertThat(groups.map { it.size }).containsExactly(2, 1)
        assertThat(groups.flatten()).containsExactly(shared, duplicate, separate)
    }

    private fun row(id: String, path: String) = RecordingRow(
        recording = SavedCallRecording(id, "", "", null, 0, 0, 1, path, 1),
        storage = "private"
    )
}
