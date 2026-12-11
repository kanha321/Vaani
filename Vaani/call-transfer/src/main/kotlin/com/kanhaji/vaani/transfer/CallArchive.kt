package com.kanhaji.vaani.transfer

import android.content.ContentResolver
import android.net.Uri
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class CallArchiveManifest(
    val version: Int,
    val recordings: List<SavedCallRecording>,
    val transcripts: List<SavedCallTranscript>,
    val missingRecordings: Int,
    val dialer: TransferDialerSettings,
    val appearance: TransferAppearance
)

internal object CallArchive {
    private const val VERSION = 1
    private const val INDEX = "manifest.json"
    private const val MAX_INDEX = 16L * 1024 * 1024
    private const val MAX_AUDIO = 256L * 1024 * 1024
    private const val MAX_ARCHIVE = 2L * 1024 * 1024 * 1024
    const val MAX_RECORDINGS = 200
    const val MAX_TRANSCRIPTS = 100
    private val idFormat = Regex("[a-zA-Z0-9_-]{1,128}")
    private val audioName = Regex("recording-[0-9]{1,3}\\.m4a")

    fun export(
        destination: OutputStream,
        resolver: ContentResolver,
        recordings: List<SavedCallRecording>,
        transcripts: List<SavedCallTranscript>,
        dialer: TransferDialerSettings,
        appearance: TransferAppearance
    ): Int {
        val copied = mutableListOf<SavedCallRecording>()
        var total = 0L
        ZipOutputStream(destination.buffered()).use { zip ->
            recordings.forEach { recording ->
                val stream = runCatching { openAudio(resolver, recording.filePath) }.getOrNull() ?: return@forEach
                val name = "recording-${copied.size}.m4a"
                val size = stream.use {
                    zip.putNextEntry(ZipEntry(name))
                    val count = copy(it, zip, minOf(MAX_AUDIO, MAX_ARCHIVE - total))
                    total += count
                    zip.closeEntry()
                    count
                }
                copied.add(recording.copy(filePath = name, sizeBytes = size))
            }
            zip.putNextEntry(ZipEntry(INDEX))
            zip.write(Json.encodeToString(CallArchiveManifest(
                VERSION, copied, transcripts, recordings.size - copied.size, dialer, appearance
            )).toByteArray())
            zip.closeEntry()
        }
        return recordings.size - copied.size
    }

    fun stage(source: InputStream, directory: File): CallArchiveManifest {
        val files = mutableMapOf<String, Long>()
        var manifest: CallArchiveManifest? = null
        var total = 0L
        ZipInputStream(source.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                require(!entry.isDirectory)
                when {
                    name == INDEX -> {
                        require(manifest == null)
                        val buffer = java.io.ByteArrayOutputStream()
                        copy(zip, buffer, MAX_INDEX)
                        manifest = Json.decodeFromString<CallArchiveManifest>(buffer.toString(Charsets.UTF_8.name()))
                    }
                    audioName.matches(name) -> {
                        require(name !in files && files.size < MAX_RECORDINGS)
                        val size = File(directory, name).outputStream().use { copy(zip, it, minOf(MAX_AUDIO, MAX_ARCHIVE - total)) }
                        total += size
                        files[name] = size
                    }
                    else -> error("Unrecognized archive entry")
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val result = requireNotNull(manifest)
        require(result.version == VERSION && result.missingRecordings in 0..MAX_RECORDINGS)
        require(result.transcripts.size <= MAX_TRANSCRIPTS)
        val recordings = result.recordings
        require(recordings.map { it.id }.distinct().size == recordings.size)
        require(result.transcripts.map { it.sessionId }.distinct().size == result.transcripts.size)
        require(recordings.all { idFormat.matches(it.id) && files[it.filePath] == it.sizeBytes && it.sizeBytes > 0 })
        require(recordings.size == files.size && recordings.map { it.filePath }.toSet() == files.keys)
        return result
    }

    private fun openAudio(resolver: ContentResolver, path: String): InputStream? =
        if (path.startsWith("content://")) resolver.openInputStream(Uri.parse(path)) else File(path).inputStream()

    private fun copy(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var bytes = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return bytes
            bytes += read
            require(bytes <= maxBytes) { "Archive entry is too large" }
            output.write(buffer, 0, read)
        }
    }
}
