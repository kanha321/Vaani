package com.kanhaji.vaani.ui.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.PendingDeleteStore
import com.kanhaji.vaani.model.SavedCallRecording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecordingsViewModel(
    private val repository: CallRecordingRepository,
    playerFactory: (CoroutineScope) -> CallAudioPlayer = { CallAudioPlayer(it) }
) : ViewModel() {

    private val player = playerFactory(viewModelScope)
    private val deleteStore = PendingDeleteStore<String, SavedCallRecording>(viewModelScope, { it.id }) { rec ->
        repository.deleteRecording(rec.id)
    }

    val recordings: StateFlow<List<SavedCallRecording>> = combine(repository.recordings, deleteStore.staged) { list, staged ->
        if (staged.isEmpty()) list else list.filterNot { it.id in staged }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), repository.recordings.value)

    val playback: StateFlow<RecordingPlaybackState> = player.playback

    fun togglePlay(recording: SavedCallRecording) = player.togglePlay(recording.id, recording.filePath)

    fun stageDelete(recording: SavedCallRecording) {
        if (playback.value.activeId == recording.id) player.stop()
        deleteStore.stage(recording)
    }

    fun restoreDeleted(recording: SavedCallRecording) = deleteStore.restore(recording)

    fun commitDelete(recording: SavedCallRecording) = deleteStore.commit(recording)

    val isLoading = repository.isLoading
    private val clearing = MutableStateFlow(false)
    val isClearing = clearing.asStateFlow()

    fun clearAll() {
        if (clearing.value) return
        clearing.value = true
        deleteStore.clearAllStaged()
        player.stop()
        viewModelScope.launch {
            try {
                repository.clearAll()
            } finally {
                clearing.value = false
            }
        }
    }

    override fun onCleared() {
        deleteStore.commitAllPending()
        player.stop()
        super.onCleared()
    }
}
