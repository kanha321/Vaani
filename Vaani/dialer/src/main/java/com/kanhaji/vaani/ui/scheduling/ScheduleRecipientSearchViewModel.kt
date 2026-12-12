package com.kanhaji.vaani.ui.scheduling

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.scheduling.ScheduleRecipientSearch
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class ScheduleRecipientSearchViewModel(
    private val contacts: ContactsRepository
) : ViewModel() {
    private val search = ScheduleRecipientSearch()
    private val query = MutableStateFlow("")
    val suggestions = combine(query, contacts.contacts) { text, items ->
        search.suggestions(text, items)
    }.debounce(150).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _problem = MutableStateFlow<String?>(null)
    val problem = _problem.asStateFlow()
    private var refreshJob: Job? = null

    fun updateQuery(value: String) {
        query.value = value
    }

    fun refreshContacts() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _loading.value = true
            _problem.value = null
            try {
                when (val result = contacts.refresh()) {
                    is DialerResult.Success -> Unit
                    is DialerResult.Failure -> {
                        _problem.value = when (result.error) {
                            DialerError.MissingPermission -> "Allow contacts access to search for people."
                            else -> "Could not load contacts. Try again."
                        }
                    }
                }
            } finally {
                _loading.value = false
            }
        }
    }
}
