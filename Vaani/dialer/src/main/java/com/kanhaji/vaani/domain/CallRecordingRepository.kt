package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface CallAudioFileWriter {
    fun start(outputFile: File)
    fun writePcm16k(pcm16k: ByteArray)
    fun finish(keepFile: Boolean): Boolean
}

interface CallRecordingStorageBridge {
    fun finalizeFile(localFile: File, recording: SavedCallRecording): SavedCallRecording
    fun exists(filePath: String): Boolean
    fun delete(filePath: String)

    object LocalOnly : CallRecordingStorageBridge {
        override fun finalizeFile(localFile: File, recording: SavedCallRecording): SavedCallRecording = recording
        override fun exists(filePath: String): Boolean = File(filePath).exists()
        override fun delete(filePath: String) { runCatching { File(filePath).delete() } }
    }
}

interface CallRecordingRepository {
    suspend fun awaitLoaded() = Unit
    val isLoading: Flow<Boolean> get() = flowOf(false)
    val recordings: StateFlow<List<SavedCallRecording>>
    fun createOutputFile(sessionId: String): File
    suspend fun saveRecording(recording: SavedCallRecording)
    suspend fun deleteRecording(recordingId: String)
    suspend fun clearAll()

    object NoOp : CallRecordingRepository {
        private val empty = MutableStateFlow<List<SavedCallRecording>>(emptyList())
        override val recordings: StateFlow<List<SavedCallRecording>> = empty.asStateFlow()
        override fun createOutputFile(sessionId: String): File = File("/dev/null")
        override suspend fun saveRecording(recording: SavedCallRecording) = Unit
        override suspend fun deleteRecording(recordingId: String) = Unit
        override suspend fun clearAll() = Unit
    }
}

object RecordingMatcher {
    fun findForCall(entry: CallLogEntry, recordings: List<SavedCallRecording>): SavedCallRecording? =
        CallArtifactMatcher.findForCall(entry, recordings, { it.number }, { it.startedAtMs })

    fun matchEntries(entries: List<CallLogEntry>, recordings: List<SavedCallRecording>): Map<Long, SavedCallRecording> =
        CallArtifactMatcher.matchEntries(entries, recordings, { it.number }, { it.startedAtMs })
}
