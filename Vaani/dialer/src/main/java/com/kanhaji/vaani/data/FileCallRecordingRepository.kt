package com.kanhaji.vaani.data

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallRecordingStorageBridge
import com.kanhaji.vaani.model.SavedCallRecording
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class FileCallRecordingRepository(
    private val indexFile: File,
    private val recordingsDir: File,
    private val dispatchers: AppDispatchers,
    private val storageBridge: CallRecordingStorageBridge = CallRecordingStorageBridge.LocalOnly
) : CallRecordingRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val _recordings = MutableStateFlow<List<SavedCallRecording>>(emptyList())
    private val loading = MutableStateFlow(true)
    override val isLoading = loading.asStateFlow()
    private val initialLoad = CoroutineScope(dispatchers.io).launch {
        try {
            _recordings.value = readInitial()
        } finally {
            loading.value = false
        }
    }

    override suspend fun awaitLoaded() = initialLoad.join()

    override val recordings: StateFlow<List<SavedCallRecording>> = _recordings.asStateFlow()

    override fun createOutputFile(sessionId: String): File {
        recordingsDir.mkdirs()
        return File(recordingsDir, "call_$sessionId.m4a")
    }

    override suspend fun saveRecording(recording: SavedCallRecording) {
        awaitLoaded()
        withContext(dispatchers.io) {
            val finalized = storageBridge.finalizeFile(File(recording.filePath), recording)
            mutex.withLock {
                val combined = (listOf(finalized) + _recordings.value.filterNot { it.id == finalized.id })
                    .sortedByDescending { it.startedAtMs }
                val kept = combined.take(MAX_RECORDINGS)
                combined.drop(MAX_RECORDINGS).forEach { storageBridge.delete(it.filePath) }
                writeIndex(kept)
                _recordings.value = kept
            }
        }
    }

    override suspend fun deleteRecording(recordingId: String) {
        awaitLoaded()
        withContext(dispatchers.io) {
            mutex.withLock {
                val target = _recordings.value.firstOrNull { it.id == recordingId }
                val updated = _recordings.value.filterNot { it.id == recordingId }
                writeIndex(updated)
                _recordings.value = updated
                target?.let { storageBridge.delete(it.filePath) }
            }
        }
    }

    override suspend fun clearAll() {
        awaitLoaded()
        withContext(dispatchers.io) {
            mutex.withLock {
                _recordings.value.forEach { storageBridge.delete(it.filePath) }
                writeIndex(emptyList())
                _recordings.value = emptyList()
            }
        }
    }

    private fun readInitial(): List<SavedCallRecording> = runCatching {
        if (!indexFile.exists()) return emptyList()
        val raw = indexFile.readText()
        if (raw.isBlank()) return emptyList()
        json.decodeFromString<List<SavedCallRecording>>(raw)
            .filter { storageBridge.exists(it.filePath) }
            .sortedByDescending { it.startedAtMs }
            .take(MAX_RECORDINGS)
    }.getOrDefault(emptyList())

    private fun writeIndex(entries: List<SavedCallRecording>) {
        indexFile.parentFile?.mkdirs()
        val encoded = json.encodeToString(entries)
        val temp = File(indexFile.parentFile, "${indexFile.name}.tmp")
        temp.writeText(encoded)
        if (!temp.renameTo(indexFile)) {
            indexFile.writeText(encoded)
            temp.delete()
        }
    }

    private companion object {
        const val MAX_RECORDINGS = 200
    }
}
