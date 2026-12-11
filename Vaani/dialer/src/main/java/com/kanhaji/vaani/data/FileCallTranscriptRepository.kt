package com.kanhaji.vaani.data

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.model.SavedCallTranscript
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

class FileCallTranscriptRepository(
    private val storageFile: File,
    private val dispatchers: AppDispatchers
) : CallTranscriptRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val _sessions = MutableStateFlow<List<SavedCallTranscript>>(emptyList())
    private val loading = MutableStateFlow(true)
    override val isLoading = loading.asStateFlow()
    private val initialLoad = CoroutineScope(dispatchers.io).launch {
        try {
            _sessions.value = readInitial()
        } finally {
            loading.value = false
        }
    }

    override suspend fun awaitLoaded() = initialLoad.join()

    override val sessions: StateFlow<List<SavedCallTranscript>> = _sessions.asStateFlow()

    override suspend fun saveSession(session: SavedCallTranscript) {
        if (session.lines.isEmpty()) return
        awaitLoaded()
        withContext(dispatchers.io) {
            mutex.withLock {
                val updated = (listOf(session) + _sessions.value.filterNot { it.sessionId == session.sessionId })
                    .sortedByDescending { it.startedAtMs }
                    .take(MAX_SAVED_SESSIONS)
                writeAll(updated)
                _sessions.value = updated
            }
        }
    }

    override suspend fun deleteSession(sessionId: String) {
        awaitLoaded()
        withContext(dispatchers.io) {
            mutex.withLock {
                val updated = _sessions.value.filterNot { it.sessionId == sessionId }
                writeAll(updated)
                _sessions.value = updated
            }
        }
    }

    override suspend fun clearAll() {
        awaitLoaded()
        withContext(dispatchers.io) {
            mutex.withLock {
                writeAll(emptyList())
                _sessions.value = emptyList()
            }
        }
    }

    private fun readInitial(): List<SavedCallTranscript> = runCatching {
        if (!storageFile.exists()) return emptyList()
        val raw = storageFile.readText()
        if (raw.isBlank()) return emptyList()
        json.decodeFromString<List<SavedCallTranscript>>(raw)
            .sortedByDescending { it.startedAtMs }
            .take(MAX_SAVED_SESSIONS)
    }.getOrDefault(emptyList())

    private fun writeAll(entries: List<SavedCallTranscript>) {
        storageFile.parentFile?.mkdirs()
        val encoded = json.encodeToString(entries)
        val temp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        temp.writeText(encoded)
        if (!temp.renameTo(storageFile)) {
            storageFile.writeText(encoded)
            temp.delete()
        }
    }

    private companion object {
        const val MAX_SAVED_SESSIONS = 100
    }
}
