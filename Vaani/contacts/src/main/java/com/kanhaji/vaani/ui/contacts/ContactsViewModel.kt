package com.kanhaji.vaani.ui.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.ContactsFilter
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ContactsViewModel(private val contactsRepository: ContactsRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    private val loading = MutableStateFlow(true)
    private val error = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    val uiState = combine(contactsRepository.contacts, query, loading, error) { contacts, text, busy, message ->
        ContactsUiState(text, ContactsFilter.filterAndSort(contacts, text), errorMessage = message, isLoading = busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ContactsUiState())

    fun updateQuery(value: String) { query.value = value }
    fun refresh() {
        if (refreshJob?.isActive == true) return
        loading.value = true
        error.value = null
        refreshJob = viewModelScope.launch {
            try {
                val result = contactsRepository.refresh()
                if (result is DialerResult.Failure) error.value = result.error.toUserMessage()
            } finally {
                loading.value = false
            }
        }
    }
}
