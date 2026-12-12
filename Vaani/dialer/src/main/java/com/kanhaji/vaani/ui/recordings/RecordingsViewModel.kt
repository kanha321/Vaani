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
import kotlinx.coroutines.flow.flatMapLatest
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

    private val limit = MutableStateFlow(50)
    val hasMore = combine(repository.count, limit) { count, shown -> count > shown }
    fun loadMore() { limit.value += 50 }
    suspend fun reveal(id: String) { limit.value = maxOf(limit.value, repository.position(id)) }
    val recordings: StateFlow<List<SavedCallRecording>> = combine(limit.flatMapLatest(repository::page), deleteStore.staged) { list, staged ->
        if (staged.isEmpty()) list else list.filterNot { it.id in staged }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val playback: StateFlow<RecordingPlaybackState> = player.playback

    fun togglePlay(recording: SavedCallRecording) = player.togglePlay(recording.id, recording.filePath)

    fun stageDelete(recording: SavedCallRecording) {
        if (playback.value.activeId == recording.id) player.stop()
        deleteStore.stage(recording)
    }

    fun restoreDeleted(recording: SavedCallRecording) = deleteStore.restore(recording)

    fun commitDelete(recording: SavedCallRecording) = deleteStore.commit(recording)

    val error = repository.error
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
