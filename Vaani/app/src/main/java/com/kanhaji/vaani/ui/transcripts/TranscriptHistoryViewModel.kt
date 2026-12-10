package com.kanhaji.vaani.ui.transcripts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.model.SavedCallTranscript
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class TranscriptHistoryViewModel(
    private val repository: CallTranscriptRepository
) : ViewModel() {

    val sessions: StateFlow<List<SavedCallTranscript>> = repository.sessions

    fun deleteSession(sessionId: String) {
        viewModelScope.launch { repository.deleteSession(sessionId) }
    }

    fun clearAll() {
        viewModelScope.launch { repository.clearAll() }
    }
}
