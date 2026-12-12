package com.kanhaji.vaani.ui.recents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogFilter
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.PendingDeleteStore
import com.kanhaji.vaani.domain.RecordingMatcher
import com.kanhaji.vaani.domain.TranscriptMatcher
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.ui.recordings.CallAudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

class RecentsViewModel(
    private val callLogRepository: CallLogRepository,
    private val callController: CallController,
    private val transcriptRepository: CallTranscriptRepository = CallTranscriptRepository.NoOp,
    private val recordingRepository: CallRecordingRepository = CallRecordingRepository.NoOp,
    playerFactory: (CoroutineScope) -> CallAudioPlayer = { CallAudioPlayer(it) }
) : ViewModel() {

    private val audioPlayer = playerFactory(viewModelScope)
    private val deleteStore = PendingDeleteStore<Long, CallLogEntry>(viewModelScope, { it.id }) { entry ->
        callLogRepository.deleteEntries(entry.rowIds)
    }
    private val contactNumbers = MutableStateFlow<List<String>>(emptyList())
    private val filterFlow = MutableStateFlow(CallHistoryFilter.ALL)
    private val queryFlow = MutableStateFlow("")
    private val textSearchEnabled = MutableStateFlow(true)
    private val refreshingFlow = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)

    private val visibleCallsFlow = combine(callLogRepository.calls, deleteStore.staged, contactNumbers) { calls, staged, numbers ->
        calls.filter { call -> call.id !in staged && (numbers.isEmpty() || numbers.any {
            com.kanhaji.vaani.domain.PhoneNumberUtils.numbersLikelyMatch(call.number, it)
        }) }
    }

    private val filteredCallsFlow = combine(
        visibleCallsFlow,
        filterFlow,
        combine(queryFlow, textSearchEnabled, ::Pair),
        transcriptRepository.sessions
    ) { calls, filter, (query, searchEnabled), savedSessions ->
        val filtered = CallLogFilter.filter(calls, filter, if (searchEnabled) query else "")
        val grouped = CallLogFilter.groupByDateAndConsecutiveNumber(filtered, ZoneId.systemDefault())
        Triple(filter, query, grouped to TranscriptMatcher.matchEntries(grouped, savedSessions))
    }.flatMapLatest { (filter, query, data) ->
        recordingRepository.attachments(data.first.map { it.id }).map { recordings ->
            val byCall = recordings.groupBy { it.callLogId }.mapNotNull { (id, segments) ->
                id?.let { it to segments.maxBy { rec -> rec.startedAtMs } }
            }.toMap()
            Triple(filter, query, Triple(data.first, data.second, byCall))
        }
    }

    val uiState: StateFlow<RecentsUiState> = combine(
        filteredCallsFlow,
        audioPlayer.playback,
        refreshingFlow,
        errorFlow
    ) { (filter, query, data), playback, refreshing, error ->
        RecentsUiState(
            filter = filter,
            query = query,
            entries = data.first,
            transcriptMatches = data.second,
            recordingMatches = data.third,
            playback = playback,
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), RecentsUiState())

    fun togglePlayRecording(recording: SavedCallRecording) = audioPlayer.togglePlay(recording.id, recording.filePath)

    fun setContactNumbers(numbers: List<String>) { contactNumbers.value = numbers }

    fun selectFilter(filter: CallHistoryFilter) { filterFlow.value = filter }

    fun updateQuery(query: String) { queryFlow.value = query }

    fun setTextSearchEnabled(enabled: Boolean) { textSearchEnabled.value = enabled }

    fun refresh() {
        viewModelScope.launch {
            refreshingFlow.value = true
            when (val res = callLogRepository.refresh()) {
                is DialerResult.Success -> errorFlow.value = null
                is DialerResult.Failure -> if (res.error == DialerError.MissingPermission) errorFlow.value = "Call history permission required" else {
                    errorFlow.value = (res.error as? DialerError.PlatformFailure)?.reason
                }
            }
            refreshingFlow.value = false
        }
    }

    fun dial(number: String) {
        if (number.isBlank()) return
        val res = callController.placeCall(number)
        if (res is DialerResult.Failure) {
            errorFlow.value = when (val err = res.error) {
                DialerError.MissingPermission -> "Grant phone permission to place calls"
                is DialerError.PlatformFailure -> err.reason
                else -> "Unable to place call"
            }
        }
    }

    fun stageDelete(entry: CallLogEntry) = deleteStore.stage(entry)

    fun restoreDeleted(entry: CallLogEntry) = deleteStore.restore(entry)

    fun commitDelete(entry: CallLogEntry) = deleteStore.commit(entry)

    override fun onCleared() {
        deleteStore.commitAllPending()
        audioPlayer.stop()
        super.onCleared()
    }
}
