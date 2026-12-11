package com.kanhaji.vaani.transfer

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.feature.settings.domain.model.ThemeSettings
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CallArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    private val recording = SavedCallRecording(
        "sample", "call", "+14155550137", null, 0, 3000, 3, "recording-0.m4a", 4
    )
    private val manifest = CallArchiveManifest(
        1, listOf(recording), emptyList(), 0, TransferDialerSettings(GeminiConfig()),
        TransferAppearance(ThemeSettings())
    )

    @Test
    fun stage_matchingArchive_stagesAudioAndPreservesMetadata() {
        val audio = byteArrayOf(1, 2, 3, 4)
        val source = archive("recording-0.m4a" to audio, "manifest.json" to Json.encodeToString(manifest).toByteArray())
        val output = folder.newFolder()

        val restored = CallArchive.stage(source, output)

        assertThat(restored).isEqualTo(manifest)
        assertThat(output.resolve(recording.filePath).readBytes()).isEqualTo(audio)
    }

    @Test(expected = IllegalArgumentException::class)
    fun stage_recordingSizeMismatch_rejectsArchive() {
        val source = archive("recording-0.m4a" to byteArrayOf(1),
            "manifest.json" to Json.encodeToString(manifest).toByteArray())

        CallArchive.stage(source, folder.newFolder())
    }

    @Test(expected = IllegalStateException::class)
    fun stage_entryOutsideArchiveDirectory_rejectsArchive() {
        CallArchive.stage(archive("../outside.m4a" to byteArrayOf(1)), folder.newFolder())
    }

    private fun archive(vararg entries: Pair<String, ByteArray>): ByteArrayInputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(bytes.toByteArray())
    }
}
