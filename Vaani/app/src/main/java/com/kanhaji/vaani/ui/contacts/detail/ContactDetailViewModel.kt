package com.kanhaji.vaani.ui.contacts.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.domain.RecordingMatcher
import com.kanhaji.vaani.domain.TranscriptMatcher
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.ui.recordings.CallAudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ContactDetailViewModel(
    private val contactsRepository: ContactsRepository,
    private val callLogRepository: CallLogRepository,
    private val callController: CallController,
    private val transcriptRepository: CallTranscriptRepository = CallTranscriptRepository.NoOp,
    private val recordingRepository: CallRecordingRepository = CallRecordingRepository.NoOp,
    private val extrasReader: ContactExtrasReader = ContactExtrasReader.Empty,
    private val contactWriteRepository: ContactWriteRepository = ContactWriteRepository.NoOp,
    playerFactory: (CoroutineScope) -> CallAudioPlayer = { CallAudioPlayer(it) }
) : ViewModel() {

    private val audioPlayer = playerFactory(viewModelScope)
    private val contactIdFlow = MutableStateFlow<String?>(null)
    private val extraInfoFlow = MutableStateFlow(ContactExtraInfo())
    private val pickerFlow = MutableStateFlow<NumberPickerPurpose?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    private val contactAndCallsFlow = combine(
        contactIdFlow,
        contactsRepository.contacts,
        callLogRepository.calls,
        transcriptRepository.sessions,
        recordingRepository.recordings
    ) { id, contacts, calls, sessions, recordings ->
        val contact = id?.let { targetId -> contacts.firstOrNull { it.id == targetId } }
        val matchingCalls = if (contact == null || contact.phones.isEmpty()) {
            emptyList()
        } else {
            calls.filter { entry ->
                entry.number.isNotBlank() &&
                    contact.phones.any { phone -> PhoneNumberUtils.numbersLikelyMatch(entry.number, phone.number) }
            }.take(MAX_RECENT_CALLS)
        }
        val tMatches = TranscriptMatcher.matchEntries(matchingCalls, sessions)
        val rMatches = RecordingMatcher.matchEntries(matchingCalls, recordings)
        Triple(contact, matchingCalls, tMatches to rMatches)
    }

    val uiState: StateFlow<ContactDetailUiState> = combine(
        contactAndCallsFlow,
        extraInfoFlow,
        audioPlayer.playback,
        pickerFlow,
        errorFlow
    ) { (contact, calls, matchPair), extra, playback, picker, error ->
        ContactDetailUiState(
            contact = contact,
            extraInfo = extra,
            recentCalls = calls,
            transcriptMatches = matchPair.first,
            recordingMatches = matchPair.second,
            playback = playback,
            numberPickerPurpose = picker,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ContactDetailUiState())

    fun selectContact(contactId: String) {
        val changed = contactIdFlow.value != contactId
        contactIdFlow.value = contactId
        if (changed) extraInfoFlow.value = ContactExtraInfo()
        viewModelScope.launch { extraInfoFlow.value = extrasReader.load(contactId) }
    }

    fun requestPrimaryCall() {
        val phones = uiState.value.contact?.phones.orEmpty()
        when (phones.size) {
            0 -> Unit
            1 -> dialNumber(phones.first().number)
            else -> pickerFlow.value = NumberPickerPurpose.CALL
        }
    }

    fun requestMessageNumberPicker() {
        pickerFlow.value = NumberPickerPurpose.MESSAGE
    }

    fun dismissNumberPicker() { pickerFlow.value = null }

    fun toggleStarred() {
        val contact = uiState.value.contact ?: return
        viewModelScope.launch {
            val res = contactWriteRepository.setStarred(contact.id, !contact.isStarred)
            if (res is DialerResult.Failure) {
                errorFlow.value = when (val err = res.error) {
                    DialerError.MissingPermission -> "Grant Contacts write permission to update favorites"
                    is DialerError.PlatformFailure -> err.reason
                    else -> "Unable to update favorite"
                }
            }
        }
    }

    fun dialNumber(number: String) {
        pickerFlow.value = null
        if (number.isBlank()) return
        when (val res = callController.placeCall(number)) {
            is DialerResult.Success -> errorFlow.value = null
            is DialerResult.Failure -> errorFlow.value = when (val err = res.error) {
                DialerError.MissingPermission -> "Grant phone permission to place calls"
                is DialerError.PlatformFailure -> err.reason
                else -> "Unable to place call"
            }
        }
    }

    fun togglePlayRecording(recording: SavedCallRecording) = audioPlayer.togglePlay(recording.id, recording.filePath)

    fun clearError() { errorFlow.value = null }

    override fun onCleared() {
        audioPlayer.stop()
        super.onCleared()
    }

    private companion object {
        const val MAX_RECENT_CALLS = 20
    }
}
