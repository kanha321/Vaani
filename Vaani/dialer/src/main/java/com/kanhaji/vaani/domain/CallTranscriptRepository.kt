package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallTranscript
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface CallTranscriptRepository {
    suspend fun awaitLoaded() = Unit
    val isLoading: Flow<Boolean> get() = flowOf(false)
    val sessions: StateFlow<List<SavedCallTranscript>>
    suspend fun saveSession(session: SavedCallTranscript)
    suspend fun deleteSession(sessionId: String)
    suspend fun clearAll()

    object NoOp : CallTranscriptRepository {
        private val empty = MutableStateFlow<List<SavedCallTranscript>>(emptyList())
        override val sessions: StateFlow<List<SavedCallTranscript>> = empty.asStateFlow()
        override suspend fun saveSession(session: SavedCallTranscript) = Unit
        override suspend fun deleteSession(sessionId: String) = Unit
        override suspend fun clearAll() = Unit
    }
}

object TranscriptMatcher {
    fun findForCall(entry: CallLogEntry, sessions: List<SavedCallTranscript>): SavedCallTranscript? =
        CallArtifactMatcher.findForCall(entry, sessions, { it.number }, { it.startedAtMs })

    fun matchEntries(entries: List<CallLogEntry>, sessions: List<SavedCallTranscript>): Map<Long, SavedCallTranscript> =
        CallArtifactMatcher.matchEntries(entries, sessions, { it.number }, { it.startedAtMs })
}
