package com.kanhaji.vaani.ui.transcripts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.PendingDeleteStore
import com.kanhaji.vaani.model.SavedCallTranscript
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TranscriptHistoryViewModel(
    private val repository: CallTranscriptRepository
) : ViewModel() {

    private val deleteStore = PendingDeleteStore<String, SavedCallTranscript>(viewModelScope, { it.sessionId }) { session ->
        repository.deleteSession(session.sessionId)
    }

    val sessions: StateFlow<List<SavedCallTranscript>> = combine(repository.sessions, deleteStore.staged) { list, staged ->
        if (staged.isEmpty()) list else list.filterNot { it.sessionId in staged }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), repository.sessions.value)

    fun stageDelete(session: SavedCallTranscript) = deleteStore.stage(session)

    fun restoreDeleted(session: SavedCallTranscript) = deleteStore.restore(session)

    fun commitDelete(session: SavedCallTranscript) = deleteStore.commit(session)

    fun clearAll() {
        deleteStore.clearAllStaged()
        viewModelScope.launch { repository.clearAll() }
    }

    override fun onCleared() {
        deleteStore.commitAllPending()
        super.onCleared()
    }
}
