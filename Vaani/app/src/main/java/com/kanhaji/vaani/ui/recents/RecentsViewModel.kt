package com.kanhaji.vaani.ui.recents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogFilter
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecentsViewModel(
    private val callLogRepository: CallLogRepository,
    private val callController: CallController
) : ViewModel() {

    private val filterFlow = MutableStateFlow(CallHistoryFilter.ALL)
    private val queryFlow = MutableStateFlow("")
    private val refreshingFlow = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<RecentsUiState> = combine(
        callLogRepository.calls,
        filterFlow,
        queryFlow,
        refreshingFlow,
        errorFlow
    ) { calls, filter, query, refreshing, error ->
        RecentsUiState(
            filter = filter,
            query = query,
            entries = CallLogFilter.filter(calls, filter, query),
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), RecentsUiState())

    fun selectFilter(filter: CallHistoryFilter) {
        filterFlow.value = filter
    }

    fun updateQuery(query: String) {
        queryFlow.value = query
    }

    fun refresh() {
        viewModelScope.launch {
            refreshingFlow.value = true
            when (val res = callLogRepository.refresh()) {
                is DialerResult.Success -> errorFlow.value = null
                is DialerResult.Failure -> if (res.error !is DialerError.MissingPermission) {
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

    fun deleteEntry(entry: CallLogEntry) {
        viewModelScope.launch {
            callLogRepository.deleteEntries(entry.rowIds)
        }
    }
}
