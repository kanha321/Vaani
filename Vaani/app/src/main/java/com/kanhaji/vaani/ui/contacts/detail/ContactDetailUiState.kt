package com.kanhaji.vaani.ui.contacts.detail

import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.ui.recordings.RecordingPlaybackState

enum class NumberPickerPurpose {
    CALL,
    MESSAGE
}

data class ContactDetailUiState(
    val contact: Contact? = null,
    val extraInfo: ContactExtraInfo = ContactExtraInfo(),
    val recentCalls: List<CallLogEntry> = emptyList(),
    val transcriptMatches: Map<Long, SavedCallTranscript> = emptyMap(),
    val recordingMatches: Map<Long, SavedCallRecording> = emptyMap(),
    val playback: RecordingPlaybackState = RecordingPlaybackState(),
    val numberPickerPurpose: NumberPickerPurpose? = null,
    val errorMessage: String? = null
) {
    val showNumberPicker: Boolean get() = numberPickerPurpose != null
}
