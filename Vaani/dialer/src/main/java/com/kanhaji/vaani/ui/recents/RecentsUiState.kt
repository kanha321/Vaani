package com.kanhaji.vaani.ui.recents

import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

data class RecentsUiState(
    val filter: CallHistoryFilter = CallHistoryFilter.ALL,
    val query: String = "",
    val entries: List<CallLogEntry> = emptyList(),
    val transcriptMatches: Map<Long, SavedCallTranscript> = emptyMap(),
    val recordingMatches: Map<Long, SavedCallRecording> = emptyMap(),
    val playback: RecordingPlaybackState = RecordingPlaybackState(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)
