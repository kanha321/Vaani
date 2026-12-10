package com.kanhaji.vaani.ui.recordings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.model.SavedCallRecording
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class RecordingsViewModel(
    private val repository: CallRecordingRepository,
    private val playerFactory: (kotlinx.coroutines.CoroutineScope) -> CallAudioPlayer = { CallAudioPlayer(it) }
) : ViewModel() {

    private val player = playerFactory(viewModelScope)
    val recordings: StateFlow<List<SavedCallRecording>> = repository.recordings
    val playback: StateFlow<RecordingPlaybackState> = player.playback

    fun togglePlay(recording: SavedCallRecording) = player.togglePlay(recording.id, recording.filePath)

    fun deleteRecording(recordingId: String) {
        if (playback.value.activeId == recordingId) player.stop()
        viewModelScope.launch { repository.deleteRecording(recordingId) }
    }

    fun clearAll() {
        player.stop()
        viewModelScope.launch { repository.clearAll() }
    }

    override fun onCleared() {
        player.stop()
        super.onCleared()
    }
}
