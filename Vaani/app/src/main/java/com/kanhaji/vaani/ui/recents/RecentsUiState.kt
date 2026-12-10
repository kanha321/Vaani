package com.kanhaji.vaani.ui.recents

import com.kanhaji.vaani.model.CallHistoryFilter
import com.kanhaji.vaani.model.CallLogEntry

data class RecentsUiState(
    val filter: CallHistoryFilter = CallHistoryFilter.ALL,
    val query: String = "",
    val entries: List<CallLogEntry> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)
