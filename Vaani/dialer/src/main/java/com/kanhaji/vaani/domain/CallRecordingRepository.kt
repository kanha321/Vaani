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
    fun writePcm16k(pcm16k: ByteArray): Long
    fun finish(keepFile: Boolean): Boolean
}

interface CallRecordingRepository {
    val error: Flow<String?> get() = flowOf(null)
    val count: Flow<Int> get() = kotlinx.coroutines.flow.combine(recordings, flowOf(Unit)) { rows, _ -> rows.size }
    fun page(limit: Int): Flow<List<SavedCallRecording>> = kotlinx.coroutines.flow.combine(recordings, flowOf(limit)) { rows, size -> rows.take(size) }
    suspend fun position(id: String): Int = recordings.value.indexOfFirst { it.id == id } + 1
    fun attachments(ids: List<Long>): Flow<List<SavedCallRecording>> = kotlinx.coroutines.flow.combine(recordings, flowOf(ids)) { rows, keys -> rows.filter { it.callLogId in keys } }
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
